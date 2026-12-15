package com.ican.tvplay.player.cast

import org.jupnp.UpnpServiceConfiguration
import org.jupnp.android.AndroidUpnpServiceImpl

/**
 * 投屏用的 jupnp 控制点服务（照抄蜂米 `service/DLNACastService`）：
 * 只管局域网设备发现与 AVTransport 投放，随投屏弹窗绑定/解绑，不做常驻。
 */
class CastUpnpService : AndroidUpnpServiceImpl() {

    override fun onCreate() {
        super.onCreate()
        upnpService.startup()
    }

    override fun createConfiguration(): UpnpServiceConfiguration = CastUpnpConfiguration()
}
