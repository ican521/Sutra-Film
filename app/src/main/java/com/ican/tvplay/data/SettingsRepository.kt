package com.ican.tvplay.data

import android.content.Context
import com.ican.tvplay.data.remote.DoubanChannels
import com.ican.tvplay.data.remote.TvBoxSite
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** 主题模式：跟随系统 / 浅色 / 深色 */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** 首页网格布局大小：小（手机3列/平板~7列）/ 中（手机2列/平板~5列）/ 大（仅平板可选，~3列） */
enum class HomeLayoutSize { SMALL, MEDIUM, LARGE }

/** 跨站源搜索结果卡片样式：POSTER=竖版海报网格（默认）/ WIDE=长条形横卡（左海报 + 右站源/标题/标签，对齐 fongmi adapter_search） */
enum class SearchCardStyle { POSTER, WIDE }

/** 底栏样式：FLOATING=悬浮胶囊（默认）/ COUI_FLOATING=ColorOS 17底栏（ColorOS 17复刻悬浮胶囊）/ NORMAL=普通样式（铺满全宽直角普通底栏） */
enum class BottomBarStyle { FLOATING, COUI_FLOATING, NORMAL }

/** 后台播放模式（fongmi「后台播放」三态） */
const val BACKGROUND_OFF = 0 // 关闭：退出播放页即停止（默认）
const val BACKGROUND_ON = 1  // 开启：后台续播 + 通知栏控制
const val BACKGROUND_PIP = 2 // 画中画：开启基础上，全屏播放切后台自动进 PiP

/** 字幕字号倍率范围（仿 fongmi SubtitleSetting，5.8.0 起上限 4.0） */
const val SUBTITLE_MIN_SCALE = 0.5f
const val SUBTITLE_MAX_SCALE = 4.0f

/** 字幕时间偏移范围与步长（仿 fongmi SubtitleOffsetUtil，±300 秒 / 100 毫秒） */
const val SUBTITLE_OFFSET_MAX_MS = 300_000L
const val SUBTITLE_OFFSET_STEP_MS = 100L

/** 字幕位置范围（仿 fongmi SubtitleSetting，-100% - +100%，正数上移） */
const val SUBTITLE_MIN_POSITION = -100f
const val SUBTITLE_MAX_POSITION = 100f

/** 字幕自定义样式参数范围（仿 fongmi SubtitleSetting 的 MIN/MAX） */
const val SUBTITLE_MIN_OPACITY = 0f
const val SUBTITLE_MAX_OPACITY = 1f
const val SUBTITLE_MIN_EDGE_WIDTH = 0f
const val SUBTITLE_MAX_EDGE_WIDTH = 6f
const val SUBTITLE_MIN_SHADOW = 0f
const val SUBTITLE_MAX_SHADOW = 8f

/**
 * 应用设置。初始骨架阶段使用 SharedPreferences 持久化，
 * 后续新增设置项可继续在此扩展。
 */
class SettingsRepository(context: Context) {

    private val appContext = context.applicationContext

    private val prefs = appContext
        .getSharedPreferences("tvplay_settings", Context.MODE_PRIVATE)

    private val _themeMode = MutableStateFlow(
        runCatching {
            ThemeMode.valueOf(prefs.getString(KEY_THEME, null) ?: ThemeMode.SYSTEM.name)
        }.getOrDefault(ThemeMode.SYSTEM),
    )
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME, mode.name).apply()
        _themeMode.value = mode
    }

    /** 主题色板种子色，0 表示默认（品牌蓝） */
    private val _themeColor = MutableStateFlow(prefs.getInt(KEY_THEME_COLOR, 0))
    val themeColor: StateFlow<Int> = _themeColor.asStateFlow()

    fun setThemeColor(color: Int) {
        prefs.edit().putInt(KEY_THEME_COLOR, color).apply()
        _themeColor.value = color
    }

    /** 「历史按钮移到底栏」：开启后首页顶部历史圆钮移到底栏，搜索胶囊自动拓宽 */
    private val _bottomBarHistory = MutableStateFlow(prefs.getBoolean(KEY_BOTTOM_BAR_HISTORY, false))
    val bottomBarHistory: StateFlow<Boolean> = _bottomBarHistory.asStateFlow()

    /**
     * 「合并收藏与历史」：底栏只留一个「我的」入口，页内用顶部 Tab 切换收藏 / 历史。
     * 与 [bottomBarHistory] 互斥（合并后历史不再单独占底栏），开启时自动关掉另一项。
     */
    private val _mergeRecords = MutableStateFlow(prefs.getBoolean(KEY_MERGE_RECORDS, false))
    val mergeRecords: StateFlow<Boolean> = _mergeRecords.asStateFlow()

    fun setBottomBarHistory(enabled: Boolean) {
        val editor = prefs.edit().putBoolean(KEY_BOTTOM_BAR_HISTORY, enabled)
        if (enabled) {
            // 互斥：历史进底栏后收藏与历史就不再合并
            editor.putBoolean(KEY_MERGE_RECORDS, false)
            _mergeRecords.value = false
        }
        editor.apply()
        _bottomBarHistory.value = enabled
    }

    fun setMergeRecords(enabled: Boolean) {
        val editor = prefs.edit().putBoolean(KEY_MERGE_RECORDS, enabled)
        if (enabled) {
            // 互斥：合并页已经把历史收进页内 Tab，底栏不再单独给历史留位
            editor.putBoolean(KEY_BOTTOM_BAR_HISTORY, false)
            _bottomBarHistory.value = false
        }
        editor.apply()
        _mergeRecords.value = enabled
    }

    /** 个性化：底栏样式（默认悬浮胶囊；ColorOS 17底栏用 ColorOS 17复刻悬浮胶囊；普通样式铺满全宽直角、无指示器高亮） */
    private val _bottomBarStyle = MutableStateFlow(
        runCatching {
            BottomBarStyle.valueOf(
                prefs.getString(KEY_BOTTOM_BAR_STYLE, null) ?: BottomBarStyle.FLOATING.name,
            )
        }.getOrDefault(BottomBarStyle.FLOATING),
    )
    val bottomBarStyle: StateFlow<BottomBarStyle> = _bottomBarStyle.asStateFlow()

    fun setBottomBarStyle(style: BottomBarStyle) {
        prefs.edit().apply {
            putString(KEY_BOTTOM_BAR_STYLE, style.name)
            if (style == BottomBarStyle.NORMAL) {
                putBoolean(KEY_GLASS_ENABLED, false)
            }
        }.apply()
        _bottomBarStyle.value = style
        if (style == BottomBarStyle.NORMAL) {
            _glassEnabled.value = false
        }
    }

    /** 个性化：底栏模糊（默认关，关掉时与原视觉完全一致） */
    private val _blurEnabled = MutableStateFlow(prefs.getBoolean(KEY_BLUR_ENABLED, false))
    val blurEnabled: StateFlow<Boolean> = _blurEnabled.asStateFlow()

    fun setBlurEnabled(enabled: Boolean) {
        prefs.edit().apply {
            putBoolean(KEY_BLUR_ENABLED, enabled)
            if (enabled) putBoolean(KEY_GLASS_ENABLED, false)
        }.apply()
        _blurEnabled.value = enabled
        if (enabled) _glassEnabled.value = false
    }

    /** 个性化：顶栏毛玻璃（独立开关；首次升级沿用旧「模糊」开关的状态） */
    private val _topBarBlurEnabled = MutableStateFlow(
        if (prefs.contains(KEY_TOP_BAR_BLUR_ENABLED)) {
            prefs.getBoolean(KEY_TOP_BAR_BLUR_ENABLED, false)
        } else {
            prefs.getBoolean(KEY_BLUR_ENABLED, false)
        },
    )
    val topBarBlurEnabled: StateFlow<Boolean> = _topBarBlurEnabled.asStateFlow()

    fun setTopBarBlurEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_TOP_BAR_BLUR_ENABLED, enabled).apply()
        _topBarBlurEnabled.value = enabled
    }

    /** 个性化：液态玻璃（底栏胶囊折射 + 高光，依赖模糊；默认关） */
    private val _glassEnabled = MutableStateFlow(prefs.getBoolean(KEY_GLASS_ENABLED, false))
    val glassEnabled: StateFlow<Boolean> = _glassEnabled.asStateFlow()

    /** 个性化：COUI 弹窗/按钮材质绘制（模糊、发光边缘、触摸聚光；默认开，对齐 COUI 默认） */
    private val _couiMaterialEffectsEnabled =
        MutableStateFlow(prefs.getBoolean(KEY_COUI_MATERIAL_EFFECTS_ENABLED, true))
    val couiMaterialEffectsEnabled: StateFlow<Boolean> = _couiMaterialEffectsEnabled.asStateFlow()

    fun setCouiMaterialEffectsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_COUI_MATERIAL_EFFECTS_ENABLED, enabled).apply()
        _couiMaterialEffectsEnabled.value = enabled
    }

    /**
     * 豆瓣内容（首页五块片单 + 「豆瓣（内置）」站源顶部 Tab）的显示顺序，存频道 key 的逗号串。
     * 默认：动漫 → 电影 → 剧集 → 综艺 → 纪录片（[DoubanChannels.DEFAULT_ORDER]）。
     * 首页片单、「更多」跳转与站源 Tab 共用这一份顺序，个性化定制页可上下调整。
     */
    private val _doubanShelfOrder = MutableStateFlow(
        DoubanChannels.parseOrder(prefs.getString(KEY_DOUBAN_SHELF_ORDER, null)),
    )
    val doubanShelfOrder: StateFlow<List<String>> = _doubanShelfOrder.asStateFlow()

    fun setDoubanShelfOrder(order: List<String>) {
        val normalized = DoubanChannels.normalizeOrder(order)
        prefs.edit().putString(KEY_DOUBAN_SHELF_ORDER, normalized.joinToString(",")).apply()
        _doubanShelfOrder.value = normalized
    }

    fun setGlassEnabled(enabled: Boolean) {
        prefs.edit().apply {
            putBoolean(KEY_GLASS_ENABLED, enabled)
            if (enabled) putBoolean(KEY_BLUR_ENABLED, false)
        }.apply()
        _glassEnabled.value = enabled
        if (enabled) _blurEnabled.value = false
    }

    /** 检查更新开关（默认开；关掉后 App 完全不请求更新信息） */
    private val _checkUpdateEnabled = MutableStateFlow(prefs.getBoolean(KEY_CHECK_UPDATE, true))
    val checkUpdateEnabled: StateFlow<Boolean> = _checkUpdateEnabled.asStateFlow()

    fun setCheckUpdateEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CHECK_UPDATE, enabled).apply()
        _checkUpdateEnabled.value = enabled
    }

    /** 首页网格布局大小（默认中） */
    private val _homeLayoutSize = MutableStateFlow(
        runCatching {
            HomeLayoutSize.valueOf(
                prefs.getString(KEY_HOME_LAYOUT_SIZE, null) ?: HomeLayoutSize.MEDIUM.name,
            )
        }.getOrDefault(HomeLayoutSize.MEDIUM),
    )
    val homeLayoutSize: StateFlow<HomeLayoutSize> = _homeLayoutSize.asStateFlow()

    fun setHomeLayoutSize(size: HomeLayoutSize) {
        prefs.edit().putString(KEY_HOME_LAYOUT_SIZE, size.name).apply()
        _homeLayoutSize.value = size
    }

    private fun readOptionalColumns(key: String): Int? =
        if (prefs.contains(key)) prefs.getInt(key, 0).takeIf { it > 0 } else null

    private fun writeOptionalColumns(key: String, columns: Int?) {
        prefs.edit().apply {
            if (columns == null) remove(key) else putInt(key, columns)
        }.apply()
    }

    /**
     * 一次性清掉早期版本遗留的「具体列数」覆盖：那时选中「默认」也会把当时算出的 2 存进偏好，
     * 结果默认档被钉死在 2 列（宽卡应随屏宽算成 4 列）。清空一次后「默认」才是真的默认。
     */
    private fun migrateGridColumnDefaultsOnce() {
        if (prefs.getBoolean(KEY_GRID_COLUMNS_RESET, false)) return
        prefs.edit()
            .remove(KEY_POSTER_COLUMNS_LANDSCAPE)
            .remove(KEY_POSTER_COLUMNS_PORTRAIT)
            .remove(KEY_WIDE_COLUMNS_LANDSCAPE)
            .remove(KEY_WIDE_COLUMNS_PORTRAIT)
            .putBoolean(KEY_GRID_COLUMNS_RESET, true)
            .apply()
    }

    init {
        migrateGridColumnDefaultsOnce()
    }

    /** 首页普通卡片列数（横屏）：null = 默认（按屏幕宽度自适应） */
    private val _posterColumnsLandscape = MutableStateFlow(
        readOptionalColumns(KEY_POSTER_COLUMNS_LANDSCAPE),
    )
    val posterColumnsLandscape: StateFlow<Int?> = _posterColumnsLandscape.asStateFlow()

    fun setPosterColumnsLandscape(columns: Int?) {
        writeOptionalColumns(KEY_POSTER_COLUMNS_LANDSCAPE, columns)
        _posterColumnsLandscape.value = columns
    }

    /** 首页普通卡片列数（竖屏）：null = 默认 */
    private val _posterColumnsPortrait = MutableStateFlow(
        readOptionalColumns(KEY_POSTER_COLUMNS_PORTRAIT),
    )
    val posterColumnsPortrait: StateFlow<Int?> = _posterColumnsPortrait.asStateFlow()

    fun setPosterColumnsPortrait(columns: Int?) {
        writeOptionalColumns(KEY_POSTER_COLUMNS_PORTRAIT, columns)
        _posterColumnsPortrait.value = columns
    }

    /** 首页宽卡（4:3）列数（横屏）：null = 默认（普通卡列的 0.6 倍） */
    private val _wideColumnsLandscape = MutableStateFlow(
        readOptionalColumns(KEY_WIDE_COLUMNS_LANDSCAPE),
    )
    val wideColumnsLandscape: StateFlow<Int?> = _wideColumnsLandscape.asStateFlow()

    fun setWideColumnsLandscape(columns: Int?) {
        writeOptionalColumns(KEY_WIDE_COLUMNS_LANDSCAPE, columns)
        _wideColumnsLandscape.value = columns
    }

    /** 首页宽卡（4:3）列数（竖屏）：null = 默认 */
    private val _wideColumnsPortrait = MutableStateFlow(
        readOptionalColumns(KEY_WIDE_COLUMNS_PORTRAIT),
    )
    val wideColumnsPortrait: StateFlow<Int?> = _wideColumnsPortrait.asStateFlow()

    fun setWideColumnsPortrait(columns: Int?) {
        writeOptionalColumns(KEY_WIDE_COLUMNS_PORTRAIT, columns)
        _wideColumnsPortrait.value = columns
    }

    /** 跨站源搜索结果卡片样式（默认竖版海报网格） */
    private val _searchCardStyle = MutableStateFlow(
        runCatching {
            SearchCardStyle.valueOf(
                prefs.getString(KEY_SEARCH_CARD_STYLE, null) ?: SearchCardStyle.POSTER.name,
            )
        }.getOrDefault(SearchCardStyle.POSTER),
    )
    val searchCardStyle: StateFlow<SearchCardStyle> = _searchCardStyle.asStateFlow()

    fun setSearchCardStyle(style: SearchCardStyle) {
        prefs.edit().putString(KEY_SEARCH_CARD_STYLE, style.name).apply()
        _searchCardStyle.value = style
    }

    /** 导入配置的 URL 链接（仅保存，不解析） */
    private val _configUrl = MutableStateFlow(prefs.getString(KEY_CONFIG_URL, null).orEmpty())
    val configUrl: StateFlow<String> = _configUrl.asStateFlow()

    fun setConfigUrl(url: String) {
        prefs.edit().putString(KEY_CONFIG_URL, url).apply()
        _configUrl.value = url
        // 换配置时同步给 jar 会读取的宿主库（Config 表），保持与峰米一致
        HostDbCompat.syncAsync(appContext, url)
    }

    /**
     * 用户手动选择的站点 key。
     * 没选过（没有记录 / 空串）时默认「豆瓣（内置）」——首次安装、没配任何链接也有内容可看，
     * 不必先手动去站源列表里选一次。
     */
    private val _siteKey = MutableStateFlow(
        prefs.getString(KEY_SITE_KEY, null).orEmpty().ifEmpty { BUILTIN_DOUBAN_SITE_KEY },
    )
    val siteKey: StateFlow<String> = _siteKey.asStateFlow()

    fun setSiteKey(key: String) {
        prefs.edit().putString(KEY_SITE_KEY, key).apply()
        _siteKey.value = key
    }

    // ---- 每个接口配置各自记住选中的站源（fongmi Config.home：按配置 url 分别保存）----

    /** 某个配置链接上次选中的站源 key；没有记录返回空串（调用方按配置第一个站兜底） */
    fun siteKeyForConfig(url: String): String {
        if (url.isBlank()) return ""
        return runCatching {
            org.json.JSONObject(prefs.getString(KEY_SITE_KEY_BY_CONFIG, "{}").orEmpty())
                .optString(url, "")
        }.getOrDefault("")
    }

    /** 记录某个配置链接当前使用的站源；「豆瓣（内置）」不记，免得下次用该配置时又落回内置 */
    fun setSiteKeyForConfig(url: String, key: String) {
        if (url.isBlank() || key.isBlank() || key == BUILTIN_DOUBAN_SITE_KEY) return
        runCatching {
            val obj = org.json.JSONObject(prefs.getString(KEY_SITE_KEY_BY_CONFIG, "{}").orEmpty())
            if (obj.optString(url) == key) return@runCatching
            obj.put(url, key)
            prefs.edit().putString(KEY_SITE_KEY_BY_CONFIG, obj.toString()).apply()
        }
    }

    // ---- 站源开关（fongmi Site.searchable/changeable 同款；0=配置锁定关，1=开，2=用户关） ----

    private fun effectiveFlag(configValue: Int, override: Int): Boolean {
        if (configValue == 0) return false          // 配置不允许该能力，锁定关
        if (override != 0) return override == 1     // 用户覆盖：1=开 2=关
        return true                                  // 默认开（配置 1/2 都视为默认可用）
    }

    /** 站内是否可搜索（含本地 override 生效后的值） */
    fun isSiteSearchable(site: TvBoxSite): Boolean =
        effectiveFlag(site.searchable, prefs.getInt(KEY_SITE_SEARCHABLE_PREFIX + site.key, 0))

    /** 播放失败时是否可自动换源 */
    fun isSiteChangeable(site: TvBoxSite): Boolean =
        effectiveFlag(site.changeable, prefs.getInt(KEY_SITE_CHANGEABLE_PREFIX + site.key, 0))

    /** 切换 searchable override：配置为0（锁定）时不变，返回 false */
    fun toggleSiteSearchable(site: TvBoxSite): Boolean {
        if (site.searchable == 0) return false
        val key = KEY_SITE_SEARCHABLE_PREFIX + site.key
        val next = if (isSiteSearchable(site)) 2 else 1
        prefs.edit().putInt(key, next).apply()
        _siteToggleVersion.value += 1
        return next == 1
    }

    /** 切换 changeable override：配置为0（锁定）时不变，返回 false */
    fun toggleSiteChangeable(site: TvBoxSite): Boolean {
        if (site.changeable == 0) return false
        val key = KEY_SITE_CHANGEABLE_PREFIX + site.key
        val next = if (isSiteChangeable(site)) 2 else 1
        prefs.edit().putInt(key, next).apply()
        _siteToggleVersion.value += 1
        return next == 1
    }

    /** 每次开关切换自增：供弹窗/UI 触发重组刷新 */
    private val _siteToggleVersion = MutableStateFlow(0)
    val siteToggleVersion: StateFlow<Int> = _siteToggleVersion.asStateFlow()

    // ---- 播放器设置 ----

    /** 倍速（0.5x - 3.0x） */
    private val _playerSpeed = MutableStateFlow(prefs.getFloat(KEY_PLAYER_SPEED, 1.0f))
    val playerSpeed: StateFlow<Float> = _playerSpeed.asStateFlow()

    fun setPlayerSpeed(speed: Float) {
        prefs.edit().putFloat(KEY_PLAYER_SPEED, speed).apply()
        _playerSpeed.value = speed
    }

    /** 画面缩放模式名（Players.ScaleMode） */
    private val _playerScale = MutableStateFlow(prefs.getString(KEY_PLAYER_SCALE, null).orEmpty())
    val playerScale: StateFlow<String> = _playerScale.asStateFlow()

    fun setPlayerScale(scale: String) {
        prefs.edit().putString(KEY_PLAYER_SCALE, scale).apply()
        _playerScale.value = scale
    }

    /** 连播：一集播完是否自动播下一集（默认开） */
    private val _playerAutoNext = MutableStateFlow(prefs.getBoolean(KEY_PLAYER_AUTO_NEXT, true))
    val playerAutoNext: StateFlow<Boolean> = _playerAutoNext.asStateFlow()

    fun setPlayerAutoNext(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PLAYER_AUTO_NEXT, enabled).apply()
        _playerAutoNext.value = enabled
    }

    /** 音乐播放器播放模式（ORDER / LIST / SINGLE，默认 ORDER 顺序播放，对齐 CatTV MusicSettings.playMode） */
    private val _musicPlayMode = MutableStateFlow(prefs.getString(KEY_MUSIC_PLAY_MODE, null).orEmpty().ifEmpty { "ORDER" })
    val musicPlayMode: StateFlow<String> = _musicPlayMode.asStateFlow()

    fun setMusicPlayMode(mode: String) {
        prefs.edit().putString(KEY_MUSIC_PLAY_MODE, mode).apply()
        _musicPlayMode.value = mode
    }

    /** 音乐播放页歌词字号倍率（独立设置，默认 1.0x，只影响音乐页歌词，不改视频字幕） */
    private val _musicLyricScale = MutableStateFlow(
        prefs.getFloat(KEY_MUSIC_LYRIC_SCALE, 1.0f).coerceIn(MUSIC_LYRIC_SCALE_MIN, MUSIC_LYRIC_SCALE_MAX),
    )
    val musicLyricScale: StateFlow<Float> = _musicLyricScale.asStateFlow()

    fun setMusicLyricScale(scale: Float) {
        val value = scale.coerceIn(MUSIC_LYRIC_SCALE_MIN, MUSIC_LYRIC_SCALE_MAX)
        prefs.edit().putFloat(KEY_MUSIC_LYRIC_SCALE, value).apply()
        _musicLyricScale.value = value
    }

    /** 播放内核：EXO / MPV（默认 EXO，仿 fongmi PlayerSetting.player_engine） */
    private val _playerEngine = MutableStateFlow(prefs.getString(KEY_PLAYER_ENGINE, null).orEmpty())
    val playerEngine: StateFlow<String> = _playerEngine.asStateFlow()

    fun setPlayerEngine(engine: String) {
        prefs.edit().putString(KEY_PLAYER_ENGINE, engine).apply()
        _playerEngine.value = engine
    }

    /**
     * 视频渲染方式（仿 fongmi PlayerSetting.render）：
     * SURFACE（默认，独立图层交给系统合成器：HDR 片源 10bit/PQ 直通到屏幕；代价是缩放动画可能滞后一帧、圆角失效）/
     * TEXTURE（手动可选，画面作为普通 View 参与合成：缩放跟手、支持圆角、播完可抓静帧，但 HDR 在应用内被压成 SDR）。
     */
    private val _playerRender = MutableStateFlow(
        prefs.getString(KEY_PLAYER_RENDER, null).orEmpty().ifEmpty { RENDER_SURFACE },
    )
    val playerRender: StateFlow<String> = _playerRender.asStateFlow()

    fun setPlayerRender(render: String) {
        val value = if (render == RENDER_SURFACE) RENDER_SURFACE else RENDER_TEXTURE
        prefs.edit().putString(KEY_PLAYER_RENDER, value).apply()
        _playerRender.value = value
        // 仿 fongmi PlayerSetting.putRender：切回 TextureView 时隧道模式自动关闭
        // （tunnel 只在 Surface 输出下才有意义，留着开关会让人以为「开着但没生效」）
        if (value == RENDER_TEXTURE && _playerTunnel.value) setPlayerTunnel(false)
    }

    /**
     * AAC 音轨优先（仿 fongmi DecodeSetting.isPreferAAC，默认关）：
     * 打开后多音轨片源优先选 AAC，避免优先选中手机不支持的 AC3/EAC3 造成无声；关掉交给播放器自行按码率挑。
     */
    private val _playerAacFirst = MutableStateFlow(prefs.getBoolean(KEY_PLAYER_AAC_FIRST, false))
    val playerAacFirst: StateFlow<Boolean> = _playerAacFirst.asStateFlow()

    fun setPlayerAacFirst(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PLAYER_AAC_FIRST, enabled).apply()
        _playerAacFirst.value = enabled
    }

    /**
     * 隧道模式（仿 fongmi DecodeSetting.isTunnel + PlayerSetting 联动，默认关）：
     * 视频/音频走一条 tunneled 硬件通路，只有 SurfaceView 支持，开启即强制切 Surface 渲染。
     */
    private val _playerTunnel = MutableStateFlow(prefs.getBoolean(KEY_PLAYER_TUNNEL, false))
    val playerTunnel: StateFlow<Boolean> = _playerTunnel.asStateFlow()

    fun setPlayerTunnel(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PLAYER_TUNNEL, enabled).apply()
        _playerTunnel.value = enabled
        // fongmi DecodeSetting.putTunnel：开隧道强制 Surface 渲染（Texture 下 tunneled 播放不成立）
        if (enabled && _playerRender.value != RENDER_SURFACE) setPlayerRender(RENDER_SURFACE)
    }

    /** 播放解码方式（存 Decode.name 字符串，默认 AUTO；data 层不依赖 player 包） */
    private val _playerDecode = MutableStateFlow(prefs.getString(KEY_PLAYER_DECODE, null).orEmpty())
    val playerDecode: StateFlow<String> = _playerDecode.asStateFlow()

    fun setPlayerDecode(decode: String) {
        prefs.edit().putString(KEY_PLAYER_DECODE, decode).apply()
        _playerDecode.value = decode
    }

    /**
     * 缓冲时间档位：1–10（默认 1），就是默认缓冲时长的倍率，仿 fongmi PlayerSetting.getBuffer。
     * 只影响 ExoPlayer 的 LoadControl 时长；内存字节上限另有 TARGET_BUFFER_BYTES。
     */
    private val _playerBuffer = MutableStateFlow(
        prefs.getInt(KEY_PLAYER_BUFFER, 1).coerceIn(MIN_BUFFER_TIER, MAX_BUFFER_TIER),
    )
    val playerBuffer: StateFlow<Int> = _playerBuffer.asStateFlow()

    fun setPlayerBuffer(tier: Int) {
        val value = tier.coerceIn(MIN_BUFFER_TIER, MAX_BUFFER_TIER)
        prefs.edit().putInt(KEY_PLAYER_BUFFER, value).apply()
        _playerBuffer.value = value
    }

    /**
     * 解码器预热（仿 fongmi PreloadSetting.shouldPrewarmDecoder，默认开）：
     * 起播时提前把 MediaCodec 实例创建好，减少首帧前的解码器初始化等待。
     */
    private val _playerDecoderPrewarm = MutableStateFlow(prefs.getBoolean(KEY_PLAYER_PREWARM, true))
    val playerDecoderPrewarm: StateFlow<Boolean> = _playerDecoderPrewarm.asStateFlow()

    fun setPlayerDecoderPrewarm(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PLAYER_PREWARM, enabled).apply()
        _playerDecoderPrewarm.value = enabled
    }

    /**
     * 预载总开关（仿 fongmi PreloadSetting.isEnabled，默认关）：
     * 关掉后下集预载、当前集磁盘预载、网盘段落盘预取、MPV 磁盘缓存全部停用。
     */
    private val _playerPreload = MutableStateFlow(prefs.getBoolean(KEY_PLAYER_PRELOAD, false))
    val playerPreload: StateFlow<Boolean> = _playerPreload.asStateFlow()

    fun setPlayerPreload(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PLAYER_PRELOAD, enabled).apply()
        _playerPreload.value = enabled
    }

    /**
     * 预载下集（仿 fongmi PreloadSetting.isNextEpisodeEnabled，默认关）：
     * 播放中把下一集开头 10 秒提前灌进磁盘缓存，切集时直接读盘出画。
     * 仅在总开关开启、且内核为 EXO 时生效。
     */
    private val _playerPreloadNext = MutableStateFlow(prefs.getBoolean(KEY_PLAYER_PRELOAD_NEXT, false))
    val playerPreloadNext: StateFlow<Boolean> = _playerPreloadNext.asStateFlow()

    fun setPlayerPreloadNext(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PLAYER_PRELOAD_NEXT, enabled).apply()
        _playerPreloadNext.value = enabled
    }

    /**
     * 预载时间（秒，仿 fongmi PreloadSetting.getTimeSeconds）：20–120 秒、步长 10、默认 120。
     * 语义与 fongmi 对齐：只控制「当前集从播放头往后预载到磁盘」的时长与 MPV 磁盘缓存时长；
     * 下集预载固定为开头 10 秒，不受此值影响。
     * 网盘/代理源额外把它换算成段落盘预取预算（SegmentCache.prefetchLoop）。
     */
    private val _playerPreloadSeconds = MutableStateFlow(
        prefs.getInt(KEY_PLAYER_PRELOAD_SECONDS, DEFAULT_PRELOAD_SECONDS)
            .coerceIn(MIN_PRELOAD_SECONDS, MAX_PRELOAD_SECONDS),
    )
    val playerPreloadSeconds: StateFlow<Int> = _playerPreloadSeconds.asStateFlow()

    fun setPlayerPreloadSeconds(seconds: Int) {
        val value = seconds.coerceIn(MIN_PRELOAD_SECONDS, MAX_PRELOAD_SECONDS)
        prefs.edit().putInt(KEY_PLAYER_PRELOAD_SECONDS, value).apply()
        _playerPreloadSeconds.value = value
    }

    /**
     * 缓存上限（MB，语义来自 fongmi PreloadSetting.getSizeBytes）：最小 128MB、步进 128MB、默认 128MB。
     * 同时是 EXO 播放缓存与网盘/代理源段落盘的上限；实际可用值还会被「剩余空间 80%」压一次，
     * 见 PlaybackCache.limitBytes。
     */
    private val _playerCacheMb = MutableStateFlow(
        prefs.getInt(KEY_PLAYER_CACHE_MB, DEFAULT_CACHE_MB).coerceIn(MIN_CACHE_MB, MAX_CACHE_MB),
    )
    val playerCacheMb: StateFlow<Int> = _playerCacheMb.asStateFlow()

    fun setPlayerCacheMb(mb: Int) {
        val value = mb.coerceIn(MIN_CACHE_MB, MAX_CACHE_MB)
        prefs.edit().putInt(KEY_PLAYER_CACHE_MB, value).apply()
        _playerCacheMb.value = value
    }

    /** 后台播放（fongmi 同款三态）：关闭 / 开启（后台续播+通知栏） / 画中画 */
    private val _playerBackgroundPlay = MutableStateFlow(
        prefs.getInt(KEY_PLAYER_BACKGROUND, BACKGROUND_OFF),
    )
    val playerBackgroundPlay: StateFlow<Int> = _playerBackgroundPlay.asStateFlow()

    fun setPlayerBackgroundPlay(mode: Int) {
        prefs.edit().putInt(KEY_PLAYER_BACKGROUND, mode).apply()
        _playerBackgroundPlay.value = mode
    }

    /** 字幕字号倍率（0.5x - 4.0x，默认 1.0，仿 fongmi SubtitleSetting.getScale） */
    private val _subtitleScale = MutableStateFlow(
        prefs.getFloat(KEY_PLAYER_SUBTITLE_SCALE, 1.0f)
            .coerceIn(SUBTITLE_MIN_SCALE, SUBTITLE_MAX_SCALE),
    )
    val subtitleScale: StateFlow<Float> = _subtitleScale.asStateFlow()

    fun setSubtitleScale(scale: Float) {
        val value = scale.coerceIn(SUBTITLE_MIN_SCALE, SUBTITLE_MAX_SCALE)
        prefs.edit().putFloat(KEY_PLAYER_SUBTITLE_SCALE, value).apply()
        _subtitleScale.value = value
    }

    /** 字幕位置（-100% - +100%，正数上移，仿 fongmi SubtitleSetting.getPosition） */
    private val _subtitlePosition = MutableStateFlow(
        prefs.getFloat(KEY_PLAYER_SUBTITLE_POSITION, 0f)
            .coerceIn(SUBTITLE_MIN_POSITION, SUBTITLE_MAX_POSITION),
    )
    val subtitlePosition: StateFlow<Float> = _subtitlePosition.asStateFlow()

    fun setSubtitlePosition(position: Float) {
        val value = position.coerceIn(SUBTITLE_MIN_POSITION, SUBTITLE_MAX_POSITION)
        prefs.edit().putFloat(KEY_PLAYER_SUBTITLE_POSITION, value).apply()
        _subtitlePosition.value = value
    }

    /**
     * 字幕样式（仿 fongmi SubtitleSetting）：
     * 跟随系统 / 自定义，自定义含文字色+透明度、描边样式/色/透明度/粗细、阴影、背景色+透明度。
     */
    private val _subtitleStyle = MutableStateFlow(readSubtitleStyle())
    val subtitleStyle: StateFlow<com.ican.tvplay.player.core.SubtitleStyle> =
        _subtitleStyle.asStateFlow()

    fun setSubtitleStyle(style: com.ican.tvplay.player.core.SubtitleStyle) {
        val value = style.copy(
            mode = style.mode.coerceIn(
                com.ican.tvplay.player.core.SubtitleStyle.MODE_SYSTEM,
                com.ican.tvplay.player.core.SubtitleStyle.MODE_CUSTOM,
            ),
            textOpacity = style.textOpacity.coerceIn(SUBTITLE_MIN_OPACITY, SUBTITLE_MAX_OPACITY),
            edgeType = style.edgeType.coerceIn(
                com.ican.tvplay.player.core.SubtitleStyle.EDGE_NONE,
                com.ican.tvplay.player.core.SubtitleStyle.EDGE_SHADOW,
            ),
            edgeOpacity = style.edgeOpacity.coerceIn(SUBTITLE_MIN_OPACITY, SUBTITLE_MAX_OPACITY),
            edgeWidth = style.edgeWidth.coerceIn(SUBTITLE_MIN_EDGE_WIDTH, SUBTITLE_MAX_EDGE_WIDTH),
            shadow = style.shadow.coerceIn(SUBTITLE_MIN_SHADOW, SUBTITLE_MAX_SHADOW),
            backgroundOpacity = style.backgroundOpacity
                .coerceIn(SUBTITLE_MIN_OPACITY, SUBTITLE_MAX_OPACITY),
        )
        prefs.edit()
            .putInt(KEY_SUBTITLE_STYLE_MODE, value.mode)
            .putInt(KEY_SUBTITLE_TEXT_COLOR, value.textColor)
            .putFloat(KEY_SUBTITLE_TEXT_OPACITY, value.textOpacity)
            .putInt(KEY_SUBTITLE_EDGE_TYPE, value.edgeType)
            .putInt(KEY_SUBTITLE_EDGE_COLOR, value.edgeColor)
            .putFloat(KEY_SUBTITLE_EDGE_OPACITY, value.edgeOpacity)
            .putFloat(KEY_SUBTITLE_EDGE_WIDTH, value.edgeWidth)
            .putFloat(KEY_SUBTITLE_SHADOW, value.shadow)
            .putInt(KEY_SUBTITLE_BG_COLOR, value.backgroundColor)
            .putFloat(KEY_SUBTITLE_BG_OPACITY, value.backgroundOpacity)
            .apply()
        _subtitleStyle.value = value
    }

    // 重置后样式档回到默认（跟随系统）
    fun resetSubtitleStyle() = setSubtitleStyle(
        com.ican.tvplay.player.core.SubtitleStyle.DEFAULT,
    )

    private fun readSubtitleStyle(): com.ican.tvplay.player.core.SubtitleStyle {
        val d = com.ican.tvplay.player.core.SubtitleStyle.DEFAULT
        var mode = prefs.getInt(KEY_SUBTITLE_STYLE_MODE, d.mode)
        // 旧存档的「原样」(MODE_ORIGINAL=0) 归一为「跟随系统」(MODE_SYSTEM)，并写回 prefs 完成一次性迁移
        if (mode == com.ican.tvplay.player.core.SubtitleStyle.MODE_ORIGINAL) {
            mode = com.ican.tvplay.player.core.SubtitleStyle.MODE_SYSTEM
            prefs.edit().putInt(KEY_SUBTITLE_STYLE_MODE, mode).apply()
        }
        return com.ican.tvplay.player.core.SubtitleStyle(
            mode = mode,
            textColor = prefs.getInt(KEY_SUBTITLE_TEXT_COLOR, d.textColor),
            textOpacity = prefs.getFloat(KEY_SUBTITLE_TEXT_OPACITY, d.textOpacity)
                .coerceIn(SUBTITLE_MIN_OPACITY, SUBTITLE_MAX_OPACITY),
            edgeType = prefs.getInt(KEY_SUBTITLE_EDGE_TYPE, d.edgeType),
            edgeColor = prefs.getInt(KEY_SUBTITLE_EDGE_COLOR, d.edgeColor),
            edgeOpacity = prefs.getFloat(KEY_SUBTITLE_EDGE_OPACITY, d.edgeOpacity)
                .coerceIn(SUBTITLE_MIN_OPACITY, SUBTITLE_MAX_OPACITY),
            edgeWidth = prefs.getFloat(KEY_SUBTITLE_EDGE_WIDTH, d.edgeWidth)
                .coerceIn(SUBTITLE_MIN_EDGE_WIDTH, SUBTITLE_MAX_EDGE_WIDTH),
            shadow = prefs.getFloat(KEY_SUBTITLE_SHADOW, d.shadow)
                .coerceIn(SUBTITLE_MIN_SHADOW, SUBTITLE_MAX_SHADOW),
            backgroundColor = prefs.getInt(KEY_SUBTITLE_BG_COLOR, d.backgroundColor),
            backgroundOpacity = prefs.getFloat(KEY_SUBTITLE_BG_OPACITY, d.backgroundOpacity)
                .coerceIn(SUBTITLE_MIN_OPACITY, SUBTITLE_MAX_OPACITY),
        )
    }

    /** 收藏同步模式（fongmi Setting.sync_mode）：0=双向 1=上传 2=下载 */
    private val _syncMode = MutableStateFlow(prefs.getInt(KEY_SYNC_MODE, 0))
    val syncMode: StateFlow<Int> = _syncMode.asStateFlow()

    fun setSyncMode(mode: Int) {
        prefs.edit().putInt(KEY_SYNC_MODE, mode).apply()
        _syncMode.value = mode
    }

    // ---- 追番更新检测 ----

    /**
     * 检测周期（[PERIOD_EACH_LAUNCH] = 每次启动，[PERIOD_DAILY] = 每天自然日一次，
     * [PERIOD_WEEKLY] = 每周自然周一次），默认「每次启动」。
     * 旧版是按小时节流（0 / 6 / 24）：一次性迁移为 0→每次启动，其余→每天。
     */
    private val _favoriteUpdatePeriod = MutableStateFlow(
        run {
            if (!prefs.getBoolean(KEY_FAVORITE_UPDATE_PERIOD_MIGRATED, false)) {
                val legacyHours = prefs.getInt(KEY_FAVORITE_UPDATE_INTERVAL, 0)
                prefs.edit()
                    .putInt(
                        KEY_FAVORITE_UPDATE_PERIOD,
                        if (legacyHours == 0) PERIOD_EACH_LAUNCH else PERIOD_DAILY,
                    )
                    .putBoolean(KEY_FAVORITE_UPDATE_PERIOD_MIGRATED, true)
                    .apply()
            }
            prefs.getInt(KEY_FAVORITE_UPDATE_PERIOD, PERIOD_EACH_LAUNCH)
        },
    )
    val favoriteUpdatePeriod: StateFlow<Int> = _favoriteUpdatePeriod.asStateFlow()

    fun setFavoriteUpdatePeriod(period: Int) {
        prefs.edit().putInt(KEY_FAVORITE_UPDATE_PERIOD, period).apply()
        _favoriteUpdatePeriod.value = period
    }

    /**
     * 更新弹窗频率（[POPUP_OFF] = 关闭，[POPUP_DAILY] = 当天只弹一次，
     * [POPUP_EACH_LAUNCH] = 每次启动都弹），默认「每次启动」。
     * 旧版是「开关 + 每次启动/每天一次」两个键：一次性迁移到单一下拉。
     */
    private val _favoriteUpdatePopupMode = MutableStateFlow(
        run {
            if (!prefs.getBoolean(KEY_FAVORITE_UPDATE_POPUP_MODE_MIGRATED, false)) {
                val enabled = prefs.getBoolean(KEY_FAVORITE_UPDATE_POPUP, true)
                val everyLaunch = prefs.getBoolean(KEY_FAVORITE_UPDATE_POPUP_EVERY_LAUNCH, true)
                val mode = when {
                    !enabled -> POPUP_OFF
                    everyLaunch -> POPUP_EACH_LAUNCH
                    else -> POPUP_DAILY
                }
                prefs.edit()
                    .putInt(KEY_FAVORITE_UPDATE_POPUP_MODE, mode)
                    .putBoolean(KEY_FAVORITE_UPDATE_POPUP_MODE_MIGRATED, true)
                    .apply()
            }
            prefs.getInt(KEY_FAVORITE_UPDATE_POPUP_MODE, POPUP_EACH_LAUNCH)
        },
    )
    val favoriteUpdatePopupMode: StateFlow<Int> = _favoriteUpdatePopupMode.asStateFlow()

    fun setFavoriteUpdatePopupMode(mode: Int) {
        prefs.edit().putInt(KEY_FAVORITE_UPDATE_POPUP_MODE, mode).apply()
        _favoriteUpdatePopupMode.value = mode
    }

    /** 最近一次弹窗日期（yyyy-MM-dd），用于「每天只弹一次」；普通读写即可 */
    fun favoriteUpdatePopupDate(): String =
        prefs.getString(KEY_FAVORITE_UPDATE_POPUP_DATE, null).orEmpty()

    fun setFavoriteUpdatePopupDate(date: String) {
        prefs.edit().putString(KEY_FAVORITE_UPDATE_POPUP_DATE, date).apply()
    }

    /** 最近一次自动检测时间（毫秒），用于频率节流 */
    fun favoriteUpdateLastCheckAt(): Long = prefs.getLong(KEY_FAVORITE_UPDATE_LAST_CHECK, 0L)

    fun setFavoriteUpdateLastCheckAt(at: Long) {
        prefs.edit().putLong(KEY_FAVORITE_UPDATE_LAST_CHECK, at).apply()
    }

    // ---- 搜索历史 ----

    // 搜索历史：List<String> 序列化成 JSON 字符串落盘（对齐 fongmi RecordAdapter + Setting.putKeyword），
    // 有序以保留「最新置顶」顺序；旧版 StringSet 数据不迁移，读回失败/缺失按空列表处理。
    private val historyJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private fun decodeSearchHistory(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            historyJson.decodeFromString<List<String>>(raw)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
        }.getOrDefault(emptyList())
    }

    private fun encodeSearchHistory(list: List<String>): String =
        historyJson.encodeToString(list)

    private val _searchHistory = MutableStateFlow(
        runCatching { decodeSearchHistory(prefs.getString(KEY_SEARCH_HISTORY, null)) }
            .getOrDefault(emptyList()),
    )
    val searchHistory: StateFlow<List<String>> = _searchHistory.asStateFlow()

    fun addSearchHistory(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        // fongmi checkToAdd：先移除旧位置，再插到头部；超出上限删尾部最旧一条
        val updated = _searchHistory.value.filter { it != q }.toMutableList()
        updated.add(0, q)
        if (updated.size > MAX_SEARCH_HISTORY) updated.removeAt(MAX_SEARCH_HISTORY)
        prefs.edit().putString(KEY_SEARCH_HISTORY, encodeSearchHistory(updated)).apply()
        _searchHistory.value = updated
    }

    fun clearSearchHistory() {
        prefs.edit().remove(KEY_SEARCH_HISTORY).apply()
        _searchHistory.value = emptyList()
    }

    fun removeSearchHistory(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        val updated = _searchHistory.value.filter { it != q }
        prefs.edit().putString(KEY_SEARCH_HISTORY, encodeSearchHistory(updated)).apply()
        _searchHistory.value = updated
    }

    // ---- 接口配置历史 ----

    // 只记录「成功加载过」的配置链接（失败的不入历史，避免坏链接堆积）；
    // 与搜索历史同样序列化成 JSON 字符串落盘，顺序即「最新置顶」。
    private val _configUrlHistory = MutableStateFlow(
        runCatching { decodeSearchHistory(prefs.getString(KEY_CONFIG_URL_HISTORY, null)) }
            .getOrDefault(emptyList()),
    )
    val configUrlHistory: StateFlow<List<String>> = _configUrlHistory.asStateFlow()

    fun addConfigUrlHistory(url: String) {
        val u = url.trim()
        if (u.isEmpty()) return
        val updated = _configUrlHistory.value.filter { it != u }.toMutableList()
        updated.add(0, u)
        if (updated.size > MAX_CONFIG_URL_HISTORY) updated.removeAt(MAX_CONFIG_URL_HISTORY)
        prefs.edit().putString(KEY_CONFIG_URL_HISTORY, encodeSearchHistory(updated)).apply()
        _configUrlHistory.value = updated
    }

    fun removeConfigUrlHistory(url: String) {
        val u = url.trim()
        if (u.isEmpty()) return
        val updated = _configUrlHistory.value.filter { it != u }
        prefs.edit().putString(KEY_CONFIG_URL_HISTORY, encodeSearchHistory(updated)).apply()
        _configUrlHistory.value = updated
    }

    // ---- 热搜词缓存（fongmi Setting.hot：先读缓存立即展示，网络刷新成功后回写）----

    private val _hotWordsJson = MutableStateFlow(prefs.getString(KEY_HOT, null).orEmpty())
    val hotWordsJson: StateFlow<String> = _hotWordsJson.asStateFlow()

    fun setHotWordsJson(hot: String) {
        if (hot.isBlank()) return
        prefs.edit().putString(KEY_HOT, hot).apply()
        _hotWordsJson.value = hot
    }

    /**
     * 从 SharedPreferences 重新读取全部设置到 StateFlow（恢复备份后调用，免重启生效，
     * 对齐 fongmi SettingFragment 恢复成功后 initConfig() 的重载语义）。
     */
    fun reloadFromPrefs() {
        _themeMode.value = runCatching {
            ThemeMode.valueOf(prefs.getString(KEY_THEME, null) ?: ThemeMode.SYSTEM.name)
        }.getOrDefault(ThemeMode.SYSTEM)
        _themeColor.value = prefs.getInt(KEY_THEME_COLOR, 0)
        _bottomBarHistory.value = prefs.getBoolean(KEY_BOTTOM_BAR_HISTORY, false)
        _mergeRecords.value = prefs.getBoolean(KEY_MERGE_RECORDS, false)
        _bottomBarStyle.value = runCatching {
            BottomBarStyle.valueOf(
                prefs.getString(KEY_BOTTOM_BAR_STYLE, null) ?: BottomBarStyle.FLOATING.name,
            )
        }.getOrDefault(BottomBarStyle.FLOATING)
        _doubanShelfOrder.value = DoubanChannels.parseOrder(prefs.getString(KEY_DOUBAN_SHELF_ORDER, null))
        _homeLayoutSize.value = runCatching {
            HomeLayoutSize.valueOf(
                prefs.getString(KEY_HOME_LAYOUT_SIZE, null) ?: HomeLayoutSize.MEDIUM.name,
            )
        }.getOrDefault(HomeLayoutSize.MEDIUM)
        _posterColumnsLandscape.value = readOptionalColumns(KEY_POSTER_COLUMNS_LANDSCAPE)
        _posterColumnsPortrait.value = readOptionalColumns(KEY_POSTER_COLUMNS_PORTRAIT)
        _wideColumnsLandscape.value = readOptionalColumns(KEY_WIDE_COLUMNS_LANDSCAPE)
        _wideColumnsPortrait.value = readOptionalColumns(KEY_WIDE_COLUMNS_PORTRAIT)
        _searchCardStyle.value = runCatching {
            SearchCardStyle.valueOf(
                prefs.getString(KEY_SEARCH_CARD_STYLE, null) ?: SearchCardStyle.POSTER.name,
            )
        }.getOrDefault(SearchCardStyle.POSTER)
        _configUrl.value = prefs.getString(KEY_CONFIG_URL, null).orEmpty()
        _configUrlHistory.value = runCatching {
            decodeSearchHistory(prefs.getString(KEY_CONFIG_URL_HISTORY, null))
        }.getOrDefault(emptyList())
        _siteKey.value = prefs.getString(KEY_SITE_KEY, null).orEmpty().ifEmpty { BUILTIN_DOUBAN_SITE_KEY }
        _playerSpeed.value = prefs.getFloat(KEY_PLAYER_SPEED, 1.0f)
        _playerScale.value = prefs.getString(KEY_PLAYER_SCALE, null).orEmpty()
        _playerAutoNext.value = prefs.getBoolean(KEY_PLAYER_AUTO_NEXT, true)
        _musicPlayMode.value = prefs.getString(KEY_MUSIC_PLAY_MODE, null).orEmpty().ifEmpty { "ORDER" }
        _musicLyricScale.value = prefs.getFloat(KEY_MUSIC_LYRIC_SCALE, 1.0f)
            .coerceIn(MUSIC_LYRIC_SCALE_MIN, MUSIC_LYRIC_SCALE_MAX)
        _playerEngine.value = prefs.getString(KEY_PLAYER_ENGINE, null).orEmpty()
        _playerRender.value = prefs.getString(KEY_PLAYER_RENDER, null).orEmpty()
            .ifEmpty { RENDER_SURFACE }
        _playerDecode.value = prefs.getString(KEY_PLAYER_DECODE, null).orEmpty()
        _playerAacFirst.value = prefs.getBoolean(KEY_PLAYER_AAC_FIRST, false)
        _playerTunnel.value = prefs.getBoolean(KEY_PLAYER_TUNNEL, false)
        _playerBuffer.value = prefs.getInt(KEY_PLAYER_BUFFER, 1)
        _playerPreload.value = prefs.getBoolean(KEY_PLAYER_PRELOAD, false)
        _playerPreloadNext.value = prefs.getBoolean(KEY_PLAYER_PRELOAD_NEXT, false)
        _playerPreloadSeconds.value = prefs.getInt(KEY_PLAYER_PRELOAD_SECONDS, DEFAULT_PRELOAD_SECONDS)
            .coerceIn(MIN_PRELOAD_SECONDS, MAX_PRELOAD_SECONDS)
        _playerDecoderPrewarm.value = prefs.getBoolean(KEY_PLAYER_PREWARM, true)
        _playerCacheMb.value = prefs.getInt(KEY_PLAYER_CACHE_MB, DEFAULT_CACHE_MB)
            .coerceIn(MIN_CACHE_MB, MAX_CACHE_MB)
        _playerBackgroundPlay.value = prefs.getInt(KEY_PLAYER_BACKGROUND, BACKGROUND_OFF)
        _subtitleScale.value = prefs.getFloat(KEY_PLAYER_SUBTITLE_SCALE, 1.0f)
            .coerceIn(SUBTITLE_MIN_SCALE, SUBTITLE_MAX_SCALE)
        _subtitlePosition.value = prefs.getFloat(KEY_PLAYER_SUBTITLE_POSITION, 0f)
            .coerceIn(SUBTITLE_MIN_POSITION, SUBTITLE_MAX_POSITION)
        _subtitleStyle.value = readSubtitleStyle()
        _syncMode.value = prefs.getInt(KEY_SYNC_MODE, 0)
        _favoriteUpdatePeriod.value = prefs.getInt(KEY_FAVORITE_UPDATE_PERIOD, PERIOD_EACH_LAUNCH)
        _favoriteUpdatePopupMode.value =
            prefs.getInt(KEY_FAVORITE_UPDATE_POPUP_MODE, POPUP_EACH_LAUNCH)
        _searchHistory.value = runCatching {
            decodeSearchHistory(prefs.getString(KEY_SEARCH_HISTORY, null))
        }.getOrDefault(emptyList())
        _hotWordsJson.value = prefs.getString(KEY_HOT, null).orEmpty()
        _siteToggleVersion.value += 1
    }

    /** 视频渲染方式取值（设置页/播放页共用） */
    companion object {
        const val RENDER_TEXTURE = "TEXTURE"
        const val RENDER_SURFACE = "SURFACE"

        const val KEY_THEME = "theme_mode"
        const val KEY_THEME_COLOR = "theme_color"
        const val KEY_BOTTOM_BAR_HISTORY = "bottom_bar_history"
        const val KEY_MERGE_RECORDS = "merge_records"
        const val KEY_BOTTOM_BAR_STYLE = "bottom_bar_style"
        const val KEY_BLUR_ENABLED = "blur_enabled"
        const val KEY_TOP_BAR_BLUR_ENABLED = "top_bar_blur_enabled"
        const val KEY_GLASS_ENABLED = "glass_enabled"
        const val KEY_COUI_MATERIAL_EFFECTS_ENABLED = "coui_material_effects_enabled"
        const val KEY_DOUBAN_SHELF_ORDER = "douban_shelf_order"
        const val KEY_CHECK_UPDATE = "check_update_enabled"
        const val KEY_HOME_LAYOUT_SIZE = "home_layout_size"
        const val KEY_SEARCH_CARD_STYLE = "search_card_style"
        const val KEY_CONFIG_URL = "config_url"
        const val KEY_SITE_KEY = "site_key"
        /** 每个配置链接上一次选中的站源：JSON 对象 {配置url: 站源key} */
        const val KEY_SITE_KEY_BY_CONFIG = "site_key_by_config"
        const val KEY_SITE_SEARCHABLE_PREFIX = "site_searchable_"
        const val KEY_SITE_CHANGEABLE_PREFIX = "site_changeable_"
        const val KEY_PLAYER_SPEED = "player_speed"
        const val KEY_PLAYER_SCALE = "player_scale"
        const val KEY_PLAYER_AUTO_NEXT = "player_auto_next"
        const val MUSIC_LYRIC_SCALE_MIN = 0.7f
        const val MUSIC_LYRIC_SCALE_MAX = 1.8f
        const val KEY_MUSIC_PLAY_MODE = "music_play_mode"
        const val KEY_MUSIC_LYRIC_SCALE = "music_lyric_scale"
        const val KEY_PLAYER_ENGINE = "player_engine"
        const val KEY_PLAYER_RENDER = "player_render"
        const val KEY_PLAYER_DECODE = "player_decode"
        // 输出设置（仿 fongmi decode_prefer_aac / decode_tunnel）
        const val KEY_PLAYER_AAC_FIRST = "player_aac_first"
        const val KEY_PLAYER_TUNNEL = "player_tunnel"
        const val KEY_PLAYER_BUFFER = "player_buffer"
        // 预加载 / 缓存（仿 fongmi PreloadSetting）
        const val KEY_PLAYER_PREWARM = "player_decoder_prewarm"
        const val KEY_PLAYER_PRELOAD = "player_preload"
        const val KEY_PLAYER_PRELOAD_NEXT = "player_preload_next"
        const val KEY_PLAYER_PRELOAD_SECONDS = "player_preload_seconds"
        /** 预载时间范围（20–120 秒、步长 10，仿 fongmi PreloadSetting.MIN_TIME_SECONDS 等） */
        const val MIN_PRELOAD_SECONDS = 20
        const val MAX_PRELOAD_SECONDS = 120
        const val STEP_PRELOAD_SECONDS = 10
        const val DEFAULT_PRELOAD_SECONDS = 120
        const val KEY_PLAYER_CACHE_MB = "player_cache_mb"
        /** 缓存上限默认值（MB）：对齐 fongmi PreloadSetting.getSizeMb 默认 128MB */
        const val DEFAULT_CACHE_MB = 128
        /** 缓存上限下限（MB）：照 fongmi，最小 128MB，步进 128MB */
        const val MIN_CACHE_MB = 128
        const val MAX_CACHE_MB = 4096
        const val STEP_CACHE_MB = 128
        /** 缓冲时间档位范围（1–10，仿 fongmi PlayerSetting.MIN_BUFFER/MAX_BUFFER） */
        const val MIN_BUFFER_TIER = 1
        const val MAX_BUFFER_TIER = 10
        const val KEY_PLAYER_BACKGROUND = "player_background"
        const val KEY_PLAYER_SUBTITLE_SCALE = "player_subtitle_scale"
        const val KEY_PLAYER_SUBTITLE_POSITION = "player_subtitle_position"
        // 字幕样式（对齐 fongmi SubtitleSetting 的 Prefers key 语义，前缀区分本项目）
        const val KEY_SUBTITLE_STYLE_MODE = "subtitle_style_mode"
        const val KEY_SUBTITLE_TEXT_COLOR = "subtitle_text_color"
        const val KEY_SUBTITLE_TEXT_OPACITY = "subtitle_text_opacity"
        const val KEY_SUBTITLE_EDGE_TYPE = "subtitle_edge_type"
        const val KEY_SUBTITLE_EDGE_COLOR = "subtitle_edge_color"
        const val KEY_SUBTITLE_EDGE_OPACITY = "subtitle_edge_opacity"
        const val KEY_SUBTITLE_EDGE_WIDTH = "subtitle_edge_width"
        const val KEY_SUBTITLE_SHADOW = "subtitle_shadow"
        const val KEY_SUBTITLE_BG_COLOR = "subtitle_background_color"
        const val KEY_SUBTITLE_BG_OPACITY = "subtitle_background_opacity"
        /** 首页普通卡片列数覆盖（横屏；缺省 = 默认自适应） */
        const val KEY_POSTER_COLUMNS_LANDSCAPE = "home_poster_columns_land"
        /** 首页普通卡片列数覆盖（竖屏；缺省 = 默认自适应） */
        const val KEY_POSTER_COLUMNS_PORTRAIT = "home_poster_columns_port"
        /** 首页宽卡（4:3）列数覆盖（横屏；缺省 = 默认） */
        const val KEY_WIDE_COLUMNS_LANDSCAPE = "home_wide_columns_land"
        /** 首页宽卡（4:3）列数覆盖（竖屏；缺省 = 默认） */
        const val KEY_WIDE_COLUMNS_PORTRAIT = "home_wide_columns_port"
        /** 列数覆盖一次性重置标记（见 migrateGridColumnDefaultsOnce） */
        const val KEY_GRID_COLUMNS_RESET = "grid_columns_reset_v1"
        const val KEY_SYNC_MODE = "sync_mode"
        // 追番更新检测周期：0 每次启动 / 1 每天 / 2 每周（自然周，周一 0 点起）
        const val KEY_FAVORITE_UPDATE_PERIOD = "favorite_update_period"
        const val KEY_FAVORITE_UPDATE_PERIOD_MIGRATED = "favorite_update_period_migrated"
        // 更新弹窗频率：0 关闭 / 1 每天一次 / 2 每次启动
        const val KEY_FAVORITE_UPDATE_POPUP_MODE = "favorite_update_popup_mode"
        const val KEY_FAVORITE_UPDATE_POPUP_MODE_MIGRATED = "favorite_update_popup_mode_migrated"
        // 旧版键：只用于迁移，不再读写
        const val KEY_FAVORITE_UPDATE_CHECK = "favorite_update_check"
        const val KEY_FAVORITE_UPDATE_INTERVAL = "favorite_update_interval"
        const val KEY_FAVORITE_UPDATE_POPUP = "favorite_update_popup"
        const val KEY_FAVORITE_UPDATE_POPUP_EVERY_LAUNCH = "favorite_update_popup_every_launch"
        const val KEY_FAVORITE_UPDATE_POPUP_DATE = "favorite_update_popup_date"
        const val KEY_FAVORITE_UPDATE_LAST_CHECK = "favorite_update_last_check"

        /** 检测周期：每次启动 */
        const val PERIOD_EACH_LAUNCH = 0

        /** 检测周期：每天（同一自然日只检测一次） */
        const val PERIOD_DAILY = 1

        /** 检测周期：每周（同一自然周只检测一次） */
        const val PERIOD_WEEKLY = 2

        /** 检测周期：关闭（启动/进详情后都不自动检测，手动「重新检查」仍可用） */
        const val PERIOD_OFF = 3

        /** 更新弹窗：关闭 */
        const val POPUP_OFF = 0

        /** 更新弹窗：每天一次 */
        const val POPUP_DAILY = 1

        /** 更新弹窗：每次启动 */
        const val POPUP_EACH_LAUNCH = 2

        const val KEY_SEARCH_HISTORY = "search_history"
        const val KEY_HOT = "hot"
        const val MAX_SEARCH_HISTORY = 10

        /** 接口配置历史：最近成功加载过的配置链接，最新置顶，最多 10 条 */
        const val KEY_CONFIG_URL_HISTORY = "config_url_history"
        const val MAX_CONFIG_URL_HISTORY = 10
    }
}
