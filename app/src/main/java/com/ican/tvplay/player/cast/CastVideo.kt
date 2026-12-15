package com.ican.tvplay.player.cast

import com.ican.tvplay.data.remote.LocalProxyServer

/**
 * 投屏用的播放信息（照抄蜂米 `bean/CastVideo`）：
 * 片名 + 真实播放地址 + 起始进度 + 请求头。
 */
data class CastVideo(
    val name: String,
    val url: String,
    val position: Long = 0L,
    val headers: Map<String, String> = emptyMap(),
) {

    /**
     * 蜂米 CastVideo 紧凑初始化块里的地址改写：
     * 本站 jar 站源返回的是 `http://127.0.0.1:port/proxy?...`，电视端拉不到这个回环地址，
     * 必须换成本机局域网 IP（本项目 NanoHTTPD 绑定全部网卡，局域网可直接访问）。
     */
    fun resolved(): CastVideo {
        if (!url.contains("127.0.0.1") && !url.contains("localhost")) return this
        val ip = LocalProxyServer.localIp()
        if (ip.isBlank()) return this
        return copy(url = url.replace("127.0.0.1", ip).replace("localhost", ip))
    }
}

/** 局域网里发现的一台 DLNA 渲染设备（蜂米 Device 里 type=DLNA 那一档的简化版，不入库） */
data class CastDevice(
    val uuid: String,
    val name: String,
) : Comparable<CastDevice> {

    override fun compareTo(other: CastDevice): Int =
        name.compareTo(other.name, ignoreCase = true)
}
