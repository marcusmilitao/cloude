package br.com.despachoos

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import kotlinx.coroutines.flow.MutableStateFlow

private val MENSAGEIROS = setOf("com.whatsapp", "com.whatsapp.w4b")

/** Lê as notificações do WhatsApp e cadastra somente os comunicados do grupo escolhido. */
class GroupListener : NotificationListenerService() {
    override fun onListenerConnected() { atual = this; ligado.value = true; reler() }

    override fun onListenerDisconnected() { ligado.value = false; atual = null }

    override fun onDestroy() { if (atual === this) { ligado.value = false; atual = null }; super.onDestroy() }

    /** Passa de novo pelos avisos que ainda estão na barra; o que já entrou não repete. */
    private fun reler() { runCatching { activeNotifications }.getOrNull()?.forEach(::onNotificationPosted) }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName !in MENSAGEIROS) return
        // Um aviso com defeito não pode derrubar o serviço: depois de quedas seguidas, o Android deixa de religá-lo.
        runCatching { Ajustes(this).ultimoAviso = System.currentTimeMillis(); tratar(this, sbn.notification) }
            .onFailure { Log.e("DespachoOS", "aviso não lido", it); runCatching { Ajustes(this).ultimaFalha = System.currentTimeMillis() } }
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
            if (!mesmoGrupo(conversa ?: titulo, grupo)) {
                // Não cadastra nada de outro grupo; só guarda o nome, para avisar se o grupo certo foi renomeado.
                if (conversa != null && estilo.isGroupConversation && estilo.messages.any { Leitor.temCabecalho(it.text?.toString().orEmpty()) }) ajustes.grupoParecido = limparTitulo(conversa)
                return null
            }

            val banco = Banco.de(context)
            val mensagens = estilo?.messages.orEmpty()
            if (mensagens.isNotEmpty()) {
                for (m in mensagens) criada = receber(context, banco, grupo, m.person?.name?.toString().orEmpty(), m.text?.toString(), m.timestamp) ?: criada
            } else {
                val texto = n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: n.extras.getCharSequence(Notification.EXTRA_TEXT)
                criada = receber(context, banco, grupo, "", texto?.toString(), n.`when`)
            }
            if (mensagens.none { it.person?.name == SIMULACAO }) { ajustes.ultimaLeitura = System.currentTimeMillis(); ajustes.grupoParecido = "" }
            return criada
        }

        /** Monta uma notificação igual à do WhatsApp, sem mostrá-la, e passa pela mesma leitura. */
        fun simular(context: Context, grupo: String, texto: String): Long? {
            val estilo = NotificationCompat.MessagingStyle(Person.Builder().setName("Eu").build()).setConversationTitle(grupo).setGroupConversation(true)
                .addMessage(texto, System.currentTimeMillis(), Person.Builder().setName(SIMULACAO).build())
            return tratar(context, NotificationCompat.Builder(context, "simulacao").setSmallIcon(R.drawable.ic_os).setStyle(estilo).build())
        }

        private fun receber(context: Context, banco: Banco, grupo: String, quem: String, texto: String?, quando: Long): Long? {
            if (texto.isNullOrBlank()) return null
            if (!Leitor.ehComunicado(texto)) return null
            val origem = if (quem == SIMULACAO) "Criada na tela de teste" else "Recebida do grupo"
            val partes = Leitor.separar(texto).ocorrencias
            val novas = if (partes.size < 2) listOfNotNull(banco.receber(grupo, quem, texto, quando, origem))
                else partes.mapNotNull { banco.receber(grupo, quem, it.texto, it.quando ?: quando, origem) }
            if (BuildConfig.LEITURA) novas.forEach { Avisos.mostrar(context, it) }
            return novas.firstOrNull()
        }

        fun permitido(context: Context): Boolean =
            Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty().split(':')
                .any { ComponentName.unflattenFromString(it)?.packageName == context.packageName }

        /** Se o Android está entregando as notificações a este app agora. */
        val ligado = MutableStateFlow(false)
        private var atual: GroupListener? = null
        /** Tempo para o Android ligar o serviço sozinho quando o app abre. */
        const val TOLERANCIA = 6_000L

        /** Ligado: relê a barra, para não perder nada. Parado: religa. */
        fun verificar(context: Context) {
            if (!BuildConfig.LEITURA || !permitido(context)) return
            if (ligado.value) atual?.reler() else religar(context)
        }

        /**
         * O pedido oficial (requestRebind) só vale depois de um desligamento pedido pelo próprio app; quando é o sistema que derruba, nada acontece.
         * Desativar e reativar o serviço obriga o Android a ligá-lo de novo, sem perder a permissão.
         */
        fun religar(context: Context) {
            val servico = ComponentName(context, GroupListener::class.java)
            runCatching {
                for (estado in listOf(PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.COMPONENT_ENABLED_STATE_ENABLED))
                    context.packageManager.setComponentEnabledSetting(servico, estado, PackageManager.DONT_KILL_APP)
            }
            runCatching { requestRebind(servico) }
        }
    }
}
