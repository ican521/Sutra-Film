# Sutra-Film 项目记忆

## Hard Constraints（不可回退的设计决定）

- **首页「继续观看」横图优先级：退出播放截帧 → 豆瓣横图 → 历史原封面**（2027-01-01 主人确认）
  - 退出播放页时抓当前画面：由 `PlayerActivity.finish()` 的 `beforeFinish` 钩子统一触发（系统返回手势/顶部返回/画中画关闭全覆盖，抓帧落盘后再真正 finish，最多等 500ms），抓帧后再暂停；TextureView 用 `.bitmap`，默认 SurfaceView 用 `PixelCopy`，按片源内容比例裁切并过滤纯黑/MTK 深蓝空帧，落盘到 App 私有目录 `filesDir/continue_frames/<videoId SHA-256>.jpg`（`util/ContinueFrameStore.kt`），不改历史表 `cover` 字段，避免本机路径进备份/跨设备同步。
  - 纯音频/音乐不截；抓帧或落盘失败不挡退出，仍回退豆瓣横图或历史原封面；截帧优先于豆瓣（同名动画/真人版不会串图）。
  - `HomeContinueSection` 按「本地截帧 → `DoubanHeroSource.backdropForTitle(title, categoryName)` → `history.cover`」加载；`PosterImages.posterModel` 需支持 `file://` 本地文件，不能把本机路径当网络 URL 去解析 `@Referer` 后缀。

- **首页榜单布局：手机与平板竖屏用单榜 Tab 卡片，平板横屏才用三栏并排**（2027-01-01 主人确认）
  - `HomeRankSection` 的 `phoneLayout = 最小边 < 600dp || 高度 > 宽度`：平板竖屏直接复用手机版 `PhoneRankCard` / `PhoneRankPlaceholder`（顶部胶囊 Tab 切换 + 5 行单列列表），避免三栏并排在竖屏宽度下挤压片名、截断不一致。
  - 仅平板横屏 / 宽屏走 `TabletRankColumns`（`heroShowsSideBoard` 时两栏，否则三栏），手机端与平板横屏原样不动。

- **UI 过渡取舍：大图海报必须覆盖过渡，文字类可直接无动画切换**（2026-12-25 主人确定）
  - 大图海报（如音乐页切歌封面、同类大图）直接无动画切换会闪一下、过渡不自然 → 必须「旧图留在下层不动，新图加载完成后 200ms 渐显覆盖，盖满再撤旧图」。
  - 文字类（标题/副标题/歌词/空占位）直接替换、无动画，不会显得不自然；歌词禁止新旧两层叠加（文字会重影）。
  - 已落地：`player/music/MusicPlayerScreen.kt` 切歌过渡（海报 `MusicCover` 双层 `prevArtworkModel` + `incomingAlpha`；副标题/歌词/空占位 `snapTo(1f)` 无动画）。

- **投屏（DLNA）严格照风米实现：jupnp + 脱糖，不换自研 SSDP**
  （主人 2026-12-15 明确选「严格按照蜂米的来」，别再改成手写 SSDP/SOAP）
  - 依赖：`org.jupnp:org.jupnp / org.jupnp.android / org.jupnp.support` **3.0.6**（与蜂米同版本），
    并开启 `isCoreLibraryDesugaringEnabled = true` + `desugar_jdk_libs_nio 2.1.5`（蜂米同样开）。
    这条是**全项目构建配置改动**，删依赖前先想清楚 jupnp 在 minSdk 24 下的 Java 8 API 依赖。
  - 代码全部在 `player/cast/`：
    `CastVideo`（片名/地址/进度/请求头，`resolved()` 把 127.0.0.1 换成本机局域网 IP）、
    `CastDevice`、`CastUpnpService`（= 蜂米 DLNACastService）、`CastUpnpConfiguration`
    （= DLNAServiceConfiguration，只广播 AVTransport）、`OkHttpUpnpStreamClient`、
    `SocketUpnpStreamServer`、`DlnaCastManager`（= DLNACastManager，设备发现）、
    `DlnaCast`（= DLNACast，SetAVTransportURI → Play → Seek）、`CastManager`（界面门面）、
    `CastSheet`（= CastDialog/DeviceDialog 的 Compose 版弹窗）。
  - 入口两处，图标是蜂米 `ic_control_cast`（已内置 `AppIcons.Cast`）：
    ① 预览小窗控制层顶栏右端（`PreviewPlayerArea`，竖屏/横屏小窗共用）；
    ② 全屏控制栏顶栏 **info 左侧**（蜂米 `view_control_vod.xml` 的 cast→info 顺序）。
    `onCast == null` 时两颗按钮都不出现（未起播/磁力源/解析失败不给入口）。
  - 投放成功的行为照蜂米 `onCasted`：关弹窗 → 本机 `Players.pause()` → toast「已投屏到 XX」。
  - 权限：`ACCESS_WIFI_STATE`、`CHANGE_WIFI_MULTICAST_STATE`，另加 `ACCESS_LOCAL_NETWORK`
    （SDK 37 起访问局域网要运行时授权，`CastSheet` 里按蜂米 `requestLocalNetwork` 的门禁申请）。
  - release 混淆必须整包 keep `org.jupnp.**`（见 `proguard-rules.pro`）。
  - 已知未覆盖：本地文件地址投不出去（本项目 `LocalProxyServer` 没有 `/file` 路由，
    蜂米那边靠 `Server.get()` 的 file 路由兜底）；局域网里只有本 App 的「App 设备互投」也没抄，
    只做 DLNA 渲染器（电视/盒子）。

- **首页榜单卡片/动漫侧栏的底色 = 设置页卡片色 `surfaceContainer`，并且不描边**（2026-12-15 主人指定）
  - 三块一起改：手机榜卡（`PhoneRankCard`）、平板三栏方框（`TabletRankColumns`）、轮播右侧动漫榜
    （`HomeHeroCarousel` 的 `HeroSideBoard`）。统一 `MiuixTheme.colorScheme.surfaceContainer`
    —— 就是 miuix `Card`/设置页每行的底色，**浅色白 `#FFFFFF`、深色 `#242424`**；
    **不是 `secondaryVariant`**（那是 `#F0F0F0`/`#434343`，铺在 `#F7F7F7` 页底上会变成一块灰，踩过一次）。
  - 原来那圈 `onSurface 8%` 的 1px 描边全部去掉，只留 16dp 圆角；卡内分隔线仍用 `onSurface 8%`，
    名次金银铜、海报占位色、评分色不动。手机榜的选中胶囊是 `surfaceContainerHigh`，压在白底上才分得清。

- **任何重建分类表的路径都必须带上筛选维度 `filters`**（2026-12-15 踩过）
  - 筛选只从 `homeContent` 根级 `filters` 来（`VideoRepository.parseFilters`），
    分类必须用 `toCategory(filterMap[typeId])` 构造。冷启动（`refreshFromNetwork`）和切站
    （`switchSite`）两条路径**都要**这么写：切站那条之前漏了，一换站分类就全变无筛选版本，
    `HomeScreen` 的 `canFilter = currentCategory?.filters?.isNotEmpty()` 于是把「更多 → 筛选」置灰，
    而且这份坏分类还会被 `persistConfigCache` 写进 `config_cache.json`。
  - HTTP 采集站（type 0/1/4）那条分支目前根本不解析筛选（`VodListResult` 没有 `filters` 字段），
    要支持得先给该 DTO 加字段再解析根级 `filters`，别以为「改一处就够了」。

- **筛选弹窗（`FilterSheetDialog`）的 chip 行左右通栏**（2026-12-15 主人指定）
  - 内容列不再整体缩进，只留 `padding(bottom = dialogContentMargin)`；chip 行的左右留白要放在
    `horizontalScroll(...)` **之后**用 `padding(horizontal = dialogContentMargin)` —— 留白属于滚动内容，
    chip 才能滑到弹窗最左/最右边缘。
  - 维度标题（「类型」「地区」等）保留 `dialogContentMargin` 缩进，与弹窗正文对齐；标题本身不贴边。

- **更新弹窗的「更新内容」必须完整显示，不做字数与条数截断**（2026-12-15 主人指定）
  - 数据层 `AppUpdateChecker.parseNotes` 不再有 `MAX_NOTE_CHARS` 截断与 `MAX_NOTES` 的 `take(8)`：
    Release 里写多长、多少条都原样保留（别再加回来）。
  - 显示层 `MiuixUpdateDialog` 的清单区限高**不写死固定 dp**，按 `LocalWindowInfo.containerDpSize.height * 0.42`
    夹在 `200dp ~ 560dp`：固定 260dp 在平板上浪费空间、系统大字号下能看到的条目太少。
  - 长清单靠清单区内部 `verticalScroll` 查看，按钮区始终留在屏幕内（这层限高的唯一目的就是保住按钮可点）。
  - 验收口径：条目全在、长句自然折行且句尾无「…」、可滑到最后一条、「跳过 / 更新」始终可点。

- **「合并收藏与历史」与「历史按钮移到底栏」互斥**（`SettingsRepository.mergeRecords` / `KEY_MERGE_RECORDS`）
  - 两个开关都在「设置 → 个性化定制」的底栏入口卡里，**一个开着时另一个 `enabled = false` 并置灰**，
    摘要行说明「与另一项互斥，先关掉它才能打开」；仓库层 `setMergeRecords` / `setBottomBarHistory`
    开一个就把另一个写回 false，`reloadFromPrefs` 也按同样语义读取，避免备份还原带回双开状态。
  - 合并开启：`Destinations.bottomTabs(historyInBar, mergeRecords)` → 首页 / 收藏页 / 设置
    （历史页页码 2 不再出现在底栏，但**页码含义仍固定**，四页常驻不变）；`AppRoot` 把页码 1
    渲染成 `RecordsScreen`，底栏那一项标题改「我的」、图标改 `AppIcons.ContactsFill`（实心人形，COUI `Contacts` 同路径填充 + 1.4dp 描边；ColorOS 17 底栏未选中 `COUIIcons.Contacts` / 选中 `AppIcons.ContactsFill`）。
    标签是「我的」不是「记录」，图标是清单不是心形/时钟——主人逐个比过，别再改。
  - 合并页顶栏 = `PlainSegmentSelector` 普通胶囊分段标签栏（收藏 / 历史，无任何材质效果）：高 `40dp`、
    内缩 `4dp`，接在 COUI 2.3.0 主题 `CouiSettingsTheme` 内；外观沿用 COUI SegmentButton 普通态轨道/指示器/阴影；
    交互对齐悬浮底栏：外胶囊全程固定不动，只有内部指示器跟手连续拖动、可停在任意中间态，松手吸附最近一段；
    上下各留 `16dp`（共 `72dp`），左右按 `Spacing.pageHorizontal`（16dp）铺满，两段平分宽度。
    收藏同步弹窗「选择设备」里的「双向 / 上传 / 下载」模式切换也复用同一组件（`compact = true`、
    `fillWidth = false`，32dp 高、2dp 内缩、按最小段宽 52dp 自适应内容宽度）。
    指示器动效对齐纯色悬浮底栏终版（2027-01-01）：按住拖动期间指示器（含底部渐变阴影）按 0.99/0.15s 弹簧缩到 0.9、拖动全程保持、松手 0.99/0.3s 回弹，文字不缩；位置/宽度用 `indicatorLeft`/`indicatorRight` 两条边 `Animatable`，照抄 MIUI X 前导 0.7/0.4s、拖尾 0.75/0.5s、同段跟手 1.0/0.15s，trail = |delta|*4 上限 60px，超椭圆与阴影跟随拉长后的矩形。主人明确这两处**不要**跟手高亮（文字颜色仍只按 `currentIndex` 切，拖动中不随胶囊变色），也不要材质效果。
    全屏播放页字幕设置右侧侧栏只把顶部三个 Tab「外观 / 调节 / 偏移」换成 `PlainSegmentSelector`（`CouiDialogTheme(forceDark = true)` 包裹、`height = 48.dp`，`SegmentButtonColors` 适配深色面板：轨道沿用 `white 10%`、指示器 `white 18%`、阴影黑 10%；已有指示器标识选中，选中/未选中文字统一 `white 62%` 不变色）；下面「系统/自定义」「描边样式」「背景颜色」仍是独立胶囊 chip 行（`SubtitleStyleChipRow` / `EpisodeChip`），不要换成连通轨道。
    内容直接复用 `FavoritesContent` / `HistoryContent`（顶部留白传 `innerPadding.top`），用
    `HorizontalPager` 承载，切 Tab 不重建列表、不丢滚动位置。
  - 首页只认「历史圆钮是否显示」：`showHistoryButton = !bottomBarHistory && !mergeRecords`，
    搜索胶囊 `weight(1f)` 自动吃满到 16dp 边距，不要再单独写一套宽度逻辑。
  - 全局搜索框与返回按钮迁到 COUI：`MiuixSearchInput` 内部改 COUI `InputField`（`CouiSettingsTheme` 包一层跟随深浅色），
    旧的 48dp 圆底 `MiuixBackButton` 已删除；音乐播放页返回用二级页 `CouiBackButton`（40dp 无材质
    `ChevronBackward`），音乐页放 `CouiSettingsTheme` 内并传 `scheme.onSurface` 保持深浅色可读。
    搜索页左侧 48dp 返回钮与结果态右上角 48dp 卡片样式切换钮都用 COUI `IconButton`
    (`material = LocalCOUIMaterialEffectEnabled.current`, `cornerRadius = 24dp`) 保留材质效果且为正圆
    （48dp 下沿用默认 20dp 圆角会变成矩圆）；`CouiBackButton` 默认仍 material=false 不影响其他页。
    COUI `InputField` 在 `expanded` true→false 时会自动回调 `onQueryChange("")` 清空搜索词；`MiuixSearchInput` 内部用
    `everExpanded + query 非空` 保持内部展开态，防止提交后搜索词被清掉、结果态被打回编辑态，用户点清除按钮仍可正常清空。
    搜索页 `submit()` 只 `clearFocus()` 收键盘，不把 `expanded` 置 false；搜索页顶栏搜索栏、左侧返回钮、
    结果态右上角卡片样式切换钮统一 `48dp`，避免搜索页 / 结果页来回切换时顶栏高度跳动。
    首页顶部搜索栏与搜索页共用 `MiuixSearchInput`：首页传 `onClick` 走只读假输入态（同款 48dp COUI 输入框视觉 +
    tvCardEffect 点击缩放），点首页搜索进搜索页时 queryText 固定从空开始（空 `initialQuery` 不回填旧搜索词）、
    `expanded/editing` 初始 true 自动聚焦弹键盘；热词/卡片带 `initialQuery` 进入仍直达结果页。

- **版本号日期一律按东八区生成，构建脚本里必须显式传 `ZoneId.of("Asia/Shanghai")`**
  （`app/build.gradle.kts` 的 `buildDate` / `buildTime`）。GitHub runner 默认 UTC，
  北京时间凌晨构建会算成前一天，而 `release.yml` 的 tag 用 `TZ=Asia/Shanghai` 生成 →
  APK 里 `versionName` 比 Release tag 旧一天，`AppUpdateChecker` 就会永远判定「有新版本」、装完还提示。
  踩过一次（2026.12.15 那次发布的包内显示 2026.12.14）。

- **底栏样式三选一（`BottomBarStyle`：`FLOATING` 悬浮胶囊 / `COUI_FLOATING` ColorOS 17底栏 / `NORMAL` 普通样式）**：「ColorOS 17底栏」用 COUI 原生 `FloatingNavigationBar` + `FloatingNavigationBarItem`（外层包 `CouiSettingsTheme`），对外文案叫「ColorOS 17复刻」悬浮胶囊（56dp），COUI 胶囊高度在库里写死 56dp 且无对外参数，项目内改在调用处 `AppRoot.kt` 的 `FloatingNavigationBar(modifier = … graphicsLayer{})`：`COUI_BAR_SCALE = 60f/56f` 等比放大整条底栏，**宽度对齐悬浮胶囊（2027-01-01）**：`BoxWithConstraints` 全宽触摸拦截外层 + 内层 `FloatingNavigationBar` 用 `.width(couiBarWidth / COUI_BAR_SCALE + HorizontalOutSidePadding × 2)`（**必须补回内部 `.padding(horizontal = HorizontalOutSidePadding = 16dp)` 吃掉的 32dp 缩放前宽度，否则可见胶囊会偏窄**），`couiBarWidth = min(76.dp × tab 数 + 8.dp, maxWidth - 56.dp)`（3 tab 236dp / 4 tab 312dp）；COUI 原生测量把项宽等分收窄到该约束再放大 60/56，**可见胶囊最外层总宽 = 悬浮胶囊**、高=60dp，图标/文字尺寸不变（3 tab 项宽约 64.4dp），可见胶囊 60dp（与悬浮胶囊统一 60dp；图标 24→25.7dp、文字 10→10.7dp、单项 70×48→75×51.4dp，胶囊宽 250→268dp，比例不变、命中区随图层同步放大），保留全部 COUI 原生描边/聚光/按压形变/毛玻璃；变换原点钉在胶囊底边中心（`size.height - 底部 inset - 16dp`），底边再用 translationY 按差值平移（有导航栏时向下 8dp、无导航栏时向上 4dp）对齐悬浮胶囊底距（贴导航热区上缘／兜底 20dp），**不要在项目里改 D:\coui 源码或改用 includeBuild/mavenLocal 接本地库**，触摸聚光 `SpotLight` 跟随手指 + `TouchMotion` 按压/拖动形变，`materialEffect = couiMaterialEffectsEnabled`（由「凝光视效」总开关控制，原「弹窗与按钮材质」改名）；交互照 COUI 原生（按住在胶囊上滑到哪项选中哪项、松手提交切页），Tab 数据/合并「我的」/触感复用 `tabPages`，**ColorOS 17底栏的 Tab 图标为「未选中镂空 / 选中填充」双形态**：收藏 `COUIIcons.Favorites`→`FavoritesFill`、设置 `COUIIcons.Settings`→`SettingsFill` 为 COUI 原生成对；首页未选中自绘 `AppIcons.HomeOutline`（与 `MiuixIcons.Regular.Home` 同轮廓描边 1.4dp）→选中原实心 `MiuixIcons.Regular.Home`；历史 `COUIIcons.Recent`→自绘 `AppIcons.HistoryFill`（实心外圆 + EvenOdd 挖空指针）；合并「我的」`COUIIcons.Contacts`→自绘 `AppIcons.ContactsFill`（Contacts 同路径填充 + 1.4dp 描边对齐外沿）；其余底栏样式（悬浮胶囊/普通样式）用 `tabPages` 图标：首页 `MiuixIcons.Regular.Home`、收藏 `AppIcons.Favorite`、设置 `AppIcons.Settings`，历史改为实心 `AppIcons.HistoryFill`（原带箭头时钟 `AppIcons.History` 弃用），合并「我的」改为实心 `AppIcons.ContactsFill`（原 `AppIcons.Mine` 清单图标弃用）；首页顶部搜索栏「历史」圆钮用 COUI 镂空 `COUIIcons.Recent`，不接 miuix 毛玻璃/液态玻璃；选「ColorOS 17底栏」时「底栏毛玻璃」「液态玻璃」两行收起，选「普通样式」时「液态玻璃」行收起，只有「悬浮胶囊」显示液态玻璃；`bottomBarBackdrop` 创建条件排除 ColorOS 17底栏；ColorOS 17底栏的 COUI 原生背景模糊（`TYPE_FRAMEWORK_BOTTOM_BAR`：25px 背景模糊 + 两层混合色，浅色 COLOR_DODGE+LUMINOSITY / 深色 OVERLAY+LUMINOSITY）已接通：`AppRoot` 在样式=COUI_FLOATING 且「凝光视效」开启时创建 `couiBottomBarBackdrop = rememberCouiPageBackdrop(...)` 并登记到 HorizontalPager（与 miuix `bottomBarBackdrop` 互斥，不重复录制），`FloatingNavigationBar` 外层 `LocalMaterialBackdrop provides rememberCouiMaterialBackdropProvider(...)`（`ui/coui/CouiSettingsRows.kt`，内部 `Modifier.couiViewBlur(backdrop, ViewBlurStyle(spec), shape)`，照 COUI 官方示例）；「凝光视效」关掉或系统不支持 RuntimeShader 时退回不透明纯色胶囊。它是 COUI/ColorOS 17 原生材质，不是复用悬浮胶囊的 miuix `textureBlur` 毛玻璃；「底栏样式」副标题按当前选中样式动态显示各自说明。个性化定制页底部那行「毛玻璃/液态玻璃/凝光视效会增加开销」提示已删除；播放设置页底部的 5 条 `CouiSettingsNote` 说明块已删除（不再加顶栏问号说明按钮），各行副标题改成面向普通用户能看懂的文案（缓冲倍率补了副标题，缓存上限/清除缓存保留动态占用 MB）。
- **COUI 下拉菜单毛玻璃材质 + 凝光视效明暗边界（2027-01-01）**：设置类页面统一主题 `CouiSettingsTheme(popupBackdrop = couiBackdrop)` 在「凝光视效」开启且拿到页面 `rememberCouiPageBackdrop` 时向内容提供 `LocalPopupMaterialBlur`（`MaterialBlurProvider` 用 `Modifier.couiMaterialBlur(backdrop, style)`，样式转换照抄 COUI 示例 `rememberPopupMaterialBlur`），参数传在已有 `couiBackdrop` 的页面内容作用域（`SettingsScreen` / `PersonalizationScreen` / `PlaybackSettingsScreen` / `UpdateScheduleScreen`），不要包在 COUI `Scaffold` 外（会被判定弹窗宿主在 backdrop 录制层内而强制不模糊）。COUI 聚光/材质光是叠加白光：浅色模式（`bar = #FAFAFA` 等白底）用 Overlay 白光几乎不可见、深色用 Plus 才明显，这是 COUI/ColorOS 原生设计，不要把浅色参数改掉来强行显光。不要把浅色参数改掉来强行显光。**弹窗宿主必须在 COUI 暗色主题作用域内**：四个页面的 COUI `Scaffold` 必须整体包在外层 `CouiSettingsTheme` 里（`LocalPopupMaterialBlur` 仍只放在 Scaffold 内容里），否则弹窗内容在 Scaffold 宿主槽位组合时读到默认浅色 `COUITheme`，`popupMaterialEffect` 误用浅色 `PopupLight` 4dp/0.9 白色描边，深色菜单会出现一圈很亮的白边；页面内容里再包一层 `CouiSettingsTheme(popupBackdrop = couiBackdrop)` 只负责给调用点提供弹窗毛玻璃。
- **个性化外观两开关：顶栏/底栏模糊 + 底栏液态玻璃（都默认关，关掉时视觉与加入前完全一致）**
  - 开关都在「设置 → 个性化定制」（`settings/PersonalizationScreen.kt`，`Route.Personalization`）；
    主题色与「历史按钮移到底栏」也挪进了这一页，设置页只留一行入口，别再往设置页塞外观开关。
  - **开关语义（两个开关完全独立）**：
    - 「顶栏与底栏模糊」= 顶栏毛玻璃 + 底栏毛玻璃（`vibrancy + blur 4dp`，**不带 lens**）；
    - 「液态玻璃」= **只作用于底栏**，且**优先于毛玻璃**：开着就按玻璃渲染（`vibrancy + blur 4dp +
      lens 24dp + 0.75 高光 + 跟手高光 + 液态指示器`），不再走毛玻璃那套半透明；
    - 只开玻璃、不开模糊也可以（顶栏保持纯色，底栏是玻璃）——`AppRoot` 里 `bottomBarBackdrop` 的创建
      条件是 `blurEnabled || glassEnabled`，不要改回只看 `blurEnabled`。
  - **底色 alpha 分档**（KernelSU 只有一档 0.4，那是因为它恒定带 lens）：
    玻璃态 `surfaceContainer 0.4`（KernelSU 原值）；纯毛玻璃态 `surfaceContainer 0.85`
    （没有边缘折射撑着，同样的 0.4 在平板上会「太透、像没底」，85% 才接近 KernelSU 的观感密度）。
    无背景层时用不透明 `surfaceContainer`。
  - **顶栏毛玻璃 = 与底栏毛玻璃同一套 `drawBackdrop` 参数**（`BarBlur.kt` 的 `barBlurBackground`）：
    `padding 40dp` + `vibrancy()` 1.5 + `blur(8.dp)` + 叠色 alpha **0.85**，矩形通栏，不带 lens/高光/阴影。
    **叠色色值各用各的**：顶栏 `baseColor`（= `surface`，`#F7F7F7` 浅 / `#000000` 深），
    底栏 `surfaceContainer`（`#FFFFFF` / `#242424`）。两者在本项目色板里不同值，
    顶栏若套 `surfaceContainer` 会浅色发白、深色发灰，与页面底色脱节（踩过）。
    门禁统一 `isRuntimeShaderSupported()`（API 33+，`drawBackdrop` 走 RuntimeShader）。
  - 曾一度改成 KernelSU 那版 `textureBlur(blurRadius = 25f, surface 0.87)`（25 的单位是 **dp**、
    相当于底栏 8dp 的三倍重），主人反馈与底栏不是同一种材质，已撤回。
    0.9.4 里 `progressiveTextureBlur + ProgressiveBlur` 可做“上糊下清”的渐进模糊，
    是将来升级到 0.9.5 的 `GlassTopAppBar` 之前的替代方案，目前未启用。
  - **糊度统一 8dp**（KernelSU 原值 4dp）：主人要"更糊"，`FloatingBottomBar.kt` 里胶囊主 backdrop
    与液态玻璃那张透明副本**必须同步改**（两处 `blur(...)`），否则两张图错位。
  - **悬浮胶囊外高 2027-01-01 由 64dp 改为 60dp 与 ColorOS 17底栏统一（`Spacing.bottomBarHeight = 60.dp`）**：内层指示器/内容区必须一起缩——主 Row 与非玻璃指示器 Box 统一 `padding(4.dp)` 四周内衬，内容区高度 `Spacing.bottomBarContentHeight = bottomBarHeight - bottomBarInnerPadding * 2 = 52.dp`（定义在 `bottomBarInnerPadding` 之后，避免 Kotlin object 初始化顺序拿到 0），玻璃态指示器 Box、透明副本 Row、纯色遮罩副本 Row 全部用 52dp；**液态玻璃的透明副本节点必须是 `height(52.dp) + padding(horizontal = 4.dp)`**（与指示器同高，采样 UV 才对得上，KernelSU 原样是 56+横向4）。普通样式底栏 `NormalBottomBar` 的 `barHeight` 固定写 56dp，不随悬浮胶囊外高变化；图标文字放在系统导航 inset 之上的 56dp 内容区里垂直居中（2027-01-01 与 QQ/微信对齐确认），不按含手势区的整块底栏居中，也不画顶部 0.5dp `dividerLine` 分割线。
    写成 `height(64.dp) + 四周 4dp` 时内容高度一样是 56dp、看着没差，但它登记给 `tabsBackdrop`
    的图层高 64dp，而指示器只有 56dp → 纵向 UV 差约 14%，长按折射的边缘会错位、不贴边（踩过）。
  - **首页顶区也要接**：`HomeScreen.kt` 的内容层 Box 上加 `.barBackdropLayer()` 登记，
    顶区 `Column(...).barBlurBackground(barContainerColor())`。首页原先用的是不透明
    `.background(surface)`，所以只有首页顶栏"没效果"（不是开关没生效）。
  - **液态玻璃的所有液态参数必须乘 `dampedDragAnimation.pressProgress`**（照搬 KernelSU）：
    折射 `lens(10dp×p, 14dp×p, depthEffect, CA 0.5)`、边缘高光 `alpha = p`、内阴影 `8dp×p / alpha p`、
    按下时胶囊 `lerp(1, 1+16dp/宽, p)`、指示器 `scaleX/scaleY` + 速度挤压、tab 内容 `lerp(1, 1.2, p)`。
    静止时 `p = 0` → 指示器只是「浅色黑 10% / 深色白 10%」一层平涂。**不要把 p 写死成 1**，
    那样就是「一直按住」的一帧被冻住（踩过）。因此 `pressFeedbackEnabled = glassActive`：
    关掉液态玻璃时保持无缩放，开着才吃按压。
  - **纯色底栏指示器按压缩放 + 跟手高亮（2027-01-01 主人最终确认，照 MIUI X `GlassNavigationIndicator` + 液态玻璃跟手语义）**：非玻璃态（纯色 / 毛玻璃）结构 = 主 Row 底层内容按「0.9 缩放后的胶囊」`ClipOp.Difference` 挖空，上层叠一个指示器 Box（位置随拖动）：里面是①浅蓝背景胶囊（`matchParentSize` + `graphicsLayer{scaleX=scaleY=plainIndicatorScale}` 0.9，毛玻璃态恒 1）②主题色内容副本 Row（`LocalContentColor provides accentColor`、`-progressOffset` 抵消拖动），副本外层用 `drawWithContent` + `clipPath` 裁到**同一个 0.9 缩放胶囊**，副本本身不缩放（图标文字保持原大小，**绝不要把缩放挂到外层把副本一起缩**，主人明确否决过）。
    挖空窗口、主题色副本裁切边界、背景胶囊三者必须几何完全重合：旧实现挖空/裁切整格不缩、只有胶囊缩 0.9 时，胶囊外那圈露白又画出蓝色副本 →「一圈带指示器颜色的透明边」（主人反复反馈过）；
    反过来去掉副本、选中项只按 `selected` 着色（曾用 `LocalFloatingBottomBarSelectedAccent`，已删）时拖动中不跟胶囊变色，主人反馈和液态玻璃不一致。
    按下缩到 0.9 后**整个拖动过程保持 0.9、松手才回弹**（对应 MIUI X `chipPressed = pressedIndex >= 0`）；弹簧用 MIUI X `pressDown`/`pressUp`（0.99/0.15s、0.99/0.3s）。
    缩小后四周露出的底栏底色是 0.9 缩放的几何结果。胶囊滑到哪格、那格图标文字就变主题色（边缘切到半个图标时胶囊内主题色、外普通色）。
    非玻璃态指示器位置/宽度由 `plainIndicatorLeft` / `plainIndicatorRight` 两个 `Animatable`（逻辑坐标 px）决定，照抄 MIUI X `GlassNavigationBar` + `NavigationDragTarget` + `GlassMotion` 的水滴感：
    弹簧 `PlainNavIndicatorSpring`（0.7/0.4s 前导边）、`PlainNavIndicatorTrailSpring`（0.75/0.5s 拖尾边）、`PlainNavDragFollowSpring`（1.0/0.15s 同格跟手），由 `plainFolmeSpring(damping, response)` 按 `(2π/response)²` 算 stiffness；
    同格拖动两边用跟手弹簧并按 `trail = |deltaLogical|*4`（上限 60px 原始像素）把拖尾边往后拉长；指针跨到相邻 tab 时 trail 归零、前导边快拖尾边慢 → 行进中拉长、停下收缩；松手/取消靠 `plainSettleGeneration` 触发双沿弹簧吸附回收；渲染时左右边夹在 [0, contentWidth]（对应 `navigationIndicatorBounds`），RTL 用 `size.width - right` 镜像，主 Row 挖空与上层整块内容区 overlay 的胶囊绘制/副本裁切都用同一套左右边换算出的 `scaledPill`。
    手势仍由 `DampedDragAnimation` 驱动（未改手势），只在既有回调里累计 `plainDragLogicalDelta`、记录按下格与指针所在格。
  - 玻璃态那份 `alpha(0)` 的 tab 副本自己也要 `drawBackdrop(vibrancy + blur + lens 24dp)`，
    指示器采样到的才是「已经过玻璃」的图标；另外还有 `InteractiveHighlight` 跟手高光。
  - **液态玻璃那段必须逐行对齐 KernelSU**（`D:\KernelSU-main` 的
    `manager/.../ui/component/FloatingBottomBar.kt`）：主 Row 与副本 Row 的
    `.graphicsLayer { translationX = panelOffset }` **常驻不删**（曾按性能理由改成「仅回弹时挂」，
    已回退），指示器采 `combinedBackdrop = CombinedBackdrop(页面 backdrop, tabsBackdrop)`，
    不要改成「把 tab 内容直接画进指示器」那种写法。
  - **指示器整格空洞（2026.12.18 主人截图反馈）**：指示器先铺的是不透明页面画面，
    图标只来自 `tabsBackdrop` 的图层采样；而 miuix `LayerBackdrop.drawBackdrop` 第一句就是
    `layerCoordinates ?: return`，副本当帧没登记坐标 / 没 record 就整格采不到 → 选中 tab 看着是空的。
    排查方向按「副本是否被登记、坐标是否对得上」查，不要靠改绘制顺序掩盖。
  - **底栏宿主现已与 KernelSU 一并对齐（2026.12.18）**：底栏不再套 `AnimatedVisibility`，
    直接 `if (路由 is Main)` 摆在 Box 底部 + `align(BottomCenter)`；底栏玻璃的采样层改成
    `AppRoot` 里单建一份 `bottomBarBackdrop = rememberBarBlurBackdrop(...)`，
    用 `Modifier.layerBackdrop(...)` 登记在 `HorizontalPager` 本体（同 KernelSU `MainActivity`），
    不再借各页 `BarBlurHost` 的那份、也不再维护 `pageBackdrops` 映射。
    页面级 `BarBlurHost` 现在**只服务顶栏**毛玻璃。**不要**把底栏采样层改回按页取，
    那会随页面切身份、指示器当帧采不到就整格空白。
  - 代价：Pager 一份 + 每页一份 = 页面内容仍会离屏录两遍（KernelSU 同构）。
    若之后要回退性能，只能从「顶栏改共用同一份」下手，不要再动底栏这层。
  - 高光光源跟随重力（`rememberDeviceTilt`，3° 量化）：胶囊 `-45°`、指示器 `+90°`。
  - 实现：`ui/components/BarBlur.kt`（`LocalBarBlurEnabled` / `LocalBarBlurBackdrop` /
    `rememberBarBlurBackdrop` / `BarBlurHost` / `barBackdropLayer()` / `barBlurBackground()`）
    ＋ `ui/components/liquid/*`（Lens / InnerShadow / CombinedBackdrop / Vibrancy，照搬 KernelSU manager）。
  - **一个 `LayerBackdrop` 同一时刻只能被一个 `layerBackdrop` 修饰符登记**，多页面同时登记会互相顶掉，
    采样不到内容 → 栏整块变透明（踩过：底栏全透明）。所以分了两种用法：
    - 底栏胶囊：`AppRoot` 里一份 `bottomBarBackdrop`，只登记在一级页面 `HorizontalPager` 上；
    - 页面顶栏：每个页面用 `BarBlurHost { ... }` 各给一份自己的 backdrop（`AppRoot` 的每个
      `entry<Route.*>` 与 Pager 每页都套了 `BarBlurHost`），页面内容挂 `.barBackdropLayer()`、
      顶栏底色用 `.barBlurBackground(barColor)`，两者必须成对出现。
  - 系统门槛：`isRuntimeShaderSupported()`（Android 13 及以上），低版本整条链路自动退化为原视觉。
  - 首页顶栏没接（`HomeScreen` 悬浮搜索区的内容不从其下方穿过，毛玻璃无可采样内容，保持纯色）。

- **缓存常开，最小 128MB，不提供「关闭缓存」**（对齐 fongmi PreloadSetting）。
  `SettingsRepository.MIN_CACHE_MB = 128`、`DEFAULT_CACHE_MB = 4096`；`PlaybackCache.limitBytes()` 用 `coerceAtLeast(128)`，
  旧数据里的 0 会在读取时被抬到 128。想关缓存只能改代码，不要再加回 0 = 关闭的语义。
- **缓冲时间只有一个入口：设置 → 播放设置 → 缓冲时间滑条（1–10）**（对齐 fongmi BufferDialog）。
  播放页底部不再有「缓冲」按钮，`BufferTier` 是 `data class(multiplier)` 而不是三档枚举。
  档位算式与 fongmi `ExoUtil.buildLoadControl` 完全一致：min/max 一起乘 multiplier（流媒体 50s×档），
  开播门槛 1s、复播门槛 2s 不乘。**不要写死 `setTargetBufferBytes`**：字节上限交给 media3 按轨道默认预算
  推算（video 125MB + audio 12.5MB ≈ 137.5MB，夹在 12.5MB~200MB），与 fongmi 主播放器一致；
  曾经写死的 64MB 会高码率下把档位差别压平。字节吃满即停止加载（prioritizeTimeOverSizeThresholds 保持 false）。
- **「预载时长」20–120 秒（步长 10，默认 60）是唯一控制预取深度的旋钮**（对齐 fongmi `PreloadSetting.getTimeSeconds`）。
  网盘/代理源：播放器把「总字节 ÷ 时长 × 预载秒数」换算成 `SegmentCache.setPrefetchTarget` 的预算（上限 32 片 = 128MB），
  预取循环按预算补片，不再用固定 4 片。直链/站源：同一个值传给 `EpisodePreloader` 的 `specifiedRangeLoaded`。
  不要再把预取片数写死成常量。
- **播放页进度条的浅色段是 media3 的 buffered 语义，不是磁盘缓存**（对齐 fongmi：单段、跟播放头走、往回拖归零）。
  曾经做过「按磁盘真实缓存画多段」，因圆点接缝错位、远端孤立小条等问题被否，已整体回退，不要重新引入。
- **视频播放页底部进度条统一用 COUI 原生 `IntentSlider`**（2027-01-01，小窗/全屏共用 `PlayerProgressRow`）：
  轨道尺寸沿用 `IntentSliderSize.Default`（轨道保持原有静止 4dp，组件手势已关闭所以不触发放大），触摸区保持 26dp；缓冲段走原生 `secondaryValue`，
  不做自绘 `LineSlider`；配色：材质效果开启时已播放进度和锥形光效用 `MiuixTheme.colorScheme.primary` 主题色，关闭材质效果后已播放进度恢复 COUI 媒体固定进度色 `0x8AFFFFFF`；未播放轨道用 COUI 媒体固定配色 `0x4DFFFFFF`、缓冲段微调为 `0x66FFFFFF`（COUI 原生 `0x29FFFFFF` 叠在 `0x4D` 上太弱、旧版 `0x99` 又偏亮，取 40% 白让缓冲段稍明显）（不要整条改成主题色），`showThumb = false`（不显示实心圆点滑块）、加载/缓冲中映射为 `Idle` 不显示组件自带扫描加载动画（页面已有转圈）。
  拖动关闭组件手势改为外层自定义触摸处理：`followThumb = false`（拖动按手指相对位移移动进度，不跳到手指位置；点击才跳到点击处），只消费 down 防播放手势穿透，**全屏 Row 父级禁止消费 move 事件**（否则和拖动抢事件导致偶发拖不动），不再依赖反向 `graphicsLayer` 抵消整条位移。
  锥形光效与进度条绘制改用项目内 `CouiIntentSliderTrack.kt` + `ConicLightShader.kt`（复刻 COUI 2.3.0 `IntentSlider`/`IntentSliderTrack` 的绘制层：背景轨道、缓冲段、进度、进度末端白色高光渐变、双层光锥、播放/拖动形态与弹簧参数全部照搬，仅把手势留给外层 `CouiProgressSlider` 自定义触摸）；唯一区别是绘制 Canvas 由调用方加高到至少 180dp 且能容纳 450px 光锥，避免 COUI 原版固定 24dp Canvas 把光效上下截断；不再调用 maven 里的 `IntentSlider` 组件（其内部 Canvas 高度写死 24dp，外层改高无效）；保留松手才 seek、拖动顶部「跳转至」、pendingSeek 防回跳。
- **后台续播返回不能只靠一次性 `resumeFromBackground` 跳过解析**（2027-01-01）：切后台后 `Players`/`PlaybackService` 保活，系统媒体控件可能重建 `PlayerActivity`；存活接管后解析 effect 仍可能因状态回填或重组再次启动，导致音乐重新解析并从 0 开播。守卫必须同时核对存活 `PlaybackContext`（videoId/episodeIndex/lineFlag）与当前请求签名（id、flag、集数、画质、刷新轮次），同一轮恢复的重复 effect 重启直接跳过；切集、切线路、画质切换、手动刷新等真实请求键变化必须放行。跳过解析时还必须从 `PlaybackContext` 恢复音乐/视频结果态（`playResultReady`、`musicSessionVideoId`、音频/视频判定、封面、歌词、画质列表与当前画质），否则音乐页会因 `pendingMusicEntry` 一直显示加载圈。
- **网盘/代理源（`PlaybackCache.isLocalProxy`）跳过 CacheDataSource 与预加载**。
  原因：jar 的 `/proxy/play/` 不幂等（每次请求重新转存取新直链），CacheDataSource 分段重连会跨副本拼接，
  mkv 按绝对偏移解析 EBML 报 `Invalid integer size`，表现为拖动两三次后黑屏卡死。
  这条是暂时的规避，不是最终方案；放开前必须先解决代理地址幂等（本地落盘代理层）。
- **播放页详情的行序固定为「更新至第X集 → 站源·年份·地区·类型 → 导演 → 演员 → 简介」**（`PlayerScreen.kt` 的 `VideoMetaSection` / `DescriptionSection`）。
  第一行单独放 remark（`更新至第X集` / `已完结`）；第二行以站源打头，`·` 连接年份、地区、类型，字段名一律不显示，
  vod_time（「更新：日期」）不显示，放不下自然折行、最多两行、再长末尾省略；
  类型项之间统一用 `/`：分隔符认 `、 ， , / |` 和**半角空格**（玩偶哥哥的 type_name 就是空格分隔，如「国产动漫 古装 动画 剧情 情」），
  拆完去重，并把出现在别的标签里的碎片单字丢掉（如上例末尾的「情」）。任何一项的值是「未知」或空白就整项不显示，不留空档。
  导演行 `导演：X`（拆 `/` 后用 `、` 连接、单行省略）；**演员行直接显示站源 `vod_actor` 原文，不拆不改**（单行省略）；
  两行任一为空 / 「未知」/ 「无」就整行不显示，绝不显示「无」占位。
  简介紧跟其后（8dp）、不显示「简介」标题、**默认折叠 3 行 + 末尾「…」，点击整段展开、再点收起，无按压特效**
  （短简介没溢出时点击不生效；曾经做过「全量显示不折叠」和「2 行 + 无水波纹」两版，都已废弃）。
  竖屏信息流与横屏右侧信息列共用；**横屏右列保持整列 `verticalScroll`，展开后整段铺开靠滚动看完**，
  不要用「按可视高度换算 maxLines」的截断写法 —— 那样展开也会被切掉尾巴、读不全，
  而且声明行高比实测行高大，会多算一行导致最后一行被裁掉却没有省略号（踩过）。
  **横屏右列高度必须收在上半板块下缘以内（`h = playerHeight + 16dp`，`LandscapeTopBlockBottomExtra = 16.dp`），
  不能用 `screenHeight - playerTop`** —— 下方通栏（线路/画质/选集）与上半板块同锚这条下缘
  （`playerTop + playerHeight + 16dp`）、`fillMaxWidth()` 且有不透明 `background(surface)`，顶部 padding 0，
  绘制顺序在右列之后，会把右列伸出去的下半截整块盖住：表现就是「简介到边界就没了、没有省略号、下方大片空白」，
  而且列自认为有整屏高 → `verticalScroll` 永远不触发。这个坑排查了三轮才定位，别再改回去。
  （2027-01-02 主人要求：上半板块底部在原视频下缘基础上再向下延长 16dp，下方第一行距上方改为 0dp；下方第一行绝对位置不变。）
- **选集区是常驻分页网格，不再有「展开」弹窗**（`PlayerScreen.kt` 的 `EpisodeSection` / `EpisodeGridInline`，原 `EpisodeGridDialog` 已删除）。
  标题行只有「选集」，没有展开入口；网格直属页面、随信息流滚动。
  排布沿用原弹窗规则：列数按最长集名实测宽度动态算（1~5 列）、多页时顶部 Tab 显示每页集号范围（`1 - 10`）、底部 `HorizontalPager` 翻页；
  差异只有两条：**每页固定 4 行**（`INLINE_GRID_ROWS`，页高 = 4×chip 高 + 3×间距，末页不满也占满高度防跳动），
  **不再有单行横滑 `LazyRow`**。集始终按站源正序，分页与页内顺序一致。
  网格 chip 的标题折成多行时**居中**（`EpisodeChip(textAlign = TextAlign.Center)` + 文本区 `fillMaxWidth()`；默认 Start 会让折行文字贴左）；
  侧栏选集、字幕 chip 仍保持默认左对齐。
  **「正序/倒序」开关是主人主动要求暂时下线，不是被否的设计**：将来要恢复时，按「反转每页内部顺序、分页与 Tab 文案仍按正序」实现即可，不要当成新需求重做。
  切集/换线路时 pager 与 Tab 无动画跟随到当前页。
- **视频卡片角位语义（`ui/components/VideoCard.kt`）**：参数名与角位严格对应 —— `topStartBadge` = 左上、
  `topEndBadge` = 右上、`tagLine` = 左下、`showRating` = 右上评分胶囊。首页竖卡左上放年份，
  跨站源搜索结果竖卡的站源胶囊也统一落在**左上角**（原来错放在右上，已改正）；右上角当前留空，
  搜索横卡（`SearchWideVideoCard`）的站源文字栏不变。不要再把站源胶囊挪回右上角。
- **首页「豆瓣三榜」（`data/remote/DoubanChartSource.kt` + `ui/home/HomeRankSection.kt`）**：
  榜单不是站源数据，站源没有「热门榜」排序能力，数据全部来自豆瓣片单接口
  `m.douban.com/rexxar/api/v2/subject_collection/{tv_hot|movie_real_time_hotest|tv_animation}/items`
  （照熊猫项目 `src/mobile/douban.ts`）。三条硬规则：
  ① **失败必须静默降级** —— 单榜失败少显示一榜，全空则整块不渲染，绝不允许首页报错或留白；
  ② 豆瓣图 CDN 无 Referer 直接 418，海报 URL 必须带 `@Referer=` + `@User-Agent=` 后缀（`withImageHeaders`）；
  ③ 榜单条目只承载豆瓣元数据（`RankItem`），**不得塞进 `Video` 模型**，点击一律走
  `Route.Search(片名)` 到跨站源搜索页现搜片源，不做「直达详情」。
  布局口径：手机（窗口最小边 < 600dp）是「卡片 + 顶部胶囊 Tab 切三榜」，平板是「三栏并排」。
  手机那张卡的容器底色照熊猫 `.m-hero-side`（与 hero 侧栏同一配方，别再改回 miuix `Card`）：
  `clip(16dp)` + `surfaceContainer` 底 + 顶部 3%(暗)/2%(亮) 纸色渐变到 45% + `border(1dp, onSurface 8%)`。
  手机那张卡**不铺底色、不叠渐变、不加阴影**，只留 `border(1dp, onSurface 8%)` + 16dp 圆角。平板三榜同样只套
  「1px 描边 + 16dp 圆角 + 16dp 内边距」的框；hero 侧栏也是描边 + 圆角、无底色无阴影。侧栏标题下那条 1px
  分割线用「标题 → 6dp → 线 → 6dp → 列表」的显式留白画（**不要**再用 `heightIn + padding + drawBehind`：
  文字会撑满内容区，线仍贴着字底）。侧栏内边距 16dp。
- **首页顶部大横卡（hero 轮播，`data/remote/DoubanHeroSource.kt` + `ui/home/HomeHeroCarousel.kt`）**：
  数据全部豆瓣，**不从站源取图**：`tv_hot` 前 3 + `movie_latest` 前 2（电影用「最新」而非榜单页的
  `movie_real_time_hotest`，与熊猫 hero 一致）；横图另取 `movie/{id}/photos?count=8`，筛「宽 ≥ 600、
  宽高比 1.3~2.8、非动图」，按 `min(width,1920) - |比例-16/9|*200` 取最优（熊猫 `landscapePhoto` 同规则，
  实测剧集 id 也走同一接口）。参数照熊猫：7 秒自动切、手机 16:9 / 平板卡高 260dp、圆角 16dp、
  侧栏 260dp 且只在宽 ≥ 901dp 横屏出现（**侧栏固定放动漫榜**，被占用的那一榜从下方列表剔除，
  下方显示剧集榜 + 电影榜）、进度条 4dp 高 + 24dp 间距、文案手机 14dp / 平板 22·18dp。
  hero 文案的左/下边距与右下进度条的视觉右/下边距统一用 16dp 项目常量（`Spacing.pageHorizontal`）。
  四条硬规则：① **没有数据也必须占位**（空海报纯底色，不画文字与进度条，列表不跳）；
  ② 横图失败**不**用首字色块兜底（hero 上彩色大字块比空着更难看），直接留空；
  ③ 自动切换由进度条驱动（`withFrameNanos` 累加），按住时进度与切页一起暂停，不引入独立计时器；
  ④ 点卡片只回调片名 → `Route.Search(片名)`，与榜单同一条路径，不做豆瓣详情页。
  第六条（画面与切换，别再用 pager）：hero 画面**不再由 `HorizontalPager` 承载**，改成
  `currentIndex`（唯一切换入口）+ 整卡 `Crossfade(180ms)`。原因是 `animateScrollToPage` 是「滚动到目标页」，
  1↔最后一张会**逐页扫过中间那几张**（用户看到「先闪倒数第二张再到最后一张」，自动轮播回第 1 张时倒着扫）。
  现在手势、自动轮播都只改 `currentIndex`（循环取模），永远是纯交叉淡入；进度条/文案/点击标题都读它。
  第五条（手势，踩过三次坑，按最后这条来）：
  ① 外层一级 `HorizontalPager` 与首页分类 pager 都是 `userScrollEnabled = false`，**不会抢卡内横滑**；
  ② **不要**开 pager 自带拖动再配 `graphicsLayer { translationX = offset * width }` 抵消位移——拖动零视觉反馈、
    且要拖过半页才吸附，手感等于「滑不动」；
  ③ 现行做法：**在卡片最上层（最后一个子节点）叠一个 `fillMaxSize()` 手势层**统一接管点击与横滑
     （`awaitEachGesture`，超 touchSlop 判横向并 `consume()`，松手时 |dx| > 40dp 才切到上/下一张，否则当点击）；
  ④ **位移必须用 `positionChangeIgnoreConsumed()`**：`positionChange()` 在事件被别的节点消费后返回 0，
     会让「滑动」累积不到位移、最后被当成点击（这条是最难找的坑，前两版都栽在这里）；
  ⑤ 首页分类「横滑切 Tab」来自 miuix `pagerGestureOverride(..., CrossAxisInterceptor)`
     （README 里 `HomeScreen` 上那一行），它在 `PointerEventPass.Initial` 里消费横向位移、**且内部有
     `if (change.isConsumed) break`**。所以卡内横滑优先级靠「页面根节点的手势闸门」实现：根 Box 上
     `onGloballyPositioned` 换算窗口坐标 + `pointerInput` 在 Initial 阶段判断 down 是否落在 hero 矩形
     （`heroWindowRect`，由 `HomeHeroCarousel(onBoundsChanged=…)` 上报）内，是则横向超 touchSlop 后 consume
     （miuix 让步、不切 Tab），竖向先到阈值则退出让列表滚动。**不要**为了卡内横滑去删那行 override，
     否则 Tab 横滑会一起消失。



- **卡片副标题就是站源备注 `vod_remarks`**（「更新至第15集」/「HD」这类），空则整行不显示；
  **不显示类型、也不显示分类名**。「用豆瓣补类型」和「封面右下角豆瓣评分角标」两套方案已整条撤销（主人否决），
  `DoubanSubjectSource` / `DoubanCardTypes` 已删除，不要再引入。
  附带留档（将来真要接豆瓣时用得上）：主通道 `rexxar/api/v2/search/movie?q=&count=30`，兜底 `movie.douban.com/j/subject_suggest`
  → `rexxar/api/v2/movie/{id}`；请求头必须 iPhone Safari UA + `Referer: https://m.douban.com/movie/`
  （缺 Referer 400、okhttp UA 403、python UA 418）；**禁止并发**，实测 12 路并发全部 403 且按 IP 封禁、75 秒未恢复。

- **hero 右侧榜单（`HeroSideBoard`）的间距是「序号｜图文组」两段式**：序号列 20dp 宽 + 右侧 12dp，
  海报 24dp 宽 + 右侧 8dp，行内**不留左右边距**（序号左缘与「动漫榜」标题落在同一条 16dp 线上），
  头部「标题 10dp → 1px 分割线 → 6dp → 列表」。别再退回 8 / 9 / 4 那套等距，也不要再给行加水平 padding。
- **名次配色两端统一**：1/2/3 一律金 `#F4BD62` / 银 `#D9D4CB` / 铜 `#CF9C74`，4 名起 32% 白，
  手机榜与平板三榜、hero 侧栏动漫榜同色（`rankNumberColor` 已去掉 `phone` 参数，别再按端区分）。
  hero 侧栏序号列 14dp 宽 + 右侧 10dp（原来 20+12，数字才 7dp 宽，周围全是白，主人否掉）。

- **历史/收藏记录带自己的接口配置链接**（`configUrl` 列，DB v10，2026-12-17）：写入时记当前 `settingsRepository.configUrl`；
  点击时 `VideoRepository.resolveSiteForPlayback(sourceKey, recordConfigUrl)` 若与当前配置不同，先 `switchConfigUrl`
  （自带失败回滚）**并把 `siteKey` 设成记录的 sourceKey**，切成功再取站点播放。
  ① 不要退回「找不到站点就用当前配置的 siteKey 顶替」那套兜底——会把别的站的 vodId 丢给当前站解析，必然详情为空报错；
  ② 老记录 configUrl 为空时，用 `VodApiClient.probeConfig`（**不覆盖全局 cachedConfig、不改 VIP flags**）沿
  `configUrlHistory`（≤10 条）探测，命中再切；③ 探测/切换一律走 `switchConfigUrl`，保证站点、spider jar、flags 同一份配置。
- **「合并收藏与历史」开启时，历史 Tab 不做错峰渐显**（2026-12-17）：`skipStagger = mergeRecords` 时卡片初始即
  `revealed = true`、不挂 `Modifier.alpha`、不设 120ms 起点延迟；关闭时保留原 40ms 错峰 + 200ms 淡入。
- **设置页不再放卡片列数入口**（2026-12-17）：4 个列数下拉（普通/宽卡 × 横/竖屏）已移到「个性化定制」；
  个性化定制卡片顺序为 ① 主题色（单独一卡、置顶）② 模糊/液态玻璃 ③ 底栏入口与合并开关 ④ 卡片列数 ⑤ 开销提示。
  `columnOptions` 已从 private 改 internal 供两页共用，默认档算法不变。

- **跨配置点播只切「接口配置链接」，不动首页站源**（2026-12-17 修正）：`resolveSiteForPlayback` 里
  切换配置时**禁止**调用 `settingsRepository.setSiteKey(sourceKey)`——那样点了「热播」站的视频，
  首页站源就被顶成热播。正确做法：只 `switchConfigUrl(记录的 configUrl)`，再在**新配置**里按 sourceKey
  取站点交给播放页；首页站源继续用用户自己选的那档（或由 loadHomeSite 自动挑默认站）。
  另：`loadedSiteFor` 快路径只在「记录配置为空 或 与当前配置相同」时才可用——两份配置可能有同名 key 的站点，
  先命中加载态会把别的站的 api 拿来播。

- **发版说明 `release_notes.md` 是发版前置条件**（2026-12-17）：`release.yml` 里 Release 说明一律
  `--notes-file release_notes.md`，**不用** `--generate-notes`（那产出英文 What's Changed + PR 链接，App 内弹窗要中文条目）。
  2026.12.17 就因为忘了改这个文件，新包配着上一版说明发出去了。
  现在工作流在编译前有 `Verify release notes updated`：新 tag 且 `release_notes.md` 与上一个 Release
  的 body 完全一致就直接失败；同日重跑（该 tag 已有 Release）跳过校验。
  改过 `.github/workflows/*` 后 push 需要 token 带 `workflow` scope。
- **App 侧不为更新说明做缓存**：`AppUpdateChecker` 里的 `fetchNotes` / `app_update_cache` 已删除，
  `check(currentVersion)` 每次确认有新版本都重新 GET Release 页面。别再按 tag 缓存——说明事后修正时，
  同 tag 的设备会一直显示旧正文，而清缓存只能清整个 App 数据。解析与展示口径（不截断、内部滚动、丢标题行）不变。

- **首页大卡图与选片口径对齐熊猫**（2026-12-17）：`HeroItem.backdrop` = 条目自带 `photos` 的第一张，
  **不按宽高比筛**（竖剧照直接裁满），对应熊猫 `normalize.ts` 的 `photos.map(imageUrl).find(Boolean)`；
  ① 剧集那 3 条走 `/tv/recommend?start=0&count=14&sort=U&tags=电视剧`（熊猫 `LANES.tv`），不再用 `tv_hot`；
  ② 电影那 2 条仍走 `movie_latest`（条目不携带 `photos`），**只有这两条**补一次
  `movie/{id}/photos?count=8` + 「宽≥600 且 1.3~2.8 且非动图」打分挑横图，别再对剧集条目也打这个请求；
  ③ 拿不到图时 `HeroBackdrop` 用竖海报做氛围底：`scale 1.5` + `blur(56.dp)` + 饱和度 1.35 + `BiasAlignment(0.5f, -0.4f)`，
  对应熊猫 `.hero__img[data-ambient]`。别再退回「挑不到横图就整块空白」——2026.12.17《新聊斋》就是这样空着的。
  ④ 唯一刻意偏离熊猫：推荐流剧照地址里写死的 `/view/photo/m/`（实测 540×342）换成 `/view/photo/l/`
  （实测 1701×1080、约 146KB），否则手机大卡约 1080px 宽会明显发糊；逻辑在 `DoubanHeroSource.heroStillUrl`。

- **预览小窗双击进全屏必须保留**（2026-12-17）：`PreviewPlayerArea` 手势层双击窗口与全屏手势层共用
  `DOUBLE_TAP_TIMEOUT_MS = 150L`（用户最终定 150）——抬手后用这个窗口等第二下：等到了就进全屏
  （`locked` 时不响应），等不到才当单击显隐控制层；底栏右侧展开钮同样保留。
  别再为了「单击抬手即响应」把双击判掉：2026-12-14 的 `60ff35f` 就是这么删的，用户又要回来了。
  也别再折腾「抬手即显示 / 按下即预备显示 / 熊猫式不撤回」：用户 2026-12-17 三种都实测过并全部否掉
  （前两种有 60–120ms 收回闪，熊猫式双击时控件仍会先亮一下），最终就要这个「老实等判窗」的版本。
  参考结论：fongmi（`BaseInput.onSingleTapConfirmed`）与 CatTV（`VideoGestureHandler.TAP_PENDING` +
  `postDelayed(doubleTapTimeoutMs)`）同样是硬等判窗才响应单击，只是它们的窗口是系统 300ms。
  实现上别想起协程延时显示：`PointerInputScope` 没有 launch，用 `withTimeoutOrNull` 包住事件等待表达时间窗口。

- **165Hz 平板首页掉帧优化：静止不逐帧重绘 + 去常驻 graphicsLayer**（2026-12-17）：
  atrace + framestats 实测（联想 Y700，165Hz，关模糊/液态玻璃也掉帧），瓶颈不是模糊：
  ① `HomeHeroCarousel` 的 7s 进度条 `LaunchedEffect` 每帧写 `progress` state → 即使静止首页也是 165 次/秒整页重绘；
     现改为约 30Hz 节流（`PROGRESS_REFRESH_NANOS = 33_000_000L`，到点翻页/按压变化立即刷），视觉进度条仍连续；
  ② `HomeScreen` 内容层 `contentSwitchAlpha`、分类 Tab 层 `tabsSwitchAlpha`、Tab 文字 `textScale`，
     `FloatingBottomBar` 的 tab 项 `scale` 与两处 `panelOffset` 平移，原本 alpha=1/scale=1/offset=0 也常驻 `graphicsLayer`
     （每个图层每帧多一次离屏记录+合成+纹理上传）；现统一用 `derivedStateOf` 判「真在动画/非恒等」才挂 `Modifier.graphicsLayer`；
  ③ 新挂图层必须沿用此模式：`graphicsLayer { alpha = 动画值 }` 恒挂比「不加图层」贵，静止态一律不挂。
  ④ **视频卡片不要再套 `Modifier.clip(SquircleShape)`（2026-12-17 atrace 定位）**：`SquircleShape` 是
     `Outline.Generic`（贝塞尔路径），HWUI 对路径裁剪没有快速抗锯齿通道，只能 `saveLayer` + mask；
     滚动时每张可见卡每帧重做一次整卡离屏光栅并上传纹理——25s trace 实测每帧 14 次纹理上传，
     其中 11 次是整卡尺寸（767x548 / 766x547，被屏幕边缘裁后 476x547、276x548），约 18MB/帧，
     GPU p50 4.9ms、p90 6.9ms（预算 6.06ms）。`VideoCard` 已给 `tvCardEffect` 传 `clipContent = false`，
     圆角裁剪交给外层 miuix `Card` 的 `squircleSurface`（DstIn 遮罩，一次合成）。
     注意：关 `LocalSquircleEnabled` 无效，因为 `SquircleShape` 是项目自带 shape，不走该开关（已实测排除）。
     做 A/B 时先确认 trace 抓的是哪个包（`pm dump` 看 lastUpdateTime），否则结论会错配。
  ⑤ **首页「豆瓣三榜」冷启动占位（2026-12-17）**：`AppViewModel.rankPending`（首轮榜单请求没收尾）为 true 时，
     榜单 item 恒定留在网格里；`HomeRankSection` 收到空 `boards` 就按真实布局画占位块——外壳
     （surfaceContainer 底、16dp 圆角、`Spacing.pageHorizontal` / 12dp 内边距）、栏间距、每行高度全部照抄真实行
     （行高由 38dp（手机）/ 44dp（平板）宽的 5:7 缩略图位撑起，榜名用同字号透明 `Text` 只为拿行高），
     不画任何文字与海报。平板横屏且 `heroShowsSideBoard` 为 true 时按**两栏**占位（侧栏会拿走一个榜），否则三栏；
     手机固定 3 个 Tab 位 + 5 行。首轮请求失败（`boards` 仍空且 `pending` 已结束）时整块不渲染，离线不留灰底。
     不要再把渲染条件写成「只判断 `rankBoards.isNotEmpty()`」：那样冷启动会整块后插入，把下方卡片整体顶下去。
     **hero 右侧侧栏同样要占位**（2026-12-17 追加）：侧栏位置不能只按 `sideBoard.items.isNotEmpty()` 判断，
     否则冷启动时侧栏不参与布局、hero 撑满整宽，页面只有两块，与数据到达后的三块（hero 窄卡 / 动漫榜侧栏 /
     下方榜单整卡）不同形。口径统一为「尺寸满足 `heroShowsSideBoard` 且（有数据 或 首轮请求未收尾）」，
     `HomeHeroCarousel` 的 `sidePlaceholder` 收这个状态，空数据时画 `HeroSideBoardPlaceholder`：
     同宽 260dp、同 `HeroTabletHeight` 高、同 `surfaceContainer` 底 + 16dp 圆角 + `pageHorizontal` 内边距、
     同 10dp + 1dp 分割线 + 6dp 头部节奏，5 行等高（行高由 24dp 宽 5:7 缩略图位撑起），不画文字不加载图片。
     **占位期不画那条分割线**（空块里它是唯一可见内容，太扎眼），改用等高的 1dp 透明空位保持头部总高，
     真实侧栏的线不动。拉取失败时侧栏占位与榜单占位一起消失、hero 回整宽。
6. **内置「首页」是独立一页，不占用站源的「推荐」位**（2026-12-17，二次调整后的最终口径）：数据来自
   `data/remote/DoubanFeedSource.kt`——五个豆瓣片单
   `tv_hot` / `movie_latest` / `tv_variety_show` / `tv_animation` / `tv_documentary`（各 30 条取整行、10 分钟内存缓存，
   对齐熊猫 `src/main/data/douban.ts` 的 `HOME_SHELVES`），界面按块渲染「20sp SemiBold 块标题 + 该块海报卡」。
   四条不能回退的写法：① 分类 id 用 `HOME_BUILTIN_CATEGORY_ID = "builtin_home"`（Tab 文案「首页」），
   排在 `tabs` 第一位；`HOME_REC_CATEGORY_ID = "my0"` 是**站源** homeContent 的推荐位，仍归站源、照旧走
   `refreshHomeContent` / `getCategoryVideos`，不要再用它承载内置内容；② **内置「首页」页只属于「豆瓣（内置）」站源**
   （2026-12-17 四改，原 `builtinHomeEnabled` 开关已删除，不要再加回来）：`tabs` 里只有
   `currentSiteKey == BUILTIN_DOUBAN_SITE_KEY` 时才插入内置页；**默认站源就是「豆瓣（内置）」**
   （`SettingsRepository` 里 `siteKey` 缺省/空串一律回落到 `BUILTIN_DOUBAN_SITE_KEY`，`HomeViewModel.currentSiteKey`
   初始值也取它），所以冷启动首帧就有内置首页，**不要再加「`currentSiteKey` 为空时凭空补一页首页」的兜底**
   （那会在什么都没配时出现一个孤零零的「首页」Tab，用户明确要求删掉）；普通配置站源下 `tabs` 是纯站源分类，
   首屏没有豆瓣大卡与三榜；`tabs` 变化后若 `selectedCategory` 已不在列表里要回落到第一项（切到普通站源时内置页自动让位）；
   ③ 内置页不受 `siteReady` 拦截、`pageVideos` 恒空，
   卡片只走 `doubanShelves`；hero / 三榜 / 片单的渲染条件都必须判断 `HOME_BUILTIN_CATEGORY_ID`；④ 豆瓣卡片点按走
   `onRankTitleClick(title)`，即按片名进跨站源搜索页现搜，与 hero / 榜单同一条路径，绝不进站源详情。
   站源只负责站源分类、详情与播放。
7. **豆瓣内置站源 + 片单对齐熊猫 + 可调顺序 + 「更多」跳转**（2026-12-17）：
   - **「豆瓣（内置）」站源**：`BUILTIN_DOUBAN_SITE_KEY = "builtin_douban"`，`listSites()` 永远置顶返回它（没配置也能选）；
     选中不发任何网络/配置请求，`VideoRepository.applyBuiltinDoubanState()` 直接把 `_categories` 发布成豆瓣五分类
     `douban_<key>`（key：tv/movie/variety/anime/doc，见 `DoubanChannels`）。`ensureLoaded` / `refreshFromNetwork` /
     `switchSite` 三处都先判内置 key；**换配置链接时一律离开内置站源真正加载**（2026-12-20 修正）：
     `switchConfigUrl` 只要当前 `siteKey == builtin_douban` 且新链接非空，就先清空 siteKey 再 `reload()`，
     让配置真正下载并按配置里的默认站点发布分类；失败整体回滚 `configUrl` / `siteKey` / 站点 / 分类 / spider，
     提示「配置加载失败，已保留原配置」。想回豆瓣内置，在站源列表里再选一次即可。
     踩过的坑：以前只在「首次配置链接（oldUrl 为空）」时清 siteKey，之后停在内置站源再换配置，
     `refreshFromNetwork` 第一行就按内置站源 `return true`，一次请求都不发，界面却弹「配置加载成功」。
     另加空分类保险：配置解析成功但分类与推荐都为空（链接错、站点空壳、homeContent 被拦）也判失败并回滚。
   - **站源按配置分别记（2026-12-20 对齐 fongmi `Config.home`）**：`SettingsRepository` 新增
     `site_key_by_config`（JSON 对象 `{配置url: 站源key}`，`siteKeyForConfig` / `setSiteKeyForConfig`，
     「豆瓣（内置）」不写进映射）。`refreshFromNetwork` 优先用该配置上次的站 → 没记录才沿用当前 `siteKey`
     （老版本用户不丢已选站）→ 都没有就取配置里第一个站（`VodApiClient.loadHomeSite` 的 `sites[0]` 兜底，
     对齐 fongmi `initSite`）。加载成功/切站成功后 `siteKey` 与映射都同步成**实际生效站点**。
     踩过的坑：以前只在 `siteKey` 为空时写回，换配置后旧 key（新配置里根本没有）一直留着，
     站源列表高亮不到任何一项、实际站点和记录对不上。
     站源选择弹窗里内置项**不画**搜索/换源两个开关图标（`searchable=0/changeable=0`）；分类页点卡片（id 前缀 `douban-`）
     走 `onRankTitleClick` 按片名跨站源搜索，绝不进站源详情。
   - **豆瓣频道数据源** `data/remote/DoubanChannelSource.kt`：照熊猫 `listChannel` 默认态，
     `/{kind}/recommend?sort=U&tags=...`（动画/纪录片为 tv+movie 双路）→ `normalize.ts` 归类（动画→anime、
     综艺/真人秀/脱口秀→variety、纪录片→doc、含「情色」丢弃）→ 按频道过滤（电影频道只看 kind=movie，其余看归类）
     → 多路「轮次交替」合并 + 按豆瓣 id 去重；每路 offset / done 独立推进，一路读完换下一路；
     每页 `PAGE_SIZE=18`（熊猫 PAGE_TARGET），单路一次 `LANE_COUNT=30`，单次最多 4 轮，10 分钟缓存。
     首轮全部失败并无可合并结果才回退 `FALLBACK_HOT` 集合（movie_hot_gaia→movie_latest / tv_hot / tv_variety_show /
     tv_animation / tv_documentary）。`page()` 供分类页分页，`hot()` 给首页片单用（独立状态，不占频道游标）。
   - **首页五块片单对齐熊猫**：标题照熊猫 `热播剧集 / 最新电影 / 综艺 / 动漫 / 纪录片`；
     热播剧集、综艺、动漫、纪录片 = `DoubanChannelSource.hot(key, 14)`（综艺/动漫/纪录片失败按熊猫 `again()` 重试两次，
     间隔 2s/6s；热播剧集不重试）；最新电影 = `movie_latest` 集合拉 20 条取前 14。集合条目海报取值链仍是
     `pic.large → pic.normal → cover_url → cover → cover.url`（`movie_latest` 只有 `cover.url`，不能只取 `pic`）。
   - **顺序设置（不可回退）**：`SettingsRepository.doubanShelfOrder`（`KEY_DOUBAN_SHELF_ORDER`，逗号串 key），
     默认 `anime,movie,tv,variety,doc`（动漫 → 电影 → 剧集 → 综艺 → 纪录片），`DoubanChannels.normalizeOrder` 清洗、
     缺的按默认序补尾。**首页片单块、豆瓣站源顶部 Tab、「更多」跳转目标三者共用这一份顺序**：
     片单排序在 `HomeViewModel`（`refreshDoubanFeed` 后按 order 排 + init 里 collect order 就地重排，不重新请求）；
     站源 Tab 在 `VideoRepository`（`applyBuiltinDoubanState` 生成 + init 里 collect order 在内置站源生效时更新 `_categories`）。
     个性化定制页 `PersonalizationScreen` 末尾新增一张卡：每行「序号. 中文名」+「上移 / 下移」`TextButton`
     （不做拖动排序），点一下即 `setDoubanShelfOrder` 落盘生效。
   - **「更多 ›」**：`DoubanShelfHeader(title, onMoreClick)`，`onMoreClick != null` 时标题行右侧显示「更多 ›」。
     只在 `currentSiteKey == BUILTIN_DOUBAN_SITE_KEY` 且 `tabs` 里存在 `douban_<shelf.key>` 时传回调，
     **点击只调 `onChipClick(index)` 切当前站源顶部 Tab，不自动切站源**；普通站源下不显示。
   - 下拉刷新豆瓣分类：`getCategoryVideosPage(..., force = forceNetwork)` → `repo.getVideosPage(force)` →
     `loadCategoryPage(refresh = force)` → `fetchCategoryVideos(force)` → `DoubanChannelSource.page(force = true)` 丢游标重取。
   - **豆瓣分类筛选（2026-12-17，与普通站源同一套面板）**：`DoubanChannels.filtersOf(key)` 给五个豆瓣分类生成
     `VideoFilter` 三行——`genre` 类型 / `region` 地区 / `year` 年份，词表照熊猫 `taxonomy.ts`
     （GENRES 五组、`华语/欧美` + 国家、`今年→2010` + `2000年代…60年代` + `更早`）。
     `init` 全部为 null，所以空 extend 即默认态、仍走首屏缓存；有筛选时绕缓存直连。
     取数链路：`loadCategoryPage(extend)` → `fetchCategoryVideos(extend)` → `loadDoubanCategoryPage(extend)` →
     `DoubanChannelSource.page(key, page, force, extend)`；tags 拼接顺序 `lane.tags, genre, region, year`
     （逗号分隔，照熊猫 `readLane`），豆瓣 tag 会漏标，所以年份/地区还要按条目自身
     `card_subtitle`（`年份 / 地区 / 类型` 段）与 `countries` 二次校验（`DoubanChannels.matchesYear` /
     `matchesRegion`，都是熊猫 `taxonomy.matchesYear` / `matchesRegion` 的 Kotlin 版）。
     分页游标按 `type|genre|region|year` 各自一份 `ChannelState`，切筛选条件不串页；
     **带筛选时不做集合片单兜底**（集合不认筛选条件，会混进不符的片子）。
     筛选面板与左上角菜单「筛选」项完全复用站源那套（`FilterSheetDialog`），未新增 UI。
   - 用户已否决：点「更多」时自动切换到豆瓣站源。
8. **豆瓣条目 → 内置线路直接播放（对齐熊猫「默认线路」）**（2026-12-17）：点豆瓣内置站源的任意卡片
   （首页 hero / 三榜 / 五块片单 / 豆瓣分类页）**不再进跨站源搜索页，直接进播放页**，播放页「线路」
   chip 就是内置线路，可现场切换。四条不能回退的写法：
   - **线路清单** `data/remote/PandaRoutes.kt`：与熊猫 `resources/play-sources.json` 同源，
     `BUILTIN` 内置 9 条启用源（量子/魔都/非凡/U酷/红牛/爱坤/光速/无尽/360），
     启动后 `refresh()` 从 `https://cdn.jsdelivr.net/gh/7788dev/PandaTv@master/resources/play-sources.json`
     拉最新清单（24h 内只拉一次，成功落 `panda_routes` prefs，失败静默沿用），只采纳 `enabled=true` +
     http(s) 的条目；站点 key 统一 `panda_<key>`，`type=1`（纯 HTTP 采集站，无 jar）。
   - **聚合** `data/remote/DoubanRoutePlay.kt`：按片名并行搜全部线路 → 每条命中取「片名最匹配」的一条 →
     有 `vod_play_url` 就直接用（ac=videolist 的站省一次 detail），否则拉 detail → 挑集数最多的一条播放线路
     → 每线路合成一条 `PlayLine(flag = 线路短名)` → 合成一个 `Video`。`flag` 就是播放页线路 chip 上显示的文字
     （`LineSection` 直接画 `source.flag`），所以用短名（去掉「资源」后缀）。
   - **入口**：`AppRoot.onRankTitleClick = { openDoubanTitle(it) }`，聚合期间弹「正在匹配线路」不可取消弹窗
     （9 条线路并发，1~3 秒），完成后 `Players.cacheVideo(video, 第一线路 siteKey, 对应 TvBoxSite, "")` 再
     `openPlayer(video.id, 0, flag = video.playFrom)`。播放页因为有完整 `playSources` 不会再拉详情；
     播放地址也不解析（type=1 非 type=4，`resolvePlaySource` 原样返回 playUrl）。
   - **收藏/历史回放**：`VideoRepository.resolveSiteForPlayback` 开头认 `PandaRoutes.siteOf(sourceKey)`，
     内置线路 key 直接返回内置站点（不走接口配置、不动首页站源）。否则豆瓣条目播过的片在收藏里点不开。
   - **点开即进播放页，线路在页内聚合**（2026-12-17 二轮）：首页点豆瓣卡片不再等待聚合、
     不再弹「正在匹配线路」，改为 `Players.cacheVideo(元数据, BUILTIN_DOUBAN_SITE_KEY, 占位站点, "")`
     + 立刻 `openPlayer`，复用「搜索卡片点击立即跳转、详情页内补拉」那条链路：
     `AppRoot.openDoubanTitle` 只塞 `Video(id = douban_<片名>, title, cover)`；
     `PlayerScreen.loadSiteDetail` 识别 `DoubanRoutePlay.titleOf(id)` 非空就走页内聚合。
     因为 ID 里带片名，历史/收藏回放也能从 ID 反解片名重建线路（不必依赖内存缓存）。
     聚合完成后必须 `Players.cacheVideo(merged, agg.siteKey, agg.site, ...)` 换成**真实命中的线路站点**，
     否则历史会记成空 api 的「豆瓣（内置）」占位站点，回放定位不到线路。
   - **聚合速度**：`VodApiClient.quickSearch` 单请求打 `ac=videolist&wd=`（通用 `search` 会先试 fongmi 参数再退回老式参数，等于两次串行）；
     每站 `withTimeoutOrNull(3500ms)`、整体 `TOTAL_BUDGET_MS=2500ms` 到点放行（原来 `awaitAll()` 被 360/无尽等慢站拖到 8~15 秒）；
     聚合结果按片名缓存 10 分钟（`DoubanRoutePlay.cached`）。
   - **线路内必须过滤非直链**：采集站同一部片常给两条线路，一条是 `/share/xxxx`、`/play/xxxx`
     网页（`text/html`），一条是 `.../index.m3u8`。喂网页地址给播放器必然报「当前视频格式暂不支持」。
     `DoubanRoutePlay.isDirectPlayable` 按 path 扩展名（m3u8/mp4/flv/ts/mkv/mov/mpd/avi）判断，
     整条线路一集直链都没有就整条丢弃；同站多条可用线路比较「直链集数」再比「总集数」。
     `pickBest` 也不许回退搜索结果首条（点 A 播 B）。
   - **长番集数区间**（`data/remote/DoubanAliases.kt`，2026-12-18）：豆瓣把超长连载番每一段单独做成条目，
     段落写在别名里（「凡人修仙传 第177-228集」），采集站只有一条整部记录从第 1 集编号。
     链路：标题 → `search/movie?q=` 取 subject → `{tv|movie}/<id>` 取 `aka` → 解析区间
     → `DoubanRoutePlay.cutRange` 把命中线路裁到这一段并**重新从 1 编号**（地址仍指向真实第 177 集，照熊猫 `runOf`）。
     只在标题带季数/年番后缀时才查（不带后缀就是第一段），且与采集站搜索并行开跑，不占点击关键路径。
     `cutRange` 三道保护：带集号条目 ≥90%、最大集号 ≤ 条目数×3+10、重复编号剔除；任一不过退回全集，宁播第 1 集不给错段。
   - **九条线路全 miss 的出口**（2026-12-18）：豆瓣条目聚合结果为空时播放页会走 `PlayerErrorScreen`，
     那里必须给「跨站源搜索」按钮（`Players.requestSearch(keyword)` → `AppRoot` 收集后 `navigator.push(Route.Search(keyword))`），
     不能只留一个「返回」让用户卡死。非豆瓣条目（普通站源）不显示这颗按钮。
   - 用户已明确：**跨站源搜索页（`MultiSourceSearchViewModel`）左边的站源选择不要动**，内置线路不进它的站点列表。

9. **跨站源搜索页新增「豆瓣（内置）」伪站源一路**（2026-12-24）：
   - 数据源 `data/remote/DoubanSearchSource.kt`：先打 `/search/movie?q=&start=0&count=12` 取命中
     （标题/年份/签名小封面/`card_subtitle`），再**串行**逐条拉 `/{tv|movie}/<id>` 详情取大图
     `pic.large → pic.normal → cover_url` 以及地区/类型/主创/简介；**详情禁止并发**（豆瓣按 IP
     403 封禁，踩过 12 路并发被封、75s 未恢复），单条详情失败退回搜索条目自带字段，不拖垮整轮。
   - VM `MultiSourceSearchViewModel.searchAll`：豆瓣伪站源 `BUILTIN_DOUBAN_SITE` 独立一路，与配置站
     并行；`configUrl` 为空**不再早退**，豆瓣这一路独立跑；collector 合入时豆瓣 entry 前置，胶囊固定
     置顶在「全部」之后，配置站按到达顺序追加。命中映射成 `Video`：`id = DoubanRoutePlay.idOf(title)`，
     空 episodes/playSources，`sourceName = "豆瓣"`；点卡片复用现有 `douban_` 链路，播放页按前缀聚合
     内置线路，搜索页不取线路、不调站源 detail。
   - 边界：进搜索胶囊的是**豆瓣元数据搜索结果**；`PandaRoutes` 内置播放线路仍不进搜索列表（沿用旧约束）。
     海报取值链与 `@Referer=` + `@User-Agent=` 图片头后缀沿用既有约定。

### 首页静止零帧（2026-12-18 下午排查定论）
- 现象：Scene 显示 165fps / gfxinfo 静止 3 秒约 1000 帧（发烫、耗电），Scene 里 KernelSU 是 0 帧。
- 根因两处（其它 page content / LaunchedEffect / Hero / Categorized 全是烟雾弹，被 GIF 满帧掩盖）：
  1. 左上角嫌弃按钮 AsyncImage(model = R.raw.xianqi) 是 155KB 循环 GIF，每帧 invalidate → 165Hz 重绘；
     已改为静态首帧 
es/drawable-nodpi/xianqi_static.png + Image(painterResource(...))，点击/长按/尺寸不变，
     xianqi.gif 资源保留不删（方便回退）。
  2. Hero 轮播进度条原 while(true){ withFrameNanos{...} } 按 33ms 刷新 progress 约 30fps 重绘；
     已去掉 progress 状态与 30Hz 循环，**视觉上不显示进度条**（当前页那格直接铺主题色高亮），
     自动切页改 delay 100ms 轮询计时 7 秒切一页（按住暂停、松手继续、手动滑动重置计时），不写 State 不重绘。
- 验收：改完后静止 gfxinfo = 0 帧（主人已实测确认）。以后排查静止重绘先查 GIF/循环动画。
### 动态图标与 hero 进度条已按主人要求回滚（2026-12-18 晚）
- 上一节的两条「零帧」改动被回滚：左上角恢复 `AsyncImage(model = R.raw.xianqi)` 循环 GIF，
  hero 恢复 `progress` + `withFrameNanos` 约 30Hz 刷新，自动切页重新由进度跑满驱动（按住一起暂停）。
- 已知代价（主人明确接受，视觉优先）：首页静止时重新有约 30Hz 持续重绘 + GIF 每帧 invalidate，
  静止发热/耗电回到排查前水平。`xianqi_static.png` 保留不删，便于再次切换。
- 口径：静态图标 / 不显示进度条只是「验证零帧」的实验版，不是最终设计决定。
- 同批修复（c512e35）：横滑切页后立刻竖滑被网格对齐钩子抢滚动导致卡住+抖动 →
  `alignGridToCollapse` / `mirrorGridToCollapse` 跳过 `isScrollInProgress` 的页；钩子② 跳过 `targetPage`；
  钩子③ 落点页改用同步 `mirrorGridToCollapse`。

### 收藏追更检测（2026-12-19）
- 集数来源：收藏副标题「共 X 集」= Room `favorites.episodeCount`；`EpisodeNumber.latest(v)` 从选集标题解析最大集号，
  `vod_remarks` 只判完结，不用站源备注当集数主数据源。
- 后台检测器 `FavoriteUpdateChecker`：启动延迟 60s、避开播放会话；spider 站逐部请求（单部 12s 硬超时），
  HTTP 站批量；整轮预算 90s；连续失败 2 次退避 2h（手动「重新检查」force 不受限）。
- **进详情/播放页单部补刷（C 方案，2026-12-19）**：`refreshFavoriteOnce(videoId, siteKey, latest)` 复用页面已加载
  详情选集算集数回写收藏，**不再发第二次详情请求（零额外流量）**；站点与收藏记录 `sourceKey` 不一致不回写
  （旧数据 sourceKey 为空兜底放行）；**不受周期节流 / 退避 / 追更开关约束**——收藏副标题集数与
  「追番更新检测是否打开」无关。触发点在 `PlayerScreen` 详情就绪块，与 `resumeAfterDetail()` 并列。
  DAO 新增 `FavoriteDao.getOne(videoId)` 单条查询。

### 液态玻璃底栏必须放进 Main 路由内部（2026-12-24）
- 底栏 `FloatingBottomBar` 挂在 `NavDisplay` 的 `entry<Route.Main>` 内部（和 `HorizontalPager` 同一个 `Box`，BottomCenter），
  对齐 KernelSU `MainScreen` 的 `Scaffold(bottomBar)`；**禁止**挂 `NavDisplay` 外层根 Box 再用 `if (isMain)` / `visible`
  门控隐藏（会被卸载重建或靠离屏层隐藏，液态玻璃指示器采样错位：半透明灰绿、中间竖直直缝）。
- 二级页压上时由 NavDisplay 上层 entry 自然盖住 Main（被盖 entry 平移 -25% 宽 + alpha 0.9），底栏不写任何隐藏代码；
  `bottomBarBackdrop` 仍 `layerBackdrop` 登记在 Pager 上。
### 站源解析链路对齐 fongmi（2026-12-24）
- csp 解析代码在配置下发的 guard jar 内，壳改不了；站源异常只从壳侧对齐 fm（`D:\TV-fongmi`）。
- playerContent 返回体只有一份解析器 `SpiderManager.parsePlayerContentJson`：spider 站、type=4 站、跨站源缓存、
  跨站源搜索解析全部走它；字段对齐 fm `Result`：url(字符串/数组/values+position)、`playUrl` 前缀拼接、`header`
  （站点 header 打底 + 返回覆盖）、`parse/jx/flag/isUseParse`（needParse = parse==1 || jx==1 || isUseParse）、
  `format` → `PlaySource.format` → `PlaySpec.format` → Exo `MediaItem.setMimeType`、`subs/artwork/skips/position/msg`。
- `vod_play_from/vod_play_url` 只有一份实现 `VodParse.parsePlayLines`（对齐 fm `Flag.setEpisodes`：无 # 整串一集、
  无 $ 段保留并用 %02d 编号、空集名 %02d、同名同址去重、空线路名丢弃）。
- 详情「导演：」行（音乐站专辑落在此字段）与「演员：」行都原样 trim 显示，不拆分/不重排（fm `Vod.getDirector/getActor`）。
- HTTP 站（type 0/1）：相对路径 vod_pic 按请求 URL 补全（保留 @Headers= 等后缀）；站点 ext 非空时所有 JSON 请求带 `extend`。
- `posterModel` 仅在命中 `@Headers= / @Cookie= / @Referer= / @User-Agent=` 时才按 @ 截断地址。
- spider 搜索第 2 页起反射调三参 `searchContent(key, quick, page)`，无三参方法回退两参。
- **音乐播放页对齐 CatTV v1.4.6（2026-12-24）**
  - UI 以 GitHub `cx342662/CatTV` tag `v1.4.6` 的 `MusicPlayerScreen.kt` 为准：顶栏左返回圆钮 + 居中站源名 + 右侧定时关闭（`ic_detail_timer`）；封面宽 `min(maxWidth * 0.88, maxHeight)`、16dp 圆角；歌名/副标题左对齐；纯图标上一首/播放/下一首；底部四段胶囊宽 296dp 高 60dp、`surfaceContainer.copy(alpha=.42)`、分段底 `surfaceBright`。仅进度条保留本项目原有波形块。
  - 浅色页不启用封面取色/模糊背景（对齐 CatTV 关闭双氛围状态）：文字与图标近黑。
  - 表面层级（2026-12-25 覆盖上面旧硬编码）：`MusicScheme` 浅色档 `surface/surfaceContainer/surfaceContainerHigh/surfaceBright` 全部改取 `MiuixTheme.colorScheme` 的 `base.surface / base.surfaceContainer / base.surfaceContainerHigh / base.surfaceContainerHigh`，深色档原本即取 base，横竖屏底色与项目根底一致（浅色 `#F7F7F7`、深色 `#000000`）。
  - 歌词：`SpiderManager.dataToLyricUri` 必须把 `data` 当 UTF-8 原文再做 Base64（对齐 CatTV `PlaybackFetch.getSubtitleUrl`），不能再把原文直接拼进 `data:text/plain;base64,`；`MusicLrc.decode` 用 `UniversalDetector` + BOM 检测编码；不再用无时间标签的纯文本兜底，避免二进制乱码被当歌词展示。
  - 后续对齐（2026-12-24）：顶部中间改显示歌名 + 副标题（不再显示站源名，封面下方不再重复标题）；底部动作条收藏由五角星改为项目现有爱心 `AppIcons.Favorite/FavoriteBorder`，激活色用 BrandPink；底部胶囊外底 `#F5F3FB`、分段 `#FBF7FF`、图标纯黑；右上角定时关闭弹窗改用项目统一 `MiuixBottomSheetDialog` + miuix TextField/TextButton 风格。
  - 顶/底栏重排（2026-12-24）：右上角改为收藏爱心（24dp、与左上返回箭头视觉一致，激活 BrandPink）；底栏四位固定为「播放顺序（点击仅切图标/模式，不做整格高亮）→ 定时关闭（`ic_music_timer` 时钟图标）→ 播放列表 → 更多设置（横向三点 `ic_music_more`）」；投屏移入三点设置弹窗，弹窗另有独立歌词字号 `musicLyricScale`（0.7x–1.8x，0.1 步进，仅缩放音乐页歌词 16sp/14sp，不改视频字幕）。
  - 切歌过渡（2026-12-24）：切上一首/下一首时封面与歌词共用同一个 `contentAlpha`，旧内容一起 200ms 渐隐；等新歌海报加载完成且新歌词到达（无歌词时等缓冲结束并延时兜底）后，新封面+新歌词再共用同一透明度一起 200ms 渐显。
  - 音乐播放页 2026-12-25 迭代（已替代上面的旧过渡规则）：
    - **MV 分流**：音乐站源内播放结果明确是视频（`format` 以 `video/` 开头或地址命中 `VIDEO_EXTS`）时走普通视频播放（`explicitVideoSource`，与 `audioOnlySource` 互斥）；`musicMode` 必须等 `playResultReady` 后判定，结果就绪前用中性转圈 `NeutralLoadingTransition`（浅色纯白 / 深色黑底 + 主题转圈）过渡，避免先闪音乐页或视频骨架。
    - **显隐解耦 + 统一 200ms**：不再共用 `contentAlpha`。标题/副标题、海报、歌词、空占位各自独立淡入，时长统一引用 `MUSIC_CONTENT_FADE_MS = 200`；`animateFloatAsState` 目标态必须从 0f 起步（`remember` 初始 0，再由 `LaunchedEffect` 置 1），否则首帧即满值会闪现。换歌时旧歌词先 200ms 渐隐（保留旧内容）再换新内容淡入；无歌词时空占位与控件一起淡入、歌词到达后淡出；控件层用 `enterAlpha` 进入渐显。
    - **布局**：竖屏音乐页左右通栏（去横向 padding）；竖屏波形进度条与海报同宽居中；横屏 `MusicLandscapeBody` 左栏/右栏各 `weight(1f)` 平分屏宽、中间无间距，两栏内容各自在栏内水平居中（左栏各项统一 `width(coverSide)`，右栏歌词去 `padding(end)` 仅留上下 5% 屏宽）。**海报边长 `coverSide` 判定公式不动**。
    - **横屏歌词遮罩**：遮罩必须与歌词视口同边界，才能像竖屏那样看不出截断分界线——把「歌词/空占位 + 上下渐隐遮罩」一起放进 `Box(fillMaxSize().padding(top = lyricPadV, bottom = lyricPadV))`，歌词与遮罩都 `fillMaxSize()`，遮罩不再铺满右栏整高；横屏 `MusicLyrics` 传 `centerOffset = 0.45f`（当前句略偏上，落在 38%~62% 透明段内，原默认 0.3 会落进顶部渐隐段）。
    - **切歌过渡（2026-12-25）**：同一音乐视频内切上一首/下一首/自动下一首/列表选曲时，`PlayerScreen` 用 `musicSessionVideoId` 保持 `musicMode` 为真（`pendingMusicEntry` 在会话内不触发），页面不卸载、不出现整屏转圈；控件层（进度条、播放键、底栏胶囊、爱心、返回）常驻不动。**标题固定**（切歌不变，只做首次进入时的渐显）；**切歌时副标题、歌词与空占位一律无动画直接切换**（`trackKey != 首次 initialTrackKey` 时 `snapTo(1f)`）；**海报例外，保留覆盖效果**（原因：大图直接无动画切换会闪一下、过渡不自然；文字直接替换不会不自然）：`MusicCover` 双层（旧封面 `prevArtworkModel` 铺下层不动，新封面加载完成后 `incomingAlpha` 从 0 渐显 200ms 覆盖，盖满再撤旧层；封面未变不动）。首次进入/首次加载仍保留 200ms 渐显。底部胶囊按钮底色渐变 250→`MUSIC_CONTENT_FADE_MS`（200ms）。音乐页爱心按钮 `MusicFavoriteButton` 的 `beat`/`heartScale` 不能以 `collected` 作 remember 键（否则点击后父层回写 collected 会把回弹与粒子状态重置掉，导致无动效），改为 `remember {}` + `LaunchedEffect(resetKey)` 在换歌（`trackKey`）时重置。切歌解析开始不再清空 `lyricUrl`，改由解析完成后 `lyricLoadNonce++` 触发歌词重载，避免中途闪「暂无歌词」。
    - **动画时长**：小窗↔全屏缩放 `LAND_ZOOM_DURATION_MS` 150→200ms（横竖屏共用）；双击判定 `DOUBLE_TAP_TIMEOUT_MS` 仍为 150ms，仅订正过时注释。
    - **播放列表弹窗**：`MusicQueueDialog` 必须常驻组合并把 `queueVisible` 作为 `show` 传入，不能再用 `if (queueVisible)` 条件挂载，否则退出动画来不及执行；进入/退出均由面板自绘 `translationY` 与遮罩 alpha 独立通道控制，DialogLayout 仅作浮层容器（`EnterTransition.None/ExitTransition.None`、关闭宿主默认 dim）；退出位移目标取「面板实测高度 + 导航栏底边距 + 1px」，不能按整屏高度滑出，也不能只算面板高度导致底部露一截；进/出均保留 250ms tween（进入 `CubicBezierEasing(0.3f, 0f, 0.1f, 1f)`，退出 `CubicBezierEasing(0.3f, 0f, 1f, 1f)`）；圆角与边距统一回项目 MIUI X 弹窗规则：`SquircleShape(Spacing.dialogDeviceCorner)` 动态 squircle 32–48dp，面板左右外边距 `Spacing.dialogOutsideMargin`(16dp)，标题与行左右内边距及列表底部留白均用 `Spacing.dialogContentMargin`(16dp)，标题「播放列表」水平居中。
### 全项目 COUI 动态按压（2026-12-26）
- `ui/components/FocusEffects.kt` 的 `tvCardEffect` 默认统一为 COUI 动态按压缩放：按控件实测面积/宽高比动态算目标（20dp²～150dp² 映射 0.85～0.97，aspect>2 混入 aspectScale 并取平均），按下临界阻尼 response 0.25s（长条 0.3s），松手 response 0.5s、bounce 0.6（长条 0.5）；不含 COUI 跟手拖拽拉伸形变。
- `pressEffect` 是按压反馈总开关：true（默认）启用 COUI 缩放，false 表示点击无按压缩放反馈。
- 按 COUI 规则，有按压缩放的控件不再叠加按压蒙层：已移除 `MiuixIndication`、旧固定 `pressSinkAmount`/`pressColor` 参数和所有外层 `pressable + SinkFeedback`（收藏/历史海报、站源胶囊、首页菜单/历史圆钮），避免双重缩放。
- 影响范围：全 App `tvCardEffect` 调用（首页/搜索/收藏历史/更新页/设置/播放器/音乐页等）；`pressEffect=false` 的选集、线路、清晰度、锁屏及更新弹窗卡片仍保持无按压缩放。
- **按压状态改由原始指针驱动（2026-12-27）**：`PointerEventPass.Initial` 收到按下立即启动缩放（不等 `PressInteraction`），`Final` 检测抬手/被滚动消费的位移/移出控件、取消手势时回弹；按下速度归零，松手保留当前速度延续动量。
- **`tvCardEffect` 已对齐 COUI 正式版 `COUIPressScale.kt`（2026-12-27）**：内部改用 0..1 `pressFraction` + 每帧记录速度的弹簧（按下速度归零、松手/反向继承速度），实际缩放 `1 + (targetScale - 1) * progress`；按下最小可见变化 `0.001`、松手 `1e-4`，阈值按按压量 `1-targetScale` 折算；jelly（宽高比≤2）按下 k=631.65/ζ=1、松手 k=157.91/ζ=0.4，candy（>2）按下 k=438.65/ζ=1、松手 k=157.91/ζ=0.5。宽高比通道分母 `15 - 2 = 13` 与 `FocusEffects.kt` 的 `13f` 等价，别再误改成 15。
### COUI 组件库接入（2026-12-26）
- 依赖 `io.github.itseo` 的实际 groupId 是 **`io.github.itoseo:coui:17.0.2`**（Maven Central，源码 jar 与工程镜像在 `D:\coui-src-17.0.2`、`D:\COUI-Kit`）；`itseo` 少一个 `o` 会 404，写坐标时别手抖。
- **minSdk 24 → 31、compileSdk 37 → 37.2 是 COUI 的硬门槛，不可回退**：低版本设备将无法安装；Compose 1.13 与 COUI 的 AAR metadata 要求 minCompileSdk 37.1，compileSdk 必须写成 `compileSdk { version = release(37) { minorApiLevel = 2 } }`，退回 `compileSdk = 37` 会直接编译失败。
- 替换策略：整体从 MIUI X 换 COUI，分批推进（先设置类 5 页，再通用控件，最后首页/播放页/底栏并移除 miuix）。COUI 的 `layout/CouiPageComponents.kt` 提供设置页三件套 `Group`/`Item`/`Divider`，`Item` 的 `onClick` 会自动装 `couiButtonFeedback(list = true)`；下拉选择用 `menu/Menu.kt` + `CouiMenuAnchor`（Popup 实现，**无全屏黑遮罩**，只保留该行 COUI 按压态）。
### 设置类卡片行 COUI 按压蒙层（2026-12-26）
- 新增 `ui/components/CouiPreferenceIndication.kt`：COUI 规则按压蒙层，替代 miuix 默认 `MiuixIndication`。**按压状态由原始指针驱动**（与 COUI `CouiListPressMask` 同构）：`PointerEventPass.Initial` 收到按下立即启动，长按期间保持不动、不被 `PressInteraction` 重派发打断；`Final` 里检测抬手 / 被滚动消费的位移 / 移出控件矩形，`onCancelPointerInput` 也收尾；`PressInteraction` 仅作键盘与无障碍点击兜底。**颜色已对齐 COUI 正式版 `COUIIndication.kt`（2026-12-27）**：press 浅 12% 黑 `0x1F000000` / 深 20% 白 `0x33FFFFFF`，hover 浅 8% 黑 `0x14000000` / 深 15% 白 `0x26FFFFFF`，不再用 miuix `onBackground` 的 10%/6%；弹簧 `response = 0.3s`、bounce 0（临界阻尼，刚度 `(2π/0.3)² ≈ 438.65`），用解析解逐帧推进并保留重定向速度；短按/取消先在最低进度 70% 处推进再退场；蒙层画在内容下层，不压暗文字与开关。**不加按压缩放。**
- 弹簧逐帧推进必须用临界阻尼的**正确**速度递推 `v(t) = e^{-ωt}(v0 − ω·c·dt)`（`c = v0 + ω·d0`）。写成 `v0 − ω·(d0 + c·dt)` 会引入额外的 `−ω·d0` 项，使弹簧变成欠阻尼谐振：按下后数值在 1.0 附近来回抖一秒多不吸附，长按看起来就是蒙层在闪（踩过，2026-12-26 修复）。
- 蒙层透明度只能设在颜色自身 alpha 上：`DrawScope.drawRect(color, alpha)` 的 `alpha` 会和颜色 alpha 再相乘，两处都设会导致实际只有 1%（踩过，颜色过淡）。
- 注入方式：只在设置类页面根作用域用 `ProvideCouiPreferenceIndication { }` 局部替换 `LocalIndication`（AppRoot 的 settings / personalization / playbackSettings / updates / updateSchedule 五个 entry + 收藏页 `UpdatesEntry`），**不做全局替换**，不影响自带 ripple 的组件与 `tvCardEffect` 卡片。
- 圆角不单独裁剪：宿主 miuix `Card` 已用 squircle mask 裁剪内容，蒙层随之切角；后续新增加食 `LocalIndication` 的卡片行应同样放在 Card 内，不要自己再叠裁剪层。
- **下拉选择行 CouiDropdownRow 按压改原始指针驱动（2026-12-27）**：对齐 COUI 2.3.0 OverlayDropdownPreference（BasicComponent + couiTouchFeedback，按下即进按压态、不等 clickable 的 PressInteraction）；pointerInput 观察按下/抬手、被滚动消费的位移、移出控件矩形，pressed || expanded 共用蒙层进度，展开期间保持、关闭后退去；蒙层颜色取 COUI 列表按压色（`0x33FFFFFF` / `0x1F000000`），弹簧刚度 `438.65f`（`CouiArrowRow` 与 `CouiDropdownRow` 均同此值）。行尾箭头为 COUI 正式版 `ArrowUpDown` 1:1 路径（14×24dp、1.4dp 圆头描边、上下两段贝塞尔），不再用 16dp 自绘双箭头。
- **CouiArrowRow 底部弹窗行蒙层保持（2026-12-27）**：对齐 COUI 正式版 `EditTextPreference` 的 `isHoldDown` + `holdDownState`：点击时调用共享的 `CouiRowMaskHold.hold()`（与按压缩放同一 active 状态），`CouiBottomSheet` / `MiuixBottomSheetDialog` 的 `onHidden`（退场弹簧结束、面板完全收回后才回调）触发 `release()`，蒙层才退场。`CouiArrowRow` 按压用单一状态机（`active = 指针按住 || hold`），弹簧 response 0.3s / bounce 0 重定向保留速度，退场走 `fadeOut(0.7)` 最低进度；**禁止再用宿主窗口焦点判断释放**，也不要拆成独立 `Animatable` + 父组件 Boolean 传参（点击释放与 hold 生效会差一拍，出现“变深→变浅→变深”）。若点击因忙碌未真正弹窗（hold 未置位），按短按规则退场。纯跳转行继续用 `holdMaskOnNav` 保持到导航过渡结束；普通行保持 COUI Item 原样。
- 明确不改（仅蒙层无缩放的其它位置，保持原样）：播放器字幕设置「重置」胶囊、首页站源小图标、片单「更多 ›」、普通 `TextButton`/`IconButton`、miuix 确认弹窗按钮。
### COUI 配色与暗色风格（2026-12-27）
- 配色对齐 suqi8/coui（`D:\coui`，ColorOS 风格 COUI 2.3.0）：浅色页面根底 `#F0F1F2`、卡片 `#FFFFFF`、主文字 90% 黑、副文字 54% 黑、分割线 `#1F000000`；深色卡片 `0x1AFFFFFF`（10% 白）、surface 容器 `#1E1E1E`、抬升 `#333333`、主文字 90% 白、副文字 54% 白、分割线 `#33FFFFFF`；默认主题蓝改 COUI 蓝（浅 `#0080FF` / 深 `#1A8CFF`），`themeColor == 0` 走这套。
- 深色页面根底固定纯黑 `#000000`（COUI 增强档）；曾加过 ColorOS 暗色风格（增强/适中/柔和）选项，用户要求删掉，不再保留。
- miuix 色板映射：`surface`/`background` = 页面根底（浅 `#F0F1F2` / 深 `#000000`），`surfaceContainer` = 卡片（浅 `#FFFFFF` / 深 `#1A1A1A`，即 `#1AFFFFFF` 叠黑的合成色），`surfaceContainerHigh` 深 `#333333` / 浅 `#EBEBEB`。
### COUI 按键与弹窗（2026-12-27）
- 全 App 不再使用 miuix `TextButton` / `ButtonDefaults` / `OverlayDialog`：按钮统一走 `ui/components/MiuixDialogs.kt` 的 `CouiActionButton`（COUI `Button` 胶囊：取消 Secondary、主操作 Primary、危险操作 `CouiDialogDefaults.colors(dark).destructive` 红色），配色取 `CouiButtonDefaults`，不写死色值。
- 弹窗统一走 COUI：`MiuixBottomSheetDialog` 内部用 COUI `BottomSheet`（`material = null`，不依赖宿主窗口源；`visible` 由 `show` 同步，关闭动作只回调宿主，保持不可取消弹窗不被遮罩点掉）；`MiuixConfirmDialog` / `MiuixUpdateDialog` 内部用 COUI `dialog.Dialog`（`visible` 保留退场窗口、按钮栏由 COUI 绘制、危险操作使用 destructive 红）。
- 弹窗主题由 `CouiDialogTheme` 提供：色板取 `CouiPresets.Light/Dark`，强调色沿用 `MiuixTheme.colorScheme.primary`（默认即 COUI 蓝）；`forceDark = true` 固定深色档（播放页全屏 OptionDialog/SubtitleDialog/CastSheet）。原 miuix 弹窗调用点全部切到上述 COUI 封装，`Miuix*` 函数名暂保留以减小调用面改动。
### 底部弹窗动画对齐 COUI 正式版（2026-12-27）
- `MiuixBottomSheetDialog` 不再调用 17.0.2 AAR 的 `com.itos.coui.sheet.BottomSheet`，改为项目内 `ui/components/CouiBottomSheet.kt`，按 `D:\coui`（suqi8/coui 正式版）`OverlayBottomSheet` / `BottomSheetContentLayout` 实现；**以后对齐 COUI 效果一律以 `D:\coui` 为准，不用 `D:\oppo的c17效果-17.0.2` 的实现**。
- 关键行为不可回退：`show` 每次变化取消上一段动画，`animateProgress` 保留 `slideVelocity` 反向连续打断（入场中可点遮罩/返回/切换 show 直接收回）；去掉 17.0.2 `motion.entered` 门禁，面板显示即响应外部点击与内容滚动；入场 response `0.25~0.45s`、退场 `0.18~0.37s`、拖拽回弹 `0.4s`、bounce 0，圆角 45dp weight 3.0 顶圆底直、底延伸 60dp、最大宽 540dp、`material = null`。
### 整体切换 COUI 2.3.0（2026-12-27，覆盖以上 17.0.2 接入细节）
- 依赖从旧 `io.github.itoseo:coui:17.0.2`（`com.itos.coui.*`）整体切到 **`io.github.suqi8.coui.kmp:coui-ui:2.3.0` + `coui-preference:2.3.0`**（包名 `io.github.suqi8.coui.kmp.*`）。效果与源码对齐一律以 `D:\coui` 正式版为准；`D:\oppo的c17效果-17.0.2` 不再作为实现依据。
- 设置行改用 2.3.0 原生组件：普通箭头行 `ArrowPreference`、开关 `SwitchPreference`、下拉 `OverlayDropdownPreference`、滑杆 `SliderPreference`；排序/文字操作/只读行用 `BasicComponent`；分组容器用 `Card` + `Column`。底部弹窗行/跳页行仍保留项目内 `CouiArrowRow` 单一状态机与 `CouiRowMaskHold`（70% 保持到 `onHidden`）不可简化成普通 `holdDownState`。
- 弹窗：确认/更新弹窗改用 2.3.0 原生 `WindowDialog` + `DialogButtonBar`；全局底部弹窗继续用项目内 `CouiBottomSheet.kt`（250ms 进出、大屏缩放淡入 250/退出 150、45dp squircle、最大 360×600、左右 16dp），颜色改取 2.3.0 `lightColorScheme()/darkColorScheme()` 的 `surface`、`mask`、`labelPrimary`，标题用 `headlineS` + weight 550 居中。
- 主题：`CouiSettingsTheme` / `CouiDialogTheme` 直接用 `COUITheme(colors = lightColorScheme()/darkColorScheme())`，弹窗强调色通过 `Colors.copy(primary/primaryText/labelTheme/link/containerTheme = MiuixTheme.colorScheme.primary)` 保留 App 主题色。
- 弹窗/胶囊底栏底距：统一走 `floatingDialogBottomGap(navigationBar)`，直接取系统导航栏/手势热区高度，无导航栏时 20dp 兜底；弹窗和底栏共用同一函数。滚动列表类弹窗开启 `extendContentToBottom = true`，列表视口到弹窗底边，内容末尾留 16dp。
- 二级页顶栏（个性化定制/播放设置/主题色板/追番更新/更新提醒/带返回键的播放历史）：统一用 `CouiSecondaryTopBar`，固定 COUI `SmallTopAppBar` 小标题靠左（18dp、550 字重，不随滚动缩放），返回键用 COUI `IconButton` + `COUIIcons.ChevronBackward`（纯左向折角，**不要**带横杠的 `COUIIcons.Back`）；顶栏通过项目封装 `CouiTopBarGlow` 使用 `progressiveTextureBlur` + `LayerBackdrop` 渐进模糊：滚动偏移为 0 时整层不绘制（不压住未滚动首行），开始滚动后按 30dp 整层淡入；底色渐变改为 24 段 `1 - smoothstep(t)` 平滑采样（浅色峰值 alpha 1、深色 0.4），从 glow 顶部整段衰减到底部透明，替代 COUI 原生三色标（0/0.6/1）以免 60% 处出现明显分段，模糊仍用原生 30px 半径与 curve 3；设置首页与全部二级页的溢出带统一用项目常量 `CouiTopBarGlowExtraHeight = 24dp`（与 COUI 原生 24dp 一致），二级页模糊带高 `状态栏 + 52dp + 24dp`，透明端在栏底下方 24dp；设置首页 `状态栏 + 68dp + 24dp`。`coui-icons` 依赖已加入（`libs.coui.icons`）。

### 横屏预览小窗白缝与描边（2027-01-01）
- **SurfaceView + FIT 底部细缝**：media3 `AspectRatioFrameLayout` 把内层 `SurfaceView` 缩成片源比例，它是独立系统图层，边缘与窗口挖洞边界在合成器里有 1px 级取整误差，黑留边与画面交界处漏一条细缝（TextureView 无独立图层所以没有；离屏合成不是根因，已回退）。修复在 `PlayerScreen.kt` 横屏视频 Box 内叠一层 `Canvas(Modifier.matchParentSize())`：`!letterboxed && scaleMode == FIT && videoRatio > 0f` 时按 media3 口径（比例差 ≤1% 不缩框、`f2i` 截断）算内容矩形，用 1.5dp 居中黑描边压住缝。该现象截屏/录屏拍不到（GPU 合成），只能实机肉眼验证。
- **横屏小窗描边渐隐**：深色 0.5dp outline 60% 描边改用 `Modifier.drawWithContent` + `drawOutline`（`androidx.compose.ui.graphics.drawOutline`），透明度读 `animBorderAlpha`（200ms FastOutSlowIn，展开即 1→0），只在绘制阶段读值不触发重组；尺寸/位置不变。
- **平板横屏首页 hero 也统一 COUI Banner**：`HomeHeroCarousel.kt` 删除旧 `HeroPager` 自绘进度条/Crossfade，全部形态走 `HeroBanner`/`HeroLoopBanner`（新增 `horizontalInset`/`contentInset` 参数，横屏带榜单时 `horizontalInset = 0.dp`）。
### 底栏图标改用 Miuix 0.9.5 官方静态矢量（2027-01-02）
- miuix 依赖保持 0.9.4 不升级（0.9.5-rc08 要 Kotlin 2.5/Compose foundation 1.13，还删掉了 `blur.highlight.*` 液态玻璃 API）。0.9.5 图标是 `VariableSymbol`（Base91 编码 TrueType 轮廓 + gvar 变重数据），按官方 `SymbolOutline.kt` 算法离线解码成静态 `ImageVector` 写进 `AppIcons.kt`（`symbolVector`，视口 1330×1330，wght=330 Regular，与官方 `toImageVector()` 等效）。
- 替换规则：原本镂空→官方镂空版、原本填充→官方填充版：`HomeOutline`=Symbol.Home、`HomeFill`=Symbol.HomeFill、`HistoryOutline`=Symbol.Clock、`HistoryFill`=Symbol.ClockFill、`ContactsOutline`=Symbol.Contacts、`ContactsFill`=Symbol.ContactsFill。ColorOS 17 底栏首页/历史/合并我的按未选中镂空、选中填充切换；悬浮胶囊与普通底栏首页用 `AppIcons.HomeFill`、合并我的用 `AppIcons.ContactsFill`、历史用 `AppIcons.HistoryFill`。**收藏爱心不换 0.9.5**：`AppIcons.Favorite`/`FavoriteBorder` 保留 Miuix 0.9.4 `Normal.FavoritesFill`/`Normal.Favorites`，播放详情页/音乐页、悬浮胶囊/普通底栏及 ColorOS 17 底栏（未选中镂空、选中填充）都用这两枚 0.9.4 爱心（ColorOS 17 收藏不再用 COUI Favorites）。设置仍用 COUI 原生图标。不要再为此升级 miuix。


### 播放页竖屏信息流线路前间距（2027-01-02）
- `PlayerScreen.kt` 的 `DetailInfoColumn`：简介块隐藏（详情未加载完/无简介）时也要在「线路」前保留 `Spacing.sectionSpacing`（16dp），与「线路→选集」同档，避免「线路」标题紧贴上方标题信息行。
