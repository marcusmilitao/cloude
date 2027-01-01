package br.com.carrolivre.core

import java.time.LocalDate
import java.time.YearMonth
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

fun resource(name: String) = Json.parseToJsonElement(
    BluelinkBrazilTest::class.java.getResource("/$name")!!.readText()).jsonObject

class BluelinkBrazilTest {
    private val server = MockWebServer()
    private val overrides = mutableMapOf<String, ArrayDeque<MockResponse>>()
    private val saved = mutableListOf<Session>()
    private var reads = 0
    private var frozen = false
    private val car = Car("CAR", "Creta", "CRETA", Fuel.COMBUSTION)

    @Before fun start() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.requestUrl!!.encodedPath
                overrides.entries.firstOrNull { path.endsWith(it.key) }?.value?.removeFirstOrNull()?.let { return it }
                return when {
                    path.endsWith("/authorize") -> ok("{}").addHeader("Set-Cookie", "account=abc; Path=/")
                    path.endsWith("/signin") -> ok("""{"redirectUrl":"https://x.test/r?code=CODE"}""")
                    path.endsWith("/token") -> ok("""{"access_token":"ACCESS","refresh_token":"REFRESH","expires_in":86400}""")
                    path.endsWith("/register") -> ok("""{"retCode":"S","resMsg":{"deviceId":"DEVICE"}}""")
                    path.endsWith("/spa/vehicles") -> ok("""{"retCode":"S","resMsg":{"vehicles":[{"vehicleId":"CAR","nickname":"Creta","vehicleName":"CRETA","type":"GN","ccuCCS2ProtocolSupport":0}]}}""")
                    path.endsWith("/pin") -> ok("""{"controlToken":"CONTROL","expiresTime":600}""")
                    path.endsWith("/latest") -> {
                        if (!frozen) reads++
                        val vehicle = resource("creta_2025.json").at("resMsg.state.Vehicle")
                        ok("""{"retCode":"S","resMsg":{"lastUpdateTime":"$reads","state":{"Vehicle":$vehicle}}}""")
                    }
                    path.endsWith("/records") -> ok("""{"retCode":"S","resMsg":[{"recordId":"OTHER","result":"fail"},{"recordId":"MSG","result":"success"}]}""")
                    path.endsWith("/tripinfo") -> ok(if ("setTripMonth" in request.body.peek().readUtf8())
                        """{"retCode":"S","resMsg":{"monthTripDayCnt":1,"tripDist":31.5,"tripDrvTime":60,"tripAvgSpeed":30,"tripMaxSpeed":90,"tripDayList":[{"tripDayInMonth":"20261224","tripCntDay":2}]}}"""
                        else """{"retCode":"S","resMsg":{"dayTripList":[{"tripDist":31.5,"tripDrvTime":60,"tripList":[{"tripTime":"181500","tripDist":20,"tripDrvTime":35},{"tripTime":"074200","tripDist":11.5,"tripDrvTime":25}]}]}}""")
                    else -> ok("""{"retCode":"S","resCode":"0000","msgId":"MSG"}""")
                }
            }
        }
        server.start()
    }
    @After fun stop() = server.shutdown()

    private fun ok(body: String) = MockResponse().setBody(body)
    private fun client(session: Session? = null) =
        BluelinkBrazil(Credentials("a@b.c", "s3nh@", "1234"), session, server.url("/"), pause = {}, onSession = { saved += it })
    private fun valid() = Session("ACCESS", "REFRESH", System.currentTimeMillis() / 1000 + 9999, "DEVICE")
    private fun taken() = generateSequence { server.takeRequest(0, TimeUnit.MILLISECONDS) }.toList()
    private fun paths() = taken().map { it.requestUrl!!.encodedPath.substringAfterLast('/') }

    /** Compara com o que a biblioteca Python de referência envia nas mesmas operações. */
    @Test fun `envia as mesmas requisicoes da biblioteca de referencia`() {
        val reference = resource("reference_requests.json")
        val c = client()
        fun step(name: String, run: () -> Unit) {
            run()
            val base = server.url("/").toString().trimEnd('/')
            val sent = taken().associateBy { it.method + " " + it.requestUrl!!.encodedPath }
            val expected = (reference[name] as JsonArray).associateBy { it.str("method") + " " + it.str("path") }
            assertEquals(name, expected.keys, sent.keys)
            expected.forEach { (key, want) ->
                val got = sent.getValue(key)
                val where = "$name $key"
                want.at("query")!!.jsonObject.keys.forEach { q ->
                    assertEquals("$where ?$q", want.str("query.$q")!!.replace("BASE", base), got.requestUrl!!.queryParameter(q))
                }
                for (h in listOf("authorization", "content-type", "user-agent", "cookie", "offset", "accept", "accept-language",
                    "ccsp-device-id", "ccsp-application-id", "ccsp-service-id", "ccuccs2protocolsupport")) {
                    // Detalhes sem efeito: agente do requests/okhttp no GET inicial e corpo ausente.
                    if (key.endsWith("/authorize")) continue
                    if (h == "content-type" && (got.method == "GET" || name == "flash")) continue
                    // O cookie só importa no login; com token salvo a biblioteca também funciona sem ele.
                    if (h == "cookie" && !(name == "login" && (key.endsWith("/signin") || key.endsWith("/token")))) continue
                    if (key.endsWith("/token") && h.startsWith("accept")) continue
                    assertEquals("$where $h", want.at("headers")!!.jsonObject[h]?.let { want.at("headers").str(h) }?.lowercase()?.replace("; ", ";"),
                        got.getHeader(h)?.lowercase()?.replace("; ", ";"))
                }
                val body = got.body.readUtf8()
                val wantBody = want.str("body").orEmpty()
                if (wantBody.startsWith("{")) assertEquals(where, normal(Json.parseToJsonElement(wantBody)), normal(Json.parseToJsonElement(body)))
                else assertEquals(where, form(wantBody.replace("BASEENC", java.net.URLEncoder.encode(base, "UTF-8"))), form(body))
            }
        }
        step("login") { c.javaClass.getDeclaredMethod("session").apply { isAccessible = true }.invoke(c) }
        step("cars") { assertEquals(listOf(car), c.cars()) }
        step("cached") { c.cached(car) }
        step("fresh") { c.fresh(car) }
        step("lock") { assertEquals("MSG", c.lock(car)) }
        step("unlock") { c.unlock(car) }
        step("windowsOpen") { c.windows(car, true) }
        step("windowsClose") { c.windows(car, false) }
        step("flash") { c.flash(car) }
        step("startClimate") { c.startClimate(car, Climate(22, 10, true)) }
        step("stopClimate") { c.stopClimate(car) }
        step("commandResult") { assertEquals(CommandResult.DONE, c.commandResult(car, "MSG")) }
        step("month") { assertEquals(mapOf(LocalDate.of(2026, 12, 24) to 2), c.month(car, YearMonth.of(2026, 12))!!.tripsPerDay) }
        step("day") { assertEquals(listOf("074200", "181500"), c.day(car, LocalDate.of(2026, 12, 24))!!.trips.map { it.time }) }
    }

    private fun normal(e: JsonElement) = JsonObject(e.jsonObject.filterKeys { it != "pushRegId" && it != "uuid" })
    private fun form(s: String) = s.split('&').toSet()

    @Test fun `sessao vencida renova sem mandar a senha de novo`() {
        client(valid().copy(expiresAt = 0)).cars()
        assertEquals(listOf("token", "vehicles"), paths())
        assertEquals("DEVICE", saved.single().device)
    }

    @Test fun `refresh recusado cai para login completo e mantem o aparelho`() {
        overrides["/token"] = ArrayDeque(listOf(ok("""{"errCode":"x"}""").setResponseCode(400)))
        client(valid().copy(expiresAt = 0)).cars()
        assertEquals(listOf("token", "authorize", "signin", "token", "vehicles"), paths())
    }

    @Test fun `servidor fora do ar na renovacao nao gasta tentativa de login`() {
        overrides["/token"] = ArrayDeque(listOf(ok("").setResponseCode(503)))
        assertThrows(CarException::class.java) { client(valid().copy(expiresAt = 0)).cars() }
        assertEquals(listOf("token"), paths())
    }

    @Test fun `senha errada e termos pendentes viram acesso negado`() {
        overrides["/signin"] = ArrayDeque(listOf(ok("""{"errCode":"4003","errMsg":"wrong"}""").setResponseCode(400), ok("""{"step":3}""")))
        assertThrows(AccessDenied::class.java) { client().cars() }
        assertTrue(assertThrows(AccessDenied::class.java) { client().cars() }.message!!.contains("termos"))
    }

    @Test fun `aparelho invalidado registra outro e repete`() {
        val bad = """{"retCode":"F","resCode":"4002","resMsg":"Invalid deviceId"}"""
        overrides["/vehicles"] = ArrayDeque(listOf(ok(bad).setResponseCode(400)))
        overrides["/register"] = ArrayDeque(listOf(ok("""{"retCode":"S","resMsg":{"deviceId":"NEW"}}""")))
        client(valid()).cars()
        assertEquals(listOf("vehicles", "register", "vehicles"), paths())
        assertEquals("NEW", saved.last().device)
    }

    @Test fun `401 numa leitura renova uma vez so`() {
        overrides["/vehicles"] = ArrayDeque(List(2) { ok("{}").setResponseCode(401) })
        assertThrows(CarException::class.java) { client(valid()).cars() }
        assertEquals(listOf("vehicles", "token", "vehicles"), paths())
    }

    @Test fun `queda de conexao no comando nunca repete`() {
        overrides["/door"] = ArrayDeque(listOf(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST)))
        assertThrows(OutcomeUnknown::class.java) { client(valid()).unlock(car) }
        assertEquals(listOf("pin", "door"), paths())
    }

    @Test fun `PIN errado tenta uma vez so e nao chega ao carro`() {
        overrides["/pin"] = ArrayDeque(listOf(ok("""{"errCode":"4003","errMsg":"wrong pin"}""").setResponseCode(400)))
        assertThrows(PinDenied::class.java) { client(valid()).lock(car) }
        assertEquals(listOf("pin"), paths())
    }

    @Test fun `ligar so o motor nao manda nada do ar`() {
        client(valid()).startClimate(car, Climate(22, 5, true, air = false))
        val body = Json.parseToJsonElement(taken().last().body.readUtf8())
        assertEquals(Json.parseToJsonElement("""{"action":"start","deviceId":"DEVICE","options":{"airCtrl":0,"heating1":0,"seatHeaterVentCMD":{"drvSeatOptCmd":0},"igniOnDuration":5}}"""), body)
    }

    private fun photo() = ok("""{"retCode":"S","resCode":"0000","msgId":"MSG","resMsg":{"scsDetail":
        {"svmImage":"/9j/\r\n4A==","imageSize":[2300,360,500,360,300,350]}}}""")
    private val waiting = """{"retCode":"F","resCode":"5911","resMsg":"No Data Found"}"""

    @Test fun `foto pede uma vez e consulta ate chegar`() {
        overrides["/svm/async"] = ArrayDeque(listOf(ok("""{"retCode":"S","resCode":"0000","msgId":"A+B"}"""), ok(waiting), ok(waiting).setResponseCode(404),
            MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST), photo()))
        val photo = client(valid()).photo(car.copy(ccs2 = 1))
        assertEquals(listOf(0xff, 0xd8, 0xff, 0xe0), photo.jpeg.map { it.toInt() and 0xff })
        assertEquals(PhotoView(Photo.View.LEFT, 1000, 500, 360), photo.views[2]); assertEquals(PhotoView(Photo.View.TOP, 2000, 300, 350), photo.views[4])
        val sent = taken()
        assertEquals(listOf("PUT", "POST", "GET", "GET", "GET", "GET"), sent.map { it.method })
        assertEquals("/api/v1/spa/vehicles/CAR/svm/async", sent[1].path); assertEquals(0, sent[1].bodySize)
        assertTrue(sent.drop(1).all { it.getHeader("Authorization") == "Bearer ACCESS" && it.getHeader("ccuCCS2ProtocolSupport") == "1" })
        assertTrue(sent.drop(2).all { it.requestUrl!!.queryParameter("msgId") == "A+B" })
    }

    @Test fun `erros da foto param na hora e pedido perdido nao se repete`() {
        overrides["/svm/async"] = ArrayDeque(listOf(ok("""{"retCode":"S","msgId":"M"}"""), ok("""{"retCode":"F","resCode":"7782"}""")))
        assertTrue(assertThrows(CarException::class.java) { client(valid()).photo(car) }.message!!.contains("Bateria"))
        assertEquals(listOf("pin", "async", "async"), paths())
        overrides["/svm/async"] = ArrayDeque(listOf(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST)))
        assertThrows(OutcomeUnknown::class.java) { client(valid()).photo(car) }
        assertEquals(listOf("pin", "async"), paths())
        overrides["/svm/async"] = ArrayDeque(listOf(ok("""{"retCode":"S","msgId":"M"}""")) + List(40) { ok(waiting) })
        assertTrue(assertThrows(CarException::class.java) { client(valid()).photo(car) }.message!!.contains("não chegou"))
        assertEquals(31, paths().size)
    }

    @Test fun `tamanho de imagem ausente usa o padrao`() {
        assertEquals(Photo.DEFAULT, Photo(ByteArray(0), emptyList()).sizes)
        assertEquals(Photo.DEFAULT, Photo(ByteArray(0), listOf(1, 2, 0, 0, 0, 0)).sizes)
    }

    @Test fun `leitura velha nao se passa por nova`() {
        frozen = true
        assertThrows(CarException::class.java) { client(valid()).fresh(car) }
    }

    @Test fun `limite de chamadas tem mensagem clara`() {
        overrides["/latest"] = ArrayDeque(listOf(ok("""{"retCode":"F","resCode":"5091","resMsg":"Exceeds"}""").setResponseCode(429)))
        assertTrue(assertThrows(CarException::class.java) { client(valid()).cached(car) }.message!!.contains("Limite"))
    }
}
