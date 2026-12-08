# Sutra-Film 项目记忆

## Hard Constraints（不可回退的设计决定）

- **缓存常开，最小 128MB，不提供「关闭缓存」**（对齐 fongmi PreloadSetting）。
  `SettingsRepository.MIN_CACHE_MB = 128`、`DEFAULT_CACHE_MB = 4096`；`PlaybackCache.limitBytes()` 用 `coerceAtLeast(128)`，
  旧数据里的 0 会在读取时被抬到 128。想关缓存只能改代码，不要再加回 0 = 关闭的语义。
- **缓冲时间只有一个入口：设置 → 播放设置 → 缓冲时间滑条（1–10）**（对齐 fongmi BufferDialog）。
  播放页底部不再有「缓冲」按钮，`BufferTier` 是 `data class(multiplier)` 而不是三档枚举。
  档位只影响 ExoPlayer 的 LoadControl 时长（基础 30 秒 × multiplier），不改内存字节上限 `TARGET_BUFFER_BYTES = 64MB`。
- **网盘/代理源（`PlaybackCache.isLocalProxy`）跳过 CacheDataSource 与预加载**。
  原因：jar 的 `/proxy/play/` 不幂等（每次请求重新转存取新直链），CacheDataSource 分段重连会跨副本拼接，
  mkv 按绝对偏移解析 EBML 报 `Invalid integer size`，表现为拖动两三次后黑屏卡死。
  这条是暂时的规避，不是最终方案；放开前必须先解决代理地址幂等（本地落盘代理层）。
