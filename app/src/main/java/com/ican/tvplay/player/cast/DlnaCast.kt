package com.ican.tvplay.player.cast

import android.os.Handler
import android.os.Looper
import com.google.gson.Gson
import org.jupnp.controlpoint.ControlPoint
import org.jupnp.model.action.ActionInvocation
import org.jupnp.model.message.UpnpResponse
import org.jupnp.model.meta.RemoteService
import org.jupnp.support.avtransport.callback.Play
import org.jupnp.support.avtransport.callback.Seek
import org.jupnp.support.avtransport.callback.SetAVTransportURI
import org.jupnp.support.contentdirectory.DIDLParser
import org.jupnp.support.model.DIDLContent
import org.jupnp.support.model.DIDLObject
import org.jupnp.support.model.ProtocolInfo
import org.jupnp.support.model.Res
import org.jupnp.support.model.SeekMode
import org.jupnp.support.model.item.VideoItem
import java.util.Locale

/**
 * DLNA 投放（照抄蜂米 `dlna/DLNACast`）：
 * SetAVTransportURI（带 DIDL-Lite 元数据）→ Play → 有进度就 Seek 到本机播放位置。
 * 回调统一切回主线程，界面直接改状态。
 */
class DlnaCast(
    private val video: CastVideo,
    private val callback: (Result<Unit>) -> Unit,
) {

    private val mainHandler = Handler(Looper.getMainLooper())

    fun cast(device: CastDevice) {
        val manager = DlnaCastManager
        val control = manager.controlPoint
        val service = manager.findAVTransport(device)
        if (control == null || service == null) {
            notifyFailure("设备不在线，请重新搜索")
            return
        }
        control.execute(setUriAction(control, service))
    }

    private fun setUriAction(control: ControlPoint, service: RemoteService) =
        object : SetAVTransportURI(service, video.url, buildMetaData()) {
            override fun success(invocation: ActionInvocation<*>) {
                control.execute(playAction(control, service))
            }

            override fun failure(invocation: ActionInvocation<*>, operation: UpnpResponse?, msg: String?) {
                notifyFailure(msg)
            }
        }

    private fun playAction(control: ControlPoint, service: RemoteService) =
        object : Play(service) {
            override fun success(invocation: ActionInvocation<*>) {
                if (video.position > 0) control.execute(seekAction(service)) else notifySuccess()
            }

            override fun failure(invocation: ActionInvocation<*>, operation: UpnpResponse?, msg: String?) {
                notifyFailure(msg)
            }
        }

    private fun seekAction(service: RemoteService) =
        object : Seek(service, SeekMode.REL_TIME, formatMs(video.position)) {
            override fun success(invocation: ActionInvocation<*>) {
                notifySuccess()
            }

            override fun failure(invocation: ActionInvocation<*>, operation: UpnpResponse?, msg: String?) {
                notifyFailure(msg)
            }
        }

    /** 元数据照蜂米：VideoItem + video 协议信息，请求头塞进 DC.DESCRIPTION（少数盒子会读） */
    private fun buildMetaData(): String = runCatching {
        val content = DIDLContent()
        val item = VideoItem(
            "0",
            "-1",
            video.name,
            "",
            Res(ProtocolInfo("http-get:*:video/*:*"), 0L, video.url),
        )
        if (video.headers.isNotEmpty()) {
            item.addProperty(DIDLObject.Property.DC.DESCRIPTION(Gson().toJson(video.headers)))
        }
        content.addItem(item)
        DIDLParser().generate(content)
    }.getOrDefault("")

    private fun notifySuccess() {
        mainHandler.post { callback(Result.success(Unit)) }
    }

    private fun notifyFailure(msg: String?) {
        mainHandler.post { callback(Result.failure(CastException(msg ?: "投放失败"))) }
    }

    private fun formatMs(ms: Long): String {
        if (ms <= 0) return "00:00:00"
        val seconds = ms / 1000
        return String.format(Locale.US, "%02d:%02d:%02d", seconds / 3600, (seconds % 3600) / 60, seconds % 60)
    }
}

class CastException(message: String) : Exception(message)
