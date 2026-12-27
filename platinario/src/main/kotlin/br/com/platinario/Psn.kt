package br.com.platinario

import android.content.SharedPreferences
import android.net.Uri
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class SemAcesso : IOException("Acesso à PlayStation expirado")
class Resposta(val status: Int, val tipo: String, val corpo: ByteArray)

/**
 * Conversa com a PlayStation usando o mesmo acesso do app oficial, o "PlayStation App".
 * A Sony não publica uma API de troféus para terceiros; estes endereços foram documentados pela comunidade
 * (biblioteca psn-api). A senha nunca passa por aqui: só o código que a Sony devolve depois do login.
 */
class Psn(
    private val prefs: SharedPreferences,
    private val contas: String = "https://ca.account.sony.com/api/authz/v3/oauth",
    private val dados: String = "https://m.np.playstation.com/api/",
    private val agora: () -> Long = System::currentTimeMillis,
) {
    val conectado get() = prefs.getString("renova", null) != null
    val enderecoLogin = "$contas/authorize?" + form(
        "access_type" to "offline", "client_id" to CLIENTE, "redirect_uri" to VOLTA, "response_type" to "code", "scope" to ESCOPO,
    )

    @Synchronized fun sair() = prefs.edit().clear().apply()

    /** Troca o código do login por um acesso. */
    @Synchronized fun entrarComCodigo(codigo: String) =
        guardar(token("code" to codigo, "redirect_uri" to VOLTA, "grant_type" to "authorization_code", "token_format" to "jwt"))

    /** Caminho alternativo: o código NPSSO copiado do navegador. */
    fun entrarComNpsso(npsso: String) {
        val c = abrir(enderecoLogin)
        c.instanceFollowRedirects = false
        c.setRequestProperty("Cookie", "npsso=$npsso")
        val destino = try { c.responseCode; c.getHeaderField("Location") } finally { c.disconnect() }
        entrarComCodigo(codigoDe(destino) ?: throw SemAcesso())
    }

    private fun guardar(j: JSONObject) {
        val e = prefs.edit()
            .putString("acesso", j.getString("access_token"))
            .putLong("vence", agora() + j.optLong("expires_in", 3600) * 1000)
        j.optString("refresh_token").takeIf { it.isNotEmpty() }?.let { e.putString("renova", it) }
        e.commit()
    }

    private fun token(vararg campos: Pair<String, String>): JSONObject {
        val c = abrir("$contas/token")
        try {
            c.requestMethod = "POST"
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            c.setRequestProperty("Authorization", "Basic $CHAVE_APP")
            c.outputStream.use { it.write(form(*campos).toByteArray()) }
            if (c.responseCode in 400..401) throw SemAcesso()
            if (c.responseCode != 200) throw IOException("Login: erro ${c.responseCode}")
            return JSONObject(c.inputStream.bufferedReader().readText())
        } finally { c.disconnect() }
    }

    @Synchronized private fun acesso(recusado: String? = null): String {
        val a = prefs.getString("acesso", null)
        if (a != null && a != recusado && agora() < prefs.getLong("vence", 0) - 60_000) return a
        val r = prefs.getString("renova", null) ?: throw SemAcesso()
        guardar(token("refresh_token" to r, "grant_type" to "refresh_token", "token_format" to "jwt", "scope" to ESCOPO))
        return prefs.getString("acesso", null)!!
    }

    /** Só leitura, e só dos serviços de troféus e de jogos. */
    fun ler(caminho: String): Resposta {
        if (!permitido(caminho)) return Resposta(403, "text/plain", ByteArray(0))
        val a = acesso()
        val r = pedir(caminho, a)
        return if (r.status == 401) pedir(caminho, acesso(recusado = a)) else r
    }

    private fun pedir(caminho: String, acesso: String): Resposta {
        val c = abrir(dados + caminho)
        try {
            c.setRequestProperty("Authorization", "Bearer $acesso")
            c.setRequestProperty("Accept-Language", "pt-BR")
            val s = c.responseCode
            val corpo = (if (s < 400) c.inputStream else c.errorStream)?.use { it.readBytes() } ?: ByteArray(0)
            return Resposta(s, "application/json", corpo)
        } finally { c.disconnect() }
    }

    companion object {
        private const val CLIENTE = "09515159-7237-4370-9b40-3806e67c0891"
        private const val CHAVE_APP = "MDk1MTUxNTktNzIzNy00MzcwLTliNDAtMzgwNmU2N2MwODkxOnVjUGprYTV0bnRCMktxc1A="
        private const val ESCOPO = "psn:mobile.v2.core psn:clientapp"
        const val VOLTA = "com.scee.psxandroid.scecompcall://redirect"

        fun abrir(url: String) = (URL(url).openConnection() as HttpURLConnection).apply { connectTimeout = 15_000; readTimeout = 30_000 }
        private fun form(vararg c: Pair<String, String>) = c.joinToString("&") { (k, v) -> "$k=" + URLEncoder.encode(v, "UTF-8") }
        fun codigoDe(url: String?): String? =
            url?.takeIf { it.startsWith(VOLTA) }?.let { Uri.parse(it).getQueryParameter("code") }?.takeIf { it.isNotEmpty() }
        fun permitido(caminho: String) =
            (caminho.startsWith("trophy/v1/") || caminho.startsWith("gamelist/v2/")) && !caminho.contains("..")
        /** O usuário pode colar só o código ou a resposta inteira {"npsso":"..."}. */
        fun npssoDe(texto: String) = Regex("[A-Za-z0-9]{64}").find(texto)?.value
        fun imagemPermitida(url: String): Boolean {
            val u = Uri.parse(url)
            val h = u.host ?: return false
            return u.scheme == "https" && (h.endsWith(".playstation.com") || h.endsWith(".playstation.net"))
        }
    }
}
