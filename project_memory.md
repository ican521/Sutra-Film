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
- **播放页详情＝「站源单独一行 + 详情行 + 紧随其后的简介」，底部不再有独立简介区块**（`PlayerScreen.kt` 的 `VideoMetaSection` / `DescriptionSection`）。
  标题下方第一行只有站源；第二行 `年份 · 地区 · 类型 · 更新至第X集`——字段名一律不显示，vod_time（「更新：日期」）不显示，
  放不下自然折行、最多两行、再长末尾省略；类型项之间统一用 `/`：分隔符认 `、 ， , / |` 和**半角空格**
  （玩偶哥哥的 type_name 就是空格分隔，如「国产动漫 古装 动画 剧情 情」），拆完去重，并把出现在别的标签里的碎片单字丢掉
  （如上例末尾的「情」）。
  任何一项的值是「未知」或空白就整项不显示，不留空档。
  简介紧跟详情行下方（8dp），不显示「简介」标题，默认 2 行、点击在「展开全部 / 收起」之间切换，短简介不可点，
  点击/长按均无水波纹（`indication = null`）。
  竖屏信息流与横屏右侧信息列共用；横屏右侧列因此改为「宽度=剩余宽度、高度=视频上缘→屏幕底」并加内部滚动，避免简介展开后溢出屏幕。
