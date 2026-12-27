package br.com.platinario

import android.content.Context
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class PsnTest {
    private val srv = MockWebServer()
    private lateinit var psn: Psn
    private val pedidos = mutableListOf<String>()
    private var hora = 1_000_000L
    private var valido = "A1"
    private var renovaOk = true

    @Before fun antes() {
        srv.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val corpo = request.body.readUtf8()
                val url = request.path!!
                synchronized(pedidos) { pedidos += "${request.method} $url $corpo" }
                val r = MockResponse().setBody("{}")
                return when {
                    url == "/oauth/token" && corpo.contains("refresh_token=") ->
                        if (renovaOk) { valido = "A2"; r.setBody("""{"access_token":"A2","expires_in":3600,"refresh_token":"R2"}""") } else r.setResponseCode(400)
                    url == "/oauth/token" -> r.setBody("""{"access_token":"A1","expires_in":3600,"refresh_token":"R1"}""")
                    url.startsWith("/oauth/authorize") -> r.setResponseCode(302).setHeader("Location",
                        if (request.getHeader("Cookie") == "npsso=ok") Psn.VOLTA + "/?code=v3.abc&cid=1" else "https://my.account.sony.com/sonyacct/signin/")
                    request.getHeader("Authorization") != "Bearer $valido" -> r.setResponseCode(401)
                    else -> r
                }
            }
        }
        srv.start()
        val u = "http://127.0.0.1:${srv.port}"
        psn = Psn(RuntimeEnvironment.getApplication().getSharedPreferences("t", Context.MODE_PRIVATE), "$u/oauth", "$u/api/") { hora }
    }
    @After fun depois() = srv.shutdown()

    @Test fun entraLeERenova() {
        assertFalse(psn.conectado)
        psn.entrarComNpsso("ok")
        assertTrue(psn.conectado)
        assertTrue(pedidos.any { it.contains("code=v3.abc") })
        assertEquals(200, psn.ler("trophy/v1/users/me/trophyTitles?limit=800&offset=0").status)
        assertTrue(pedidos.last().contains("/api/trophy/v1/users/me/trophyTitles?limit=800&offset=0"))
        hora += 3_600_000
        assertEquals(200, psn.ler("gamelist/v2/users/me/titles").status)
        assertTrue(pedidos.any { it.contains("refresh_token=R1") })
    }
    @Test fun acessoRecusadoAntesDaHoraTambemRenova() {
        psn.entrarComCodigo("x"); valido = "outro"
        assertEquals(200, psn.ler("trophy/v1/a").status)
    }
    @Test fun renovacaoRecusadaPedeLogin() {
        psn.entrarComCodigo("x"); hora += 9_000_000; renovaOk = false
        assertThrows(SemAcesso::class.java) { psn.ler("trophy/v1/a") }
        psn.sair()
        assertFalse(psn.conectado)
    }
    @Test fun npssoErradoNaoEntra() {
        assertThrows(SemAcesso::class.java) { psn.entrarComNpsso("ruim") }
        assertFalse(psn.conectado)
    }
    @Test fun filtros() {
        assertEquals(403, psn.ler("userProfile/v1/x").status)
        assertFalse(Psn.permitido("trophy/v1/../../x"))
        assertTrue(Psn.imagemPermitida("https://image.api.playstation.com/a.png"))
        assertTrue(Psn.imagemPermitida("https://psnobj.prod.dl.playstation.net/a.png"))
        assertFalse(Psn.imagemPermitida("https://playstation.com.exemplo.com/a.png"))
        assertFalse(Psn.imagemPermitida("http://image.api.playstation.com/a.png"))
        val n = "aB3".repeat(21) + "z"
        assertEquals(n, Psn.npssoDe("""{"npsso":"$n"}"""))
        assertNull(Psn.npssoDe("curto"))
        assertNull(Psn.codigoDe("https://exemplo.com/?code=1"))
        assertNull(Psn.codigoDe(Psn.VOLTA + "?error=login_required"))
    }
    @Test fun telaAbre() {
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        a.Ponte().entrar()
        assertFalse(a.Ponte().conectado())
        assertEquals("ok", a.Ponte().compartilhar("../carta.gif", "image/gif", "R0lG"))
    }
}
