package com.example.engine

import android.util.Base64
import com.example.model.ProxyItem
import com.example.model.ProxyScheme
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.util.Collections
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

data class RelayUpstreamSpec(
    val proxy: ProxyItem,
    val useTlsUpstream: Boolean = false
)

/**
 * High-speed local loopback HTTP proxy (127.0.0.1:<port>) so Android WebView ProxyController
 * reliably tunnels through HTTP, HTTPS, and SOCKS5 proxies (with or without auth).
 */
object LocalProxyRelay {

    private val lock = Any()
    private val workerPool = Executors.newCachedThreadPool { runnable ->
        Thread(runnable, "jz-proxy-relay").apply { isDaemon = true }
    }

    @Volatile
    private var activeSpec: RelayUpstreamSpec? = null

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var boundPort: Int = 0

    fun startOrUpdate(proxy: ProxyItem, useTlsUpstream: Boolean): Int {
        synchronized(lock) {
            activeSpec = RelayUpstreamSpec(proxy, useTlsUpstream)
            val existing = serverSocket
            if (existing != null && !existing.isClosed && boundPort > 0) {
                return boundPort
            }
            val ss = ServerSocket(0, 128, InetAddress.getByName("127.0.0.1"))
            serverSocket = ss
            boundPort = ss.localPort
            workerPool.execute { acceptLoop(ss) }
            return boundPort
        }
    }

    fun stop() {
        synchronized(lock) {
            activeSpec = null
            runCatching { serverSocket?.close() }
            serverSocket = null
            boundPort = 0
        }
    }

    fun <T> withTempRelay(spec: RelayUpstreamSpec, block: (Int) -> T): T {
        val tempServer = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        val tempPort = tempServer.localPort
        val activeClients = Collections.synchronizedSet(mutableSetOf<Socket>())
        workerPool.execute {
            while (!tempServer.isClosed) {
                try {
                    val client = tempServer.accept()
                    activeClients.add(client)
                    workerPool.execute {
                        try {
                            handleClient(client, spec)
                        } finally {
                            activeClients.remove(client)
                        }
                    }
                } catch (_: Exception) {
                    if (tempServer.isClosed) break
                }
            }
        }
        return try {
            block(tempPort)
        } finally {
            runCatching { tempServer.close() }
            val snapshot = synchronized(activeClients) { activeClients.toList() }
            snapshot.forEach { runCatching { it.close() } }
        }
    }

    private fun acceptLoop(ss: ServerSocket) {
        while (!ss.isClosed) {
            try {
                val client = ss.accept()
                workerPool.execute { handleClient(client, activeSpec) }
            } catch (_: Exception) {
                if (ss.isClosed) break
            }
        }
    }

    private fun handleClient(client: Socket, overrideSpec: RelayUpstreamSpec?) {
        var upstream: Socket? = null
        try {
            client.soTimeout = 20_000
            client.tcpNoDelay = true
            val clientIn = client.getInputStream()
            val clientOut = client.getOutputStream()

            val (headerBytes, leftoverBytes) = readHttpHeaderAndLeftover(clientIn) ?: return
            val headerText = String(headerBytes, Charsets.ISO_8859_1)
            val lines = headerText.split("\r\n")
            val requestLine = lines.firstOrNull().orEmpty()
            val parts = requestLine.split(" ")
            if (parts.size < 3) return

            val method = parts[0].uppercase()
            val target = parts[1]
            val version = parts[2]
            val spec = overrideSpec ?: activeSpec ?: run {
                writeSimpleError(clientOut, 502, "No active proxy")
                return
            }

            if (method == "CONNECT") {
                val (targetHost, targetPort) = parseHostPort(target, 443)
                if (targetHost.isBlank()) {
                    writeSimpleError(clientOut, 400, "Invalid CONNECT target")
                    return
                }
                upstream = openTunnelToTarget(spec, targetHost, targetPort)
                clientOut.write("HTTP/1.1 200 Connection Established\r\n\r\n".toByteArray(Charsets.ISO_8859_1))
                clientOut.flush()

                if (leftoverBytes.isNotEmpty()) {
                    upstream.getOutputStream().apply {
                        write(leftoverBytes)
                        flush()
                    }
                }

                client.soTimeout = 35_000
                upstream.soTimeout = 35_000
                bridgeSockets(client, upstream)
            } else {
                val uri = runCatching { URI(target) }.getOrNull()
                val hostHeader = lines.drop(1)
                    .firstOrNull { it.startsWith("Host:", ignoreCase = true) }
                    ?.substringAfter(":")
                    ?.trim()
                val rawHostPort = uri?.authority?.takeIf { it.isNotBlank() } ?: hostHeader.orEmpty()
                val (targetHost, targetPort) = parseHostPort(
                    rawHostPort,
                    if (uri?.scheme.equals("https", ignoreCase = true)) 443 else 80
                )
                if (targetHost.isBlank()) {
                    writeSimpleError(clientOut, 400, "Missing target host")
                    return
                }

                if (spec.proxy.scheme == ProxyScheme.SOCKS5) {
                    upstream = openSocks5Socket(spec.proxy, targetHost, targetPort)
                    val path = buildString {
                        val p = uri?.rawPath?.takeIf { it.isNotEmpty() } ?: "/"
                        append(p)
                        if (!uri?.rawQuery.isNullOrEmpty()) {
                            append("?").append(uri?.rawQuery)
                        }
                    }
                    val rewritten = buildString {
                        append("$method $path $version\r\n")
                        lines.drop(1).forEach { line ->
                            if (line.isNotEmpty() &&
                                !line.startsWith("Proxy-Connection:", ignoreCase = true) &&
                                !line.startsWith("Proxy-Authorization:", ignoreCase = true) &&
                                !line.startsWith("Connection:", ignoreCase = true)
                            ) {
                                append(line).append("\r\n")
                            }
                        }
                        append("Connection: close\r\n\r\n")
                    }
                    val upOut = upstream.getOutputStream()
                    upOut.write(rewritten.toByteArray(Charsets.ISO_8859_1))
                    if (leftoverBytes.isNotEmpty()) upOut.write(leftoverBytes)
                    upOut.flush()
                } else {
                    upstream = openUpstreamProxySocket(spec)
                    val injected = buildString {
                        append(requestLine).append("\r\n")
                        lines.drop(1).forEach { line ->
                            if (line.isNotEmpty() &&
                                !line.startsWith("Proxy-Authorization:", ignoreCase = true) &&
                                !line.startsWith("Proxy-Connection:", ignoreCase = true) &&
                                !line.startsWith("Connection:", ignoreCase = true)
                            ) {
                                append(line).append("\r\n")
                            }
                        }
                        if (spec.proxy.hasAuth) {
                            append("Proxy-Authorization: ").append(basicProxyAuth(spec.proxy)).append("\r\n")
                        }
                        append("Proxy-Connection: close\r\n")
                        append("Connection: close\r\n\r\n")
                    }
                    val upOut = upstream.getOutputStream()
                    upOut.write(injected.toByteArray(Charsets.ISO_8859_1))
                    if (leftoverBytes.isNotEmpty()) upOut.write(leftoverBytes)
                    upOut.flush()
                }

                client.soTimeout = 35_000
                upstream.soTimeout = 35_000
                bridgeSockets(client, upstream)
            }
        } catch (e: Exception) {
            runCatching {
                writeSimpleError(client.getOutputStream(), 502, e.message ?: "Proxy tunnel failed")
            }
        } finally {
            runCatching { client.close() }
            runCatching { upstream?.close() }
        }
    }

    fun probeTunnelHandshake(
        spec: RelayUpstreamSpec,
        targetHost: String = "www.instagram.com",
        targetPort: Int = 443
    ) {
        openTunnelToTarget(spec, targetHost, targetPort).use { /* Handshake + CONNECT/SOCKS5 verified */ }
    }

    fun openTunnelToTarget(
        spec: RelayUpstreamSpec,
        targetHost: String,
        targetPort: Int
    ): Socket {
        return when (spec.proxy.scheme) {
            ProxyScheme.SOCKS5 -> openSocks5Socket(spec.proxy, targetHost, targetPort)
            ProxyScheme.HTTP, ProxyScheme.HTTPS -> openHttpConnectSocket(spec, targetHost, targetPort)
        }
    }

    private fun resolveBestSocketAddress(host: String, port: Int): InetSocketAddress {
        val all = runCatching { InetAddress.getAllByName(host) }.getOrNull()
        val chosen = all?.firstOrNull { it is Inet4Address } ?: all?.firstOrNull()
        return if (chosen != null) InetSocketAddress(chosen, port) else InetSocketAddress(host, port)
    }

    private fun resolveTargetIpv4Bytes(host: String): ByteArray? {
        return runCatching {
            InetAddress.getAllByName(host).firstOrNull { it is Inet4Address }?.address
        }.getOrNull()
    }

    private class Socks5ConnectException(
        val replyCode: Int,
        message: String
    ) : IOException(message)

    private fun openUpstreamProxySocket(spec: RelayUpstreamSpec): Socket {
        val raw = Socket()
        raw.tcpNoDelay = true
        raw.connect(resolveBestSocketAddress(spec.proxy.host, spec.proxy.port), 4_500)
        raw.soTimeout = 5_500
        return if (spec.proxy.scheme == ProxyScheme.HTTPS && spec.useTlsUpstream) {
            val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
            (factory.createSocket(raw, spec.proxy.host, spec.proxy.port, true) as SSLSocket).apply {
                startHandshake()
            }
        } else {
            raw
        }
    }

    private fun openHttpConnectSocket(
        spec: RelayUpstreamSpec,
        targetHost: String,
        targetPort: Int
    ): Socket {
        val sock = openUpstreamProxySocket(spec)
        try {
            val out = sock.getOutputStream()
            val req = buildString {
                append("CONNECT $targetHost:$targetPort HTTP/1.1\r\n")
                append("Host: $targetHost:$targetPort\r\n")
                if (spec.proxy.hasAuth) {
                    append("Proxy-Authorization: ").append(basicProxyAuth(spec.proxy)).append("\r\n")
                }
                append("Proxy-Connection: Keep-Alive\r\n\r\n")
            }
            out.write(req.toByteArray(Charsets.ISO_8859_1))
            out.flush()

            val (respBytes, _) = readHttpHeaderAndLeftover(sock.getInputStream())
                ?: throw IOException("Proxy closed connection during CONNECT")
            val statusLine = String(respBytes, Charsets.ISO_8859_1).substringBefore("\r\n")
            val statusCode = statusLine.split(" ").getOrNull(1)?.toIntOrNull() ?: 0
            if (statusCode == 407) {
                throw IOException("Wrong Proxy Username or Password (407)")
            }
            if (statusCode !in 200..299) {
                throw IOException("Proxy CONNECT failed ($statusLine)")
            }
            return sock
        } catch (e: Exception) {
            runCatching { sock.close() }
            throw e
        }
    }

    fun openSocks5Socket(
        proxy: ProxyItem,
        targetHost: String,
        targetPort: Int
    ): Socket {
        val literalIpv4 = parseIpv4Literal(targetHost)
        return try {
            openSocks5Attempt(proxy, targetHost, targetPort, literalIpv4)
        } catch (e: Socks5ConnectException) {
            if (literalIpv4 == null && e.replyCode in setOf(0x01, 0x03, 0x04)) {
                val resolvedIpv4 = resolveTargetIpv4Bytes(targetHost)
                if (resolvedIpv4 != null) {
                    return openSocks5Attempt(proxy, targetHost, targetPort, resolvedIpv4)
                }
            }
            throw e
        }
    }

    private fun openSocks5Attempt(
        proxy: ProxyItem,
        targetHost: String,
        targetPort: Int,
        ipv4Override: ByteArray?
    ): Socket {
        val sock = Socket()
        sock.tcpNoDelay = true
        sock.connect(resolveBestSocketAddress(proxy.host, proxy.port), 4_500)
        sock.soTimeout = 5_500
        try {
            val input = sock.getInputStream()
            val out = sock.getOutputStream()

            val greeting = if (proxy.hasAuth) {
                byteArrayOf(0x05, 0x02, 0x00, 0x02)
            } else {
                byteArrayOf(0x05, 0x01, 0x00)
            }
            out.write(greeting)
            out.flush()

            val methodResp = readExact(input, 2)
            if (methodResp[0].toInt() != 0x05) {
                throw IOException("Not a valid SOCKS5 server")
            }
            val selectedMethod = methodResp[1].toInt() and 0xFF
            when (selectedMethod) {
                0x00 -> Unit
                0x02 -> {
                    if (!proxy.hasAuth) {
                        throw IOException("SOCKS5 proxy requires Username & Password")
                    }
                    val uBytes = proxy.username.toByteArray(Charsets.UTF_8)
                    val pBytes = proxy.password.toByteArray(Charsets.UTF_8)
                    if (uBytes.size > 255 || pBytes.size > 255) {
                        throw IOException("SOCKS5 credentials too long")
                    }
                    val authPacket = ByteArray(3 + uBytes.size + pBytes.size)
                    authPacket[0] = 0x01
                    authPacket[1] = uBytes.size.toByte()
                    System.arraycopy(uBytes, 0, authPacket, 2, uBytes.size)
                    authPacket[2 + uBytes.size] = pBytes.size.toByte()
                    System.arraycopy(pBytes, 0, authPacket, 3 + uBytes.size, pBytes.size)
                    out.write(authPacket)
                    out.flush()

                    val authResp = readExact(input, 2)
                    if ((authResp[1].toInt() and 0xFF) != 0x00) {
                        throw IOException("Wrong SOCKS5 Username or Password (407)")
                    }
                }
                0xFF -> throw IOException("SOCKS5 authentication rejected by proxy")
                else -> throw IOException("Unsupported SOCKS5 auth method: $selectedMethod")
            }

            val req = if (ipv4Override != null) {
                ByteArray(10).apply {
                    this[0] = 0x05
                    this[1] = 0x01 // CONNECT
                    this[2] = 0x00
                    this[3] = 0x01 // IPv4
                    System.arraycopy(ipv4Override, 0, this, 4, 4)
                    this[8] = ((targetPort shr 8) and 0xFF).toByte()
                    this[9] = (targetPort and 0xFF).toByte()
                }
            } else {
                val hostBytes = targetHost.toByteArray(Charsets.US_ASCII)
                if (hostBytes.size > 255) {
                    throw IOException("Target hostname too long")
                }
                ByteArray(7 + hostBytes.size).apply {
                    this[0] = 0x05
                    this[1] = 0x01 // CONNECT
                    this[2] = 0x00
                    this[3] = 0x03 // DOMAINNAME (zero DNS leak)
                    this[4] = hostBytes.size.toByte()
                    System.arraycopy(hostBytes, 0, this, 5, hostBytes.size)
                    this[5 + hostBytes.size] = ((targetPort shr 8) and 0xFF).toByte()
                    this[6 + hostBytes.size] = (targetPort and 0xFF).toByte()
                }
            }
            out.write(req)
            out.flush()

            val replyHeader = readExact(input, 4)
            if (replyHeader[0].toInt() != 0x05) {
                throw IOException("Invalid SOCKS5 CONNECT reply")
            }
            val rep = replyHeader[1].toInt() and 0xFF
            if (rep != 0x00) {
                val reason = when (rep) {
                    0x01 -> "General SOCKS failure"
                    0x02 -> "Connection not allowed by ruleset"
                    0x03 -> "Network unreachable"
                    0x04 -> "Host unreachable"
                    0x05 -> "Connection refused"
                    0x06 -> "TTL expired"
                    else -> "Error code $rep"
                }
                throw Socks5ConnectException(rep, "SOCKS5 tunnel failed: $reason")
            }

            val atyp = replyHeader[3].toInt() and 0xFF
            when (atyp) {
                0x01 -> readExact(input, 4 + 2)
                0x03 -> {
                    val len = readExact(input, 1)[0].toInt() and 0xFF
                    readExact(input, len + 2)
                }
                0x04 -> readExact(input, 16 + 2)
                else -> throw IOException("Unknown SOCKS5 address type: $atyp")
            }
            return sock
        } catch (e: Exception) {
            runCatching { sock.close() }
            throw e
        }
    }

    private fun parseIpv4Literal(host: String): ByteArray? {
        val parts = host.split(".")
        if (parts.size != 4) return null
        val bytes = ByteArray(4)
        for (i in 0 until 4) {
            val v = parts[i].toIntOrNull() ?: return null
            if (v !in 0..255) return null
            bytes[i] = v.toByte()
        }
        return bytes
    }

    private fun bridgeSockets(a: Socket, b: Socket) {
        val t1 = workerPool.submit {
            pump(a.getInputStream(), b.getOutputStream())
            runCatching { b.shutdownOutput() }
        }
        try {
            pump(b.getInputStream(), a.getOutputStream())
            runCatching { a.shutdownOutput() }
        } finally {
            runCatching { t1.get(1_200, TimeUnit.MILLISECONDS) }
            runCatching { a.close() }
            runCatching { b.close() }
        }
    }

    private fun pump(input: InputStream, output: OutputStream) {
        val buf = ByteArray(32 * 1024)
        try {
            while (true) {
                val read = input.read(buf)
                if (read == -1) break
                output.write(buf, 0, read)
                output.flush()
            }
        } catch (_: Exception) {
            // Stream closed or socket timed out
        }
    }

    private fun readHttpHeaderAndLeftover(input: InputStream): Pair<ByteArray, ByteArray>? {
        val out = ByteArrayOutputStream(1024)
        val chunk = ByteArray(4096)
        while (out.size() < 65_536) {
            val n = input.read(chunk)
            if (n == -1) {
                return if (out.size() == 0) null else (out.toByteArray() to ByteArray(0))
            }
            val prevSize = out.size()
            out.write(chunk, 0, n)
            val all = out.toByteArray()
            val scanStart = (prevSize - 3).coerceAtLeast(0)
            for (i in scanStart until (all.size - 3)) {
                if (all[i] == '\r'.code.toByte() &&
                    all[i + 1] == '\n'.code.toByte() &&
                    all[i + 2] == '\r'.code.toByte() &&
                    all[i + 3] == '\n'.code.toByte()
                ) {
                    val headerEnd = i + 4
                    val headers = all.copyOfRange(0, headerEnd)
                    val leftover = if (headerEnd < all.size) all.copyOfRange(headerEnd, all.size) else ByteArray(0)
                    return headers to leftover
                }
            }
        }
        throw IOException("HTTP header too large")
    }

    private fun readExact(input: InputStream, len: Int): ByteArray {
        val buf = ByteArray(len)
        var offset = 0
        while (offset < len) {
            val r = input.read(buf, offset, len - offset)
            if (r == -1) throw EOFException("Unexpected EOF from SOCKS5 proxy")
            offset += r
        }
        return buf
    }

    private fun parseHostPort(raw: String, defaultPort: Int): Pair<String, Int> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return "" to defaultPort
        if (trimmed.startsWith("[")) {
            val endBracket = trimmed.indexOf(']')
            if (endBracket > 0) {
                val host = trimmed.substring(1, endBracket)
                val portPart = trimmed.substring(endBracket + 1).removePrefix(":")
                return host to (portPart.toIntOrNull() ?: defaultPort)
            }
        }
        val colonIdx = trimmed.lastIndexOf(':')
        return if (colonIdx > 0) {
            val host = trimmed.substring(0, colonIdx)
            val port = trimmed.substring(colonIdx + 1).toIntOrNull() ?: defaultPort
            host to port
        } else {
            trimmed to defaultPort
        }
    }

    private fun basicProxyAuth(proxy: ProxyItem): String {
        val raw = "${proxy.username}:${proxy.password}".toByteArray(Charsets.UTF_8)
        return "Basic " + Base64.encodeToString(raw, Base64.NO_WRAP)
    }

    private fun writeSimpleError(out: OutputStream, code: Int, message: String) {
        val body = message.toByteArray(Charsets.UTF_8)
        val header = "HTTP/1.1 $code Proxy Error\r\nContent-Type: text/plain\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n"
        out.write(header.toByteArray(Charsets.ISO_8859_1))
        out.write(body)
        out.flush()
    }
}
