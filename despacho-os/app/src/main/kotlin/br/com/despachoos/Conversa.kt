package br.com.despachoos

import java.io.BufferedInputStream
import java.io.InputStream
import java.util.Calendar
import java.util.zip.ZipInputStream

data class MensagemExportada(val quando: Long, val remetente: String, val texto: String)

/** Lê o arquivo do "Exportar conversa" do WhatsApp (.txt, ou .zip com o .txt dentro). */
object Conversa {
    // "31/12/2026 17:53 - Nome: texto" (Android) ou "[31/12/2026, 17:53:20] Nome: texto" (iPhone).
    private val inicio = Regex("^[\u200e\u200f\ufeff]*\\[?(\\d{1,2})/(\\d{1,2})/(\\d{2,4}),? (?:às )?(\\d{1,2}):(\\d{2})(?::(\\d{2}))?(?:[ \u202f\u00a0]?([AaPp])\\.?[ \u00a0]?[Mm]\\.?)?(?:\\]| [-–]) (.*)$")

    /** Comunicados entre [de] e [ate]. Devolve null se o arquivo não for uma conversa exportada. */
    fun comunicados(entrada: InputStream, de: Long, ate: Long): List<MensagemExportada>? {
        val b = BufferedInputStream(entrada)
        b.mark(4)
        val zip = b.read() == 'P'.code && b.read() == 'K'.code
        b.reset()
        val texto = if (!zip) b else ZipInputStream(b).also { z ->
            do { val e = z.nextEntry ?: return null } while (!e.name.endsWith(".txt", ignoreCase = true))
        }
        val achadas = mutableListOf<MensagemExportada>()
        var reconhecido = false
        var quando = 0L
        var remetente = ""
        var corpo: StringBuilder? = null
        fun fechar() {
            val t = corpo?.toString()?.trim() ?: return
            if (Leitor.ehComunicado(t)) achadas += MensagemExportada(quando, remetente, t)
            corpo = null
        }
        texto.bufferedReader().forEachLine { linha ->
            val m = inicio.find(linha)
            if (m == null) { corpo?.append('\n')?.append(linha); return@forEachLine }
            fechar()
            reconhecido = true
            quando = momento(m.groupValues)
            val resto = m.groupValues[8]
            val doisPontos = resto.indexOf(": ")
            // Sem "Nome: " é aviso do próprio WhatsApp ("Fulano entrou no grupo").
            if (quando in de..ate && doisPontos > 0) { remetente = resto.take(doisPontos); corpo = StringBuilder(resto.substring(doisPontos + 2)) }
        }
        fechar()
        return if (reconhecido) achadas else null
    }

    private fun momento(g: List<String>): Long {
        val a = g[1].toInt(); val b = g[2].toInt()
        val (dia, mes) = if (b > 12) b to a else a to b
        val ano = g[3].toInt().let { if (it < 100) 2000 + it else it }
        val hora = g[4].toInt().let { h -> if (g[7].isEmpty()) h else h % 12 + if (g[7].lowercase() == "p") 12 else 0 }
        return Calendar.getInstance().apply { clear(); set(ano, mes - 1, dia, hora, g[5].toInt(), g[6].ifEmpty { "0" }.toInt()) }.timeInMillis
    }
}
