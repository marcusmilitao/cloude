package br.com.despachoos

import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import android.content.pm.PackageManager
import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import androidx.lifecycle.compose.LifecycleResumeEffect
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CampoMinutos(nome: String, inicial: Int, modifier: Modifier, mudar: (Int) -> Unit) {
    var texto by rememberSaveable { mutableStateOf(if (inicial > 0) "$inicial" else "") }
    OutlinedTextField(
        texto, { t -> texto = t.filter { it.isDigit() }.take(5); mudar(texto.toIntOrNull() ?: 0) }, modifier, singleLine = true,
        label = { Text(nome) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
}

/** Abre a agenda para escolher um número. Só o contato escolhido fica legível, sem pedir acesso à agenda. */
private class EscolherTelefone : ActivityResultContract<Void?, Uri?>() {
    override fun createIntent(context: Context, input: Void?) = Intent(Intent.ACTION_PICK, Phone.CONTENT_URI)
    override fun parseResult(resultCode: Int, intent: Intent?): Uri? = intent?.data
}

@Composable
fun TelaAjustes(voltar: () -> Unit, abrir: (String) -> Unit) {
    val context = LocalContext.current
    val banco = Banco.de(context)
    val ajustes = remember { Ajustes(context) }
    var permitido by remember { mutableStateOf(GroupListener.permitido(context)) }
    var avisar by remember { mutableStateOf(ajustes.avisarNova) }
    var podeAvisar by remember { mutableStateOf(Avisos.permitido(context)) }
    val pedido = rememberLauncherForActivityResult(RequestPermission()) { ok -> podeAvisar = Avisos.permitido(context); if (!ok) Avisos.configuracoes(context) }
    val pedirAviso = { if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) pedido.launch(Manifest.permission.POST_NOTIFICATIONS) else Avisos.configuracoes(context) }
    LifecycleResumeEffect(Unit) { permitido = GroupListener.permitido(context); podeAvisar = Avisos.permitido(context); onPauseOrDispose { } }
    var grupo by remember { mutableStateOf(ajustes.grupo) }
    var frase by remember { mutableStateOf(ajustes.frase) }
    var rotas by remember { mutableStateOf(ajustes.usarRotas) }
    var chave by remember { mutableStateOf(ajustes.chaveRotas) }
    var teste by remember { mutableStateOf("") }
    val escopo = rememberCoroutineScope()
    var enviar by remember { mutableStateOf(ajustes.enviarMensagem) }
    val ligado by GroupListener.ligado.collectAsState()
    var equipes by remember { mutableStateOf(ajustes.equipes) }
    val vistos by doBanco(Unit, emptyList<String>()) { ajustes.gruposVistos }
    var copia by remember { mutableStateOf<JSONObject?>(null) }
    val mudarEquipes = { l: List<Equipe> -> equipes = l; ajustes.equipes = l }

    fun avisar(t: String) = Toast.makeText(context, t, Toast.LENGTH_LONG).show()
    var escolhendo by rememberSaveable { mutableIntStateOf(-1) }
    val contato = rememberLauncherForActivityResult(EscolherTelefone()) { uri ->
        val e = equipes.getOrNull(escolhendo)
        if (uri != null && e != null) runCatching {
            context.contentResolver.query(uri, arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER), null, null, null)!!.use { it.moveToFirst(); it.getString(0).orEmpty() to it.getString(1).orEmpty() }
        }.onSuccess { (nome, fone) -> mudarEquipes(equipes.toMutableList().also { it[escolhendo] = e.copy(responsavel = nome, telefone = fone) }) }.onFailure { avisar("Não consegui ler o contato") }
    }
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
        if (!BuildConfig.LEITURA) Unit else if (permitido) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(if (ligado) Icons.Default.CheckCircle else Icons.Default.NotificationsOff, null, tint = if (ligado) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                Spacer(Modifier.width(8.dp)); Text(if (ligado) "Leitura ligada" else "Permissão liberada, mas a leitura está parada")
            }
            Text("Último aviso do WhatsApp, de qualquer conversa: " + (if (ajustes.ultimoAviso > 0) dataHora(ajustes.ultimoAviso) else "nenhum ainda") + if (ajustes.ultimaFalha > 0) "\nÚltimo aviso que não consegui ler: ${dataHora(ajustes.ultimaFalha)}" else "", style = MaterialTheme.typography.bodyMedium)
            if (!ligado) {
                Button({ GroupListener.religar(context); avisar("Pedi ao Android para religar. Pode levar alguns segundos.") }, Modifier.fillMaxWidth()) { Text("Religar leitura") }
                Text("Se não religar, desligue e ligue de novo \"Leitura do grupo de OS\". Não precisa desinstalar.", style = MaterialTheme.typography.bodyMedium)
                OutlinedButton({ context.abrirAcessoNotificacoes() }, Modifier.fillMaxWidth()) { Text("Abrir acesso às notificações") }
            }
            Text("Para o celular não parar a leitura, deixe a bateria deste app em \"Sem restrições\" e não use \"Forçar parada\".", style = MaterialTheme.typography.bodyMedium)
            OutlinedButton({ context.abrirInfoDoApp() }, Modifier.fillMaxWidth()) { Text("Abrir bateria e informações do app") }
        } else {
            Text("O app lê as mensagens do grupo pelas notificações do WhatsApp neste celular. Ligue \"Leitura do grupo de OS\" na tela que vai abrir.")
            Button({ context.abrirAcessoNotificacoes() }, Modifier.fillMaxWidth()) { Text("Liberar acesso às notificações") }
            if (Build.VERSION.SDK_INT >= 33) {
                Text("Se aparecer \"Configuração restrita\", abra as informações do app, toque nos três pontos no canto, escolha \"Permitir configurações restritas\" e tente de novo.", style = MaterialTheme.typography.bodyMedium)
                OutlinedButton({ context.abrirInfoDoApp() }, Modifier.fillMaxWidth()) { Text("Abrir informações do app") }
            }
        }

        if (BuildConfig.LEITURA) {
            Row(Modifier.fillMaxWidth().toggleable(avisar) { avisar = it; ajustes.avisarNova = it; if (it && !podeAvisar) pedirAviso() }, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Avisar com som quando entrar OS", fontWeight = FontWeight.SemiBold)
                    Text("Prioridade alta aparece por cima da tela e vibra mais.", style = MaterialTheme.typography.bodyMedium)
                }
                Switch(avisar, null)
            }
            if (avisar && !podeAvisar) {
                Aviso(Icons.Default.NotificationsOff, "O Android está bloqueando os avisos deste app. A leitura do grupo continua funcionando.")
                OutlinedButton({ pedirAviso() }, Modifier.fillMaxWidth()) { Text("Permitir avisos") }
            }
        }

        Secao(if (BuildConfig.LEITURA) "2. Grupo de entrada" else "Grupo de entrada")
        OutlinedTextField(
            grupo, { grupo = it; ajustes.grupo = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Nome do grupo no WhatsApp") },
            supportingText = { Text(if (grupo.isBlank()) "Escreva o nome igual ao do WhatsApp." else if (!BuildConfig.LEITURA) "Usado no teste e na recuperação." else if (ajustes.ultimaLeitura > 0) "Última mensagem lida em ${dataHora(ajustes.ultimaLeitura)}" else "Nenhuma mensagem lida ainda.") },
        )
        if (grupo.isBlank() && vistos.isNotEmpty()) {
            Text("Ou escolha um grupo que mandou mensagem há pouco:")
            for (v in vistos) OutlinedButton({ grupo = v; ajustes.grupo = v }, Modifier.fillMaxWidth()) { Text(v) }
        }
        if (BuildConfig.LEITURA) Text("Não silencie o grupo. Com a conversa aberta na tela, o WhatsApp não notifica e a mensagem não é lida; nesse caso, copie e use Nova OS.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

        Secao(if (BuildConfig.LEITURA) "3. Equipes" else "Equipes")
        Row(Modifier.fillMaxWidth().toggleable(enviar) { enviar = it; ajustes.enviarMensagem = it }, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Enviar mensagem ao despachar", fontWeight = FontWeight.SemiBold)
                Text(if (enviar) "Despachar abre o WhatsApp com a OS escrita." else "Despachar só muda a OS no aplicativo.", style = MaterialTheme.typography.bodyMedium)
            }
            Switch(enviar, null)
        }
        if (enviar) Text("No grupo, a OS termina com @ e o nome do responsável. Para o WhatsApp avisar a pessoa, toque no nome dela na lista que aparece antes de enviar; se a lista não abrir, apague a última letra e digite de novo.", style = MaterialTheme.typography.bodyMedium)
        equipes.forEachIndexed { i, e ->
            val mudar = { nova: Equipe -> mudarEquipes(equipes.toMutableList().also { it[i] = nova }) }
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(Modifier.padding(12.dp), Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(e.nome, { mudar(e.copy(nome = it)) }, Modifier.weight(1f), singleLine = true, label = { Text("Nome da equipe") })
                        IconButton({ mudarEquipes(equipes.filterIndexed { k, _ -> k != i }) }, enabled = equipes.size > 1) { Icon(Icons.Default.Delete, "Remover ${e.nome}") }
                    }
                    OutlinedTextField(
                        e.responsavel, { mudar(e.copy(responsavel = it)) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Responsável") }, prefix = { Text("@") },
                        trailingIcon = { IconButton({ escolhendo = i; runCatching { contato.launch(null) }.onFailure { avisar("Não encontrei a agenda do celular") } }) { Icon(Icons.Default.Contacts, "Escolher contato de ${e.nome}") } },
                    )
                    OutlinedTextField(
                        e.telefone, { mudar(e.copy(telefone = it)) }, Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text("WhatsApp do responsável") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    )
                    if (enviar) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(!e.citar && e.noGrupo, { mudar(e.copy(noGrupo = true, citar = false)) }, { Text("Enviar no grupo") })
                        FilterChip(!e.citar && !e.noGrupo, { mudar(e.copy(noGrupo = false, citar = false)) }, { Text("Direto ao responsável") })
                    }
                    if (enviar) FilterChip(e.citar, { mudar(e.copy(citar = true)) }, { Text("Responder citando a mensagem original") })
                    if (enviar && !e.citar && !e.noGrupo && e.telefone.isBlank()) Text("Informe o WhatsApp para abrir direto na conversa.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        if (enviar && equipes.any { it.citar }) OutlinedTextField(
            frase, { frase = it; ajustes.frase = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Começo da resposta") },
            supportingText = { Text("Ficará: " + respostaCurta(Ordem(), equipes.first { it.citar }, frase)) },
        )
        TextButton({ mudarEquipes(equipes + Equipe("Equipe ${equipes.size + 1}")) }) { Icon(Icons.Default.Add, null); Text("Adicionar equipe") }

        Secao("Prazos")
        Text("Passando do prazo, o tempo aparece em vermelho. Em branco, não destaca.", style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CampoMinutos("Espera (min)", ajustes.limiteEspera, Modifier.weight(1f)) { ajustes.limiteEspera = it }
            CampoMinutos("Atendimento (min)", ajustes.limiteAtendimento, Modifier.weight(1f)) { ajustes.limiteAtendimento = it }
        }

        Secao("Deslocamento")
        Text("O app mede a distância em linha reta e soma uma porcentagem, porque o caminho pelas ruas é maior. O tempo sai dessa distância e da velocidade média.", style = MaterialTheme.typography.bodyMedium)
        CampoMinutos("Acréscimo sobre a linha reta (%)", ajustes.acrescimo, Modifier.fillMaxWidth()) { ajustes.acrescimo = it }
        CampoMinutos("Velocidade média (km/h)", ajustes.velocidade, Modifier.fillMaxWidth()) { ajustes.velocidade = it }
        Row(Modifier.fillMaxWidth().toggleable(rotas) { rotas = it; ajustes.usarRotas = it }, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Consultar rota e trânsito na TomTom", fontWeight = FontWeight.SemiBold)
                Text(if (rotas) "Precisa de internet e de uma chave." else "Desligado: usa só a estimativa acima.", style = MaterialTheme.typography.bodyMedium)
            }
            Switch(rotas, null)
        }
        if (rotas) {
            OutlinedTextField(
                chave, { chave = it; ajustes.chaveRotas = it; teste = "" }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Chave da TomTom") }, visualTransformation = PasswordVisualTransformation(),
                supportingText = { Text("Com ela, o tempo e os km seguem as ruas e o trânsito de agora. O app envia à TomTom só a posição dos dois endereços.") },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ context.abrirSite("https://developer.tomtom.com/") }) { Text("Criar chave") }
                OutlinedButton({ teste = "Testando…"; escopo.launch { teste = Rotas.testar(ajustes.chaveRotas) } }, enabled = chave.isNotBlank()) { Text("Testar chave") }
            }
            if (teste.isNotEmpty()) Text(teste)
        }

        Secao("Previsão de atendimento")
        OutlinedButton({ abrir("tempos") }, Modifier.fillMaxWidth()) { Text("Tempo médio por tipo de ocorrência") }

        Secao("Testar e recuperar")
        OutlinedButton({ abrir("simular") }, Modifier.fillMaxWidth()) { Text("Criar OS de teste") }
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
