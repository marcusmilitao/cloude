package br.com.acordazumbi.core

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/**
 * Uma ponta de WebSocket, só com mensagens de texto. O envio nunca bloqueia quem chama:
 * mensagens comuns entram em fila; o quadro do jogo ([latest]) é substituído pelo mais novo se a rede atrasar.
 */
class WebSocketLink(private val socket: Socket, private val input: InputStream, private val output: OutputStream, private val masked: Boolean) {
    private val lock = Object()
    private val queue = ArrayDeque<Pair<Int, ByteArray>>()
    private var frame: ByteArray? = null
    @Volatile var open = true; private set
    private val random = SecureRandom()

    init {
        thread(isDaemon = true, name = "ws-envio") { runCatching { writeLoop() }; close() }
    }

    fun send(text: String) = push(TEXT, text.toByteArray())

    fun latest(text: String) = synchronized(lock) {
        frame = text.toByteArray()
        lock.notifyAll()
    }

    private fun push(op: Int, data: ByteArray) {
        synchronized(lock) {
            if (queue.size < 500) {
                queue.addLast(op to data)
                lock.notifyAll()
                return
            }
        }
        close() // A outra ponta parou de ler.
    }

    private fun writeLoop() {
        while (true) {
            val (op, data) = synchronized(lock) {
                while (open && queue.isEmpty() && frame == null) lock.wait()
                if (!open) return
                queue.removeFirstOrNull() ?: (TEXT to frame!!).also { frame = null }
            }
            output.write(encode(op, data))
            output.flush()
        }
    }

    private fun encode(op: Int, data: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(data.size + 14)
        val flag = if (masked) 0x80 else 0
        out.write(0x80 or op)
        when {
            data.size < 126 -> out.write(flag or data.size)
            data.size < 65536 -> { out.write(flag or 126); out.write(data.size shr 8); out.write(data.size) }
            else -> { out.write(flag or 127); repeat(4) { out.write(0) }; for (s in 24 downTo 0 step 8) out.write(data.size shr s) }
        }
        if (!masked) out.write(data) else {
            val key = ByteArray(4).also(random::nextBytes)
            out.write(key)
            out.write(ByteArray(data.size) { (data[it].toInt() xor key[it % 4].toInt()).toByte() })
        }
        return out.toByteArray()
    }

    /** Lê até a conexão cair. Roda na thread de quem chama. */
    fun readLoop(onText: (String) -> Unit) {
        try {
            val d = DataInputStream(input)
            val message = ByteArrayOutputStream()
            while (open) {
                val b0 = d.readUnsignedByte()
                val b1 = d.readUnsignedByte()
                val size = when (val n = b1 and 0x7f) {
                    126 -> d.readUnsignedShort().toLong()
                    127 -> d.readLong()
                    else -> n.toLong()
                }
                if (size < 0 || size + message.size() > MAX_MESSAGE) throw IOException("mensagem grande demais")
                val key = if (b1 and 0x80 != 0) ByteArray(4).also(d::readFully) else null
                val data = ByteArray(size.toInt()).also(d::readFully)
                if (key != null) for (i in data.indices) data[i] = (data[i].toInt() xor key[i % 4].toInt()).toByte()
                when (b0 and 0x0f) {
                    0, TEXT -> {
                        message.write(data)
                        if (b0 and 0x80 != 0) { onText(message.toString("UTF-8")); message.reset() }
                    }
                    CLOSE -> return
                    PING -> push(PONG, data)
                }
            }
        } catch (_: IOException) {
        } finally {
            close()
        }
    }

    fun close() {
        synchronized(lock) { open = false; lock.notifyAll() }
        runCatching { socket.close() }
    }

    companion object {
        private const val TEXT = 1
        private const val CLOSE = 8
        private const val PING = 9
        private const val PONG = 10
        const val MAX_MESSAGE = 1_500_000

        fun accept(key: String): String = Base64.getEncoder().encodeToString(
            MessageDigest.getInstance("SHA-1").digest((key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").toByteArray()))

        /** Abre uma conexão como cliente (o segundo celular). */
        fun connect(host: String, port: Int): WebSocketLink {
            val s = Socket()
            try {
                s.connect(InetSocketAddress(host, port), 4000)
                s.tcpNoDelay = true
                s.soTimeout = 5000
                val key = Base64.getEncoder().encodeToString(ByteArray(16).also(SecureRandom()::nextBytes))
                s.getOutputStream().write(("GET /ws HTTP/1.1\r\nHost: $host:$port\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n" +
                    "Sec-WebSocket-Key: $key\r\nSec-WebSocket-Version: 13\r\n\r\n").toByteArray())
                val input = s.getInputStream().buffered()
                val head = readHead(input) ?: throw IOException("sem resposta")
                if (!head.first().contains(" 101 ") || head.none { it.endsWith(accept(key)) }) throw IOException("não é o jogo")
                s.soTimeout = 0
                return WebSocketLink(s, input, s.getOutputStream(), true)
            } catch (e: IOException) {
                s.close()
                throw e
            }
        }

        fun readHead(input: InputStream): List<String>? {
            val out = ByteArrayOutputStream()
            var last = 0
            while (true) {
                val b = input.read()
                if (b < 0 || out.size() > 16_000) return null
                out.write(b)
                last = (last shl 8) or b
                if (last == 0x0d0a0d0a) return out.toString("ISO-8859-1").trimEnd().split("\r\n")
            }
        }
    }
}

/** Entrega a página do jogo e aceita conexões, só dentro da rede local. */
class LocalServer(private val asset: (String) -> ByteArray?, firstPort: Int = 8080, private val onLink: (WebSocketLink) -> Unit) {
    private val server: ServerSocket = open(firstPort)
    private val sockets = CopyOnWriteArrayList<Socket>()
    val port get() = server.localPort

    init {
        thread(isDaemon = true, name = "servidor") {
            while (!server.isClosed) {
                val s = try { server.accept() } catch (_: IOException) { break }
                if (sockets.size >= MAX_CONNECTIONS || !local(s.inetAddress)) { s.close(); continue }
                sockets += s
                thread(isDaemon = true, name = "conexao") {
                    try { serve(s) } catch (_: IOException) {} finally { sockets -= s; runCatching { s.close() } }
                }
            }
        }
    }

    private fun serve(s: Socket) {
        s.tcpNoDelay = true
        s.soTimeout = 10_000
        val input = s.getInputStream().buffered()
        val out = s.getOutputStream()
        while (true) {
            val head = try { WebSocketLink.readHead(input) } catch (_: SocketTimeoutException) { null } ?: return
            val request = head.first().split(" ")
            val headers = head.drop(1).associate { it.substringBefore(":").trim().lowercase() to it.substringAfter(":").trim() }
            val host = headers["host"].orEmpty()
            // Um site da internet não pode usar o navegador da casa para falar com o jogo.
            if (request.size < 3 || request[0] != "GET" || !host.substringBefore(":").matches(HOST)) return reply(out, "403 Forbidden", "text/plain", ByteArray(0))
            val path = request[1].substringBefore("?")
            if (path == "/ws") {
                val key = headers["sec-websocket-key"]
                val origin = headers["origin"]
                if (key == null || origin != null && origin != "http://$host") return reply(out, "403 Forbidden", "text/plain", ByteArray(0))
                out.write(("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n" +
                    "Sec-WebSocket-Accept: ${WebSocketLink.accept(key)}\r\n\r\n").toByteArray())
                s.soTimeout = 0
                onLink(WebSocketLink(s, input, out, false))
                return
            }
            val name = if (path == "/") "index.html" else path.drop(1)
            val body = if (name.matches(FILE)) asset(name) else null
            if (body == null) reply(out, "404 Not Found", "text/plain", ByteArray(0))
            else reply(out, "200 OK", if (name.endsWith(".js")) "application/javascript; charset=utf-8" else "text/html; charset=utf-8", body)
        }
    }

    private fun reply(out: OutputStream, status: String, type: String, body: ByteArray) {
        out.write(("HTTP/1.1 $status\r\nContent-Type: $type\r\nContent-Length: ${body.size}\r\nCache-Control: no-store\r\n\r\n").toByteArray() + body)
        out.flush()
    }

    fun close() {
        runCatching { server.close() }
        sockets.forEach { runCatching { it.close() } }
    }

    private companion object {
        const val MAX_CONNECTIONS = 24
        val HOST = Regex("localhost|\\d+\\.\\d+\\.\\d+\\.\\d+")
        val FILE = Regex("[a-z]+\\.(html|js)")

        /** Endereço privado, ou da mesma sub-rede deste aparelho (há redes Wi-Fi com faixas incomuns). */
        fun local(a: InetAddress) = a.isLoopbackAddress || a.isSiteLocalAddress || a.isLinkLocalAddress ||
            NetworkInterface.getNetworkInterfaces().toList().any { n -> n.interfaceAddresses.any { sameNet(it.address.address, a.address, it.networkPrefixLength.toInt()) } }

        fun sameNet(mine: ByteArray, other: ByteArray, bits: Int) = mine.size == other.size && bits >= 8 &&
            (0 until bits).all { (mine[it / 8].toInt() xor other[it / 8].toInt()) shr (7 - it % 8) and 1 == 0 }

        fun open(first: Int): ServerSocket {
            for (p in (first until first + 10) + 0) {
                val s = ServerSocket()
                try { s.reuseAddress = true; s.bind(InetSocketAddress(p)); return s } catch (_: IOException) { s.close() }
            }
            throw IOException("nenhuma porta livre")
        }
    }
}

/** Faz um celular achar o outro na rede sem digitar o endereço. */
object Discovery {
    const val PORT = 47474
    private const val ASK = "ACORDA?"
    private const val ANSWER = "ACORDA!"
    /** Redes de operadora também usam endereços privados, mas a TV não chega nelas. */
    private val MOBILE = Regex("^(rmnet|ccmni|pdp|wwan)")

    class Beacon(tcpPort: Int, port: Int = PORT) {
        private val socket = runCatching { DatagramSocket(null).apply { reuseAddress = true; bind(InetSocketAddress(port)) } }.getOrNull()

        init {
            if (socket != null) thread(isDaemon = true, name = "farol") {
                val p = DatagramPacket(ByteArray(64), 64)
                while (!socket.isClosed) try {
                    p.length = 64
                    socket.receive(p)
                    if (String(p.data, 0, p.length) == ASK) {
                        val answer = "$ANSWER$tcpPort".toByteArray()
                        socket.send(DatagramPacket(answer, answer.size, p.socketAddress))
                    }
                } catch (_: IOException) {}
            }
        }

        fun close() { socket?.close() }
    }

    /** Bloqueia por até [millis]. Devolve endereço e porta do primeiro jogo que responder. */
    fun find(millis: Int = 3000, port: Int = PORT): Pair<String, Int>? {
        val targets = NetworkInterface.getNetworkInterfaces().toList().flatMap { n -> n.interfaceAddresses.mapNotNull { it.broadcast } } +
            InetAddress.getByName("255.255.255.255")
        val ask = ASK.toByteArray()
        DatagramSocket().use { s ->
            s.broadcast = true
            s.soTimeout = 500
            val end = System.nanoTime() + millis * 1_000_000L
            val p = DatagramPacket(ByteArray(64), 64)
            while (System.nanoTime() < end) {
                for (t in targets) runCatching { s.send(DatagramPacket(ask, ask.size, t, port)) }
                try {
                    p.length = 64
                    s.receive(p)
                    val text = String(p.data, 0, p.length)
                    if (text.startsWith(ANSWER)) text.removePrefix(ANSWER).toIntOrNull()?.let { return p.address.hostAddress!! to it }
                } catch (_: IOException) {}
            }
        }
        return null
    }

    /** Endereço deste aparelho no Wi-Fi (ou no ponto de acesso que ele criou). */
    fun address(): String? = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
        .filter { runCatching { it.isUp && !it.isLoopback && !it.isPointToPoint && !MOBILE.containsMatchIn(it.name) }.getOrDefault(false) }
        .sortedBy { if (it.name.startsWith("wlan")) 0 else if (it.name.startsWith("ap") || it.name.startsWith("swlan")) 1 else 2 }
        .flatMap { it.inetAddresses.toList() }
        .filter { it is java.net.Inet4Address && !it.isLoopbackAddress }
        .let { all -> all.firstOrNull { it.isSiteLocalAddress } ?: all.firstOrNull() }?.hostAddress
}
