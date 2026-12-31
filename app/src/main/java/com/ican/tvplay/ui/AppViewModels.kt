package com.ican.tvplay.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ican.tvplay.data.AppContainer
import com.ican.tvplay.data.BottomBarStyle
import com.ican.tvplay.data.FavoriteCoverRepair
import com.ican.tvplay.data.HOME_REC_CATEGORY_ID
import com.ican.tvplay.data.SettingsRepository
import com.ican.tvplay.data.ThemeMode
import com.ican.tvplay.data.local.FavoriteEntity
import com.ican.tvplay.data.local.HistoryEntity
import com.ican.tvplay.data.model.Video
import com.ican.tvplay.data.model.VideoCategory
import com.ican.tvplay.data.remote.FeedShelf
import com.ican.tvplay.data.remote.SuggestWordSource
import com.ican.tvplay.data.remote.TvBoxSite
import com.ican.tvplay.data.remote.VodStyle
import com.ican.tvplay.ui.components.siteShortName
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** 热搜榜不可用（无缓存/首次启动/离线）时的兜底推荐词 */
private val DEFAULT_HOT_WORDS = listOf("仙逆", "狂飙", "三体", "庆余年", "繁花", "凡人修仙传", "长风渡")

/**
 * 首页「推荐」里的一块内置片单（见 [com.ican.tvplay.data.remote.DoubanFeedSource]）：
 * 界面按块渲染「标题 + 该块的卡片行」，卡片点按片名去跨站源搜索。
 */
data class HomeDoubanShelf(
    val key: String,
    val title: String,
    val videos: List<Video>,
)

/** 全局：主题模式 / 主题色板 / 全局模糊 / 接口配置状态 */
class AppViewModel(container: AppContainer) : ViewModel() {
    private val settings = container.settingsRepository
    private val videoRepository = container.videoRepository

    init {
        // 内置播放线路清单：跟熊猫同源（jsdelivr 上的 play-sources.json），24h 内只拉一次，失败沿用缓存/内置
        viewModelScope.launch {
            com.ican.tvplay.data.remote.PandaRoutes.refresh()
        }
        // 热搜榜只在冷启动时静默刷新并回写缓存；搜索页与回前台都不再刷新
        viewModelScope.launch {
            val body = com.ican.tvplay.data.remote.HotWordSource.fetch() ?: return@launch
            if (com.ican.tvplay.data.remote.HotWordSource.parse(body).isNotEmpty()) {
                settings.setHotWordsJson(body)
            }
        }
    }

    val themeMode: StateFlow<ThemeMode> = settings.themeMode
    val themeColor: StateFlow<Int> = settings.themeColor
    /** 「历史按钮移到底栏」（底栏入口自定义） */
    val bottomBarHistory: StateFlow<Boolean> = settings.bottomBarHistory
    /** 「合并收藏与历史」：底栏只留一个「我的」入口（与上一项互斥） */
    val mergeRecords: StateFlow<Boolean> = settings.mergeRecords
    /** 个性化：底栏样式（默认悬浮胶囊 / 普通样式） */
    val bottomBarStyle: StateFlow<BottomBarStyle> = settings.bottomBarStyle
    /** 个性化：底栏模糊 */
    val blurEnabled: StateFlow<Boolean> = settings.blurEnabled
    /** 个性化：顶栏毛玻璃 */
    val topBarBlurEnabled: StateFlow<Boolean> = settings.topBarBlurEnabled
    /** 个性化：底栏液态玻璃 */
    val glassEnabled: StateFlow<Boolean> = settings.glassEnabled
    /** 个性化：COUI 弹窗/按钮材质绘制（模糊、发光边缘、触摸聚光） */
    val couiMaterialEffectsEnabled: StateFlow<Boolean> = settings.couiMaterialEffectsEnabled
    /** 检查更新开关（默认开，关掉后不请求更新信息） */
    val checkUpdateEnabled: StateFlow<Boolean> = settings.checkUpdateEnabled
    val configReady: StateFlow<Boolean> = videoRepository.currentSite
        .map { it != null }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /**
     * 接口链接是否已填（SharedPreferences 同步读入，冷启动第一帧即为真值）。
     * 与 [configReady] 的区别：configReady 判的是「首页当前站源是否已加载完成」，
     * 冷启动时 ensureLoaded() 还在后台跑，它会是 false。收藏/历史卡片自带 sourceKey，
     * 播放页能按记录里的站源独立拉详情（PlayerScreen 的「历史/收藏直达」分支），
     * 不依赖首页站源，所以这些入口只应校验本项。
     */
    val hasConfig: Boolean
        get() = settings.configUrl.value.isNotBlank()

    fun setThemeMode(mode: ThemeMode) = settings.setThemeMode(mode)

    /** 链接解析播放（fongmi PUSH 链路：push_agent spider 展开网盘链接，失败回退本地直链） */
    suspend fun processPushUrl(rawText: String): String? = videoRepository.processPushUrl(rawText)
}

/** 首页：分类切换 + 各分区视频 + 站源切换 */
@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(container: AppContainer) : ViewModel() {
    private val repo = container.videoRepository
    val settings = container.settingsRepository

    /** 首页网格布局大小（小/中/大） */
    val homeLayoutSize: StateFlow<com.ican.tvplay.data.HomeLayoutSize> =
        container.settingsRepository.homeLayoutSize

    /** 首页普通卡片列数覆盖（横屏 / 竖屏；null = 默认自适应） */
    val posterColumnsLandscape: StateFlow<Int?> = container.settingsRepository.posterColumnsLandscape
    val posterColumnsPortrait: StateFlow<Int?> = container.settingsRepository.posterColumnsPortrait

    /** 首页宽卡（4:3）列数覆盖（横屏 / 竖屏；null = 默认，即普通卡片列的 0.6 倍） */
    val wideColumnsLandscape: StateFlow<Int?> = container.settingsRepository.wideColumnsLandscape
    val wideColumnsPortrait: StateFlow<Int?> = container.settingsRepository.wideColumnsPortrait

    /** 分类列表：响应式，配置异步加载完成后自动推送 */
    val categories: StateFlow<List<VideoCategory>> = repo.categoriesFlow

    /** 首屏缓存版本号：首页「推荐」卡片晚到（缓存恢复后网络又刷新）时页面据此重取 */
    val homeCacheVersion: StateFlow<Int> = repo.homeCacheVersion

    /** 当前站源名；未加载成功时为「未配置」 */
    val siteName: StateFlow<String> = repo.currentSite
        .map { it?.site?.name?.takeIf { n -> n.isNotBlank() } ?: "未配置" }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "未配置")

    /**
     * 当前站源 key（用于站点选择对话框高亮）。
     * 初始值取设置里的站源 key（默认「豆瓣（内置）」），这样冷启动首帧就能按内置站源排 Tab，
     * 不会先闪一帧「该站源暂无内容」；站点加载完成后以实际加载到的 key 为准
     */
    val currentSiteKey: StateFlow<String> = repo.currentSite
        .map { it?.site?.key.orEmpty().ifEmpty { settings.siteKey.value } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), settings.siteKey.value)

    /**
     * 当前站源是否网盘类：只有网盘源才把目录卡渲染成单列行（driveStyle）。
     * 直播/短视这类源的目录卡（一直播的虎牙/斗鱼游戏频道）应该像爱刷一样用 4:3 宽卡
     */
    val driveSite: StateFlow<Boolean> = repo.currentSite
        .map { loaded ->
            val site = loaded?.site ?: return@map false
            val api = site.api.orEmpty()
            api.contains("Drive", ignoreCase = true) ||
                site.name.contains("云盘") || site.name.contains("网盘")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /**
     * 站点声明的卡片样式（fongmi Site.style，如 {"type":"rect","ratio":1.33}）：
     * fongmi 里站点样式优先于默认海报，一直播整站宽卡就是配置里带了这个字段
     */
    val siteStyle: StateFlow<VodStyle?> = repo.currentSite
        .map { it?.site?.cardStyle() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /**
     * 首页卡片直达播放页前的预缓存（对齐搜索页 handlePlayClick）：
     * 把卡片元数据 + 当前站点（含 jarSpec）塞进 Players.cachedVideo，
     * 播放页才能一进去就画出「预览小窗 + 详情骨架」，而不是先黑屏转圈
     * 等整站初始化 + 详情接口。详情（选集/播放地址）仍由播放页异步补齐。
     */
    fun cacheCardForPlayer(video: Video) {
        val loaded = repo.currentSite.value ?: return
        com.ican.tvplay.player.core.Players.cacheVideo(
            video = video.copy(
                // 站源名带上图标（siteShortName 不再剥离前缀 emoji）
                sourceName = com.ican.tvplay.ui.components.siteShortName(
                    loaded.site.name, loaded.site.key,
                ),
                // 音乐站源在点击瞬间就带上标记：播放页首帧直接进音乐播放器，不闪视频详情页
                isMusic = video.isMusic || loaded.site.looksLikeMusicSource(),
            ),
            siteKey = loaded.site.key,
            site = loaded.site,
            jarSpec = loaded.jarSpec,
        )
    }

    private val selectedCategoryId = MutableStateFlow<String?>(null)
    val selectedCategory: StateFlow<String?> = selectedCategoryId.asStateFlow()

    val sections: StateFlow<List<Pair<VideoCategory, List<Video>>>> =
        combine(selectedCategoryId, repo.categoriesFlow, repo.homeCacheVersion) { categoryId, _, _ -> categoryId }
            .flatMapLatest { categoryId -> repo.homeSectionsFlow(categoryId) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun selectCategory(id: String?) {
        selectedCategoryId.value = id
    }

    /** 配置中全部可切换站点 */
    suspend fun listSites() = repo.listSites()

    /** 切换站源：仓库层会保存选择并重新加载分类，sections 随 categoriesFlow 自动刷新。
     *  分类按需加载（不再全量预热）：返回 true = 新源分类已就绪；false = 该源加载失败（调用方负责淡入/提示） */
    suspend fun switchSite(siteKey: String): Boolean = repo.switchSite(siteKey)

    /** 站源空态下拉刷新重试：按当前站源重新加载一次（重拉配置 → spider → homeContent）。
     *  当前站源 key 为空（连配置都没读到）时整体重载配置 */
    suspend fun reloadCurrentSite(): Boolean {
        val key = currentSiteKey.value
        return if (key.isBlank()) repo.reload() else repo.switchSite(key)
    }

    /** 站源「参与搜索」开关（fongmi 同款；返回切换后是否开启；配置锁定的站点返回 false 且不变） */
    fun toggleSiteSearchable(site: TvBoxSite): Boolean = settings.toggleSiteSearchable(site)

    /** 站源「播放失败自动换源」开关 */
    fun toggleSiteChangeable(site: TvBoxSite): Boolean = settings.toggleSiteChangeable(site)

    /** 开关是否开启（弹窗图标着色用） */
    fun isSiteSearchable(site: TvBoxSite): Boolean = settings.isSiteSearchable(site)
    fun isSiteChangeable(site: TvBoxSite): Boolean = settings.isSiteChangeable(site)

    /** 开关版本号：弹窗 collect 后每次切换自动重组刷新图标 */
    val siteToggleVersion: StateFlow<Int> = settings.siteToggleVersion

    /**
     * 卡片逐个渐显开关：App 首次加载、切站源后的首次加载为 true；
     * 切换分类 Tab 后关闭。放在 ViewModel 里，页面被回收重建也不会误判为首次加载。
     */
    private val _animateCards = MutableStateFlow(true)
    val animateCards: StateFlow<Boolean> = _animateCards.asStateFlow()

    /** 切分类 Tab（pager 滚动）后关闭逐条渐显 */
    fun stopCardStagger() {
        _animateCards.value = false
    }

    // ===== 首页豆瓣三榜（剧集 / 电影 / 动漫）=====
    // 站源自身没有「热门榜」排序，榜单是豆瓣片单（见 DoubanChartSource）；
    // 拉不到就是空列表，界面上整块不渲染，绝不影响首页其余内容。
    private val _rankBoards = MutableStateFlow<List<com.ican.tvplay.data.remote.RankBoard>>(emptyList())
    val rankBoards: StateFlow<List<com.ican.tvplay.data.remote.RankBoard>> = _rankBoards.asStateFlow()

    /** 榜单是否正在请求：同一时刻只发一轮，避免切 Tab/下拉刷新连环触发 */
    private var rankLoading = false

    /**
     * 「首轮榜单请求还没结束」：冷启动为 true，第一轮请求收尾（无论成功失败）后置 false。
     * 首页据此在结果未到期间先画占位块（与 hero 的空海报同一思路），避免数据到达时
     * 整块插入把下方卡片顶下去；一旦失败就不再占位，恢复「拉不到就整块不渲染」。
     */
    private val _rankPending = MutableStateFlow(true)
    val rankPending: StateFlow<Boolean> = _rankPending.asStateFlow()

    /** 拉取榜单：[force] = true 时绕过数据源的 10 分钟缓存（下拉刷新用） */
    fun refreshRanks(force: Boolean = false) {
        if (rankLoading) return
        rankLoading = true
        viewModelScope.launch {
            try {
                com.ican.tvplay.data.remote.DoubanChartSource.fetch(force)?.let {
                    _rankBoards.value = it
                    persistDoubanHome()
                }
            } finally {
                rankLoading = false
                // 首轮结果已落定（成功则 _rankBoards 非空，失败则保持空）：占位到此收起
                _rankPending.value = false
            }
        }
    }

    // ===== 首页「推荐」内置内容（豆瓣片单，不依赖任何站源）=====
    // 与 hero / 榜单同一套豆瓣片区（见 DoubanFeedSource）：没配站源时首页也有内容可看。
    // 拉不到就是空列表，推荐页只留 hero 与榜单，其他分类不受影响。
    private val _doubanShelves = MutableStateFlow<List<HomeDoubanShelf>>(emptyList())
    val doubanShelves: StateFlow<List<HomeDoubanShelf>> = _doubanShelves.asStateFlow()

    /**
     * 片单的原始豆瓣快照（界面拿到的是转成 Video 的 [HomeDoubanShelf]）。
     * 只用于写磁盘缓存（见 [com.ican.tvplay.data.remote.DoubanHomeDisk]）：冷启动从盘里读回后
     * 也要把它放进来，否则下一次落盘会把片单写成空。
     */
    private var feedSnapshot: List<FeedShelf> = emptyList()

    /** 首轮片单请求是否还没收尾（与 [rankPending] 同义，占位/加载态用） */
    private val _feedPending = MutableStateFlow(true)
    val feedPending: StateFlow<Boolean> = _feedPending.asStateFlow()

    /** 片单是否正在请求：同一时刻只发一轮 */
    private var feedLoading = false

    /** 拉取首页内置片单：[force] = true 时绕过 10 分钟缓存（下拉刷新用） */
    fun refreshDoubanFeed(force: Boolean = false) {
        if (feedLoading) return
        feedLoading = true
        viewModelScope.launch {
            try {
                // 失败（null）时保留上一次的内容，避免一次弱网把整页刷空
                com.ican.tvplay.data.remote.DoubanFeedSource.fetch(force)?.let { shelves ->
                    val ordered = shelves.ordered()
                    feedSnapshot = ordered
                    _doubanShelves.value = ordered.map { shelf ->
                            HomeDoubanShelf(
                                key = shelf.key,
                                title = shelf.title,
                                videos = shelf.items.map { it.toVideo() },
                            )
                        }
                    persistDoubanHome()
                }
            } finally {
                feedLoading = false
                _feedPending.value = false
            }
        }
    }

    /** 三块（hero / 三榜 / 片单）任意一块刷新成功后，合并当前全量快照落盘 */
    private fun persistDoubanHome() {
        repo.schedulePersistDoubanHome(
            hero = _heroItems.value,
            ranks = _rankBoards.value,
            shelves = feedSnapshot,
        )
    }

    /** 按个性化设置里的片单顺序重排（未知 key 排最后） */
    private fun List<FeedShelf>.ordered(): List<FeedShelf> {
        val order = settings.doubanShelfOrder.value
        return sortedBy { shelf -> order.indexOf(shelf.key).let { if (it < 0) Int.MAX_VALUE else it } }
    }

    /** 豆瓣条目 → 首页卡片模型：只带展示字段，播放走「按片名搜索」 */
    private fun com.ican.tvplay.data.remote.FeedItem.toVideo(): Video = Video(
        id = "douban-$id",
        title = title,
        cover = poster,
        categoryId = HOME_REC_CATEGORY_ID,
        categoryName = "推荐",
        year = year,
        rating = if (score > 0.0) String.format(java.util.Locale.US, "%.1f", score) else "",
        region = "",
        description = "",
        tags = if (genre.isBlank()) emptyList() else listOf(genre),
        episodes = emptyList(),
    )

    // ===== 首页顶部 hero 轮播（剧集热榜前 3 + 最新电影前 2，横图从豆瓣补）=====
    // 与榜单同源同套路（见 DoubanHeroSource）：拉不到就是空列表，界面画空海报占位，位置不跳。
    private val _heroItems =
        MutableStateFlow<List<com.ican.tvplay.data.remote.HeroItem>>(emptyList())
    val heroItems: StateFlow<List<com.ican.tvplay.data.remote.HeroItem>> = _heroItems.asStateFlow()

    /** hero 是否正在请求：同一时刻只发一轮 */
    private var heroLoading = false

    /** 拉取 hero：[force] = true 时绕过列表的 10 分钟缓存（下拉刷新用） */
    fun refreshHero(force: Boolean = false) {
        if (heroLoading) return
        heroLoading = true
        viewModelScope.launch {
            try {
                // 失败（null）时保留上一次的内容，避免已经有图了还被一次弱网刷成空
                com.ican.tvplay.data.remote.DoubanHeroSource.fetch(force)?.let {
                    _heroItems.value = it
                    persistDoubanHome()
                }
            } finally {
                heroLoading = false
            }
        }
    }

    // ===== 分类首页数据缓存：只缓存真正访问过的分类，回切同一 Tab 直接命中，不再重复请求 =====
    // 必须声明在 init 之前：init 里的 collect 会同步 emit 一次，此时后面声明的字段还是 null
    private val categoryCache = mutableMapOf<String, List<Video>>()
    private val categoryCacheLock = Mutex()

    init {
        // ① 冷启动先读磁盘：hero / 三榜 / 五片单一打开就有内容（见 DoubanHomeDisk）。
        //    读完立刻上屏，占位块同步收起；网络请求随后在后台静默覆盖，不出现「空 → 有」的跳变。
        viewModelScope.launch {
            val disk = repo.loadDoubanHomeDisk() ?: return@launch
            if (disk.hero.isNotEmpty()) _heroItems.value = disk.hero
            if (disk.ranks.isNotEmpty()) {
                _rankBoards.value = disk.ranks
                // 有盘就不画榜单占位块，避免「占位 → 真实数据」闪一下
                _rankPending.value = false
            }
            if (disk.shelves.isNotEmpty()) {
                // 盘里存的是当时设置下的顺序，按当前个性化设置再排一次
                val ordered = disk.shelves.ordered()
                feedSnapshot = ordered
                _doubanShelves.value = ordered.map { shelf ->
                    HomeDoubanShelf(
                        key = shelf.key,
                        title = shelf.title,
                        videos = shelf.items.map { it.toVideo() },
                    )
                }
                _feedPending.value = false
            }
        }
        // ② 网络刷新（异步，不阻塞首帧）：回来后就地覆盖并落盘
        refreshRanks()
        refreshHero()
        refreshDoubanFeed()
        // 个性化页调整片单顺序：已有片单立即按新顺序重排（不重新请求）
        viewModelScope.launch {
            settings.doubanShelfOrder.collect { order ->
                val cur = _doubanShelves.value
                if (cur.size > 1) {
                    _doubanShelves.value = cur.sortedBy { shelf ->
                        order.indexOf(shelf.key).let { if (it < 0) Int.MAX_VALUE else it }
                    }
                }
            }
        }
        // 站源真正发生变化时：重新开启一次逐条渐显，并丢掉上一个站的已访问分类缓存
        viewModelScope.launch {
            var lastKey = ""
            repo.currentSite.collect { site ->
                val key = site?.site?.key.orEmpty()
                if (key != lastKey) {
                    lastKey = key
                    _animateCards.value = true
                    categoryCacheLock.withLock {
                        categoryCache.keys.removeAll { !it.startsWith("$key|") }
                    }
                }
            }
        }
        // 备份恢复 / 导入配置后整体重载：分类缓存全部作废（站 key 可能没变，但数据已换）
        viewModelScope.launch {
            repo.reloadSignal.collect { signal ->
                if (signal > 0) {
                    categoryCacheLock.withLock { categoryCache.clear() }
                }
            }
        }
    }

    private fun categoryCacheKey(categoryId: String) = "${currentSiteKey.value}|$categoryId"

    /** 已访问过的分类数据；未就绪返回 null（同步版本，组合阶段可用） */
    fun cachedCategoryVideosSync(categoryId: String): List<Video>? =
        categoryCache[categoryCacheKey(categoryId)]

    /** 写入分类全局缓存（普通分类页走 getCategoryVideosPage 时手动写入） */
    fun cacheCategoryVideos(categoryId: String, list: List<Video>) {
        if (list.isEmpty()) return
        categoryCache[categoryCacheKey(categoryId)] = list
    }

    /** 已访问过的分类数据；未就绪返回 null */
    suspend fun cachedCategoryVideos(categoryId: String): List<Video>? =
        categoryCacheLock.withLock { categoryCache[categoryCacheKey(categoryId)] }

    /**
     * 按分类 id 独立取该分类下视频（每页独立加载，不依赖 selectedCategory 选中态）。
     * [refresh] 为 true（下拉刷新）时跳过已访问缓存，真发一次 spider categoryContent（对齐 fongmi）。
     * [extend] 为分类筛选项（fongmi Filter.key → 选中值）：只有与站点默认（各维度 init）等价时
     * 才读写「已访问分类」缓存，其余条件直连站点，避免筛选结果和默认列表互相覆盖。
     */
    suspend fun getCategoryVideos(
        categoryId: String,
        refresh: Boolean = false,
        extend: Map<String, String> = emptyMap(),
    ): List<Video> {
        // 与站点默认等价的筛选（含 init 默认值）就是「默认列表」，可复用已访问缓存
        val isDefault = extend == repo.defaultExtend(categoryId)
        if (isDefault && !refresh) cachedCategoryVideos(categoryId)?.let { return it }
        val list = repo.getVideos(categoryId, refresh, extend)
        // 空结果不入缓存：冷启动 spider 未就绪时取到的空列表若被缓存，该分类会一直空白
        if (isDefault && list.isNotEmpty()) {
            categoryCacheLock.withLock { categoryCache[categoryCacheKey(categoryId)] = list }
        }
        return list
    }

    /**
     * 下拉刷新「推荐」tab：重拉一次 homeContent（fongmi TypeFragment.getHome → SiteApi.homeContent）。
     * 只更新推荐位缓存与卡片，不重建分类表。失败/空结果返回空列表，由页面决定是否保留旧卡片。
     */
    suspend fun refreshHomeContent(): List<Video> = repo.refreshHomeContent()

    /** 分类触底分页（page 从 1 开始，返回值带总页数）；[force] = 下拉刷新强制重取 */
    suspend fun getCategoryVideosPage(
        categoryId: String,
        page: Int,
        extend: Map<String, String>,
        force: Boolean = false,
    ): com.ican.tvplay.data.VideoPage {
        val result = repo.getVideosPage(categoryId, page, extend, force)
        // 第一页且站点默认筛选：写入已访问分类缓存 —— 切走 tab 再切回来直接铺卡片不转圈
        if (page == 1 && result.videos.isNotEmpty() && extend == repo.defaultExtend(categoryId)) {
            cacheCategoryVideos(categoryId, result.videos)
        }
        return result
    }

    /** 网盘目录触底分页（fongmi FolderFragment → TypeFragment 同款分页） */
    suspend fun getFolderVideosPage(
        folderId: String,
        page: Int,
    ): com.ican.tvplay.data.VideoPage = repo.getFolderVideosPage(folderId, page)

    /** 网盘目录钻取：按文件夹 id 取子目录内容（fongmi openFolder 同款） */
    suspend fun getFolderVideos(folderId: String): List<Video> = repo.getFolderVideos(folderId)

    /**
     * 执行当前站点 action 卡片的 jar 操作（网盘配置等），完成后回调 msg（空串不提示）。
     */
    fun executeDriveAction(action: String, onDone: (String) -> Unit) {
        viewModelScope.launch {
            val msg = runCatching { repo.executeSiteAction(action) }.getOrDefault("")
            onDone(msg)
        }
    }
}

/** 搜索：关键词防抖 + 历史记录 + 推荐词 */
@OptIn(ExperimentalCoroutinesApi::class, kotlinx.coroutines.FlowPreview::class)
class SearchViewModel(container: AppContainer) : ViewModel() {
    private val repo = container.videoRepository
    private val settings = container.settingsRepository

    private val query = MutableStateFlow("")
    val queryText: StateFlow<String> = query.asStateFlow()

    val results: StateFlow<List<Video>> = query
        .debounce(250)
        .mapLatest { q ->
            if (q.isBlank()) emptyList()
            else {
                settings.addSearchHistory(q)
                repo.search(q)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /**
     * 搜索建议：输入关键词时实时返回匹配的关联词列表（爱奇艺搜索建议接口，与 fongmi 一致）。
     * 空查询时返回空列表，由 UI 回退显示热搜推荐词。
     */
    val suggestions: StateFlow<List<String>> = query
        .debounce(250)
        .mapLatest { q ->
            if (q.isBlank()) emptyList()
            else SuggestWordSource.fetch(q)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val history: StateFlow<List<String>> = settings.searchHistory

    /**
     * 热门推荐词（空查询时显示）：本地缓存优先立即展示（fongmi Setting.getHot 同款）；
     * 网络榜单由应用启动时的 [AppViewModel] 静默刷新并回写缓存，搜索页进入时不再发请求。
     * 无缓存时用固定兜底词，避免首屏空白。
     */
    val hotWords: Flow<List<String>> = settings.hotWordsJson.map { cached ->
        com.ican.tvplay.data.remote.HotWordSource.parse(cached).ifEmpty { DEFAULT_HOT_WORDS }
    }

    fun onQueryChange(value: String) {
        query.value = value
    }

    /** 记录一条搜索历史（搜索首页提交 / 结果页改词搜索都会调用） */
    fun addHistory(keyword: String) {
        val q = keyword.trim()
        if (q.isNotEmpty()) settings.addSearchHistory(q)
    }

    fun clearHistory() {
        settings.clearSearchHistory()
    }

    fun removeHistory(keyword: String) {
        settings.removeSearchHistory(keyword)
    }
}

/** 收藏 / 播放历史列表 */
class CollectionViewModel(container: AppContainer) : ViewModel() {
    private val favoriteDao = container.favoriteDao
    private val historyDao = container.historyDao
    private val deviceDao = container.deviceDao
    private val settings = container.settingsRepository
    private val spiderManager = container.spiderManager
    private val repo = container.videoRepository

    // 收藏列表读本地数据库：采用 Eagerly，首页启动时即可把数据备好（进收藏页不用等首帧查询）
    val favorites = favoriteDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val histories = historyDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** 已发现的局域网同步设备（fongmi Device.getAll） */
    val devices = deviceDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** 收藏同步模式：0=双向 1=上传 2=下载（fongmi Setting.sync_mode） */
    val syncMode: StateFlow<Int> = settings.syncMode

    /** 合并收藏与历史开关（记录页用它决定进页是否做错峰渐显） */
    val mergeRecords: StateFlow<Boolean> = settings.mergeRecords

    /** 分段按钮直接指定模式：0=双向 1=上传 2=下载 */
    fun setSyncMode(mode: Int) {
        settings.setSyncMode(mode)
    }

    /** 清空设备表并重新扫描局域网（fongmi SyncDialog.onRefresh）；挂起函数，完成后 UI 收尾 */
    suspend fun rescanDevices(context: android.content.Context) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            deviceDao.clear()
            com.ican.tvplay.data.FavoriteSync.scan(context)
        }
    }

    /** 网格布局大小（小/中/大）：收藏/历史页列数跟随「设置-首页布局大小」，与首页同一规则 */
    val homeLayoutSize: StateFlow<com.ican.tvplay.data.HomeLayoutSize> = settings.homeLayoutSize

    /** 普通卡片列数覆盖（横屏 / 竖屏；null = 默认自适应）—— 收藏页与首页共用同一份设置 */
    val posterColumnsLandscape: StateFlow<Int?> = settings.posterColumnsLandscape
    val posterColumnsPortrait: StateFlow<Int?> = settings.posterColumnsPortrait

    /** 收藏点击播放的准备结果：带选集的完整视频 + 所在站点信息（播放页延迟解析需要） */
    data class PreparedFavoritePlay(
        val video: Video,
        val siteKey: String,
        val site: TvBoxSite?,
        val jarSpec: String,
        val firstFlag: String,
    )

    /**
     * 收藏/历史点击播放（fongmi 详情页异步加载语义 + 搜索页同款「先进骨架再补详情」）：
     * 只做站点定位（配置已全局缓存，毫秒级），把元数据空壳视频直接交给播放页；
     * 完整详情（选集/线路）由 PlayerScreen 的 needAsyncDetail 分支在页内异步补拉，
     * 慢站源（如玩偶哥哥网盘类 spider）也能秒进播放页并看到骨架。
     * 站源已失效返回 null。
     */
    private suspend fun preparePlayShell(
        videoId: String,
        title: String,
        cover: String,
        categoryName: String,
        sourceKey: String,
        sourceName: String,
        recordConfigUrl: String,
        lineFlag: String = "",
    ): PreparedFavoritePlay? =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            // 站点定位：记录带着自己的接口配置链接时，先把配置切到那一份再取站点；
            // 老记录（链接为空）走当前配置 + 配置历史探测。站源已失效返回 null。
            val located = repo.resolveSiteForPlayback(sourceKey, recordConfigUrl)
                ?: return@withContext null
            val site = located.first
            val jarSpec = located.second
            // 元数据空壳：playSources/episodes 为空，触发播放页 needAsyncDetail 补详情
            val video = Video(
                id = videoId,
                title = title,
                cover = cover,
                categoryId = "",
                categoryName = categoryName,
                year = 0,
                rating = "",
                region = "",
                description = "",
                tags = emptyList(),
                episodes = emptyList(),
                playFrom = "",
                playSources = emptyList(),
                sourceName = sourceName,
                isMusic = site.looksLikeMusicSource(),
            )
            PreparedFavoritePlay(video, site.key, site, jarSpec, firstFlag = lineFlag)
        }

    /** 点击收藏卡片：元数据先进播放页，详情页内补拉。
     *  若该视频有历史记录，复用其上次所选线路（lineFlag）。 */
    suspend fun prepareFavoritePlay(entity: FavoriteEntity): PreparedFavoritePlay? {
        // 收藏本身不存线路：查历史表取上次播放所选线路，无则留空兜底首条
        val rememberedFlag = runCatching {
            historyDao.observeOne(entity.videoId).first()?.lineFlag.orEmpty()
        }.getOrDefault("")
        return preparePlayShell(
            entity.videoId, entity.title, entity.cover, entity.categoryName,
            entity.sourceKey, entity.sourceName, entity.configUrl, rememberedFlag,
        )
    }

    /** 点击历史卡片：元数据先进播放页，详情页内补拉（续播进度播放页读历史表）。
     *  恢复历史记录中保存的线路；记录属于别的接口配置时先切回那份配置。 */
    suspend fun prepareHistoryPlay(entity: HistoryEntity): PreparedFavoritePlay? =
        preparePlayShell(
            entity.videoId, entity.title, entity.cover, entity.categoryName,
            entity.sourceKey, entity.sourceName, entity.configUrl, entity.lineFlag,
        )

    fun removeFavorite(videoId: String) {
        viewModelScope.launch { favoriteDao.delete(videoId) }
    }

    // 收藏封面自愈：收藏页下拉刷新手动触发一轮
    private val coverRepair = FavoriteCoverRepair(
        favoriteDao, settings, spiderManager,
    )

    /**
     * 下拉刷新触发一轮封面修复（后台执行，整轮 90s 预算内逐条探测假图封面并换新地址）；
     * 每修复一条写库，Room Flow 自动推送刷新卡片海报，无需等待整轮结束。
     * [onDone] 在主线程回调修复条数（0 = 无失效封面或没修到）。
     */
    fun repairCoversAsync(onDone: (Int) -> Unit = {}) {
        viewModelScope.launch {
            val changed = runCatching { coverRepair.repair() }.getOrDefault(0)
            onDone(changed)
        }
    }

    fun removeHistory(videoId: String) {
        viewModelScope.launch { historyDao.delete(videoId) }
    }

    fun clearHistory() {
        viewModelScope.launch { historyDao.clear() }
    }

    fun clearFavorites() {
        viewModelScope.launch { favoriteDao.clear() }
    }
}

/** 追番更新：收藏剧集的集数变化检测结果 + 启动弹窗 */
class UpdatesViewModel(container: AppContainer) : ViewModel() {
    private val favoriteDao = container.favoriteDao
    private val historyDao = container.historyDao
    private val checker = container.favoriteUpdateChecker
    private val settings = container.settingsRepository
    private val repo = container.videoRepository

    /** 手动「重新检查」进行中 */
    private val _checking = MutableStateFlow(false)
    val checking: StateFlow<Boolean> = _checking.asStateFlow()

    /** 全部有更新待看的收藏（「攒着未看」唯一数据源：今日/往日更新已合并为一个板块） */
    val allUpdates: StateFlow<List<com.ican.tvplay.data.FavoriteUpdateItem>> =
        combine(favoriteDao.observeAll(), historyDao.observeAll()) { favorites, histories ->
            com.ican.tvplay.data.FavoriteUpdates.compute(favorites, histories)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** 全部收藏（配置每周更新日使用） */
    val scheduleFavorites: StateFlow<List<com.ican.tvplay.data.local.FavoriteEntity>> =
        favoriteDao.observeAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** 设置某部收藏的每周更新日（0=不配置，1..7=周一..周日） */
    suspend fun setUpdateWeekday(videoId: String, weekday: Int) {
        favoriteDao.setUpdateWeekday(videoId, weekday)
    }

    /** 点击更新条目跳播放页所需：元数据空壳 + 站源（完整选集由播放页异步补拉） */
    data class PreparedUpdatePlay(
        val video: Video,
        val siteKey: String,
        val site: TvBoxSite?,
        val jarSpec: String,
        val flag: String,
    )

    suspend fun preparePlay(item: com.ican.tvplay.data.FavoriteUpdateItem): PreparedUpdatePlay? =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val favorite = item.favorite
            // 与历史/收藏同一套站点定位：优先内存站点，不因配置下载阻塞点击
            val located = repo.resolveSiteForPlayback(favorite.sourceKey) ?: return@withContext null
            val site = located.first
            val jarSpec = located.second
            val video = Video(
                id = favorite.videoId,
                title = favorite.title,
                cover = favorite.cover,
                categoryId = "",
                categoryName = favorite.categoryName,
                year = 0,
                rating = "",
                region = "",
                description = "",
                tags = emptyList(),
                episodes = emptyList(),
                playFrom = "",
                playSources = emptyList(),
                sourceName = favorite.sourceName,
            )
            PreparedUpdatePlay(
                video = video,
                siteKey = site.key,
                site = site,
                jarSpec = jarSpec,
                flag = item.history?.lineFlag.orEmpty(),
            )
        }

    /** 手动检测进度（已处理, 总数）；未在检测时为 (0,0) */
    private val _checkProgress = MutableStateFlow(0 to 0)
    val checkProgress: StateFlow<Pair<Int, Int>> = _checkProgress.asStateFlow()

    /** 手动重新检查（忽略频率节流） */
    fun manualCheck() {
        if (_checking.value) return
        viewModelScope.launch {
            _checking.value = true
            _checkProgress.value = 0 to 0
            runCatching {
                checker.check(force = true, onProgress = { done, total ->
                    _checkProgress.value = done to total
                })
            }
            _checkProgress.value = 0 to 0
            _checking.value = false
        }
    }

    /** 标记单部已读：已看基线推到当前总集数 */
    fun markRead(videoId: String) {
        viewModelScope.launch { favoriteDao.acknowledge(videoId) }
    }

    /** 全部标记已读 */
    fun markAllRead() {
        viewModelScope.launch { favoriteDao.acknowledgeAll() }
    }

    /** 后台检测完成后刷新的启动弹窗内容（供已打开的弹窗实时更新） */
    private val _startupPopupItems =
        MutableStateFlow<List<com.ican.tvplay.data.FavoriteUpdateItem>>(emptyList())
    val startupPopupItems: StateFlow<List<com.ican.tvplay.data.FavoriteUpdateItem>> =
        _startupPopupItems.asStateFlow()

    /**
     * 启动提醒：按用户为收藏配置的「每周更新时间」筛出今天会更新的剧，
     * 与站源集数检测无关；追番更新检测照常后台跑，只用于追番更新页。
     * 更新弹窗频率：0 关闭 / 1 每天一次 / 2 每次启动；空列表 = 不弹面板。
     */
    suspend fun startupTodayUpdates(): List<com.ican.tvplay.data.FavoriteUpdateItem> {
        val today = com.ican.tvplay.data.FavoriteUpdates.todayKey()
        // 本次启动是否允许弹窗：关闭不弹；每天 = 当天还没弹过；每次启动 = 都弹
        val popupMode = settings.favoriteUpdatePopupMode.value
        val allowPopup = popupMode != SettingsRepository.POPUP_OFF &&
            (popupMode == SettingsRepository.POPUP_EACH_LAUNCH ||
                settings.favoriteUpdatePopupDate() != today)
        if (settings.favoriteUpdatePeriod.value != SettingsRepository.PERIOD_OFF) {
            viewModelScope.launch {
                // 冷启动延迟 60s 再跑追番更新检测：让出启动后的网络给首页与用户首次详情；
                // 到时若仍在播放页（播放会话存活），每 15s 复查，退出播放后再跑，不与播放抢带宽
                kotlinx.coroutines.delay(60_000)
                while (com.ican.tvplay.player.core.Players.hasActivePlayback) {
                    kotlinx.coroutines.delay(15_000)
                }
                runCatching { checker.check(force = false) }
            }
        }
        val items = if (allowPopup) computeTodayScheduleItems() else emptyList()
        _startupPopupItems.value = items
        return items
    }

    /** 今天（周 X）会更新的收藏：只看用户配置的 updateWeekday，不比较集数 */
    private suspend fun computeTodayScheduleItems(): List<com.ican.tvplay.data.FavoriteUpdateItem> {
        val weekday = com.ican.tvplay.data.FavoriteUpdates.todayWeekday()
        if (weekday == 0) return emptyList()
        val favorites = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            favoriteDao.getAll()
        }.filter { it.updateWeekday == weekday }
        if (favorites.isEmpty()) return emptyList()
        val histories = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            historyDao.observeAll().first()
        }
        val byId = histories.associateBy { it.videoId }
        return favorites.map { favorite ->
            val history = byId[favorite.videoId]
            val total = favorite.episodeCount
            val resume = history?.episodeIndex?.coerceIn(0, (total - 1).coerceAtLeast(0)) ?: 0
            com.ican.tvplay.data.FavoriteUpdateItem(
                favorite = favorite,
                history = history,
                totalEpisodes = total,
                resumeIndex = resume,
                updatedToday = true,
            )
        }.sortedBy { it.favorite.title }
    }

    /** 启动弹窗标题：跟随今天是周几，如「周五的更新」 */
    fun updatePopupTitle(): String =
        com.ican.tvplay.data.FavoriteUpdates.weekdayTitle(
            com.ican.tvplay.data.FavoriteUpdates.todayWeekday(),
        )

    /** 记录今天已弹过面板（每天只弹一次） */
    fun markPopupShown() {
        settings.setFavoriteUpdatePopupDate(com.ican.tvplay.data.FavoriteUpdates.todayKey())
    }
}

/** 设置 */
class SettingsViewModel(container: AppContainer) : ViewModel() {
    private val settings = container.settingsRepository
    private val videoRepository = container.videoRepository

    init {
        // 站点/分类加载已由 TvPlayApplication 在 IO 线程发起（appScope.launch { ensureLoaded() }）。
        // 这里不要再调一次：viewModelScope 是 Main.immediate，ensureLoaded 的
        // tryRestoreConfigCache/loadDiskCacheIntoMemory 会在主线程读 config_cache.json 与
        // home_cache.json 并反序列化，冷启动直接卡首帧；且重复调用本身也没有意义。
        // 冷启动单独预热玩偶哥哥 spider：首次详情易超 15s 超时，提前初始化后首次点击即可进
        viewModelScope.launch { videoRepository.prewarmWoggSpider() }
    }

    val themeMode: StateFlow<ThemeMode> = settings.themeMode
    val themeColor: StateFlow<Int> = settings.themeColor
    val homeLayoutSize: StateFlow<com.ican.tvplay.data.HomeLayoutSize> = settings.homeLayoutSize
    /** 豆瓣片单顺序（首页五块片单 + 「豆瓣（内置）」站源顶部 Tab 共用） */
    val doubanShelfOrder: StateFlow<List<String>> = settings.doubanShelfOrder
    /** 首页普通卡列数覆盖（横屏 / 竖屏；null = 默认自适应） */
    val posterColumnsLandscape: StateFlow<Int?> = settings.posterColumnsLandscape
    val posterColumnsPortrait: StateFlow<Int?> = settings.posterColumnsPortrait
    /** 首页宽卡列数覆盖（横屏 / 竖屏；null = 默认） */
    val wideColumnsLandscape: StateFlow<Int?> = settings.wideColumnsLandscape
    val wideColumnsPortrait: StateFlow<Int?> = settings.wideColumnsPortrait
    val playerBackgroundPlay: StateFlow<Int> = settings.playerBackgroundPlay
    /** 视频渲染方式（SettingsRepository.RENDER_TEXTURE / RENDER_SURFACE） */
    val playerRender: StateFlow<String> = settings.playerRender
    val playerAacFirst: StateFlow<Boolean> = settings.playerAacFirst
    val playerTunnel: StateFlow<Boolean> = settings.playerTunnel
    // 预加载 / 缓存（仿 fongmi PreloadSetting）
    val playerPreload: StateFlow<Boolean> = settings.playerPreload
    val playerPreloadNext: StateFlow<Boolean> = settings.playerPreloadNext
    val playerDecoderPrewarm: StateFlow<Boolean> = settings.playerDecoderPrewarm
    val playerCacheMb: StateFlow<Int> = settings.playerCacheMb
    /** 预载时间 20–120 秒（仿 fongmi PreloadSetting.getTimeSeconds） */
    val playerPreloadSeconds: StateFlow<Int> = settings.playerPreloadSeconds
    /** 当前播放内核（EXO / MPV；空 = EXO），设置页据此决定预载项是否显示 */
    val playerEngine: StateFlow<String> = settings.playerEngine
    /** 缓冲时间档位 1–10（仿 fongmi PlayerSetting.getBuffer），设置页滑条用 */
    val playerBuffer: StateFlow<Int> = settings.playerBuffer
    val configUrl: StateFlow<String> = settings.configUrl
    /** 接口配置历史：最近成功加载过的链接，最新置顶（最多 10 条） */
    val configUrlHistory: StateFlow<List<String>> = settings.configUrlHistory
    val favoriteUpdatePeriod: StateFlow<Int> = settings.favoriteUpdatePeriod
    val favoriteUpdatePopupMode: StateFlow<Int> = settings.favoriteUpdatePopupMode
    /** 「历史按钮移到底栏」（底栏入口自定义） */
    val bottomBarHistory: StateFlow<Boolean> = settings.bottomBarHistory
    /** 「合并收藏与历史」：底栏只留一个「我的」入口（与上一项互斥） */
    val mergeRecords: StateFlow<Boolean> = settings.mergeRecords
    /** 个性化：底栏样式（默认悬浮胶囊 / 普通样式） */
    val bottomBarStyle: StateFlow<BottomBarStyle> = settings.bottomBarStyle
    /** 个性化：底栏模糊 */
    val blurEnabled: StateFlow<Boolean> = settings.blurEnabled
    /** 个性化：顶栏毛玻璃 */
    val topBarBlurEnabled: StateFlow<Boolean> = settings.topBarBlurEnabled
    /** 个性化：底栏液态玻璃 */
    val glassEnabled: StateFlow<Boolean> = settings.glassEnabled
    /** 个性化：COUI 弹窗/按钮材质绘制（模糊、发光边缘、触摸聚光） */
    val couiMaterialEffectsEnabled: StateFlow<Boolean> = settings.couiMaterialEffectsEnabled
    /** 检查更新开关（默认开，关掉后不请求更新信息） */
    val checkUpdateEnabled: StateFlow<Boolean> = settings.checkUpdateEnabled

    /** 当前站源名；未加载成功时为「未配置」 */
    val siteName: StateFlow<String> = videoRepository.currentSite
        .map { it?.site?.name?.takeIf { n -> n.isNotBlank() } ?: "未配置" }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "未配置")

    /** 当前站源 key（用于站点选择对话框高亮） */
    val currentSiteKey: StateFlow<String> = videoRepository.currentSite
        .map { it?.site?.key.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    fun setThemeMode(mode: ThemeMode) = settings.setThemeMode(mode)
    fun setThemeColor(color: Int) = settings.setThemeColor(color)
    fun setHomeLayoutSize(size: com.ican.tvplay.data.HomeLayoutSize) =
        settings.setHomeLayoutSize(size)
    fun setPosterColumnsLandscape(columns: Int?) = settings.setPosterColumnsLandscape(columns)
    fun setPosterColumnsPortrait(columns: Int?) = settings.setPosterColumnsPortrait(columns)
    fun setWideColumnsLandscape(columns: Int?) = settings.setWideColumnsLandscape(columns)
    fun setWideColumnsPortrait(columns: Int?) = settings.setWideColumnsPortrait(columns)

    fun setPlayerBackgroundPlay(mode: Int) = settings.setPlayerBackgroundPlay(mode)

    fun setPlayerRender(render: String) = settings.setPlayerRender(render)
    fun setPlayerAacFirst(enabled: Boolean) = settings.setPlayerAacFirst(enabled)
    fun setPlayerTunnel(enabled: Boolean) = settings.setPlayerTunnel(enabled)
    fun setPlayerPreload(enabled: Boolean) = settings.setPlayerPreload(enabled)
    fun setPlayerPreloadNext(enabled: Boolean) = settings.setPlayerPreloadNext(enabled)
    fun setPlayerPreloadSeconds(seconds: Int) = settings.setPlayerPreloadSeconds(seconds)
    fun setPlayerDecoderPrewarm(enabled: Boolean) = settings.setPlayerDecoderPrewarm(enabled)
    fun setPlayerCacheMb(mb: Int) = settings.setPlayerCacheMb(mb)
    fun setPlayerBuffer(tier: Int) = settings.setPlayerBuffer(tier)
    fun setFavoriteUpdatePeriod(period: Int) = settings.setFavoriteUpdatePeriod(period)
    fun setFavoriteUpdatePopupMode(mode: Int) = settings.setFavoriteUpdatePopupMode(mode)
    fun setBottomBarHistory(enabled: Boolean) = settings.setBottomBarHistory(enabled)
    fun setMergeRecords(enabled: Boolean) = settings.setMergeRecords(enabled)
    fun setBottomBarStyle(style: BottomBarStyle) = settings.setBottomBarStyle(style)
    fun setBlurEnabled(enabled: Boolean) = settings.setBlurEnabled(enabled)
    fun setTopBarBlurEnabled(enabled: Boolean) = settings.setTopBarBlurEnabled(enabled)
    fun setGlassEnabled(enabled: Boolean) = settings.setGlassEnabled(enabled)
    fun setCouiMaterialEffectsEnabled(enabled: Boolean) =
        settings.setCouiMaterialEffectsEnabled(enabled)
    fun setCheckUpdateEnabled(enabled: Boolean) = settings.setCheckUpdateEnabled(enabled)
    fun setDoubanShelfOrder(order: List<String>) = settings.setDoubanShelfOrder(order)

    /**
     * 保存配置 URL 后立即加载（对标 fongmi：确认即加载，不再只提示「已保存」）。
     * 返回是否加载成功；失败时仓库层已回滚到原链接与原站点数据，界面只需提示错误。
     */
    suspend fun setConfigUrl(url: String): Boolean {
        val ok = videoRepository.switchConfigUrl(url)
        if (!ok) return false
        // 只有加载成功的链接才进历史；失败的不记，避免坏链接堆在列表里
        settings.addConfigUrlHistory(url)
        viewModelScope.launch { videoRepository.prewarmJars() }
        return true
    }

    /** 配置中全部可切换站点 */
    suspend fun listSites() = videoRepository.listSites()

    /** 删除一条接口配置历史 */
    fun removeConfigUrlHistory(url: String) = settings.removeConfigUrlHistory(url)

    /** 站源「参与搜索」开关（fongmi 同款；返回切换后是否开启；配置锁定的站点返回 false 且不变） */
    fun toggleSiteSearchable(site: TvBoxSite): Boolean = settings.toggleSiteSearchable(site)

    /** 站源「播放失败自动换源」开关 */
    fun toggleSiteChangeable(site: TvBoxSite): Boolean = settings.toggleSiteChangeable(site)

    /** 开关是否开启（弹窗图标着色用） */
    fun isSiteSearchable(site: TvBoxSite): Boolean = settings.isSiteSearchable(site)
    fun isSiteChangeable(site: TvBoxSite): Boolean = settings.isSiteChangeable(site)

    /** 开关版本号：弹窗 collect 后每次切换自动重组刷新图标 */
    val siteToggleVersion: StateFlow<Int> = settings.siteToggleVersion

    /** 切换站源：仓库层会保存选择并重新加载分类；分类视频按需加载，不再全量预热 */
    fun switchSite(siteKey: String) {
        viewModelScope.launch { videoRepository.switchSite(siteKey) }
    }

    /**
     * 恢复备份成功后免重启生效（fongmi SettingFragment 恢复成功后 initConfig() 同款）：
     * 重读全部 SharedPreferences 设置到 StateFlow，并重载接口配置/站点/分类，预热首页与 jar。
     * 收藏/历史由 Room Flow 自动刷新。
     */
    fun applyRestoredBackup() {
        settings.reloadFromPrefs()
        viewModelScope.launch {
            videoRepository.reload()
            launch { videoRepository.prewarmJars() }
        }
    }
}
