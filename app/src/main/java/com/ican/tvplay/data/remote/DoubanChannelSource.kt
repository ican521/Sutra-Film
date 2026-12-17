package com.ican.tvplay.data.remote

import android.util.Log
import com.ican.tvplay.data.model.VideoCategory
import com.ican.tvplay.data.model.VideoFilter
import com.ican.tvplay.data.model.VideoFilterValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

private const val CHANNEL_TAG = "DoubanChannel"

/**
 * 内置「豆瓣（内置）」站源的五个频道 key 与显示顺序：
 * - 首页五块片单（见 [DoubanFeedSource]）与豆瓣站源的顶部 Tab 共用这一套 key 和顺序；
 * - 顺序存 `SettingsRepository.doubanShelfOrder`，默认 动漫 → 电影 → 剧集 → 综艺 → 纪录片。
 */
object DoubanChannels {
    /** 分类 id 前缀：站源分类表里用 `douban_<key>` 标识豆瓣分类 */
    const val PREFIX = "douban_"

    const val TV = "tv"
    const val MOVIE = "movie"
    const val VARIETY = "variety"
    const val ANIME = "anime"
    const val DOC = "doc"

    /** 筛选维度的 extend 键（与普通站源 fongmi Filter.key 同一套面板，见 [filtersOf]） */
    const val FILTER_GENRE = "genre"
    const val FILTER_REGION = "region"
    const val FILTER_YEAR = "year"

    /** 全部 key（规范顺序，不含用户排序） */
    val ALL = listOf(TV, MOVIE, VARIETY, ANIME, DOC)

    /** 默认显示顺序：动漫 → 电影 → 剧集 → 综艺 → 纪录片 */
    val DEFAULT_ORDER = listOf(ANIME, MOVIE, TV, VARIETY, DOC)

    /** 顶部 Tab / 片单分块标题（照熊猫：动漫、电影、剧集、综艺、纪录片） */
    fun titleOf(key: String): String = when (key) {
        ANIME -> "动漫"
        MOVIE -> "电影"
        TV -> "剧集"
        VARIETY -> "综艺"
        DOC -> "纪录片"
        else -> key
    }

    /** 清洗顺序：只留合法 key、去重，缺的按默认顺序补在末尾 */
    fun normalizeOrder(keys: List<String>): List<String> {
        val valid = keys.filter { it in ALL }.distinct()
        return valid + DEFAULT_ORDER.filter { it !in valid }
    }

    /** 从 SharedPreferences 存的逗号串解析顺序；null/空串用默认顺序 */
    fun parseOrder(csv: String?): List<String> =
        if (csv.isNullOrBlank()) DEFAULT_ORDER else normalizeOrder(csv.split(",").map { it.trim() })

    fun categoryIdOf(key: String): String = PREFIX + key

    /** catId → 频道 key；不是豆瓣分类返回 null */
    fun keyOfCategoryId(categoryId: String): String? {
        if (!categoryId.startsWith(PREFIX)) return null
        return categoryId.removePrefix(PREFIX).takeIf { it in ALL }
    }

    /** 按用户顺序生成豆瓣站源分类表（catId = douban_<key>，name = 中文标题，带类型/地区/年份三行筛选） */
    fun categories(order: List<String>): List<VideoCategory> =
        normalizeOrder(order).map {
            VideoCategory(id = categoryIdOf(it), name = titleOf(it), filters = filtersOf(it))
        }

    // ===== 分类筛选（对齐熊猫 taxonomy.ts：类型 / 地区 / 年份，全部是豆瓣 tag） =====

    private fun words(value: String): List<String> = value.split(Regex("\\s+")).filter { it.isNotBlank() }

    /** 每频道的类型词表（熊猫 GENRES，只收探测过能出片的豆瓣 tag） */
    private val GENRES: Map<String, List<String>> = mapOf(
        TV to words(
            """
            剧情 爱情 喜剧 悬疑 古装 都市 家庭 犯罪 刑侦 奇幻 科幻 武侠 仙侠 玄幻 历史 战争 年代 青春 校园 职场
            动作 谍战 军旅 抗战 医疗 律政 商战 农村 宫廷 宫斗 权谋 穿越 重生 甜宠 偶像 励志 探案 推理 惊悚 恐怖
            冒险 警匪 黑帮 反腐 民国 革命 神话 女性 婚姻 亲情 友情 成长 治愈 现实 社会 复仇 创业 运动 音乐
            传记 灾难 丧尸 吸血鬼 超级英雄 政治 西部 情景喜剧 黑色幽默 短剧 迷你剧 小说改编
            """,
        ),
        MOVIE to words(
            """
            剧情 喜剧 爱情 动作 科幻 悬疑 犯罪 惊悚 恐怖 冒险 奇幻 动画 战争 历史 传记 音乐 歌舞 武侠 古装 灾难
            西部 家庭 儿童 运动 青春 校园 文艺 纪录片 短片 黑色幽默 公路 警匪 黑帮 功夫 谍战 特工 间谍 推理 侦探 烧脑
            反转 心理 人性 社会 现实 女性 励志 治愈 温情 亲情 友情 成长 浪漫 搞笑 魔幻 史诗 神话 超级英雄 漫威 DC
            迪士尼 皮克斯 吉卜力 丧尸 吸血鬼 怪物 灵异 外星人 机器人 人工智能 太空 末日 赛博朋克 穿越 恐龙 复仇 监狱 越狱
            律政 政治 宗教 军事 二战 抗战 赛车 美食 旅行 艺术 戏曲 默片 cult 黑色电影 独立电影 小说改编 真实事件改编 经典
            都市 农村 职场 医疗 年代 宫廷
            """,
        ),
        ANIME to words(
            """
            热血 冒险 搞笑 恋爱 校园 日常 治愈 奇幻 科幻 悬疑 推理 战斗 动作 机甲 机器人 运动 竞技 音乐 偶像 魔法
            魔幻 穿越 历史 战争 神话 武侠 玄幻 修仙 仙侠 古风 国风 青春 励志 成长 少女 百合 耽美 萌 喜剧
            爱情 家庭 儿童 少儿 亲子 童话 动物 科普 感人 温情 催泪 致郁 恐怖 惊悚 犯罪 侦探 吸血鬼 妖怪 忍者 超能力
            赛博朋克 太空 游戏 特摄 漫画改编 游戏改编 原创 泡面番 OVA 定格动画 3D 迪士尼 皮克斯 吉卜力 梦工厂 漫威 DC 高达
            柯南 哆啦A梦 黑色幽默 文艺 哲学 人性
            """,
        ),
        VARIETY to words(
            """
            真人秀 脱口秀 音乐 喜剧 搞笑 旅行 竞技 选秀 访谈 谈话 舞蹈 街舞 说唱 乐队 嘻哈 亲子 萌娃 恋爱 情感 职场
            文化 生活 游戏 推理 悬疑 密室 生存 偶像 明星 时尚 运动 体育 篮球 足球 汽车 辩论 演讲 表演 演技 相声
            文学 诗词 传统文化 纪实 历史 艺术 教育 歌舞 家庭 爱情 冒险 探险 自然 宠物 励志 治愈 成长 青春 校园 社会
            女性 军事
            """,
        ),
        DOC to words(
            """
            自然 人文 社会 历史 美食 饮食 地理 科学 宇宙 天文 太空 动物 植物 海洋 生态 环保 艺术 音乐 摇滚 舞蹈
            传记 人物 运动 体育 足球 军事 战争 二战 考古 文物 博物馆 建筑 设计 摄影 旅行 探险 犯罪 医疗 医学 健康
            教育 经济 金融 商业 政治 科技 文化 文学 生活 纪实 真实 宗教 哲学 心理 城市 农村 女性 儿童 家庭 灾难
            生物 人类 生命 时尚 新闻 传统 航空 物理 BBC NHK 国家地理 Netflix HBO PBS Discovery CCTV 央视
            """,
        ),
    )

    private val COUNTRIES = words(
        """
        中国大陆 中国香港 中国台湾 日本 韩国 美国 英国 法国 德国 意大利 西班牙 印度 泰国 俄罗斯 加拿大 澳大利亚
        爱尔兰 瑞典 丹麦 挪威 芬兰 荷兰 比利时 瑞士 奥地利 波兰 捷克 匈牙利 葡萄牙 希腊 冰岛 土耳其 以色列 伊朗 新西兰 新加坡
        马来西亚 越南 菲律宾 印度尼西亚 巴西 墨西哥 阿根廷 南非
        """,
    )

    /** 豆瓣自己的语种群：这两个不按条目地区二次校验（熊猫 REGION_GROUPS） */
    val REGION_GROUPS = listOf("华语", "欧美")

    /** 片太少、熊猫从候选里剔掉的国家 */
    private val SPARSE_REGIONS: Map<String, Set<String>> = mapOf(
        VARIETY to setOf("冰岛", "伊朗", "越南", "印度尼西亚"),
    )

    fun regionsOf(key: String): List<String> {
        val sparse = SPARSE_REGIONS[key].orEmpty()
        return REGION_GROUPS + COUNTRIES.filter { it !in sparse }
    }

    /** 年份档：今年往前到 2010，再按年代，最后「更早」（熊猫 yearChoices） */
    fun yearChoices(now: Int = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)): List<String> =
        (now downTo 2010).map { it.toString() } +
            listOf("2000年代", "90年代", "80年代", "70年代", "60年代", "更早")

    private val DECADE_SPANS: Map<String, IntRange> = mapOf(
        "2000年代" to 2000..2009,
        "90年代" to 1990..1999,
        "80年代" to 1980..1989,
        "70年代" to 1970..1979,
        "60年代" to 1960..1969,
        "更早" to 0..1959,
    )

    private val FILTER_YEAR_RE = Regex("^(?:19|20)\\d{2}$")

    /** 年份二次校验（熊猫 matchesYear）：豆瓣 tag 会漏，按条目自己的年份复核 */
    fun matchesYear(year: Int, selected: String?): Boolean {
        if (selected.isNullOrBlank()) return true
        if (FILTER_YEAR_RE.matches(selected)) return year == selected.toInt()
        val span = DECADE_SPANS[selected] ?: return true
        return year > 0 && year in span
    }

    /** 地区二次校验（熊猫 matchesRegion）：语种群不校验，其余按条目 countries / 副标题地区复核 */
    fun matchesRegion(region: String, selected: String?): Boolean {
        if (selected.isNullOrBlank() || selected in REGION_GROUPS) return true
        if (region.isBlank()) return false
        return region.split(Regex("[\\s/]+")).filter { it.isNotBlank() }.contains(selected)
    }

    /** 一个频道的三行筛选（类型 / 地区 / 年份），面板与普通站源完全同一套渲染 */
    fun filtersOf(key: String): List<VideoFilter> {
        val genres = GENRES[key].orEmpty()
        if (genres.isEmpty()) return emptyList()
        return listOf(
            VideoFilter(
                key = FILTER_GENRE,
                name = "类型",
                value = genres.map { VideoFilterValue(n = it, v = it) },
            ),
            VideoFilter(
                key = FILTER_REGION,
                name = "地区",
                value = regionsOf(key).map { VideoFilterValue(n = it, v = it) },
            ),
            VideoFilter(
                key = FILTER_YEAR,
                name = "年份",
                value = yearChoices().map { VideoFilterValue(n = it, v = it) },
            ),
        )
    }
}

/**
 * 豆瓣频道数据源（对齐熊猫项目 `src/main/data/douban.ts` 的 `listChannel` 默认态）：
 *
 * - 五个频道各走 `/rexxar/api/v2/{kind}/recommend?sort=U&tags=...`，与熊猫 `LANES` 一致：
 *   剧集=`tv`(电视剧)、电影=`movie`(无标签)、综艺=`tv`(综艺)、
 *   动漫=`tv`(动画)+`movie`(动画)、纪录片=`tv`(纪录片)+`movie`(纪录片)；
 * - 多路结果按「轮次交替」合并（第 1 路的第 1 条 → 第 2 路的第 1 条 → 第 1 路的第 2 条…）并按豆瓣 id 去重；
 * - 按 `normalize.ts` 的规则归类（动画→动漫、综艺/真人秀/脱口秀→综艺、纪录片→纪录片）后按频道过滤；
 * - 单路失败不致命：只要有别的路出了结果就继续；首轮全部失败时退回 `CHANNEL_FALLBACK_COLLECTIONS` 的集合片单；
 * - 分页：每页 [PAGE_SIZE] 条，按路维护 offset / 是否读完，一路读完自动换下一路；内存缓存 [TTL_MS]。
 */
object DoubanChannelSource {

    private const val BASE = "https://m.douban.com/rexxar/api/v2"

    /** 每页交付条数（熊猫 PAGE_TARGET = 18） */
    private const val PAGE_SIZE = 18

    /** 每路一次请求条数（熊猫 PAGE_SIZE = 30） */
    private const val LANE_COUNT = 30

    /** 单次取数最多往返几轮（熊猫 PAGE_ROUNDS = 4） */
    private const val MAX_ROUNDS = 4

    /** 缓存有效期：10 分钟（与首页榜单/hero 同一口径） */
    private const val TTL_MS = 10 * 60_000L

    private const val UA =
        "Mozilla/5.0 (iPhone; CPU iPhone OS 17_5 like Mac OS X) AppleWebKit/605.1.15 " +
            "(KHTML, like Gecko) Version/17.5 Mobile/15E148 Safari/604.1"

    private const val REFERER = "https://m.douban.com/movie/"

    /** 一路推荐流（熊猫 Lane：kind + tags） */
    private data class Lane(val kind: String, val tags: String)

    /** 各频道的数据路（照熊猫 taxonomy.ts 的 LANES） */
    private val LANES: Map<String, List<Lane>> = mapOf(
        DoubanChannels.TV to listOf(Lane("tv", "电视剧")),
        DoubanChannels.MOVIE to listOf(Lane("movie", "")),
        DoubanChannels.VARIETY to listOf(Lane("tv", "综艺")),
        DoubanChannels.ANIME to listOf(Lane("tv", "动画"), Lane("movie", "动画")),
        DoubanChannels.DOC to listOf(Lane("tv", "纪录片"), Lane("movie", "纪录片")),
    )

    /** 推荐流全部失败时的兜底集合（照熊猫 CHANNEL_FALLBACK_COLLECTIONS 的 hot 档） */
    private val FALLBACK_HOT: Map<String, List<String>> = mapOf(
        DoubanChannels.MOVIE to listOf("movie_hot_gaia", "movie_latest"),
        DoubanChannels.TV to listOf("tv_hot"),
        DoubanChannels.VARIETY to listOf("tv_variety_show"),
        DoubanChannels.ANIME to listOf("tv_animation"),
        DoubanChannels.DOC to listOf("tv_documentary"),
    )

    /** 照熊猫 normalize.ts 的 FORMAL_GENRES：只有这些词才算「类型」 */
    private val FORMAL_GENRES = setOf(
        "剧情", "喜剧", "爱情", "动作", "科幻", "悬疑", "犯罪", "惊悚", "恐怖", "冒险", "奇幻", "战争",
        "历史", "传记", "音乐", "歌舞", "武侠", "灾难", "西部", "家庭", "运动", "动画", "纪录片", "短片",
        "儿童", "同性", "古装", "真人秀", "脱口秀", "戏曲", "舞台艺术", "黑色电影", "情色",
    )

    /** card_subtitle 首段若是电影/电视剧这类类别词（老数据），取年份时要跳过（照熊猫 subtitleParts） */
    private val LEADING_TYPE_WORDS = setOf("电影", "电视剧", "综艺", "动漫", "纪录片")

    private val YEAR_RE = Regex("^\\d{4}$")
    private val ID_RE = Regex("^\\d{1,16}$")

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    private val client = OkHttpClient.Builder()
        .dns(FallbackDns)
        .connectionPool(VodApiClient.sharedPool)
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    @Serializable
    private data class RecommendResp(
        val items: List<RecommendSubject> = emptyList(),
        val count: Int = 0,
        val total: Int = 0,
    )

    @Serializable
    private data class CollectionResp(
        @SerialName("subject_collection_items") val items: List<RecommendSubject> = emptyList(),
    )

    @Serializable
    private data class RecommendSubject(
        val id: String = "",
        val title: String = "",
        /** 内容形态：tv / movie（recommend 接口自带，collection 条目也有） */
        val type: String = "",
        val year: String = "",
        val pic: SubjectPic? = null,
        val cover: JsonElement? = null,
        @SerialName("cover_url") val coverUrl: String = "",
        val rating: SubjectRating? = null,
        @SerialName("card_subtitle") val cardSubtitle: String = "",
        val genres: List<String> = emptyList(),
        /** 条目自身的国家/地区（部分接口给，用于「地区」筛选二次校验） */
        val countries: List<String> = emptyList(),
        @SerialName("is_show") val isShow: Boolean? = null,
    )

    @Serializable
    private data class SubjectPic(val large: String = "", val normal: String = "")

    @Serializable
    private data class SubjectRating(val value: Double = 0.0)

    /**
     * 归一化结果：除了展示字段，还带分类判定要用的两项
     * - [kind]：豆瓣内容形态（tv / movie）
     * - [channelType]：按熊猫 mediaType() 归出的频道（tv / movie / variety / anime / doc）
     */
    private data class Normalized(
        val item: FeedItem,
        val kind: String,
        val channelType: String,
        /** 条目地区（countries 或副标题里的地区段），空 = 没给；「地区」筛选据此复核 */
        val region: String = "",
    )

    /** 一个频道的分页状态（照熊猫 listChannel 的 Cursor：每路 offset + done + 已合并条目） */
    private class ChannelState(
        val type: String,
        /** 生效的筛选条件（类型/地区/年份，空 = 默认列表）；游标按条件各自独立 */
        val genre: String = "",
        val region: String = "",
        val year: String = "",
    ) {
        val lanes: List<Lane> = LANES.getValue(type)
        val offsets = IntArray(lanes.size)
        val done = BooleanArray(lanes.size)
        val seen = HashSet<String>()
        val items = ArrayList<FeedItem>()
        var exhausted = false
        var fallbackUsed = false
        var at = 0L
        val mutex = Mutex()

        /** 是否默认（无筛选）列表：只有默认态才会在推荐流全挂时退回集合片单 */
        val isDefault: Boolean get() = genre.isBlank() && region.isBlank() && year.isBlank()
    }

    private val states = java.util.concurrent.ConcurrentHashMap<String, ChannelState>()

    /**
     * 频道分页：返回第 [page] 页（从 1 开始）的条目；没有更多返回空列表。
     * [filters] = 分类筛选面板的 extend（键 [DoubanChannels.FILTER_GENRE] / [DoubanChannels.FILTER_REGION] /
     * [DoubanChannels.FILTER_YEAR]），拼进豆瓣 tags 并按条目自身年份/地区复核；不同条件各自一份游标。
     * [force] = true 时丢弃该条件已有分页状态重新取（下拉刷新用）。
     */
    suspend fun page(
        type: String,
        page: Int,
        force: Boolean = false,
        filters: Map<String, String> = emptyMap(),
    ): List<FeedItem> {
        if (type !in DoubanChannels.ALL || page < 1) return emptyList()
        val genre = filters[DoubanChannels.FILTER_GENRE].orEmpty().trim()
        val region = filters[DoubanChannels.FILTER_REGION].orEmpty().trim()
        val year = filters[DoubanChannels.FILTER_YEAR].orEmpty().trim()
        val state = states.computeIfAbsent("$type|$genre|$region|$year") {
            ChannelState(type, genre, region, year)
        }
        return state.mutex.withLock {
            if (force || (state.at > 0 && System.currentTimeMillis() - state.at > TTL_MS)) resetLocked(state)
            val target = page * PAGE_SIZE
            var rounds = 0
            while (!state.exhausted && state.items.size < target && rounds < MAX_ROUNDS) {
                val ok = runCatching { fetchRound(state) }
                    .onFailure { Log.e(CHANNEL_TAG, "page $type round fail", it) }
                    .isSuccess
                rounds++
                if (!ok && state.items.size <= (page - 1) * PAGE_SIZE) break
                if (!ok) break
            }
            if (rounds > 0) state.at = System.currentTimeMillis()
            val from = (page - 1) * PAGE_SIZE
            if (from >= state.items.size) {
                emptyList()
            } else {
                state.items.subList(from, minOf(target, state.items.size)).toList()
            }
        }
    }

    /**
     * 频道热榜前 [limit] 条（首页片单用，照熊猫 `hot(type)` = listChannel({sort:'hot'}).slice(0,14)）：
     * 每次用独立状态现取，不占用频道分页的游标；推荐流拿不到时自动退回兜底集合。
     * 一条都拿不到时抛异常（调用方据此重试 / 决定该块不显示）。
     */
    suspend fun hot(type: String, limit: Int = 14): List<FeedItem> {
        if (type !in DoubanChannels.ALL) return emptyList()
        val state = ChannelState(type)
        var rounds = 0
        while (!state.exhausted && state.items.size < limit && rounds < MAX_ROUNDS) {
            fetchRound(state)
            rounds++
        }
        if (state.items.isEmpty()) throw IllegalStateException("douban hot $type empty")
        return state.items.take(limit)
    }

    private fun resetLocked(state: ChannelState) {
        state.offsets.fill(0)
        state.done.fill(false)
        state.seen.clear()
        state.items.clear()
        state.exhausted = false
        state.fallbackUsed = false
        state.at = 0L
    }

    /**
     * 取一轮：对每条还没读完的路并发请求一次，按路顺序交替合并（照熊猫 listChannel 的一轮）。
     * 首轮全部失败且没有任何结果时退回兜底集合；仍失败则抛出异常。
     */
    private suspend fun fetchRound(state: ChannelState) {
        if (state.fallbackUsed) {
            state.exhausted = true
            return
        }
        val open = state.lanes.indices.filter { !state.done[it] }
        if (open.isEmpty()) {
            state.exhausted = true
            return
        }
        val results = withContext(Dispatchers.IO) {
            open.map { i ->
                runCatching { fetchLane(state.lanes[i], state.offsets[i], state) }
                    .onFailure { Log.e(CHANNEL_TAG, "${state.type} lane ${state.lanes[i].kind} fail", it) }
            }
        }
        val buckets = ArrayList<List<Normalized>>()
        var failed = false
        results.forEachIndexed { idx, r ->
            val i = open[idx]
            r.onSuccess { lane ->
                state.offsets[i] = lane.next
                if (lane.items.isEmpty() || lane.total <= 0 || lane.next >= lane.total) state.done[i] = true
                // 频道归属 + 年份/地区按条目自身复核（豆瓣 tag 会漏标，照熊猫 readLane 末尾）
                buckets.add(
                    lane.items.filter {
                        it.matches(state.type) &&
                            DoubanChannels.matchesYear(it.item.year, state.year) &&
                            DoubanChannels.matchesRegion(it.region, state.region)
                    },
                )
            }.onFailure { failed = true }
        }
        if (failed && state.items.isEmpty() && buckets.all { it.isEmpty() }) {
            val lastError = results.firstNotNullOfOrNull { it.exceptionOrNull() }
            // 带筛选时不用集合兜底：集合片单不认筛选条件，会混进不符的片子
            if (state.isDefault && tryFallback(state)) return
            throw lastError ?: IllegalStateException("douban channel ${state.type} empty")
        }
        // 交替合并：外层按下标、内层按路顺序取（熊猫：for i in max(...) for bucket of buckets）
        val maxLen = buckets.maxOfOrNull { it.size } ?: 0
        for (i in 0 until maxLen) {
            for (bucket in buckets) {
                val v = bucket.getOrNull(i) ?: continue
                if (state.seen.add(v.item.id)) state.items.add(v.item)
            }
        }
        // 有路失败就停（熊猫：if (failed.length) break），后续页不再硬凑
        if (failed) state.exhausted = true
        if (state.done.all { it }) state.exhausted = true
    }

    private data class LaneResult(val items: List<Normalized>, val next: Int, val total: Int)

    /**
     * 取一路。筛选条件照熊猫 readLane：lane 自带 tag + 类型 + 地区 + 年份，逗号拼成一个 tags 参数。
     * （豆瓣用户 tag 会跨格式泄漏，所以年份/地区还要在 [fetchRound] 里按条目自身再校验一遍。）
     */
    private fun fetchLane(lane: Lane, start: Int, state: ChannelState): LaneResult {
        val tags = listOf(lane.tags, state.genre, state.region, state.year)
            .filter { it.isNotBlank() }
            .joinToString(",")
        val tagsParam = if (tags.isBlank()) "" else "&tags=${URLEncoder.encode(tags, "UTF-8")}"
        val url = "$BASE/${lane.kind}/recommend?start=$start&count=$LANE_COUNT&sort=U$tagsParam"
        val resp = json.decodeFromString<RecommendResp>(request(url))
        val norm = resp.items.mapNotNull { it.normalize() }
        val next = start + if (resp.count > 0) resp.count else LANE_COUNT
        return LaneResult(norm, next, resp.total)
    }

    /** 推荐流首轮全失败：按熊猫 CHANNEL_FALLBACK_COLLECTIONS 的顺序试集合片单，成功返回 true */
    private suspend fun tryFallback(state: ChannelState): Boolean = withContext(Dispatchers.IO) {
        for (collection in FALLBACK_HOT[state.type].orEmpty()) {
            val rows = runCatching {
                val url = "$BASE/subject_collection/$collection/items?start=0&count=$LANE_COUNT"
                val resp = json.decodeFromString<CollectionResp>(request(url))
                resp.items.mapNotNull { it.normalize() }
            }.onFailure { Log.e(CHANNEL_TAG, "fallback $collection fail", it) }.getOrNull().orEmpty()
            if (rows.isNotEmpty()) {
                rows.forEach { if (state.seen.add(it.item.id)) state.items.add(it.item) }
                state.fallbackUsed = true
                state.exhausted = true
                Log.w(CHANNEL_TAG, "${state.type} recommend fail, fallback to $collection n=${rows.size}")
                return@withContext true
            }
        }
        false
    }

    private fun request(url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json, text/plain, */*")
            .header("User-Agent", UA)
            .header("Referer", REFERER)
            .build()
        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IllegalStateException("HTTP ${response.code}")
            response.body?.string().orEmpty()
        }
    }

    /** 频道归属过滤（照熊猫 readLane 末尾）：电影频道只看 kind=movie；其余看归类后的频道 */
    private fun Normalized.matches(channelType: String): Boolean =
        if (channelType == DoubanChannels.MOVIE) kind == "movie" else channelType == this.channelType

    /**
     * 单条归一化（照熊猫 normalize.ts）：
     * 取 id/title/year/海报/评分/类型，按 mediaType() 定频道；含「情色」类型的整条丢弃。
     */
    private fun RecommendSubject.normalize(): Normalized? {
        val rawId = id.trim()
        val name = title.trim()
        if (!ID_RE.matches(rawId) || name.isEmpty() || name.length > 300) return null
        val rawKind = type.trim().ifEmpty { "movie" }
        if (rawKind != "movie" && rawKind != "tv") return null

        // subtitleParts：首段 4 位数字是年份；若首段是类别词则跳过；其后依次是地区、类型
        val parts = cardSubtitle.split("/").map { it.trim() }
        var idx = 0
        var subYear: Int? = null
        parts.getOrNull(idx)?.takeIf { YEAR_RE.matches(it) }?.let {
            subYear = it.toIntOrNull()
            idx++
        }
        if (parts.getOrNull(idx) in LEADING_TYPE_WORDS) idx++
        // 跳过「年份/类别词」后，当前段是地区（熊猫 subtitleParts.region），下一段是类型
        val subRegion = parts.getOrNull(idx).orEmpty()
        val subGenres = parts.getOrNull(idx + 1)
            ?.split(Regex("\\s+"))
            ?.filter { it in FORMAL_GENRES }
            .orEmpty()
        val allGenres = (genres + subGenres).distinct()
        if ("情色" in allGenres) return null

        val channelType = when {
            "动画" in allGenres -> DoubanChannels.ANIME
            isShow == true || allGenres.any { it == "真人秀" || it == "脱口秀" || it == "综艺" } -> DoubanChannels.VARIETY
            "纪录片" in allGenres -> DoubanChannels.DOC
            else -> rawKind // "movie" / "tv"
        }
        val poster = posterUrl()
        val yearInt = (year.trim().ifEmpty { subYear?.toString().orEmpty() })
            .takeIf { YEAR_RE.matches(it) }?.toIntOrNull() ?: 0
        val score = (rating?.value ?: 0.0).let { if (it > 0.0 && it <= 10.0) it else 0.0 }
        // 地区：条目自带的 countries 优先，没有再退回副标题里的地区段（熊猫 normalize.region）
        val region = countries.joinToString(" / ").ifBlank { subRegion }
        return Normalized(
            item = FeedItem(
                id = rawId,
                title = name,
                poster = withImageHeaders(poster),
                year = yearInt,
                genre = allGenres.firstOrNull().orEmpty(),
                score = score,
                region = region,
            ),
            kind = rawKind,
            channelType = channelType,
            region = region,
        )
    }

    /** 海报取值链照熊猫 normalize.ts：pic.large → pic.normal → cover_url → cover → cover.url */
    private fun RecommendSubject.posterUrl(): String {
        pic?.large?.takeIf { it.isNotBlank() }?.let { return it }
        pic?.normal?.takeIf { it.isNotBlank() }?.let { return it }
        coverUrl.takeIf { it.isNotBlank() }?.let { return it }
        cover?.asImageUrl()?.takeIf { it.isNotBlank() }?.let { return it }
        return ""
    }

    /** `cover` 既可能是 `{ "url": ... }` 也可能是字符串，统一取出图片地址 */
    private fun JsonElement.asImageUrl(): String = when (this) {
        is JsonPrimitive -> if (isString) content else ""
        is JsonObject -> this["url"]?.asImageUrl().orEmpty()
        else -> ""
    }

    /** 豆瓣图片 CDN 不带 Referer 直接 418：按项目约定把请求头拼进 URL，交给海报加载统一处理 */
    private fun withImageHeaders(url: String): String {
        val clean = url.trim()
        if (clean.isEmpty()) return ""
        return "$clean@Referer=$REFERER@User-Agent=$UA"
    }
}