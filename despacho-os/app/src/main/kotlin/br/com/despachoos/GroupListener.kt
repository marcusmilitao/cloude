package br.com.despachoos

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.Person

private val MENSAGEIROS = setOf("com.whatsapp", "com.whatsapp.w4b")

/** Lê as notificações do WhatsApp e cadastra somente os comunicados do grupo escolhido. */
class GroupListener : NotificationListenerService() {
    override fun onListenerConnected() {
        runCatching { activeNotifications }.getOrNull()?.forEach(::onNotificationPosted)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName in MENSAGEIROS) tratar(this, sbn.notification)
    }

    companion object {
        fun tratar(context: Context, n: Notification): Long? {
            var criada: Long? = null
            if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return null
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
                return null
            }
            if (!mesmoGrupo(conversa ?: titulo, grupo)) return null

            val banco = Banco.de(context)
            val mensagens = estilo?.messages.orEmpty()
            if (mensagens.isNotEmpty()) {
                for (m in mensagens) criada = receber(banco, grupo, m.person?.name?.toString().orEmpty(), m.text?.toString(), m.timestamp) ?: criada
            } else {
                val texto = n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: n.extras.getCharSequence(Notification.EXTRA_TEXT)
                criada = receber(banco, grupo, "", texto?.toString(), n.`when`)
            }
            if (mensagens.none { it.person?.name == SIMULACAO }) ajustes.ultimaLeitura = System.currentTimeMillis()
            return criada
        }

        /** Monta uma notificação igual à do WhatsApp, sem mostrá-la, e passa pela mesma leitura. */
        fun simular(context: Context, grupo: String, texto: String): Long? {
            val estilo = NotificationCompat.MessagingStyle(Person.Builder().setName("Eu").build()).setConversationTitle(grupo).setGroupConversation(true)
                .addMessage(texto, System.currentTimeMillis(), Person.Builder().setName(SIMULACAO).build())
            return tratar(context, NotificationCompat.Builder(context, "simulacao").setSmallIcon(R.drawable.ic_os).setStyle(estilo).build())
        }

        private fun receber(banco: Banco, grupo: String, quem: String, texto: String?, quando: Long): Long? {
            if (texto.isNullOrBlank()) return null
            if (!Leitor.ehComunicado(texto)) return null
            return banco.receber(grupo, quem, texto, quando, if (quem == SIMULACAO) "Simulada na tela de teste" else "Recebida do grupo")
        }

        fun permitido(context: Context): Boolean =
            Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty().split(':')
                .any { ComponentName.unflattenFromString(it)?.packageName == context.packageName }

        /** Alguns aparelhos derrubam o serviço; abrir o app pede ao Android para religar. */
        fun religar(context: Context) {
            if (BuildConfig.LEITURA && permitido(context)) runCatching { requestRebind(ComponentName(context, GroupListener::class.java)) }
        }
    }
}
