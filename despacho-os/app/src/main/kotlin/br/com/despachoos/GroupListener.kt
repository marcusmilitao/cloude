package br.com.despachoos

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat

private val MENSAGEIROS = setOf("com.whatsapp", "com.whatsapp.w4b")

/** Lê as notificações do WhatsApp e cadastra somente as mensagens do grupo escolhido. */
class GroupListener : NotificationListenerService() {
    override fun onListenerConnected() {
        runCatching { activeNotifications }.getOrNull()?.forEach(::onNotificationPosted)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName in MENSAGEIROS) tratar(this, sbn.notification)
    }

    companion object {
        fun tratar(context: Context, n: Notification) {
            if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
            val ajustes = Ajustes(context)
            val estilo = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)
            val titulo = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val conversa = estilo?.conversationTitle?.toString()
            val grupo = ajustes.grupo
            if (grupo.isEmpty()) {
                if (conversa != null && estilo.isGroupConversation) {
                    val nome = limparTitulo(conversa)
                    ajustes.gruposVistos = listOf(nome) + (ajustes.gruposVistos - nome)
                    Banco.de(context).versao.let { v -> v.value++ }
                }
                return
            }
            if (!mesmoGrupo(conversa ?: titulo, grupo)) return

            val banco = Banco.de(context)
            val mensagens = estilo?.messages.orEmpty()
            if (mensagens.isNotEmpty()) {
                for (m in mensagens) receber(banco, grupo, m.person?.name?.toString().orEmpty(), m.text?.toString(), m.timestamp)
            } else {
                val texto = n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: n.extras.getCharSequence(Notification.EXTRA_TEXT)
                receber(banco, grupo, "", texto?.toString(), n.`when`)
            }
            ajustes.ultimaLeitura = System.currentTimeMillis()
        }

        private fun receber(banco: Banco, grupo: String, quem: String, texto: String?, quando: Long) {
            if (texto.isNullOrBlank()) return
            if (norm(texto).let { "mensagem foi apagada" in it || "mensagem apagada" in it || "message was deleted" in it }) return
            banco.receber(grupo, quem, texto, quando)
        }

        fun permitido(context: Context): Boolean =
            Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty().split(':')
                .any { ComponentName.unflattenFromString(it)?.packageName == context.packageName }

        /** Alguns aparelhos derrubam o serviço; abrir o app pede ao Android para religar. */
        fun religar(context: Context) {
            if (permitido(context)) runCatching { requestRebind(ComponentName(context, GroupListener::class.java)) }
        }
    }
}
