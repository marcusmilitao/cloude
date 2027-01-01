package br.com.despachoos

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat

/** Avisa com som quando entra uma OS pelo grupo; prioridade alta aparece por cima da tela e vibra mais. */
object Avisos {
    const val ORDEM = "ordem"
    private const val NORMAL = "os_nova"
    private const val ALTA = "os_alta"
    private fun central(c: Context) = c.getSystemService(NotificationManager::class.java)

    /** O Android deixa este app mostrar avisos. */
    fun permitido(c: Context): Boolean = central(c).areNotificationsEnabled() &&
        (Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    private fun criarCanais(c: Context) = central(c).createNotificationChannels(listOf(
        NotificationChannel(NORMAL, "OS nova", NotificationManager.IMPORTANCE_DEFAULT),
        NotificationChannel(ALTA, "OS de prioridade alta", NotificationManager.IMPORTANCE_HIGH).apply { enableVibration(true); vibrationPattern = longArrayOf(0, 600, 250, 600, 250, 600) },
    ))

    /** Uma falha aqui não pode atrapalhar o cadastro da OS. Sem nome nem telefone, porque o aviso pode aparecer na tela bloqueada. */
    fun mostrar(c: Context, id: Long) {
        if (!Ajustes(c).avisarNova) return
        runCatching {
            val o = Banco.de(c).ordem(id) ?: return
            criarCanais(c)
            val titulo = (if (o.simulada) "TESTE: " else "") + (if (o.alta) "PRIORIDADE ALTA" else "OS nova") + if (o.situacao == Situacao.CONFERIR) " para conferir" else ""
            val texto = listOf(o.enderecoCompleto.takeIf { o.endereco.isNotBlank() } ?: o.alerta, o.tipo).filter { it.isNotBlank() }.joinToString("\n")
            val abrir = Intent(c, MainActivity::class.java).putExtra(ORDEM, id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            central(c).notify(id.toInt(), NotificationCompat.Builder(c, if (o.alta) ALTA else NORMAL).setSmallIcon(R.drawable.ic_os)
                .setContentTitle(titulo).setContentText(texto.replace('\n', ' ')).setStyle(NotificationCompat.BigTextStyle().bigText(texto))
                .setPriority(if (o.alta) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT).setDefaults(if (o.alta) 0 else NotificationCompat.DEFAULT_ALL)
                .setCategory(NotificationCompat.CATEGORY_MESSAGE).setColor(if (o.alta) 0xFFB3261E.toInt() else 0xFF0B4F6C.toInt()).setAutoCancel(true)
                .setContentIntent(PendingIntent.getActivity(c, id.toInt(), abrir, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)).build())
        }.onFailure { Log.e("DespachoOS", "aviso não mostrado", it) }
    }

    /** Quem abriu o app já está vendo a lista. */
    fun limpar(c: Context) { runCatching { central(c).cancelAll() } }

    fun configuracoes(c: Context) { runCatching { c.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName)) } }
}
