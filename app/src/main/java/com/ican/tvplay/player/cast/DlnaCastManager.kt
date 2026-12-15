package com.ican.tvplay.player.cast

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import org.jupnp.android.AndroidUpnpService
import org.jupnp.controlpoint.ControlPoint
import org.jupnp.model.message.header.STAllHeader
import org.jupnp.model.meta.RemoteDevice
import org.jupnp.model.meta.RemoteService
import org.jupnp.model.types.UDADeviceType
import org.jupnp.model.types.UDAServiceType
import org.jupnp.registry.DefaultRegistryListener
import org.jupnp.registry.Registry

/**
 * DLNA 设备发现（照抄蜂米 `dlna/DLNACastManager`）。
 *
 * 进程内单例：绑定 [CastUpnpService] 后向局域网发 SSDP 搜索，
 * 注册表监听到 MediaRenderer 设备就回调给界面；弹窗关闭时解绑释放。
 */
object DlnaCastManager : DefaultRegistryListener(), ServiceConnection {

    private val rendererType = UDADeviceType("MediaRenderer", 1)
    private val avtType = UDAServiceType("AVTransport", 1)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var upnpService: AndroidUpnpService? = null

    @Volatile
    private var deviceListener: DeviceListener? = null

    private var bound = false

    override fun remoteDeviceAdded(registry: Registry, device: RemoteDevice) {
        if (device.type.implementsVersion(rendererType)) notifyAdded(device.toCastDevice())
    }

    override fun remoteDeviceRemoved(registry: Registry, device: RemoteDevice) {
        if (device.type.implementsVersion(rendererType)) notifyRemoved(device.toCastDevice())
    }

    override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
        if (!bound) return
        attach(binder as? AndroidUpnpService)
    }

    override fun onServiceDisconnected(name: ComponentName?) {
        detach()
    }

    fun setDeviceListener(listener: DeviceListener?) {
        deviceListener = listener
    }

    /** 绑定服务（首次）或让已绑定的控制点重新发一次搜索 */
    fun init(context: Context) {
        if (bound) search() else bind(context.applicationContext)
    }

    fun search() {
        upnpService?.controlPoint?.search(STAllHeader())
    }

    /** 注册表里已经发现的设备（重新打开弹窗时不用等广播） */
    fun getRegistered(): List<CastDevice> {
        val registry = upnpService?.registry ?: return emptyList()
        return registry.getDevices(rendererType).mapNotNull { (it as? RemoteDevice)?.toCastDevice() }
    }

    fun findAVTransport(device: CastDevice): RemoteService? {
        val registry = upnpService?.registry ?: return null
        val remote = registry.getDevices(rendererType)
            .filterIsInstance<RemoteDevice>()
            .firstOrNull { it.identity.udn.identifierString == device.uuid }
            ?: return null
        return remote.findService(avtType)
    }

    val controlPoint: ControlPoint?
        get() = upnpService?.controlPoint

    fun release(context: Context, listener: DeviceListener) {
        if (deviceListener !== listener) return
        deviceListener = null
        detach()
        unbind(context.applicationContext)
    }

    private fun bind(context: Context) {
        bound = runCatching {
            context.bindService(Intent(context, CastUpnpService::class.java), this, Context.BIND_AUTO_CREATE)
        }.getOrDefault(false)
    }

    private fun unbind(context: Context) {
        if (!bound) return
        runCatching { context.unbindService(this) }
        bound = false
    }

    private fun attach(service: AndroidUpnpService?) {
        if (service == null) return
        detach()
        upnpService = service
        service.registry.addListener(this)
        search()
    }

    private fun detach() {
        upnpService?.registry?.removeListener(this)
        upnpService = null
    }

    private fun notifyAdded(device: CastDevice) {
        val listener = deviceListener ?: return
        mainHandler.post {
            if (deviceListener === listener) listener.onDeviceAdded(device)
        }
    }

    private fun notifyRemoved(device: CastDevice) {
        val listener = deviceListener ?: return
        mainHandler.post {
            if (deviceListener === listener) listener.onDeviceRemoved(device)
        }
    }

    private fun RemoteDevice.toCastDevice(): CastDevice = CastDevice(
        uuid = identity.udn.identifierString,
        name = details.friendlyName?.takeIf { it.isNotBlank() } ?: identity.udn.identifierString,
    )

    interface DeviceListener {

        fun onDeviceAdded(device: CastDevice)

        fun onDeviceRemoved(device: CastDevice)
    }
}
