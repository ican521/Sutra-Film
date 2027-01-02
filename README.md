# 鼠条影视（Sutra-Film）

鼠条影视是一款基于 Jetpack Compose 的 Android 影视播放器，适配手机与平板，支持 TVBox 配置源、豆瓣内置推荐、多站源搜索、线路聚合播放、DLNA 投屏、后台续播与音乐播放。

> 本项目仅用于学习与技术交流，请勿用于任何侵权或非法用途。App 本身不提供任何影视资源，播放内容均来自用户自行配置的站源。

## 主要功能

- **首页推荐**
  - 豆瓣内置站源：横版 Hero 轮播、「继续观看」、豆瓣三榜与分类片单
  - 普通站源：分类 Tab 浏览、分类筛选、下拉刷新
  - 手机 / 平板自适应布局，平板横屏支持三栏榜单与右侧信息栏
- **搜索**
  - 跨站源聚合搜索，支持站源过滤与「豆瓣（内置）」伪站源
  - 搜索栏与切换按钮弹簧动画，结果支持卡片样式切换
- **播放页**
  - 竖屏小窗 / 横屏小窗 / 全屏播放，小窗与全屏手势、双击切换
  - 线路、画质、选集常驻展示，支持自动选集与下一集
  - 字幕（内置 / 外挂 / 自定义样式）、音轨、倍速、画面缩放、跳过片头片尾
  - 系统 SurfaceView / TextureView 渲染切换，横屏预览小窗描边与细缝处理
  - 后台续播：退到后台后可通过系统媒体控件返回并保留进度与队列
  - 缓存与预载：缓存上限、缓冲倍率、预载时长可调
- **音乐播放**
  - 音乐站源支持：封面、歌词、歌单队列、播放顺序、定时关闭
  - 切歌过渡与歌词滚动，支持后台播放
- **投屏**
  - DLNA 设备发现与投放（jUPnP），预览小窗与全屏控制栏均提供入口
- **收藏与历史**
  - 收藏、历史记录、跨配置回放自动切换接口配置
  - 支持合并收藏与历史为「我的」页，支持追番更新检测
  - 收藏同步：双向 / 上传 / 下载
- **个性化与界面**
  - COUI（ColorOS 17 风格）组件与设置页、底部弹窗、空状态
  - 主题色切换、卡片列数设置
  - 底栏样式：悬浮胶囊 / ColorOS 17 复刻 / 普通样式
  - 顶栏毛玻璃、底栏毛玻璃、液态玻璃、凝光视效
  - 豆瓣片单顺序调整

## 技术栈

- Kotlin + Jetpack Compose + Material 3
- Media3（ExoPlayer）播放内核
- Room 本地数据库（收藏 / 历史等）
- Coil 图片加载、OkHttp 网络请求、Gson / kotlinx.serialization
- NanoHTTPD 本地代理服务
- jUPnP（DLNA 投屏）
- COUI 2.3.0（ColorOS 17 设计组件）、Miuix 0.9.4

## 系统要求

- Android 12（API 31）及以上
- 手机、平板均可使用；针对平板横竖屏分别做了布局适配

## 构建

1. 安装 JDK 21，并配置 Android SDK（compileSdk 37.2 / targetSdk 37，minSdk 31）。
2. 在 `local.properties` 中配置 SDK 路径与 release 签名信息：

```properties
sdk.dir=你的 Android SDK 路径
RELEASE_STORE_FILE=app/release.keystore
RELEASE_STORE_PASSWORD=你的 store 密码
RELEASE_KEY_ALIAS=你的 key alias
RELEASE_KEY_PASSWORD=你的 key 密码
```

3. 编译 Debug / Release：

```bash
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
```

- Debug APK：`app/build/outputs/apk/debug/app-debug.apk`
- Release APK：`app/build/outputs/apk/release/app-release.apk`

> 版本号自动生成：`versionName` 取编译当天日期（东八区），Debug 追加编译时刻；`versionCode` 由提交总数计算，不需要手动修改。

## 发布

仓库内置 GitHub Actions 工作流 `.github/workflows/release.yml`：

1. 更新 `release_notes.md`（App 内更新弹窗会读取该文件作为更新说明）。
2. 在 GitHub 仓库页进入 **Actions → Build Release APK → Run workflow**。
3. 工作流会编译 Release APK 并使用当天日期创建 GitHub Release，附上 `Sutra-Film-YYYY.MM.DD.apk`。

本地与 CI 使用同一套 release 签名，Debug / Release 可互相覆盖安装并保留数据。

## 目录结构

```
app/src/main/java/com/ican/tvplay/
├── collection/   收藏、历史与同步相关界面
├── data/         配置解析、站源数据、豆瓣数据源、Room 数据库、设置仓库
├── player/       播放页、全屏控制、投屏、音乐页
├── settings/     设置、个性化定制、播放设置、追番更新等页面
├── ui/           主题、通用组件、首页、搜索、页签与弹窗
└── util/         通用工具类
```

## 说明

- `project_memory.md` 记录了项目的设计约束、历史决策与踩坑结论。
- `docs/` 存放疑难问题排查记录。
- 应用内不含任何片源，首次使用请在设置中填写自己的 TVBox 接口配置链接或选择「豆瓣（内置）」站源体验推荐与聚合搜索。
