package br.com.despachoos

import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TelaAjustes(voltar: () -> Unit, abrir: (String) -> Unit) {
    val context = LocalContext.current
    val banco = Banco.de(context)
    val ajustes = remember { Ajustes(context) }
    var permitido by remember { mutableStateOf(GroupListener.permitido(context)) }
    LifecycleResumeEffect(Unit) { permitido = GroupListener.permitido(context); onPauseOrDispose { } }
    var grupo by remember { mutableStateOf(ajustes.grupo) }
    var equipes by remember { mutableStateOf(ajustes.equipes) }
    val vistos by doBanco(Unit, emptyList<String>()) { ajustes.gruposVistos }
    var copia by remember { mutableStateOf<JSONObject?>(null) }
    val mudarEquipes = { l: List<Equipe> -> equipes = l; ajustes.equipes = l }

    fun avisar(t: String) = Toast.makeText(context, t, Toast.LENGTH_LONG).show()
    val exportar = rememberLauncherForActivityResult(CreateDocument("application/json")) { uri ->
        if (uri != null) runCatching {
            val j = JSONObject().put("versao", 1).put("ordens", banco.exportar())
            context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(j.toString().toByteArray()) }
        }.onSuccess { avisar("Cópia salva") }.onFailure { avisar("Não consegui salvar a cópia") }
    }
    val importar = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) runCatching {
            JSONObject(context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }).also { it.getJSONArray("ordens") }
        }.onSuccess { copia = it }.onFailure { avisar("Este arquivo não é uma cópia do Despacho OS") }
    }

    TelaBase("Ajustes", voltar) {
        if (!BuildConfig.LEITURA) Aviso(Icons.Default.Info, "Esta versão não lê o grupo sozinha. Copie a mensagem no WhatsApp e use Nova OS, ou recupere por período com a conversa exportada.")
        if (BuildConfig.LEITURA) Secao("1. Permitir a leitura")
        if (!BuildConfig.LEITURA) Unit else if (permitido) Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.CheckCircle, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(8.dp)); Text("Acesso às notificações liberado")
        } else {
            Text("O app lê as mensagens do grupo pelas notificações do WhatsApp neste celular. Ligue \"Leitura do grupo de OS\" na tela que vai abrir.")
            Button({ context.abrirAcessoNotificacoes() }, Modifier.fillMaxWidth()) { Text("Liberar acesso às notificações") }
            if (Build.VERSION.SDK_INT >= 33) {
                Text("Se aparecer \"Configuração restrita\", abra as informações do app, toque nos três pontos no canto, escolha \"Permitir configurações restritas\" e tente de novo.", style = MaterialTheme.typography.bodyMedium)
                OutlinedButton({ context.abrirInfoDoApp() }, Modifier.fillMaxWidth()) { Text("Abrir informações do app") }
            }
        }

        Secao(if (BuildConfig.LEITURA) "2. Grupo de entrada" else "Grupo de entrada")
        OutlinedTextField(
            grupo, { grupo = it; ajustes.grupo = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Nome do grupo no WhatsApp") },
            supportingText = { Text(if (grupo.isBlank()) "Escreva o nome igual ao do WhatsApp." else if (!BuildConfig.LEITURA) "Usado na simulação e na recuperação." else if (ajustes.ultimaLeitura > 0) "Última mensagem lida em ${dataHora(ajustes.ultimaLeitura)}" else "Nenhuma mensagem lida ainda.") },
        )
        if (grupo.isBlank() && vistos.isNotEmpty()) {
            Text("Ou escolha um grupo que mandou mensagem há pouco:")
            for (v in vistos) OutlinedButton({ grupo = v; ajustes.grupo = v }, Modifier.fillMaxWidth()) { Text(v) }
        }
        if (BuildConfig.LEITURA) Text("Não silencie o grupo. Com a conversa aberta na tela, o WhatsApp não notifica e a mensagem não é lida; nesse caso, copie e use Nova OS.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

        Secao(if (BuildConfig.LEITURA) "3. Equipes" else "Equipes")
        Text("Com telefone, a OS abre direto na conversa. Sem telefone, você escolhe o grupo da equipe na hora.", style = MaterialTheme.typography.bodyMedium)
        equipes.forEachIndexed { i, e ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(e.nome, { v -> mudarEquipes(equipes.toMutableList().also { it[i] = e.copy(nome = v) }) }, Modifier.weight(1f), singleLine = true, label = { Text("Nome") })
                OutlinedTextField(
                    e.telefone, { v -> mudarEquipes(equipes.toMutableList().also { it[i] = e.copy(telefone = v) }) }, Modifier.weight(1f), singleLine = true,
                    label = { Text("WhatsApp") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                )
                IconButton({ mudarEquipes(equipes.filterIndexed { k, _ -> k != i }) }, enabled = equipes.size > 1) { Icon(Icons.Default.Delete, "Remover ${e.nome}") }
            }
        }
        TextButton({ mudarEquipes(equipes + Equipe("Equipe ${equipes.size + 1}")) }) { Icon(Icons.Default.Add, null); Text("Adicionar equipe") }

        Secao("Testar e recuperar")
        OutlinedButton({ abrir("simular") }, Modifier.fillMaxWidth()) { Text("Simular mensagem do grupo") }
        OutlinedButton({ abrir("recuperar") }, Modifier.fillMaxWidth()) { Text("Recuperar ocorrências por período") }

        Secao("Cópia de segurança")
        Text("As ordens ficam só neste celular. Salve uma cópia de vez em quando.", style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ exportar.launch("despacho-os-${SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date())}.json") }) { Text("Salvar cópia") }
            OutlinedButton({ importar.launch(arrayOf("*/*")) }) { Text("Restaurar") }
        }
    }
    copia?.let { j ->
        Confirmar("Restaurar esta cópia?", "As ordens que estão no app agora serão substituídas pelas ${j.getJSONArray("ordens").length()} da cópia.", "Restaurar", "Voltar", { copia = null }) {
            runCatching { banco.importar(j.getJSONArray("ordens")) }.onSuccess { avisar("Cópia restaurada") }.onFailure { avisar("A cópia está danificada; nada foi alterado") }
            copia = null
        }
    }
}
