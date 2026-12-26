package br.com.acordazumbi.core

import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.net.HttpURLConnection
import java.net.Socket
import java.net.URI
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

class SessionTest {
    private val joins = CopyOnWriteArrayList<JoinRequest>()
    private val results = CopyOnWriteArrayList<StageResult>()
    private val session = Session({ if (it == "index.html") "oi".toByteArray() else null }, object : SessionListener {
        override fun onJoin(request: JoinRequest) { joins += request }
        override fun onResult(result: StageResult) { results += result }
    }, port = 18080, beaconPort = 47999, autoStart = false)

    @After fun close() = session.close()

    private fun wait(what: String, test: () -> Boolean) {
        repeat(300) { session.step(0.0); if (test()) return; Thread.sleep(10) }
        fail("esperando $what")
    }

    private class Client(port: Int, hello: String) {
        val got = CopyOnWriteArrayList<String>()
        val link = WebSocketLink.connect("127.0.0.1", port).also { l -> thread(isDaemon = true) { l.readLoop { got += it } }; l.send(hello) }
        fun has(s: String) = got.any { s in it }
    }

    private fun code(path: String, host: String? = null): String = Socket("127.0.0.1", session.port).use { s ->
        s.getOutputStream().write("GET $path HTTP/1.1\r\nHost: ${host ?: "127.0.0.1:${session.port}"}\r\n\r\n".toByteArray())
        WebSocketLink.readHead(s.getInputStream())!!.first()
    }

    @Test fun servesOnlyKnownFilesToLocalNames() {
        val c = URI("http://127.0.0.1:${session.port}/").toURL().openConnection(java.net.Proxy.NO_PROXY) as HttpURLConnection
        assertEquals("oi", c.inputStream.reader().readText())
        assertTrue("404" in code("/../segredo.html"))
        assertTrue("404" in code("/nada.js"))
        assertTrue("403" in code("/", "site-qualquer.com"))
    }

    @Test fun screenSeesNothingBeforeApproval() {
        session.setHost(Profile("Ana \"A\"", BladeKind.COMET, ""), IntArray(Stage.COUNT))
        val c = Client(session.port, "screen|tela-0001")
        wait("pedido") { joins.size == 1 && c.has("wait") }
        repeat(5) { session.step(0.02) }
        Thread.sleep(50)
        assertEquals(1, c.got.size)
        joins[0].approve()
        wait("quadro") { c.has("\"t\":\"s\"") && c.has("Ana \\\"A\\\"") }
        c.link.close()
        wait("saida") { session.screenCount == 0 }
        val again = Client(session.port, "screen|tela-0001")
        wait("volta sem novo pedido") { again.has("\"t\":\"ok\"") }
        assertEquals(1, joins.size)
    }

    @Test fun denialDisconnects() {
        val c = Client(session.port, "screen|tela-0002")
        wait("pedido") { joins.size == 1 }
        joins[0].deny()
        wait("queda") { !c.link.open }
    }

    @Test fun twoPhonesPlayAStageAndDisconnectionPauses() {
        session.setHost(Profile("Ana", BladeKind.FIREFLY, ""), IntArray(Stage.COUNT))
        session.step(0.0)
        val p2 = Client(session.port, "player|celular-2x|1|Beto|data:image/png;base64,AAAA")
        wait("pedido") { joins.size == 1 }
        assertEquals("Beto", joins[0].name)
        joins[0].approve()
        wait("entrada") { p2.has("ok 1") && session.partner == "Beto" }
        session.play(0, Difficulty.EASY)
        session.step(0.0)
        assertEquals(Mode.READY, session.mode)
        val point = BladePose(br.com.swinglivre.core.Vec3.Y, 0.0, 2.0)
        session.blade(point)
        p2.link.send("b 0.0 1.0 0.0 0.0 2.0")
        Thread.sleep(100)
        repeat(200) { session.step(0.05) }
        assertEquals(Mode.PLAY, session.mode)
        assertTrue(p2.has("center"))
        p2.link.close()
        wait("pausa") { session.mode == Mode.PAUSE }
        val back = Client(session.port, "player|celular-2x|1|Beto|")
        wait("reconexao") { back.has("ok 1") }
        session.resume()
        back.link.send("b 0.0 1.0 0.0 0.0 2.0")
        Thread.sleep(100)
        repeat(4000) {
            session.step(0.05)
            if (it % 8 == 0 && session.mode == Mode.PLAY) session.strike(strikeOf(Cut.HORIZONTAL))
        }
        wait("resultado") { results.size == 1 && back.has("result ") }
        val r = StageResult.decode(back.got.first { it.startsWith("result ") }.removePrefix("result "))!!
        assertTrue(r.duo && r.stars > 0 && results[0].woken > 10)
    }

    @Test fun phonesFindEachOther() {
        assertEquals(session.port, Discovery.find(2000, 47999)?.second)
    }
}
