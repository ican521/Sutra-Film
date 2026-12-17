package com.ican.tvplay.data

import android.content.Context
import com.ican.tvplay.data.local.AppDatabase
import com.ican.tvplay.data.local.DeviceDao
import com.ican.tvplay.data.local.FavoriteDao
import com.ican.tvplay.data.local.HistoryDao
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** 应用级简易依赖容器 */
class AppContainer(context: Context) {

    init {
        // 内置播放线路（豆瓣条目点开后用的采集源清单）：读本地缓存，冷启动同步可用；
        // 远程清单更新在 AppViewModel 启动时后台跑
        com.ican.tvplay.data.remote.PandaRoutes.init(context.applicationContext)
    }

    /**
     * 应用级协程域：退出播放页等 composition 销毁场景下，
     * 进度/历史落库不能用 rememberCoroutineScope（会随页面取消），必须走这里
     */
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val database: AppDatabase by lazy { AppDatabase.get(context) }

    val favoriteDao: FavoriteDao by lazy { database.favoriteDao() }
    val historyDao: HistoryDao by lazy { database.historyDao() }
    val deviceDao: DeviceDao by lazy { database.deviceDao() }

    val settingsRepository: SettingsRepository by lazy { SettingsRepository(context) }
    val videoRepository: VideoRepository by lazy {
        VideoRepository(context.applicationContext, settingsRepository)
    }

    /** 全局 spider 管理器：播放页跨站源延迟解析播放地址时使用（jar 内部缓存为进程级常驻） */
    val spiderManager: com.ican.tvplay.data.remote.SpiderManager by lazy {
        com.ican.tvplay.data.remote.SpiderManager(context.applicationContext)
    }

    /** 收藏追更检测：启动/手动刷新时比较收藏剧集的总集数 */
    val favoriteUpdateChecker: FavoriteUpdateChecker by lazy {
        FavoriteUpdateChecker(favoriteDao, settingsRepository, spiderManager)
    }
}
