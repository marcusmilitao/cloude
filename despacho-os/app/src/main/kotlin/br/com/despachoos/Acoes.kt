package br.com.despachoos

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast

fun linkMapa(o: Ordem): String = "https://www.google.com/maps/search/?api=1&query=" + Uri.encode(o.enderecoCompleto.replace(Regex("\\([^)]*\\)"), "") + " - RS")

fun mensagemParaEquipe(o: Ordem): String = buildList {
    add(if (o.numero.isNotBlank()) "*ORDEM DE SERVIÇO ${o.numero}*" else "*ORDEM DE SERVIÇO*")
    add("")
    add("*Endereço:* ${o.enderecoCompleto}")
    if (o.cliente.isNotBlank()) add("*Cliente:* ${o.cliente}")
    if (o.telefone.isNotBlank()) add("*Telefone:* ${o.telefone}")
    if (o.servico.isNotBlank()) add("*Serviço:* ${o.servico}")
    add("")
    add("Mapa: ${linkMapa(o)}")
}.joinToString("\n")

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

/** Abre o WhatsApp com a OS escrita. Com telefone, direto na conversa; sem telefone, a pessoa escolhe o grupo da equipe. */
fun Context.enviarParaEquipe(o: Ordem, e: Equipe): Boolean {
    val texto = mensagemParaEquipe(o)
    if (e.telefone.isNotBlank()) return abrir(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/${foneWhats(e.telefone)}?text=${Uri.encode(texto)}")))
    val envio = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, texto)
    val whats = listOf("com.whatsapp", "com.whatsapp.w4b").filter { runCatching { packageManager.getPackageInfo(it, 0) }.isSuccess }
    return abrir(if (whats.size == 1) envio.setPackage(whats[0]) else Intent.createChooser(envio, "Enviar para ${e.nome}"))
}

fun Context.abrirMapa(o: Ordem) = abrir(Intent(Intent.ACTION_VIEW, Uri.parse(linkMapa(o))))
fun Context.ligar(t: String) = abrir(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + t.filter { it.isDigit() || it == '+' })))
fun Context.abrirAcessoNotificacoes() = abrir(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
fun Context.abrirInfoDoApp() = abrir(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
