package com.ican.tvplay.player.cast

import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.jupnp.model.message.StreamRequestMessage
import org.jupnp.model.message.StreamResponseMessage
import org.jupnp.model.message.UpnpHeaders
import org.jupnp.model.message.UpnpResponse
import org.jupnp.transport.spi.AbstractStreamClient
import org.jupnp.transport.spi.AbstractStreamClientConfiguration
import java.util.concurrent.Callable
import java.util.concurrent.ExecutorService
import java.util.concurrent.TimeUnit

/**
 * jupnp 的 HTTP 传输实现（照抄蜂米 `dlna/OkHttpStreamClient`）。
 *
 * jupnp 自带的 StreamClient 依赖 OkHttp 之外的 HTTP 栈，Android 上没有现成实现，
 * 蜂米也是自己写这一层：所有 SOAP / 设备描述请求都走项目已有的 OkHttp。
 */
class OkHttpUpnpStreamClient(private val configuration: Configuration) :
    AbstractStreamClient<OkHttpUpnpStreamClient.Configuration, Call>() {

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout((configuration.timeoutSeconds + 5).toLong(), TimeUnit.SECONDS)
        .readTimeout((configuration.timeoutSeconds + 5).toLong(), TimeUnit.SECONDS)
        .build()

    override fun getConfiguration(): Configuration = configuration

    override fun createRequest(requestMessage: StreamRequestMessage): Call {
        val operation = requestMessage.operation
        val method = operation.httpMethodName
        val builder = Request.Builder()
            .url(operation.uri.toString())
            .method(method, buildRequestBody(requestMessage, method))
        requestMessage.headers.forEach { (key, values) ->
            values.filterNotNull().forEach { builder.addHeader(key, it) }
        }
        if (requestMessage.headers["user-agent"] == null) {
            builder.header(
                "User-Agent",
                configuration.getUserAgentValue(requestMessage.udaMajorVersion, requestMessage.udaMinorVersion),
            )
        }
        return httpClient.newCall(builder.build())
    }

    private fun buildRequestBody(requestMessage: StreamRequestMessage, method: String): RequestBody? {
        if (requestMessage.hasBody()) {
            val bytes = requestMessage.bodyBytes
            if (bytes != null && bytes.isNotEmpty()) {
                val contentType = requestMessage.headers["content-type"]?.firstOrNull()
                return bytes.toRequestBody(contentType?.toMediaTypeOrNull())
            }
        }
        // POST / NOTIFY / PUT 必须带 body（哪怕空），OkHttp 不允许这几个方法传 null
        return if (method == "POST" || method == "NOTIFY" || method == "PUT") {
            ByteArray(0).toRequestBody(null)
        } else {
            null
        }
    }

    override fun createCallable(
        requestMessage: StreamRequestMessage,
        call: Call,
    ): Callable<StreamResponseMessage> = Callable {
        call.execute().use { response ->
            val message = StreamResponseMessage(UpnpResponse(response.code, response.message))
            val headers = UpnpHeaders()
            response.headers.names().forEach { name ->
                response.headers(name).forEach { value -> headers.add(name, value) }
            }
            message.headers = headers
            val bytes = response.body?.bytes()
            if (bytes != null && bytes.isNotEmpty()) message.setBodyCharacters(bytes)
            message
        }
    }

    override fun abort(call: Call) {
        call.cancel()
    }

    override fun logExecutionException(t: Throwable): Boolean = false

    override fun stop() {
        httpClient.dispatcher.executorService.shutdown()
        httpClient.connectionPool.evictAll()
    }

    class Configuration(executorService: ExecutorService) :
        AbstractStreamClientConfiguration(executorService)
}
