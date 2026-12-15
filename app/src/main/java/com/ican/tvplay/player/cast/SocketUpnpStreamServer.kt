package com.ican.tvplay.player.cast

import org.jupnp.model.message.Connection
import org.jupnp.model.message.StreamRequestMessage
import org.jupnp.model.message.StreamResponseMessage
import org.jupnp.model.message.UpnpHeaders
import org.jupnp.model.message.UpnpMessage
import org.jupnp.model.message.UpnpRequest
import org.jupnp.protocol.ProtocolFactory
import org.jupnp.transport.Router
import org.jupnp.transport.spi.InitializationException
import org.jupnp.transport.spi.StreamServer
import org.jupnp.transport.spi.StreamServerConfiguration
import org.jupnp.transport.spi.UpnpStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.nio.charset.StandardCharsets
import java.util.Locale

/**
 * jupnp 的 HTTP 服务端实现（照抄蜂米 `dlna/SocketHttpStreamServer`）。
 *
 * jupnp 默认 StreamServer 依赖 Servlet 容器，Android 上没有，
 * 蜂米用裸 ServerSocket 自己解析 HTTP 请求交给 Router，这里同样照搬（含各项体积上限防护）。
 */
class SocketUpnpStreamServer(private val configuration: Configuration) :
    StreamServer<SocketUpnpStreamServer.Configuration> {

    private val sockets = HashSet<Socket>()
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var stopped = false
    private var router: Router? = null

    override fun getConfiguration(): Configuration = configuration

    override fun `init`(bindAddress: InetAddress, router: Router) {
        this.router = router
        try {
            serverSocket = ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress(bindAddress, configuration.getListenPort()), 50)
            }
        } catch (e: IOException) {
            throw InitializationException("Could not bind HTTP server socket on $bindAddress", e)
        }
    }

    override fun getPort(): Int = serverSocket?.localPort ?: -1

    override fun stop() {
        synchronized(sockets) {
            stopped = true
            sockets.forEach { closeQuietly(it) }
            sockets.clear()
        }
        runCatching { serverSocket?.close() }
    }

    override fun run() {
        while (!stopped) {
            var socket: Socket? = null
            try {
                val accepted = serverSocket?.accept() ?: break
                socket = accepted
                if (!dispatch(accepted)) break
                socket = null
            } catch (e: SocketException) {
                break
            } catch (e: IOException) {
                // 单个连接读失败不影响监听循环
            } finally {
                socket?.let { release(it) }
            }
        }
    }

    private fun dispatch(socket: Socket): Boolean {
        synchronized(sockets) {
            if (stopped) return false
            sockets.add(socket)
        }
        socket.soTimeout = 30_000
        router?.received(SocketUpnpStream(socket))
        return true
    }

    private fun release(socket: Socket) {
        synchronized(sockets) { sockets.remove(socket) }
        closeQuietly(socket)
    }

    private fun closeQuietly(socket: Socket) {
        runCatching { socket.close() }
    }

    private inner class SocketUpnpStream(private val socket: Socket) :
        UpnpStream(requireNotNull(router).protocolFactory) {

        override fun run() {
            try {
                val request = readRequest() ?: return
                sendResponse(process(request))
            } catch (e: Exception) {
                responseException(e)
            } finally {
                synchronized(sockets) { sockets.remove(socket) }
                closeQuietly(socket)
            }
        }

        private fun readLine(input: InputStream): String {
            val sb = StringBuilder()
            var prev = -1
            while (true) {
                val b = input.read()
                if (b == -1) throw EOFException("Truncated HTTP line")
                if (prev == '\r'.code && b == '\n'.code) {
                    sb.deleteCharAt(sb.length - 1)
                    return sb.toString()
                }
                sb.append(b.toChar())
                if (sb.length > MAX_LINE_BYTES) throw IOException("HTTP line too long")
                prev = b
            }
        }

        private fun readRequest(): StreamRequestMessage? {
            val input = socket.getInputStream()
            val requestLine = readLine(input)
            val parts = requestLine.split(" ", limit = 3)
            if (requestLine.isEmpty() || parts.size < 2) return null
            val headers = readHeaders(input)
            val request = StreamRequestMessage(
                UpnpRequest.Method.getByHttpName(parts[0]),
                java.net.URI.create(parts[1]),
            )
            request.connection = SocketConnection(socket)
            request.headers = UpnpHeaders(headers)
            readBodyInto(input, request, headers)
            return request
        }

        private fun readHeaders(input: InputStream): Map<String, List<String>> {
            val headers = HashMap<String, MutableList<String>>()
            var size = 0
            while (true) {
                val line = readLine(input)
                if (line.isEmpty()) break
                size += line.length + 2
                if (size > MAX_HEADER_BYTES) throw IOException("HTTP headers too large")
                val colon = line.indexOf(':')
                if (colon < 0) continue
                val name = line.substring(0, colon).trim().lowercase(Locale.ROOT)
                headers.getOrPut(name) { ArrayList() }.add(line.substring(colon + 1).trim())
            }
            return headers
        }

        private fun readBodyInto(
            input: InputStream,
            message: StreamRequestMessage,
            headers: Map<String, List<String>>,
        ) {
            val length = readContentLength(headers)
            if (length == 0) return
            val body = ByteArray(length)
            var offset = 0
            while (offset < length) {
                val read = input.read(body, offset, length - offset)
                if (read == -1) break
                offset += read
            }
            if (offset != length) throw EOFException("Truncated HTTP body")
            if (message.isContentTypeMissingOrText) message.setBodyCharacters(body)
            else message.setBody(UpnpMessage.BodyType.BYTES, body)
        }

        private fun readContentLength(headers: Map<String, List<String>>): Int {
            if (headers.containsKey("transfer-encoding")) throw IOException("Unsupported Transfer-Encoding")
            val length = headers["content-length"].orEmpty()
            if (length.isEmpty()) return 0
            val declared = length[0].toLongOrNull() ?: throw IOException("Invalid Content-Length")
            if (length.size != 1 || declared < 0 || declared > MAX_BODY_BYTES) {
                throw IOException("Invalid Content-Length")
            }
            return declared.toInt()
        }

        private fun sendResponse(response: StreamResponseMessage?) {
            val output = socket.getOutputStream()
            writeResponse(output, response)
            output.flush()
            if (response != null) responseSent(response)
        }

        private fun writeResponse(output: OutputStream, message: StreamResponseMessage?) {
            if (message == null) {
                writeStatusLine(output, 404, "Not Found")
                writeHeader(output, "Content-Length", "0")
                writeEndHeaders(output)
                return
            }
            writeStatusLine(output, message.operation.statusCode, message.operation.statusMessage)
            message.headers.forEach { (name, values) ->
                if (name != null) values.forEach { writeHeader(output, name, it) }
            }
            val body = if (message.hasBody()) message.bodyBytes else null
            writeHeader(output, "Content-Length", (body?.size ?: 0).toString())
            writeEndHeaders(output)
            if (body != null && body.isNotEmpty()) output.write(body)
        }

        private fun writeStatusLine(output: OutputStream, code: Int, reason: String?) {
            output.write("HTTP/1.1 $code ${reason.orEmpty()}\r\n".toByteArray(StandardCharsets.ISO_8859_1))
        }

        private fun writeHeader(output: OutputStream, name: String, value: String) {
            output.write("$name: $value\r\n".toByteArray(StandardCharsets.ISO_8859_1))
        }

        private fun writeEndHeaders(output: OutputStream) {
            output.write("\r\n".toByteArray(StandardCharsets.ISO_8859_1))
        }
    }

    private class SocketConnection(private val socket: Socket) : Connection {

        override fun isOpen(): Boolean = !socket.isClosed

        override fun getRemoteAddress(): InetAddress = socket.inetAddress

        override fun getLocalAddress(): InetAddress = socket.localAddress
    }

    /** 监听端口取自 jupnp 传进来的 NetworkAddressFactory（蜂米同款） */
    // jupnp 的接口方法是 Java 的 getListenPort()，Kotlin 不能用 val 覆写，只能写成函数
    class Configuration(private val port: Int) : StreamServerConfiguration {
        override fun getListenPort(): Int = port
    }

    private companion object {
        private const val MAX_BODY_BYTES = 1024 * 1024
        private const val MAX_HEADER_BYTES = 64 * 1024
        private const val MAX_LINE_BYTES = 8 * 1024
    }
}
