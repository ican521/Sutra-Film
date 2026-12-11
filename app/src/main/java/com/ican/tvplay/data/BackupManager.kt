package com.ican.tvplay.data

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.os.Environment
import androidx.room.withTransaction
import com.ican.tvplay.data.local.AppDatabase
import com.ican.tvplay.data.local.FavoriteEntity
import com.ican.tvplay.data.local.HistoryEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 备份与恢复管理器（照搬 fongmi BackupManager / Backup / Prefers 方案）。
 *
 * 核心对齐点：
 * 1. fongmi `Backup.prefers` 用 `Map<String, ?>` 保留原始类型（Gson 序列化），
 *    这里用 `Map<String, JsonElement>` 等价实现 —— Boolean/Int/Float/StringSet 不再被 toString() 毁掉；
 * 2. 恢复时分派写回（fongmi `Prefers.put(key, obj)` 同款：按运行时类型 putString/putBoolean/putFloat/putInt），
 *    修复旧版恢复后重启 getBoolean()/getInt() 抛 ClassCastException 闪退的问题；
 * 3. 恢复顺序与 fongmi `Backup.restore()` 一致：先清库 → 写数据 → 最后写 prefs。
 *
 * 备份内容：SharedPreferences 全部设置（剔除已下线功能的残留键）+ 收藏表 + 历史表。
 * JSON 格式，通过 SAF 由用户选择文件位置；导出用紧凑格式（收藏/历史几千条时体积差近一半）。
 */
object BackupManager {

    /** 当前备份格式版本；恢复时 version 高于它的文件直接拒绝 */
    const val CURRENT_VERSION = 2

    /**
     * 本地备份根目录名：`/sdcard/鼠条备份`。
     * 特意不共用 fongmi 的 `/sdcard/TV`：那边文件名是 `yyyy-MM-dd.tv`，
     * 同目录同日会互相覆盖，它的 trim() 也会把我们不认识的条目当垃圾处理。
     * 中文目录名在 Android 外部存储（FUSE/sdcardfs）里是 UTF-8，文件管理器正常显示。
     */
    private const val LOCAL_ROOT_NAME = "鼠条备份"

    /** 恢复前自动快照保留份数（fongmi 每日快照留 7 份，这里只在恢复前生成，3 份够回滚） */
    private const val AUTO_KEEP = 3

    /** 手动备份：一天一份（同天覆盖），保留最近 7 份（对齐 fongmi MAX_BACKUPS） */
    private const val MANUAL_PREFIX = "manual_"
    private const val MANUAL_KEEP = 7

    /** 每日自动备份：每天首次启动写一份，保留最近 7 天（对齐 fongmi MAX_BACKUPS） */
    private const val DAILY_PREFIX = "daily_"
    private const val DAILY_KEEP = 7

    /** 恢复文件大小上限：防止误选大文件把整份内容读进内存导致 OOM */
    private const val MAX_BACKUP_BYTES = 64L * 1024 * 1024

    /**
     * 已下线功能的残留键：顶栏模糊 / 底栏模糊 / 液态玻璃（enable_blur）、旧的预测性返回开关。
     * 代码里已无任何读取方，导出时剔除、恢复时忽略，
     * 避免新备份继续携带死键、旧备份又把死键写回 prefs。
     */
    private val OBSOLETE_PREF_KEYS = setOf(
        "top_bar_blur",
        "bottom_bar_blur",
        "enable_blur",
        "enable_predictive_back",
    )

    /** 导出用紧凑 JSON（不 prettyPrint：历史/收藏成千条时体积明显更小） */
    private val writeJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /** 读取用：宽容未知字段，保证旧备份仍可恢复 */
    private val readJson = Json {
        ignoreUnknownKeys = true
    }

    @Serializable
    data class BackupData(
        val version: Int = CURRENT_VERSION,
        val timestamp: Long = System.currentTimeMillis(),
        /** 保留原始类型的 prefs（fongmi: Map<String, ?>） */
        val prefers: Map<String, JsonElement> = emptyMap(),
        val favorites: List<FavoriteEntity> = emptyList(),
        val history: List<HistoryEntity> = emptyList(),
    )

    /** 恢复前给确认弹窗用的摘要（只解析，不写任何数据） */
    data class BackupSummary(
        val version: Int,
        val timestamp: Long,
        val configUrl: String,
        val siteKey: String,
        val favoriteCount: Int,
        val historyCount: Int,
    )

    /** 恢复结果：UI 按类型给不同提示，不再只有「成功/失败」 */
    sealed interface RestoreResult {
        data object Success : RestoreResult

        /** 文件里既没有设置也没有收藏/历史：恢复它等于清空当前数据，必须明确告诉用户 */
        data object Empty : RestoreResult

        /** 备份来自更新版本的 App，当前版本不认识新格式 */
        data object VersionTooNew : RestoreResult

        data object TooLarge : RestoreResult

        /** 读不出来 / JSON 损坏 / 不是本 App 的备份 */
        data object Invalid : RestoreResult
    }

    /** 本地备份目录里的一项（恢复列表用） */
    data class LocalBackup(
        val file: File,
        /** 恢复前自动快照（auto_ 前缀），列表里单独标记，方便回滚 */
        val auto: Boolean,
        /** 每日自动备份（daily_ 前缀） */
        val daily: Boolean,
        val sizeBytes: Long,
        val modified: Long,
    )

    /**
     * 写 `/sdcard/鼠条备份` 需要「所有文件访问」（MANAGE_EXTERNAL_STORAGE，Manifest 已声明）。
     * Android 10 及以下走 legacy 存储，直接可用。
     */
    fun storageReady(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager()

    /** 本地备份目录（不存在则创建）；不可用时返回 null */
    fun localBackupDir(): File? = runCatching {
        val dir = File(Environment.getExternalStorageDirectory(), LOCAL_ROOT_NAME)
        if (!dir.exists() && !dir.mkdirs()) null else dir.takeIf { it.isDirectory }
    }.getOrNull()

    /** 列出本地备份，按修改时间倒序（手动 / 每日 / 恢复前快照混排，靠标记区分） */
    fun listLocalBackups(): List<LocalBackup> =
        localBackupDir()?.listFiles { f -> f.isFile && f.name.endsWith(".json") }
            ?.sortedByDescending { it.lastModified() }
            ?.map {
                LocalBackup(
                    file = it,
                    auto = it.name.startsWith("auto_"),
                    daily = it.name.startsWith(DAILY_PREFIX),
                    sizeBytes = it.length(),
                    modified = it.lastModified(),
                )
            }
            .orEmpty()

    /** 文件超出上限时抛出，供 restore/peek 区分「太大」和「解析失败」 */
    private class TooLargeException : Exception()

    /** SharedPreferences 原始值 → JsonElement（保留类型，等价 fongmi Gson 直接序列化 Object） */
    private fun Any?.toJsonElement(): JsonElement = when (this) {
        null -> JsonNull
        is String -> JsonPrimitive(this)
        is Boolean -> JsonPrimitive(this)
        is Int -> JsonPrimitive(this)
        is Long -> JsonPrimitive(this)
        is Float -> JsonPrimitive(this)
        is Double -> JsonPrimitive(this)
        is Set<*> -> JsonArray(mapNotNull { (it as? String)?.let(::JsonPrimitive) })
        else -> JsonPrimitive(toString())
    }

    /**
     * JsonElement → 分派写回 SharedPreferences（照搬 fongmi `Prefers.put` 的类型分派）。
     * JsonNull 跳过（fongmi: `if (obj == null) return`）。
     */
    private fun SharedPreferences.Editor.putTyped(key: String, el: JsonElement) {
        when (el) {
            is JsonNull -> Unit
            // StringSet（fongmi 无此类型，此处对应我们的 search_history / drive_configs）
            is JsonArray -> putStringSet(
                key,
                el.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }.toSet(),
            )
            is JsonPrimitive -> when {
                el.isString -> putString(key, el.content)
                el.booleanOrNull != null -> el.booleanOrNull?.let { putBoolean(key, it) }
                // fongmi: Number 含 '.' → Float，否则 Int
                el.content.contains('.') -> el.floatOrNull?.let { putFloat(key, it) }
                    ?: el.content.toDoubleOrNull()?.let { putFloat(key, it.toFloat()) }
                    ?: Unit
                el.intOrNull != null -> el.intOrNull?.let { putInt(key, it) }
                // 超出 Int 范围的数字兜底 Long（fongmi 会截断为 int，这里更稳）
                el.longOrNull != null -> el.longOrNull?.let { putLong(key, it) }
                else -> Unit
            }
            // prefs 不会出现 JsonObject，忽略
            else -> Unit
        }
    }

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences("tvplay_settings", Context.MODE_PRIVATE)

    /** 汇总当前数据（prefs + 收藏 + 历史），本地备份 / SAF 导出 / 自动快照共用 */
    private suspend fun collectData(context: Context): BackupData {
        // 保留原始类型（fongmi: backup.setPrefers(Prefers.getPrefers().getAll())）
        // 已下线功能的残留键不写入备份
        val prefersMap = prefs(context).all
            .filterKeys { it !in OBSOLETE_PREF_KEYS }
            .mapValues { (_, v) -> v.toJsonElement() }

        val db = AppDatabase.get(context.applicationContext)
        return BackupData(
            prefers = prefersMap,
            favorites = db.favoriteDao().observeAll().first(),
            history = db.historyDao().observeAll().first(),
        )
    }

    private fun stamp(): String =
        SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())

    /** 导出备份到指定 Uri（SAF 返回的文件） */
    suspend fun backup(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val data = collectData(context)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(writeJson.encodeToString(BackupData.serializer(), data).toByteArray())
            } ?: return@runCatching false
            true
        }.getOrDefault(false)
    }

    /**
     * 手动备份到本地固定目录：`/sdcard/鼠条备份/manual_yyyyMMdd.json`。
     * 一天一份，同一天再点备份直接覆盖当天那份（fongmi `yyyy-MM-dd.tv` 同款行为），
     * 写完只保留最近 [MANUAL_KEEP] 份。
     */
    suspend fun backupToLocal(context: Context): File? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = localBackupDir() ?: return@runCatching null
            val day = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
            val file = File(dir, "$MANUAL_PREFIX$day.json")
            val data = collectData(context)
            file.outputStream().use {
                it.write(writeJson.encodeToString(BackupData.serializer(), data).toByteArray())
            }
            dir.listFiles { f ->
                f.isFile && f.name.startsWith(MANUAL_PREFIX) && f.name.endsWith(".json")
            }
                ?.sortedByDescending { it.lastModified() }
                ?.drop(MANUAL_KEEP)
                ?.forEach { it.delete() }
            file
        }.getOrNull()
    }

    /**
     * 恢复前自动快照：把当前数据先写一份，保留最近 [AUTO_KEEP] 份。
     * 返回 null 表示快照失败（调用方照常恢复，但要提示用户）。
     */
    suspend fun autoSnapshot(context: Context): File? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = localBackupDir() ?: return@runCatching null
            val file = File(dir, "auto_${stamp()}.json")
            val data = collectData(context)
            file.outputStream().use {
                it.write(writeJson.encodeToString(BackupData.serializer(), data).toByteArray())
            }
            dir.listFiles { f -> f.isFile && f.name.startsWith("auto_") && f.name.endsWith(".json") }
                ?.sortedByDescending { it.lastModified() }
                ?.drop(AUTO_KEEP)
                ?.forEach { it.delete() }
            file
        }.getOrNull()
    }

    /**
     * 每日自动备份：每天首次启动写一份 `daily_yyyyMMdd.json`，只保留最近 [DAILY_KEEP] 天。
     * 当天已有非空文件则跳过；返回 null 表示今天已备份 / 无权限 / 写入失败（启动路径静默处理）。
     */
    suspend fun dailyBackupIfNeeded(context: Context): File? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = localBackupDir() ?: return@runCatching null
            val today = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
            val target = File(dir, "$DAILY_PREFIX$today.json")
            if (target.isFile && target.length() > 0L) return@runCatching null
            val data = collectData(context)
            target.outputStream().use {
                it.write(writeJson.encodeToString(BackupData.serializer(), data).toByteArray())
            }
            dir.listFiles { f ->
                f.isFile && f.name.startsWith(DAILY_PREFIX) && f.name.endsWith(".json")
            }
                ?.sortedByDescending { it.lastModified() }
                ?.drop(DAILY_KEEP)
                ?.forEach { it.delete() }
            target
        }.getOrNull()
    }

    private fun summaryOf(data: BackupData): BackupSummary = BackupSummary(
        version = data.version,
        timestamp = data.timestamp,
        configUrl = data.prefers["config_url"]?.let { el ->
            (el as? JsonPrimitive)?.takeIf { it.isString }?.content
        }.orEmpty(),
        siteKey = data.prefers["site_key"]?.let { el ->
            (el as? JsonPrimitive)?.takeIf { it.isString }?.content
        }.orEmpty(),
        favoriteCount = data.favorites.size,
        historyCount = data.history.size,
    )

    /**
     * 读取备份摘要（只解析，不改任何数据）：供恢复前的二次确认弹窗展示
     * 「什么时候的备份、哪个站、多少条收藏/历史」，避免恢复错文件。
     * 文件损坏 / 太大 / 非本 App 备份时返回 null。
     */
    suspend fun peek(context: Context, uri: Uri): BackupSummary? = withContext(Dispatchers.IO) {
        runCatching { decode(context, uri)?.let(::summaryOf) }.getOrNull()
    }

    /** 本地文件版摘要（恢复列表点击后展示） */
    suspend fun peekFile(file: File): BackupSummary? = withContext(Dispatchers.IO) {
        runCatching { decodeFile(file)?.let(::summaryOf) }.getOrNull()
    }

    /** 从指定 Uri 恢复备份（顺序照搬 fongmi `Backup.restore()`：先清库写数据，最后写 prefs） */
    suspend fun restore(context: Context, uri: Uri): RestoreResult = withContext(Dispatchers.IO) {
        val data = try {
            decode(context, uri) ?: return@withContext RestoreResult.Invalid
        } catch (_: TooLargeException) {
            return@withContext RestoreResult.TooLarge
        } catch (_: Throwable) {
            return@withContext RestoreResult.Invalid
        }
        applyData(context, data)
    }

    /** 从本地备份文件恢复（/sdcard/鼠条备份 下的文件） */
    suspend fun restoreFile(context: Context, file: File): RestoreResult = withContext(Dispatchers.IO) {
        val data = try {
            decodeFile(file) ?: return@withContext RestoreResult.Invalid
        } catch (_: TooLargeException) {
            return@withContext RestoreResult.TooLarge
        } catch (_: Throwable) {
            return@withContext RestoreResult.Invalid
        }
        applyData(context, data)
    }

    /** 校验 + 落库 + 写回 prefs（两种恢复入口共用） */
    private suspend fun applyData(context: Context, data: BackupData): RestoreResult {
        if (data.version > CURRENT_VERSION) return RestoreResult.VersionTooNew
        // 三块全空 = 恢复它等于把当前数据清空，必须让用户明确知道
        if (data.prefers.isEmpty() && data.favorites.isEmpty() && data.history.isEmpty()) {
            return RestoreResult.Empty
        }

        runCatching {
            // 恢复数据库：先清空再批量写入（fongmi: clearAllTables() 后 insertOrUpdate）
            // 事务保证中途失败时旧数据不丢
            val db = AppDatabase.get(context.applicationContext)
            db.withTransaction {
                db.favoriteDao().clear()
                db.historyDao().clear()
                if (data.favorites.isNotEmpty()) db.favoriteDao().upsertAll(data.favorites)
                if (data.history.isNotEmpty()) db.historyDao().upsertAll(data.history)
            }

            // 恢复 SharedPreferences：按类型分派写回（fongmi: Prefers.put(key, entry.getValue())）
            // 旧备份里的已下线功能键直接跳过，不再写回 prefs
            val editor = prefs(context).edit()
            data.prefers.forEach { (k, v) ->
                if (k !in OBSOLETE_PREF_KEYS) editor.putTyped(k, v)
            }
            editor.apply()
        }.getOrElse {
            return RestoreResult.Invalid
        }
        return RestoreResult.Success
    }

    /** 字节 → BackupData；空内容或解析失败返回 null */
    private fun parseBytes(bytes: ByteArray): BackupData? {
        if (bytes.isEmpty()) return null
        return runCatching {
            readJson.decodeFromString(BackupData.serializer(), bytes.toString(Charsets.UTF_8))
        }.getOrNull()
    }

    /** 本地文件 → BackupData（先按 length 拦超大文件） */
    private fun decodeFile(file: File): BackupData? {
        if (!file.isFile) return null
        if (file.length() > MAX_BACKUP_BYTES) throw TooLargeException()
        return parseBytes(file.readBytes())
    }

    /**
     * 读文件 → 解析。带大小上限（先看 SAF 报告的 length，再在读取过程中累计校验，
     * 防止某些 provider 不报长度）。读不到或解析失败返回 null。
     */
    private fun decode(context: Context, uri: Uri): BackupData? {
        val declared = runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
        }.getOrNull() ?: -1L
        if (declared > MAX_BACKUP_BYTES) throw TooLargeException()

        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            val buffer = ByteArray(64 * 1024)
            val out = java.io.ByteArrayOutputStream()
            var total = 0L
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                total += read
                if (total > MAX_BACKUP_BYTES) throw TooLargeException()
                out.write(buffer, 0, read)
            }
            out.toByteArray()
        } ?: return null

        return parseBytes(bytes)
    }
}
