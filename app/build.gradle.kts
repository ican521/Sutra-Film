import java.io.FileInputStream
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    // AGP 9 内置 Kotlin，无需应用 org.jetbrains.kotlin.android
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    // AGP 9 内置 Kotlin 已在 classpath 提供 parcelize，无版本直接应用（KernelSU Route 需要 @Parcelize）
    id("org.jetbrains.kotlin.plugin.parcelize")
    alias(libs.plugins.ksp)
    // 消费 :baselineprofile 模块生成的 profile，release 构建时自动合并进 APK
    alias(libs.plugins.androidx.baselineprofile)
}

// 签名凭据存于根目录 local.properties（本地文件，已被 .gitignore 忽略），禁止硬编码进构建脚本
val localProps = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.let { file ->
        FileInputStream(file).use { load(it) }
    }
}

// 版本号：versionName = 编译当天日期（如 2026.12.08）；
// debug 包在日期后追加「编译时刻」时分秒（如 2026.12.08-183912），每次编译都不同，
// 用来判断设备上装的到底是不是最新改动的包；正式版只保留日期。
// versionCode 仍按提交数单调递增，保证覆盖安装不回退。
// git 不在系统 PATH 时回退常见安装路径，避免构建进程调不到 git 走兜底值。
fun runGit(vararg args: String): String? {
    val candidates = listOf(
        "git",
        "C:\\Program Files\\Git\\cmd\\git.exe",
        "C:\\Program Files (x86)\\Git\\cmd\\git.exe",
    )
    for (exec in candidates) {
        try {
            val process = ProcessBuilder(exec, *args)
                .directory(rootDir)
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }.trim()
            if (process.waitFor() == 0 && output.isNotEmpty()) return output
        } catch (e: Exception) {
            // 尝试下一个候选路径
        }
    }
    return null
}

fun gitCommitCount(): Int = runGit("rev-list", "--count", "HEAD")?.toIntOrNull() ?: 629

fun gitShortHash(): String = runGit("rev-parse", "--short", "HEAD") ?: "unknown"

val versionDelta = (gitCommitCount() - 629).coerceAtLeast(0)
val versionHash = gitShortHash()
// 编译当天日期，作为 versionName 主体（debug 再追加编译时刻）
// 时区必须钉死东八区：CI（GitHub runner）默认 UTC，北京时间凌晨构建会算成前一天，
// 与 Release 工作流用 TZ=Asia/Shanghai 生成的 tag 差一天 → App 里版本号比云端旧，永远提示更新
val buildZone = ZoneId.of("Asia/Shanghai")
val buildDate = LocalDate.now(buildZone)
    .format(DateTimeFormatter.ofPattern("yyyy.MM.dd"))
// 编译时刻（时.分.秒，带分隔符，如 20.26.22）：每次编译都会变，用于区分同一版代码的多次构建。
// 不写成 HHmmss 是因为 20:26:22 会拼成 202622，前四位容易跟年份/日期看混
val buildTime = LocalTime.now(buildZone)
    .format(DateTimeFormatter.ofPattern("HH.mm.ss"))

android {
    namespace = "com.ican.tvplay"
    // compileSdk 37.2：COUI 与 Compose 1.13 的 AAR metadata 要求 minCompileSdk 37.1（本机已装 android-37.2）
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.ican.tvplay"
        // minSdk 31（Android 12）：COUI 组件库硬性要求，低版本设备不再支持
        minSdk = 31
        targetSdk = 37
        versionCode = 2 + versionDelta
        versionName = buildDate

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            storeFile = file("release.keystore")
            storePassword = localProps.getProperty("RELEASE_STORE_PASSWORD")
            keyAlias = localProps.getProperty("RELEASE_KEY_ALIAS")
            keyPassword = localProps.getProperty("RELEASE_KEY_PASSWORD")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        // 调试包也用正式版 keystore 签名：可直接覆盖安装到已装正式版的设备，保留数据与登录态
        debug {
            signingConfig = signingConfigs.getByName("release")
            // debug 包名带编译时刻，方便对照设备上装的是不是最新那一次构建
            versionNameSuffix = "-$buildTime"
        }
    }

    compileOptions {
        // miuix-nav 字节码为 JVM 21（与 KernelSU 一致），target 必须对齐
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
        // jupnp（投屏）依赖 Java 8+ API，minSdk 24 下必须脱糖；蜂米同样开启
        isCoreLibraryDesugaringEnabled = true
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
        }
    }

    buildFeatures {
        compose = true
        // 生成 BuildConfig：debug 版保留诊断日志（PipTrace），release 版自动剔除
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.kotlinx.coroutines.android)

    // Lifecycle
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    // Compose
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.foundation)
    implementation(libs.androidx.material3)
    implementation("com.googlecode.juniversalchardet:juniversalchardet:1.0.3")
    debugImplementation(libs.androidx.ui.tooling)

    // Jetpack Compose for TV
    implementation(libs.androidx.tv.material)
    implementation(libs.androidx.tv.foundation)

    // Room：收藏与播放历史
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // Media3 / ExoPlayer：视频播放
    implementation(libs.androidx.media3.exoplayer)
    // HLS(m3u8)/DASH(mpd)/SmoothStreaming：TVBox 站源绝大多数为 m3u8，
    // DefaultMediaSourceFactory 靠反射加载这三个模块的 MediaSource.Factory，缺失即 ClassNotFoundException 闪退
    implementation(libs.androidx.media3.exoplayer.hls)
    implementation(libs.androidx.media3.exoplayer.dash)
    implementation(libs.androidx.media3.exoplayer.smoothstreaming)
    implementation(libs.androidx.media3.ui)
    implementation(libs.androidx.media3.common)
    // OkHttp 数据源：场景是 jar 本地代理返回「Content-Length 与 chunked 并存」的畸形响应，
    // HttpURLConnection 会按错误的全量长度算 bytesToRead，读完就判连接异常，导致 mkv 解析错位。
    // OkHttp 对 chunked 返回 contentLength=-1（未知），读到流结束即可，与蜂米同一路径。
    implementation(libs.androidx.media3.datasource.okhttp)
    // MediaSession + MediaStyle 通知栏控制（后台续播）
    implementation(libs.androidx.media3.session)
    // ffmpeg 软解扩展：fongmi 预编译 AAR（含 native so + Java 类，
    // media3 官方 maven 不发布解码器扩展；DefaultRenderersFactory 反射加载，无需编译期引用）
    implementation(fileTree("libs") { include("*.aar") })

    // miuix-blur：液态玻璃悬浮底栏的 Backdrop 模糊 / 折射
    implementation(libs.miuix.blur)

    // miuix UI + preference + icons + nav：KernelSU 同款下拉弹窗（OverlayDropdownPopup，同窗口覆盖层渲染）、
    // 顶栏折叠（TopAppBar/MiuixScrollBehavior）、裸图标（MiuixIcons.Back）
    // 与导航（NavDisplay：边缘滑动返回 + 预测性返回圆角裁剪动画）
    implementation(libs.miuix.ui)
    implementation(libs.miuix.preference)
    implementation(libs.miuix.icons)
    implementation(libs.miuix.nav)
    implementation(libs.hiddenapibypass)

    // COUI 2.3.0：ColorOS 17 风格组件（设置类页面与统一弹窗，对齐 D:\coui 正式版源码）
    implementation(libs.coui)
    implementation(libs.coui.blur)
    implementation(libs.coui.icons)
    implementation(libs.coui.preference)

    // Coil 3：网络封面加载
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.coil.gif)

    // TVBox 接口：OkHttp + kotlinx.serialization
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)

    // Gson：spider jar 内解密出的真实站点类依赖宿主提供（与 fongmi catvod 模块一致）
    implementation(libs.gson)

    // NanoHTTPD：本地代理服务器（spider jar 返回 127.0.0.1/proxy 地址时由本服务中转拉流，fongmi 同款）
    implementation(libs.nanohttpd)

    // Baseline Profile 运行时：应用启动时把 profile 安装到 ART，加速冷启动
    implementation(libs.androidx.profileinstaller)

    // 关联 baselineprofile 模块：让 :app:generateBaselineProfile 找到生成用例
    baselineProfile(project(":baselineprofile"))

    // 投屏：蜂米同款 jupnp（UPnP 发现 + AVTransport 控制），配套脱糖运行时
    implementation(libs.jupnp)
    implementation(libs.jupnp.android)
    implementation(libs.jupnp.support)
    coreLibraryDesugaring(libs.desugar.jdk.libs.nio)
}

