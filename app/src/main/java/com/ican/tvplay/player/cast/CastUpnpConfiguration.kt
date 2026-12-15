package com.ican.tvplay.player.cast

import org.jupnp.android.AndroidUpnpServiceConfiguration
import org.jupnp.model.types.ServiceType
import org.jupnp.model.types.UDAServiceType
import org.jupnp.transport.spi.NetworkAddressFactory
import org.jupnp.transport.spi.StreamClient
import org.jupnp.transport.spi.StreamServer

/**
 * jupnp 服务配置（照抄蜂米 `dlna/DLNAServiceConfiguration` + `DLNACastService` 的匿名子类）：
 * 传输层换成 OkHttp 客户端 + 裸 Socket 服务端，并且只广播 AVTransport 服务，
 * 少打一圈无关的 UPnP 包。
 */
class CastUpnpConfiguration : AndroidUpnpServiceConfiguration() {

    override fun createStreamClient(): StreamClient<OkHttpUpnpStreamClient.Configuration> =
        OkHttpUpnpStreamClient(OkHttpUpnpStreamClient.Configuration(syncProtocolExecutorService))

    override fun createStreamServer(
        networkAddressFactory: NetworkAddressFactory,
    ): StreamServer<SocketUpnpStreamServer.Configuration> =
        SocketUpnpStreamServer(SocketUpnpStreamServer.Configuration(networkAddressFactory.streamListenPort))

    override fun getExclusiveServiceTypes(): Array<ServiceType> =
        arrayOf<ServiceType>(UDAServiceType("AVTransport", 1))
}
