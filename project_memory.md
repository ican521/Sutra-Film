# Sutra-Film 项目记忆

## Hard Constraints（不可回退的设计决定）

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
  简介紧跟其后（8dp）、不显示「简介」标题、**默认全量显示、不折叠、不可点击**（曾经做过 2 行 + 点击展开 + 无水波纹，已整体移除）。
  竖屏信息流与横屏右侧信息列共用；横屏右侧列为「宽度=剩余宽度、高度=视频上缘→屏幕底 + 内部滚动」，避免长简介溢出屏幕。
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


- **卡片「类型 / 评分」来自豆瓣元数据，不用站源分类名**（`data/remote/DoubanSubjectSource.kt` + `ui/common/DoubanCardTypes.kt`）。
  站源列表接口不带类型（玩偶哥哥、豆瓣榜源都只有 `categoryName` + `rating`），类型只在详情接口；
  所以照熊猫的做法查豆瓣：主通道 `search/movie?q=&start=0&count=30`，兜底 `movie.douban.com/j/subject_suggest?q=`
  → `rexxar/api/v2/movie/{id}` 取 genres / rating。请求头必须固定 iPhone Safari UA + `Referer: https://m.douban.com/movie/`
  （缺 Referer 返回 400，okhttp UA 403，python UA 418）。**禁止改成并发批量请求**：实测 12 路并发全部 403，
  且封的是 IP（等 75 秒仍未恢复），所以固定最多 3 路并行、请求起点间隔 ≥350ms、失败退避。
  缓存：命中 24h、未命中 30min，落盘 `files/douban-cache.json`（启动时 `init` 读回，不联网）。
  **卡片副标题仍是站源备注 `vod_remarks`**（「更新至第15集」/「HD」）—— 主人明确要求撤掉「类型副标题」的改动、
  恢复原本的备注字段，不要再把它换成豆瓣类型；豆瓣结果只用于**封面右下角评分角标**（`VideoCard(scoreBadge = ...)`），
  类型数据留在 `Match.genres` 里备查，不参与卡片副标题。
