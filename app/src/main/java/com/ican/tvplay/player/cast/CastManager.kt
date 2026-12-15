package com.ican.tvplay.player.cast

import android.content.Context
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 投屏门面（界面只跟这一层打交道）：
 * 搜索状态、设备列表、投放进度、失败文案都收敛成 StateFlow，弹窗只负责画。
 *
 * 底层是蜂米同款 jupnp 控制点（[DlnaCastManager] + [DlnaCast]），
 * 弹窗关闭即 [stop] 解绑服务，不做常驻扫描。
 */
object CastManager : DlnaCastManager.DeviceListener {

    /** 搜索超时：SSDP 广播一般 1~3 秒就有回包，8 秒还没设备就按「没找到」收尾 */
    private const val SEARCH_TIMEOUT_MS = 8_000L

    private val mainHandler = Handler(Looper.getMainLooper())
    private val devicesMap = LinkedHashMap<String, CastDevice>()

    private val _devices = MutableStateFlow<List<CastDevice>>(emptyList())
    val devices: StateFlow<List<CastDevice>> = _devices.asStateFlow()

    private val _searching = MutableStateFlow(false)
    val searching: StateFlow<Boolean> = _searching.asStateFlow()

    /** 正在投屏的设备（非空 = 显示「正在投屏到 XX…」） */
    private val _pending = MutableStateFlow<CastDevice?>(null)
    val pending: StateFlow<CastDevice?> = _pending.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private var started = false

    private val timeoutRunnable = Runnable {
        if (_devices.value.isEmpty()) _searching.value = false
    }

    fun start(context: Context) {
        _error.value = null
        if (started) {
            refresh(context)
            return
        }
        started = true
        devicesMap.clear()
        _devices.value = emptyList()
        DlnaCastManager.setDeviceListener(this)
        DlnaCastManager.getRegistered().forEach { addDevice(it) }
        _searching.value = true
        DlnaCastManager.init(context.applicationContext)
        scheduleTimeout()
    }

    /** 「重新搜索」：清空列表后重新发 SSDP，已绑定的话不会再走 bindService */
    fun refresh(context: Context) {
        if (!started) {
            start(context)
            return
        }
        _error.value = null
        devicesMap.clear()
        _devices.value = emptyList()
        _searching.value = true
        DlnaCastManager.init(context.applicationContext)
        scheduleTimeout()
    }

    fun stop(context: Context) {
        mainHandler.removeCallbacks(timeoutRunnable)
        if (!started) return
        started = false
        DlnaCastManager.release(context.applicationContext, this)
        devicesMap.clear()
        _devices.value = emptyList()
        _searching.value = false
        _pending.value = null
    }

    /**
     * 投放：[video] 的地址会先过 [CastVideo.resolved] 把 127.0.0.1 换成本机局域网 IP，
     * 成功回调 [onCasted]（界面据蜂米逻辑停掉本机播放）。
     */
    fun cast(video: CastVideo, device: CastDevice, onCasted: () -> Unit) {
        _error.value = null
        _pending.value = device
        DlnaCast(video.resolved()) { result ->
            _pending.value = null
            result.fold(
                onSuccess = { onCasted() },
                onFailure = { _error.value = it.message ?: "投放失败，设备可能已离线" },
            )
        }.cast(device)
    }

    override fun onDeviceAdded(device: CastDevice) {
        addDevice(device)
    }

    override fun onDeviceRemoved(device: CastDevice) {
        devicesMap.remove(device.uuid)
        _devices.value = devicesMap.values.sorted()
    }

    private fun addDevice(device: CastDevice) {
        devicesMap[device.uuid] = device
        _devices.value = devicesMap.values.sorted()
        // 已经有设备了就不再显示「正在搜索」，避免列表上方一直转圈
        _searching.value = false
        mainHandler.removeCallbacks(timeoutRunnable)
    }

    private fun scheduleTimeout() {
        mainHandler.removeCallbacks(timeoutRunnable)
        mainHandler.postDelayed(timeoutRunnable, SEARCH_TIMEOUT_MS)
    }
}
