package br.com.despachoos

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Caminho pelas ruas, com o trânsito do momento. */
data class Rota(val minutos: Int, val km: Double)

/** Consulta opcional à TomTom, com a chave de quem usa. Só as coordenadas dos dois pontos saem do celular, e nada é guardado. */
object Rotas {
    /** Código HTTP e corpo; trocado nos testes. */
    internal var buscar: (String) -> Pair<Int, String> = ::http

    private fun http(url: String): Pair<Int, String> {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 3_000; c.readTimeout = 4_000
        return try { c.responseCode.let { it to if (it == 200) c.inputStream.bufferedReader().readText() else "" } } finally { c.disconnect() }
    }

    internal fun url(de: Lugar, para: Lugar, chave: String) =
        "https://api.tomtom.com/routing/1/calculateRoute/%.5f,%.5f:%.5f,%.5f/json?traffic=true&travelMode=car&key=".format(java.util.Locale.ROOT, de.lat, de.lon, para.lat, para.lon) + java.net.URLEncoder.encode(chave, "UTF-8")

    internal fun ler(json: String): Rota = JSONObject(json).getJSONArray("routes").getJSONObject(0).getJSONObject("summary")
        .let { Rota(((it.getInt("travelTimeInSeconds") + 59) / 60).coerceAtLeast(1), it.getInt("lengthInMeters") / 1000.0) }

    /** Rotas por nome de equipe; quem falhar fica de fora e usa a estimativa. */
    suspend fun calcular(l: List<Sugestao>, chave: String): Map<String, Rota> = withContext(Dispatchers.IO) {
        l.filter { it.de != null && it.para != null }.take(6).map { s ->
            async { runCatching { buscar(url(s.de!!, s.para!!, chave)).let { (c, t) -> if (c == 200) s.equipe.nome to ler(t) else null } }.getOrNull() }
        }.awaitAll().filterNotNull().toMap()
    }

    /** Explica em palavras se a chave funciona, com um trajeto fixo do Centro à Azenha. */
    suspend fun testar(chave: String): String = withContext(Dispatchers.IO) {
        try {
            val (c, t) = buscar(url(Lugar(-30.0277, -51.2280), Lugar(-30.0487, -51.2160), chave))
            when (c) {
                200 -> ler(t).let { "Funcionou: do Centro à Azenha, ${it.minutos} min e ${distancia(it.km)}." }
                401, 403 -> "A TomTom recusou a chave. Confira se copiou inteira e se ela permite a Routing API."
                429 -> "O limite gratuito foi atingido. Até renovar, o app usa a estimativa."
                else -> "A TomTom respondeu com erro $c. Tente mais tarde."
            }
        } catch (_: IOException) { "Não consegui acessar a TomTom. Confira a internet." } catch (_: Exception) { "A resposta da TomTom veio diferente do esperado." }
    }
}
