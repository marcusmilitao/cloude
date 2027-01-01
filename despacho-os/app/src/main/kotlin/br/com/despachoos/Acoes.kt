package br.com.despachoos

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast

fun linkMapa(o: Ordem): String = "https://www.google.com/maps/search/?api=1&query=" + Uri.encode(o.enderecoCompleto.replace(Regex("\\([^)]*\\)"), "") + " - RS")

/** Rota de carro no Google Maps, que mostra o caminho e o tempo com o trânsito do momento. */
fun linkTrajeto(origem: String, o: Ordem): String {
    fun limpo(t: String) = Uri.encode(t.replace(Regex("\\([^)]*\\)"), "") + " - RS")
    return "https://www.google.com/maps/dir/?api=1&origin=${limpo(origem)}&destination=${limpo(o.enderecoCompleto)}&travelmode=driving"
}

/**
 * Mesmo modelo do comunicado recebido, só com os campos preenchidos, mais o mapa.
 * O "@" fica por último porque o WhatsApp só marca a pessoa quando ela é escolhida na lista que abre no cursor, no fim do texto.
 */
fun mensagemParaEquipe(o: Ordem, e: Equipe? = null): String = (listOf((if (o.simulada) "*[TESTE, NÃO ATENDER]* " else "") + "*DESPACHO DE OCORRÊNCIA*") + listOf(
    "Prioridade" to o.prioridade, "Data" to o.data, "Tipo de ocorrência" to o.tipo, "Protocolo CAD" to o.numero, "Protocolo Turbina 156" to o.protocolo156,
    "Nome" to o.cliente, "Tel" to o.telefone, "End" to o.enderecoCompleto, "Descrição" to o.servico, "Mapa" to linkMapa(o),
).filter { it.second.isNotBlank() }.map { "*${it.first}:* ${it.second}" } + listOfNotNull(e?.takeIf { it.noGrupo }?.marcacao()?.let { "*Responsável:* $it" })).joinToString("\n\n")

fun Equipe.marcacao(): String? = responsavel.trim().trimStart('@').ifEmpty { foneWhats(telefone) }.takeIf { it.isNotEmpty() }?.let { "@$it" }

/** Resposta curta para colar citando a mensagem original, que já tem os dados. */
fun respostaCurta(o: Ordem, e: Equipe, frase: String): String =
    listOfNotNull(if (o.simulada) "[TESTE, NÃO ATENDER]" else null, listOf(frase.trim(), e.nome).filter { it.isNotEmpty() }.joinToString(": "), e.marcacao()).joinToString(" ")

fun Context.copiar(texto: String, aviso: String) {
    getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Despacho OS", texto))
    Toast.makeText(this, aviso, Toast.LENGTH_LONG).show()
}

/** Número no formato do wa.me. Sem DDD, assume 51. */
fun foneWhats(t: String): String {
    val d = t.filter { it.isDigit() }.trimStart('0')
    return when {
        d.length in 8..9 -> "5551$d"
        d.length in 10..11 -> "55$d"
        else -> d
    }
}

private fun Context.abrir(i: Intent): Boolean =
    runCatching { startActivity(i) }.onFailure { Toast.makeText(this, "Nenhum aplicativo consegue abrir isto", Toast.LENGTH_LONG).show() }.isSuccess

/** Abre o WhatsApp com a OS escrita. Direto na conversa do responsável, ou com a pessoa escolhendo o grupo da equipe. */
fun Context.enviarParaEquipe(o: Ordem, e: Equipe): Boolean {
    val whats = listOf("com.whatsapp", "com.whatsapp.w4b").filter { runCatching { packageManager.getPackageInfo(it, 0) }.isSuccess }
    if (e.citar) {
        val abre = whats.firstNotNullOfOrNull { packageManager.getLaunchIntentForPackage(it) }
        if (abre == null) { Toast.makeText(this, "Não encontrei o WhatsApp neste celular", Toast.LENGTH_LONG).show(); return false }
        copiar(respostaCurta(o, e, Ajustes(this).frase), "Resposta copiada. No grupo, arraste a mensagem original para o lado e cole.")
        return abrir(abre)
    }
    val texto = mensagemParaEquipe(o, e)
    if (!e.noGrupo && e.telefone.isNotBlank()) return abrir(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/${foneWhats(e.telefone)}?text=${Uri.encode(texto)}")))
    val envio = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, texto)
    return abrir(if (whats.size == 1) envio.setPackage(whats[0]) else Intent.createChooser(envio, "Enviar para ${e.nome}"))
}

fun Context.abrirMapa(o: Ordem) = abrir(Intent(Intent.ACTION_VIEW, Uri.parse(linkMapa(o))))
fun Context.abrirTrajeto(origem: String, o: Ordem) = abrir(Intent(Intent.ACTION_VIEW, Uri.parse(linkTrajeto(origem, o))))
fun Context.abrirSite(u: String) = abrir(Intent(Intent.ACTION_VIEW, Uri.parse(u)))
fun Context.ligar(t: String) = abrir(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + t.filter { it.isDigit() || it == '+' })))
fun Context.abrirAcessoNotificacoes() = abrir(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
fun Context.abrirInfoDoApp() = abrir(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
