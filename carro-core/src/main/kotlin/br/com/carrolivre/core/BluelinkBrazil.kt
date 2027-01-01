package br.com.carrolivre.core

import java.io.IOException
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.random.Random
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okio.Buffer
import okio.ByteString.Companion.decodeBase64

open class CarException(message: String) : IOException(message)
/** Login recusado. Não insista sozinho: tentativas repetidas podem bloquear a conta. */
class AccessDenied(message: String) : CarException(message)
/** O login vale, mas o PIN dos comandos não. */
class PinDenied : CarException("PIN recusado pela Hyundai. Saia e entre de novo com o PIN certo; várias tentativas erradas podem bloqueá-lo.")
/** O comando pode ou não ter chegado ao carro. */
class OutcomeUnknown : CarException("Sem resposta da Hyundai. O comando pode ter sido enviado: confira o carro antes de repetir.")
/** A Hyundai ainda não tem o dado pedido. */
private class NotReady : CarException("A Hyundai ainda não tem esses dados.")
private class SessionExpired : CarException("Sessão expirada. Entre de novo.")
private class DeviceRejected : CarException("A Hyundai recusou o registro deste aparelho. Tente de novo.")

@Serializable
data class Credentials(val email: String, val password: String, val pin: String)

@Serializable
data class Session(val access: String, val refresh: String?, val expiresAt: Long, val device: String)

/**
 * Cliente não oficial do Bluelink Brasil. Rotas e cabeçalhos seguem HyundaiBlueLinkApiBR, do projeto
 * hyundai_kia_connect_api (licença MIT, ver carro-core/NOTICE). A foto 360° segue o app oficial 1.0.22.
 */
class BluelinkBrazil(
    private val credentials: Credentials,
    private var session: Session? = null,
    private val base: HttpUrl = "https://br-ccapi.hyundai.com.br/".toHttpUrl(),
    private val pause: (Long) -> Unit = Thread::sleep,
    private val onSession: (Session) -> Unit = {},
) : CarService {
    // Sem reenvio automático: um comando repetido poderia agir duas vezes no carro.
    private val http = OkHttpClient.Builder().retryOnConnectionFailure(false)
        .connectTimeout(20, TimeUnit.SECONDS).readTimeout(45, TimeUnit.SECONDS).build()
    private var control: Pair<String, Long>? = null

    // --- Sessão ---

    @Synchronized
    private fun session(): Session {
        val current = session
        if (current != null && current.expiresAt - 60 > now()) return current
        val renewed = current?.refresh?.let { token ->
            try {
                tokens(http, current.device, token, "grant_type" to "refresh_token", "refresh_token" to token)
            } catch (_: AccessDenied) { null } // refresh vencido: login completo
        } ?: login(current?.device)
        return keep(renewed)
    }

    @Synchronized
    private fun expire(used: Session) { if (session?.access == used.access) session = used.copy(expiresAt = 0) }

    @Synchronized
    private fun replaceDevice(used: Session) {
        val current = session ?: return
        if (current.device == used.device) { control = null; keep(current.copy(device = registerDevice())) }
    }

    private fun keep(s: Session) = s.also { session = it; onSession(it) }

    private fun login(device: String?): Session {
        val cookies = MemoryCookies()
        val web = http.newBuilder().cookieJar(cookies).build()
        val authorize = url("api/v1/user/oauth2/authorize").newBuilder()
            .addQueryParameter("response_type", "code").addQueryParameter("client_id", SERVICE)
            .addQueryParameter("redirect_uri", redirectUri()).build()
        web.newCall(Request.Builder().url(authorize).build()).execute().use {
            if (it.code >= 400) authError(it.code, parse(it.body?.string()))
        }
        val body = buildJsonObject { put("email", credentials.email); put("password", credentials.password) }
        val signin = Request.Builder().url(url("api/v1/user/signin"))
            .header("Referer", url("web/v1/user/signin").toString())
            .header("Origin", base.toString().trimEnd('/')).header("Accept", "*/*")
            .header("Accept-Language", "pt-BR,en-US;q=0.9,en;q=0.8").header("User-Agent", WEB_AGENT)
            .post(body.toString().toByteArray().toRequestBody("text/plain;charset=UTF-8".toMediaType())).build()
        val answer = web.newCall(signin).execute().use { r ->
            parse(r.body?.string()).also { if (r.code >= 400) authError(r.code, it) }
        }
        val code = answer.str("redirectUrl")?.toHttpUrlOrNull()?.queryParameter("code")
            ?: throw AccessDenied(stepMessage(answer) ?: "Login recusado. Confira e-mail e senha.")
        return tokens(web, device ?: registerDevice(), null, "grant_type" to "authorization_code", "code" to code, "redirect_uri" to redirectUri())
    }

    private fun tokens(client: OkHttpClient, device: String, oldRefresh: String?, vararg fields: Pair<String, String>): Session {
        val form = FormBody.Builder().add("client_id", SERVICE).apply { fields.forEach { add(it.first, it.second) } }.build()
            .let { Buffer().also(it::writeTo).readByteString().toRequestBody("application/x-www-form-urlencoded; charset=utf-8".toMediaType()) }
        val request = Request.Builder().url(url("api/v1/user/oauth2/token"))
            .header("User-Agent", APP_AGENT).header("Authorization", BASIC).post(form).build()
        client.newCall(request).execute().use { r ->
            val json = parse(r.body?.string())
            if (r.code >= 400) authError(r.code, json)
            val access = json.str("access_token") ?: throw CarException("Resposta de login inesperada da Hyundai.")
            return Session(access, json.str("refresh_token") ?: oldRefresh, now() + (json.num("expires_in")?.toLong() ?: 3600), device)
        }
    }

    private fun registerDevice(): String {
        val body = buildJsonObject {
            put("pushRegId", Random.nextBytes(32).joinToString("") { "%02x".format(it) })
            put("pushType", "APNS")
            put("uuid", UUID.randomUUID().toString())
        }
        val request = app(url("api/v1/spa/notifications/register"))
            .header("ccsp-service-id", SERVICE).header("ccsp-application-id", APPLICATION).post(json(body)).build()
        http.newCall(request).execute().use { r ->
            val answer = parse(r.body?.string())
            if (r.code >= 400) authError(r.code, answer)
            check(r.code, answer)
            return answer.str("resMsg.deviceId") ?: throw CarException("A Hyundai não registrou este aparelho.")
        }
    }

    private fun authError(code: Int, answer: JsonElement?): Nothing {
        val detail = stepMessage(answer) ?: answer.str("errMsg") ?: answer.str("errorMessage")
        if (code == 429) throw CarException("Muitas chamadas à Hyundai. Tente mais tarde.")
        if (code >= 500) throw CarException("Bluelink fora do ar (HTTP $code). Tente mais tarde.")
        throw AccessDenied("A Hyundai recusou o acesso" + (detail?.let { ": $it" } ?: " (HTTP $code).") )
    }

    private fun stepMessage(answer: JsonElement?): String? = when (answer.num("step")?.toInt()) {
        0, 3, 4 -> "Aceite os termos pendentes no app Bluelink oficial e entre de novo."
        5 -> "Sua senha venceu. Troque no app Bluelink oficial."
        6 -> "A conta ainda não foi ativada. Conclua no app Bluelink oficial."
        7, 8, 12 -> "A Hyundai pede verificação de identidade. Conclua no app Bluelink oficial."
        9 -> "Conta bloqueada. Resolva no app Bluelink oficial."
        10, 13 -> "Confirme seu e-mail no app Bluelink oficial."
        11 -> "A Hyundai pede a troca do e-mail da conta no app oficial."
        else -> null
    }

    // --- Leituras ---

    /** Só leituras passam por aqui; por isso podem ser repetidas. */
    private fun read(path: String, body: JsonObject? = null, ccs2: Int = 0): JsonElement? {
        repeat(2) { attempt ->
            val s = session()
            val request = authorized(url(path), s, "Bearer ${s.access}").header("ccuCCS2ProtocolSupport", ccs2.toString()).apply { body?.let { post(json(it)) } }.build()
            try {
                http.newCall(request).execute().use { r -> return parse(r.body?.string()).also { check(r.code, it) } }
            } catch (e: DeviceRejected) {
                if (attempt == 1) throw e
                replaceDevice(s)
            } catch (e: SessionExpired) {
                if (attempt == 1) throw e
                expire(s)
            }
        }
        error("inalcançável")
    }

    override fun cars(): List<Car> = (read("api/v1/spa/vehicles").at("resMsg.vehicles") as? JsonArray)
        ?.map { v ->
            Car(
                id = v.str("vehicleId") ?: throw CarException("Lista de veículos inesperada."),
                name = v.str("nickname") ?: v.str("vehicleName") ?: "Meu carro",
                model = v.str("vehicleName").orEmpty(),
                fuel = when (v.str("type")) {
                    "GN" -> Fuel.COMBUSTION
                    "HV" -> Fuel.HYBRID
                    "PHEV", "PE" -> Fuel.PLUGIN
                    "EV" -> Fuel.ELECTRIC
                    else -> Fuel.UNKNOWN
                },
                ccs2 = v.num("ccuCCS2ProtocolSupport")?.toInt() ?: 0,
            )
        } ?: throw CarException("Lista de veículos inesperada.")

    private fun latest(car: Car): Pair<String?, Snapshot> {
        val json = read("api/v1/spa/vehicles/${car.id}/ccs2/carstatus/latest")
        val state = json.at("resMsg.state.Vehicle") as? JsonObject
            ?: throw CarException("A Hyundai não devolveu o estado do carro.")
        return json.str("resMsg.lastUpdateTime") to Snapshot(state)
    }

    override fun cached(car: Car) = latest(car).second

    override fun fresh(car: Car): Snapshot {
        val before = latest(car).first
        read("api/v1/spa/vehicles/${car.id}/ccs2/carstatus")
        pause(25_000)
        val (after, snapshot) = latest(car)
        if (after == before) throw CarException("O carro não respondeu. Ele pode estar sem sinal.")
        return snapshot
    }

    override fun commandResult(car: Car, id: String): CommandResult {
        val records = read("api/v1/spa/notifications/${car.id}/records").at("resMsg") as? JsonArray
        val record = records?.firstOrNull { it.str("recordId") == id } ?: return CommandResult.UNKNOWN
        return when (record.str("result")?.lowercase().orEmpty()) {
            "success" -> CommandResult.DONE
            "fail" -> CommandResult.REFUSED
            "non-response" -> CommandResult.NO_ANSWER
            "", "pending" -> CommandResult.PENDING
            else -> CommandResult.UNKNOWN
        }
    }

    override fun month(car: Car, month: YearMonth): MonthTrips? {
        val msg = read("api/v1/spa/vehicles/${car.id}/tripinfo", buildJsonObject {
            put("tripPeriodType", 0); put("setTripMonth", month.format(DateTimeFormatter.ofPattern("yyyyMM")))
        }).at("resMsg")
        if ((msg.num("monthTripDayCnt") ?: 0.0) <= 0) return null
        val days = (msg.at("tripDayList") as? JsonArray).orEmpty().mapNotNull { d ->
            val date = d.str("tripDayInMonth")?.let { runCatching { LocalDate.parse(it, DAY) }.getOrNull() }
            date?.let { it to (d.num("tripCntDay")?.toInt() ?: 0) }
        }
        return MonthTrips(month, trip(msg), days.toMap().toSortedMap())
    }

    override fun day(car: Car, date: LocalDate): DayTrips? {
        val msg = read("api/v1/spa/vehicles/${car.id}/tripinfo", buildJsonObject {
            put("tripPeriodType", 1); put("setTripDay", date.format(DAY))
        }).at("resMsg.dayTripList.0") ?: return null
        return DayTrips(date, trip(msg), (msg.at("tripList") as? JsonArray).orEmpty().map(::trip).sortedBy { it.time })
    }

    private fun trip(j: JsonElement?) = Trip(j.str("tripTime"), j.num("tripDist") ?: 0.0, j.num("tripDrvTime")?.toInt() ?: 0,
        j.num("tripAvgSpeed"), j.num("tripMaxSpeed")?.toInt())

    // --- Comandos ---

    override fun lock(car: Car) = command(car, "door") { put("action", "close") }
    override fun unlock(car: Car) = command(car, "door") { put("action", "open") }
    override fun windows(car: Car, open: Boolean) = command(car, "window") { put("action", if (open) "open" else "close") }
    override fun flash(car: Car) = command(car, "light", null)
    override fun stopClimate(car: Car) = command(car, "engine") { put("action", "stop") }
    override fun startClimate(car: Car, climate: Climate) = command(car, "engine") {
        put("action", "start")
        putJsonObject("options") {
            put("airCtrl", if (climate.air) 1 else 0)
            put("heating1", 0)
            putJsonObject("seatHeaterVentCMD") { put("drvSeatOptCmd", 0) }
            if (climate.air) put("defrost", climate.defrost)
            put("igniOnDuration", climate.minutes)
        }
        if (!climate.air) return@command // como no app oficial
        put("hvacType", 1)
        put("tempCode", "%02XH".format(climate.temperature))
        put("unit", "C")
    }

    override fun photo(car: Car): Photo {
        val path = "api/v1/spa/vehicles/${car.id}/svm/async"
        // Como no app oficial: o PIN é conferido antes, mas o pedido leva o token da conta.
        val id = send(car, path, null) { s -> control(s); "Bearer ${s.access}" }
        repeat(29) { // 145 s, o mesmo limite do app oficial
            pause(5_000)
            val detail = try { read("$path?msgId=${URLEncoder.encode(id, "UTF-8")}", ccs2 = car.ccs2).at("resMsg.scsDetail") }
                catch (_: NotReady) { return@repeat }
                catch (e: CarException) { throw e }
                catch (_: IOException) { return@repeat } // a foto já foi pedida; só a consulta falhou
            val jpeg = detail.str("svmImage")?.filterNot(Char::isWhitespace)?.decodeBase64()?.toByteArray()
                ?: throw CarException("A Hyundai respondeu sem a foto.")
            return Photo(jpeg, (detail.at("imageSize") as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()?.toInt() })
        }
        throw CarException("A foto não chegou. O carro pode estar sem sinal.")
    }

    private fun command(car: Car, kind: String, body: (JsonObjectBuilder.() -> Unit)?) =
        send(car, "api/v2/spa/vehicles/${car.id}/control/$kind", body, ::control)

    private fun send(car: Car, path: String, body: (JsonObjectBuilder.() -> Unit)?, authorize: (Session) -> String): String {
        repeat(2) { attempt ->
            val s = session()
            try {
                val permission = authorize(s)
                val payload = body?.let { json(buildJsonObject { it(); put("deviceId", s.device) }) } ?: ByteArray(0).toRequestBody()
                val request = authorized(url(path), s, permission)
                    .header("ccuCCS2ProtocolSupport", car.ccs2.toString()).post(payload).build()
                val (code, answer) = try {
                    http.newCall(request).execute().use { it.code to parse(it.body?.string()) }
                } catch (e: IOException) {
                    throw OutcomeUnknown()
                }
                check(code, answer)
                return answer.str("msgId") ?: throw OutcomeUnknown()
            } catch (e: DeviceRejected) { // recusado antes de chegar ao carro: repetir é seguro
                if (attempt == 1) throw e
                replaceDevice(s)
            } catch (e: SessionExpired) {
                if (attempt == 1) throw e
                synchronized(this) { control = null }
                expire(s)
            }
        }
        error("inalcançável")
    }

    @Synchronized
    private fun control(s: Session): String {
        control?.let { (token, until) -> if (until - 5 > now()) return token }
        val body = buildJsonObject { put("pin", credentials.pin); put("deviceId", s.device) }
        val request = authorized(url("api/v1/user/pin"), s, "Bearer ${s.access}").put(json(body)).build()
        http.newCall(request).execute().use { r ->
            val answer = parse(r.body?.string())
            if (answer.str("resCode") == "4002") throw DeviceRejected()
            if (r.code in 400..499 && r.code != 429)
                throw PinDenied()
            check(r.code, answer)
            val token = answer.str("controlToken") ?: throw CarException("A Hyundai não autorizou o comando.")
            val seconds = answer.num("expiresTime")?.toLong()?.takeIf { it > 0 } ?: 600
            return "Bearer $token".also { control = it to now() + seconds }
        }
    }

    // --- HTTP ---

    private fun check(code: Int, answer: JsonElement?) {
        val failed = answer.str("retCode") == "F" || answer.at("error") != null
        val message = answer.str("resMsg") ?: answer.str("error") ?: answer.str("errMsg")
        when {
            answer.str("resCode") == "5911" -> throw NotReady()
            answer.str("resCode") == "4002" && (failed || code >= 400) -> throw DeviceRejected()
            code == 401 || answer.str("resCode") == "7501" -> throw SessionExpired()
            message?.contains("token", true) == true && message.contains("expired", true) -> throw SessionExpired()
            answer.str("retMsg") == "Received unexpected statusCode" -> throw SessionExpired()
            code < 400 && !failed -> if (answer == null) throw CarException("Resposta inesperada da Hyundai.")
            else -> throw CarException(when (answer.str("resCode")) {
                "4004" -> "Já existe um comando em andamento. Aguarde um minuto."
                "4005" -> "Seu carro não aceita este comando."
                "4081", "9999" -> "O carro demorou a responder."
                "4292" -> "Limite de fotos da Hyundai atingido. Tente mais tarde."
                "7779" -> "Câmeras indisponíveis. O carro precisa estar desligado, com sinal e com o pisca-alerta funcionando."
                "7780" -> "A câmera do carro não respondeu."
                "7781" -> "O carro não tirou a foto porque o pisca-alerta não funcionou."
                "7782" -> "Bateria 12 V fraca demais para a foto."
                "5031" -> "Controle remoto indisponível agora."
                "5091" -> "Limite diário de chamadas da Hyundai atingido. Tente mais tarde."
                "5921" -> "A Hyundai não tem esses dados."
                else -> "Erro da Hyundai" + listOfNotNull(answer.str("resCode"), message).joinToString(" ", ": ").ifBlank { " (HTTP $code)" }
            })
        }
    }

    private fun app(url: HttpUrl) = Request.Builder().url(url)
        .header("Accept", "application/json, text/plain, */*").header("Accept-Language", "pt-BR;q=1.0, en-US;q=0.9")
        .header("User-Agent", APP_AGENT).header("offset", "-3").header("ccuCCS2ProtocolSupport", "0")

    private fun authorized(url: HttpUrl, s: Session, authorization: String) = app(url)
        .header("Content-Type", JSON).header("ccsp-device-id", s.device)
        .header("ccsp-application-id", APPLICATION).header("Authorization", authorization)

    private fun url(path: String) = base.resolve(path)!!
    private fun redirectUri() = url("api/v1/user/oauth2/redirect").toString()
    private fun json(o: JsonObject) = o.toString().toByteArray().toRequestBody(JSON.toMediaType())
    private fun parse(text: String?): JsonElement? =
        text?.takeIf { it.isNotBlank() }?.let { runCatching { Json.parseToJsonElement(it) }.getOrNull() }
    private fun now() = Instant.now().epochSecond

    private class MemoryCookies : CookieJar {
        private val all = mutableListOf<Cookie>()
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) = cookies.forEach { new ->
            all.removeAll { it.name == new.name && it.domain == new.domain && it.path == new.path }
            all += new
        }
        override fun loadForRequest(url: HttpUrl) = all.filter { it.matches(url) }
    }

    private companion object {
        val DAY: DateTimeFormatter = DateTimeFormatter.BASIC_ISO_DATE
        const val JSON = "application/json; charset=UTF-8"
        // Identificadores do app oficial, iguais para todos os usuários e públicos na biblioteca citada.
        const val SERVICE = "03f7df9b-7626-4853-b7bd-ad1e8d722bd5"
        const val APPLICATION = "513a491a-0d7c-4d6a-ac03-a2df127d73b0"
        const val BASIC = "Basic MDNmN2RmOWItNzYyNi00ODUzLWI3YmQtYWQxZThkNzIyYmQ1OnlRejJiYzZDbjhPb3ZWT1I3UkRXd3hUcVZ3V0czeUtCWUZEZzBIc09Yc3l4eVBsSA=="
        const val APP_AGENT = "BR_BlueLink/1.0.14 (com.hyundai.bluelink.br; build:10132; iOS 18.4.0) Alamofire/5.9.1"
        const val WEB_AGENT = "Mozilla/5.0 (iPhone; CPU iPhone OS 18_4 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148_CCS_APP_iOS"
    }
}
