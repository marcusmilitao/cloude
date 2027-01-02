package br.com.despachoos

import android.app.Notification
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import org.json.JSONArray
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "pt-rBR-w400dp-h860dp-xhdpi")
class AppTest {
    @get:Rule val tela = createAndroidComposeRule<MainActivity>()
    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private val banco get() = Banco.de(ctx)

    @After fun fim() = Banco.fecharParaTeste()

    private fun aviso(grupo: String, vararg msgs: Pair<Long, String>): Notification {
        val estilo = NotificationCompat.MessagingStyle(Person.Builder().setName("Eu").build()).setConversationTitle(grupo).setGroupConversation(true)
        for ((t, m) in msgs) estilo.addMessage(m, t, Person.Builder().setName("Central").build())
        return NotificationCompat.Builder(ctx, "x").setSmallIcon(android.R.drawable.ic_dialog_email).setStyle(estilo).build()
    }

    private fun foto(nome: String) {
        tela.waitForIdle()
        val pasta = System.getenv("FOTOS") ?: return
        tela.runOnUiThread {
            val v = tela.activity.window.decorView
            val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
            v.draw(Canvas(b))
            File(pasta, "$nome.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun esperar(t: String) = tela.waitUntil(5000) { tela.onAllNodesWithText(t, substring = true).fetchSemanticsNodes().isNotEmpty() }

    private val os1 = "*DESPACHO DE OCORRÊNCIA*\n\n*Prioridade:* Alta\n*Tipo de ocorrência:* Vistoria técnica\nOS: 4521\nCliente: Maria Souza\nEndereço: Av. Ipiranga, 1200 - Azenha\nTelefone: (51) 99876-5432\nServiço: Troca de medidor"

    @Test fun leSomenteOGrupoESemRepetir() {
        Ajustes(ctx).grupo = ""
        GroupListener.tratar(ctx, aviso("Entrada OS", 1L to os1))
        assertEquals(0, banco.ordens().size); assertEquals(listOf("Entrada OS"), Ajustes(ctx).gruposVistos)
        Ajustes(ctx).grupo = "Entrada OS"
        GroupListener.tratar(ctx, aviso("Família", 1L to os1))
        assertEquals(0, banco.ordens().size)
        GroupListener.tratar(ctx, aviso("Entrada OS", 1L to os1))
        GroupListener.tratar(ctx, aviso("Entrada OS (2 mensagens)", 1L to os1, 2L to "ok, obrigado"))
        val l = banco.ordens()
        assertEquals(listOf(Situacao.NOVA), l.map { it.situacao }); assertEquals("Central", l[0].remetente)
        GroupListener.tratar(ctx, aviso("Entrada OS", 3L to os1))
        assertTrue(banco.ordens()[0].alerta.startsWith("Já existe"))
    }

    @Test fun despachaEConclui() {
        Ajustes(ctx).enviarMensagem = true
        Ajustes(ctx).equipes = listOf(Equipe("Equipe 1", "51 99999-0000", "Ana Souza"), Equipe("Equipe 2"), Equipe("Equipe 3"))
        Ajustes(ctx).grupo = "Entrada OS"
        val agora = System.currentTimeMillis()
        GroupListener.tratar(ctx, aviso("Entrada OS", agora - 8_000_000 to os1, agora - 900_000 to "DESPACHO DE OCORRÊNCIA\nPrioridade: Baixa\nProtocolo CAD: 4522\nEnd: : Rua dos Andradas 1001 Centro Histórico\nDescrição: vazamento", agora - 60_000 to "DESPACHO DE OCORRÊNCIA\nEnd: Rua A, 10 - Canoas/RS"))
        esperar("Av. Ipiranga"); foto("1-inicio")
        tela.onNodeWithText("Av. Ipiranga", substring = true).performClick()
        esperar("Despachar para"); foto("2-ordem")
        tela.onNodeWithText("Equipe 1", substring = true).performScrollTo().performClick()
        esperar("Você enviou a OS?")
        val i = shadowOf(tela.activity).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, i.action); assertTrue(i.dataString!!.startsWith("https://wa.me/5551999990000?text=")); assertTrue("Ipiranga" in i.dataString!!)
        assertTrue(mensagemParaEquipe(banco.ordens().first { it.numero == "4521" }).startsWith("*DESPACHO DE OCORRÊNCIA*\n\n*Prioridade:* Alta\n\n*Tipo de ocorrência:* Vistoria técnica\n\n*Protocolo CAD:* 4521"))
        tela.onNodeWithText("Não enviei").performClick(); tela.waitForIdle()
        assertEquals(Situacao.NOVA, banco.ordens().first { it.numero == "4521" }.situacao)
        tela.onNodeWithText("Equipe 1", substring = true).performScrollTo().performClick()
        // O Android fechou o app enquanto a pessoa estava no WhatsApp: a pergunta tem de continuar lá.
        tela.activityRule.scenario.recreate(); esperar("Você enviou a OS?")
        tela.onNodeWithText("Sim, enviei").performClick()
        esperar("Marcar como concluída"); foto("3-em-campo")
        tela.onNodeWithText("Marcar como concluída").performScrollTo().performClick()
        esperar("Reabrir OS")
        val o = banco.ordens().first { it.numero == "4521" }
        assertEquals(Situacao.CONCLUIDA, o.situacao); assertEquals("Equipe 1", o.equipe); assertEquals(3, banco.eventos(o.id).size)
        tela.onNodeWithContentDescription("Voltar").performClick()
        esperar("A conferir (1)"); tela.onNodeWithText("A conferir (1)").performClick(); esperar("Endereço fora de Porto Alegre"); foto("4-conferir")
        tela.onNodeWithText("Canoas", substring = true).performClick(); esperar("Conferir e cadastrar como OS"); tela.onNodeWithText("Conferir e cadastrar como OS").performScrollTo().performClick(); esperar("Salvar OS")
        tela.onNodeWithText("Salvar OS").performScrollTo().performClick(); esperar("O endereço é em Porto Alegre?")
        tela.onAllNodesWithText("Voltar").onLast().performClick()
        assertEquals(1, banco.ordens().count { it.situacao == Situacao.CONFERIR })
    }

    @Test fun cadastroManual() {
        Ajustes(ctx).enviarMensagem = true
        tela.onNodeWithContentDescription("Nova OS").performClick()
        tela.onNodeWithText("Salvar OS").performScrollTo().performClick()
        tela.onNodeWithText("Informe o endereço").assertExists()
        tela.onNodeWithText("Endereço em Porto Alegre *").performScrollTo().performTextInput("Rua Vicente da Fontoura, 20"); foto("5-nova")
        tela.onNodeWithText("Salvar OS").performScrollTo().performClick()
        esperar("Despachar para")
        assertEquals(Situacao.NOVA, banco.ordens().single().situacao)
        tela.onNodeWithContentDescription("Voltar").performClick()
        tela.onNodeWithContentDescription("Ajustes").performClick(); foto("6-ajustes"); tela.onAllNodesWithText("Responder citando a mensagem original")[2].performScrollTo().performClick(); tela.onNodeWithText("Adicionar equipe").performScrollTo(); foto("6b-equipes")
    }

    @Test fun compartilharDoWhatsApp() {
        tela.activityRule.scenario.onActivity { shadowOf(it); it.startActivity(Intent()) }
        val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, os1)
        tela.runOnUiThread { MainActivity::class.java.getDeclaredMethod("onNewIntent", Intent::class.java).apply { isAccessible = true }.invoke(tela.activity, i) }
        esperar("Salvar OS")
        tela.onNodeWithText("Av. Ipiranga, 1200 - Azenha").assertExists()
    }

    @Test fun simulaChegadaNoGrupo() {
        Ajustes(ctx).grupo = "Entrada OS"
        tela.onNodeWithContentDescription("Ajustes").performClick()
        tela.onNodeWithText("Criar OS de teste").performScrollTo().performClick()
        tela.onNodeWithText("Enviar teste").performScrollTo().performClick()
        esperar("Cadastrada em Novas."); foto("7-simular")
        val o = banco.ordens().single()
        assertTrue(o.simulada); assertEquals(0L, Ajustes(ctx).ultimaLeitura); assertTrue("NÃO ATENDER" in mensagemParaEquipe(o))
        // Uma ocorrência real com o mesmo protocolo não pode ser barrada pela simulação.
        GroupListener.tratar(ctx, aviso("Entrada OS", 5L to o.mensagem))
        assertEquals(2, banco.ordens().count { it.situacao == Situacao.NOVA })
        esperar("Apagar testes (1)"); tela.onNodeWithText("Apagar testes (1)").performScrollTo().performClick(); tela.waitForIdle()
        assertFalse(banco.ordens().single().simulada)
    }

    @Test fun recuperaPorPeriodo() {
        val hoje = java.text.SimpleDateFormat("dd/MM/yyyy").format(java.util.Date())
        fun msg(p: String) = "*DESPACHO DE OCORRÊNCIA*\n\n*Protocolo CAD:* $p\n\n*End:* : Rua A 1 Azenha"
        GroupListener.tratar(ctx, aviso("Entrada OS".also { Ajustes(ctx).grupo = it }, 1L to msg("P1")))
        val f = File(ctx.cacheDir, "conversa.txt").apply { writeText("01/01/2020 10:00 - Central: ${msg("P0")}\n$hoje 00:01 - Central: ${msg("P1")}\n$hoje 00:02 - Central: ${msg("P2")}\n$hoje 00:03 - Ana: ok\n$hoje 00:04 - Central: ${msg("P2")}\n$hoje 00:05 - Central: ${msg("P3").replace("Rua A 1 Azenha", "Rua B 2 Cristal")}") }
        val i = Intent(Intent.ACTION_SEND_MULTIPLE).setType("text/*").putParcelableArrayListExtra(Intent.EXTRA_STREAM, arrayListOf(android.net.Uri.fromFile(f)))
        tela.runOnUiThread { MainActivity::class.java.getDeclaredMethod("onNewIntent", Intent::class.java).apply { isAccessible = true }.invoke(tela.activity, i) }
        esperar("4 no período, 1 já no aplicativo.")
        tela.onNodeWithText("Marcar todas (2)").performClick(); esperar("Cadastrar 2")
        tela.onNodeWithText("Desmarcar todas").performClick(); tela.onNodeWithText("Cadastrar", substring = true).assertDoesNotExist()
        tela.onNodeWithText("Só as que faltam").performClick(); esperar("repetida na conversa"); foto("8-recuperar"); tela.onNodeWithText("Só as que faltam").performClick()
        tela.onNodeWithText("Rua B 2 Cristal").performClick(); tela.onNodeWithText("Tirar da lista").performClick(); esperar("Trazer de volta (1)")
        tela.onNodeWithText("Rua B 2 Cristal").assertDoesNotExist()
        tela.onNodeWithText("Marcar todas (1)").performClick(); tela.onNodeWithText("Cadastrar 1").performClick()
        esperar("4 no período, 3 já no aplicativo."); esperar("1 ocorrência cadastrada.")
        assertEquals(listOf("P2", "P1"), banco.ordens().map { it.numero })
    }

    @Test fun marcaResponsavelEGuardaEquipes() {
        val o = Ordem(endereco = "Rua A, 1")
        assertTrue(mensagemParaEquipe(o, Equipe("E", "51 99999-0000", "@Ana", noGrupo = true)).endsWith("*Responsável:* @Ana"))
        assertTrue(mensagemParaEquipe(o, Equipe("E", "51 99999-0000", noGrupo = true)).endsWith("@5551999990000"))
        assertFalse("@" in mensagemParaEquipe(o, Equipe("E", "51 99999-0000", "Ana", noGrupo = false)))
        val l = listOf(Equipe("E", "1", "Ana", true)); Ajustes(ctx).equipes = l; assertEquals(l, Ajustes(ctx).equipes)
        // Equipes salvas pelas versões anteriores mantêm o comportamento.
        ctx.getSharedPreferences("ajustes", 0).edit().putString("equipes", """[{"nome":"A","telefone":"519"},{"nome":"B","telefone":""}]""").commit()
        assertEquals(listOf(false, true), Ajustes(ctx).equipes.map { it.noGrupo })
    }

    @Test fun sugereAMaisProximaNaTela() {
        org.junit.Assume.assumeFalse("base de ruas não gerada", Mapa.de(ctx).vazio)
        Ajustes(ctx).equipes = listOf(Equipe("Equipe 1", base = "Restinga"), Equipe("Equipe 2", base = "Sarandi"), Equipe("Equipe 3"))
        val agora = System.currentTimeMillis()
        banco.salvar(Ordem(numero = "P7", endereco = "Av. Manoel Elias 1500 Mário Quintana", bairro = "Mário Quintana"), "x")
        banco.salvar(Ordem(numero = "P8", endereco = "Av. Manoel Elias, 300", bairro = "Mário Quintana", situacao = Situacao.DESPACHADA, equipe = "Equipe 3", despachadaEm = agora - 3_000_000), "x")
        esperar("Novas (1)"); tela.onNodeWithText("P7").performClick(); esperar("mais próxima"); tela.onNodeWithText("Ver equipes e informar posição").performScrollTo(); foto("10-sugestao")
        tela.onNodeWithText("Equipe 3 · mais próxima", substring = true).assertExists(); tela.onNodeWithText("~4 min · ~1,4 km", substring = true).assertExists()
        shadowOf(tela.activity).let { while (it.nextStartedActivity != null) Unit }
        tela.onNodeWithText("Ver trajeto da Equipe 3").performScrollTo().performClick()
        val rota = shadowOf(tela.activity).nextStartedActivity.data!!
        assertEquals("Av. Manoel Elias, 300, Mário Quintana, Porto Alegre - RS", rota.getQueryParameter("origin")); assertTrue(rota.getQueryParameter("destination")!!.startsWith("Av. Manoel Elias 1500")); assertEquals("driving", rota.getQueryParameter("travelmode"))
        tela.onNodeWithText("Ver equipes e informar posição").performClick(); esperar("Em atendimento há"); foto("11-equipes")
        tela.onAllNodesWithText("Está agora em")[0].performScrollTo().performTextInput("Av. Manoel Elias 1400")
        tela.onNodeWithContentDescription("Salvar Está agora em").performClick()
        tela.waitUntil(5000) { tela.waitForIdle(); Ajustes(ctx).equipes[0].onde.isNotEmpty() }
        tela.onNodeWithContentDescription("Voltar").performClick(); esperar("Equipe 1 · mais próxima")
    }

    @Test fun filtraPorEquipe() {
        val agora = System.currentTimeMillis() - 20_000; val min = 60_000L
        fun campo(n: String, e: String, ha: Long) = banco.salvar(Ordem(numero = n, endereco = "Rua $n, 1", bairro = "Azenha", tipo = "Vistoria técnica", situacao = Situacao.DESPACHADA, equipe = e, criadaEm = agora - (ha + 12) * min, despachadaEm = agora - ha * min), "x")
        campo("K1", "Equipe 1", 130); campo("K2", "Equipe 1", 25); campo("K3", "Equipe 2", 50)
        banco.salvar(Ordem(numero = "K4", endereco = "Rua F, 1", situacao = Situacao.CONCLUIDA, equipe = "Equipe 2", criadaEm = agora - 3, despachadaEm = agora - 2, encerradaEm = agora), "x")
        Ajustes(ctx).limiteAtendimento = 120
        esperar("Em atendimento (2)"); tela.onNodeWithText("Em atendimento (2)").performClick(); esperar("Todas: 2 + 1 na fila"); foto("12-por-equipe")
        tela.onNodeWithText("Equipe 3: 0").assertExists(); tela.onNodeWithText("Equipe 1: 1 + 1 na fila").performClick()
        esperar("Em atendimento há 2h10 · passou do prazo"); tela.onNodeWithText("Aguardando 1 · esperando há 37 min").assertExists(); tela.onNodeWithText("K3").assertDoesNotExist()
        tela.onNodeWithContentDescription("Equipes").performClick(); esperar("REFERÊNCIA DE DISTÂNCIA"); foto("13-painel")
        tela.onNodeWithText("Total").assertExists()
    }

    @Test fun umaEmAtendimentoEAsDemaisNaFila() {
        val ids = (1..4).map { banco.salvar(Ordem(numero = "F$it", endereco = "Rua A, $it"), "x") }
        fun fila(e: String = "Equipe 1") = filas(banco.ordens())[e].orEmpty().map { it.numero }
        fun uma() = banco.ordens().filter { it.situacao == Situacao.DESPACHADA }.groupBy { it.equipe }.values.all { f -> f.count { it.iniciadaEm > 0 } == 1 }
        banco.mudar(listOf(ids[2], ids[0], ids[1]), Situacao.DESPACHADA, "Equipe 1"); Thread.sleep(5)
        banco.mudar(listOf(ids[3]), Situacao.DESPACHADA, "Equipe 1")
        assertEquals(listOf("F3", "F1", "F2", "F4"), fila()); assertTrue(uma())
        banco.mudar(listOf(ids[2]), Situacao.DESPACHADA, "Equipe 1"); assertEquals("reenviar não muda o lugar", "F3", fila().first())
        val antes = System.currentTimeMillis(); banco.mudar(listOf(ids[2]), Situacao.CONCLUIDA)
        assertEquals(listOf("F1", "F2", "F4"), fila()); assertTrue(uma()); assertTrue(banco.ordem(ids[0])!!.iniciadaEm >= antes); assertTrue(banco.eventos(ids[0]).any { it.texto.startsWith("Saiu da fila") })
        banco.mudar(listOf(ids[2]), Situacao.DESPACHADA, "Equipe 1"); assertEquals("reaberta vai para o fim", listOf("F1", "F2", "F4", "F3"), fila())
        banco.mudar(listOf(ids[0]), Situacao.DESPACHADA, "Equipe 2"); assertEquals(listOf("F1"), fila("Equipe 2")); assertEquals("F2", fila().first())
        banco.excluir(listOf(ids[1])); assertEquals(listOf("F4", "F3"), fila()); assertTrue(uma())
        banco.importar(banco.exportar()); assertEquals(listOf("F4", "F3"), fila()); assertTrue(uma())
        val velha = banco.exportar().also { a -> for (i in 0 until a.length()) a.getJSONObject(i).remove("iniciada_em") }
        banco.importar(velha); assertEquals(listOf("F4", "F3"), fila()); assertTrue(uma())
    }

    @Test fun concluiPelaEdicaoEAFilaAnda() {
        val a = banco.salvar(Ordem(numero = "E1", endereco = "Rua A, 1"), "x"); val b = banco.salvar(Ordem(numero = "E2", endereco = "Rua B, 2"), "x")
        banco.mudar(listOf(a, b), Situacao.DESPACHADA, "Equipe 1")
        esperar("Em atendimento (1)"); tela.onNodeWithText("Em atendimento (1)").performClick(); esperar("E1"); tela.onNodeWithText("E1").performClick()
        esperar("Marcar como concluída"); tela.onNodeWithContentDescription("Editar").performClick()
        esperar("Em atendimento · Equipe 1"); tela.onNodeWithText("Situação").performClick(); esperar("Concluída"); tela.onNodeWithText("Concluída").performClick()
        esperar("A fila da Equipe 1 anda"); foto("14-editar"); assertEquals("só muda ao salvar", Situacao.DESPACHADA, banco.ordem(a)!!.situacao)
        tela.onNodeWithText("Salvar").performClick(); esperar("Reabrir OS")
        assertEquals(Situacao.CONCLUIDA, banco.ordem(a)!!.situacao); assertEquals("Equipe 1", banco.ordem(a)!!.equipe)
        assertEquals(0, posicoes(banco.ordens())[b]); assertTrue(banco.ordem(b)!!.iniciadaEm > 0)
    }

    @Test fun despachaSemMensagemEAltaPrimeiro() {
        val t = System.currentTimeMillis()
        banco.salvar(Ordem(numero = "B1", prioridade = "Baixa", endereco = "Rua A, 1", criadaEm = t), "x"); val a = banco.salvar(Ordem(numero = "A1", prioridade = "ALTA", tipo = "Vistoria técnica", endereco = "Rua B, 1", criadaEm = t - 9_000_000), "x")
        banco.salvar(Ordem(numero = "M1", prioridade = "Média", endereco = "Rua C, 1", criadaEm = t - 60_000), "x")
        esperar("Prioridade alta: 1"); foto("15-prioridade"); tela.onNodeWithText("Demais: 2").assertExists(); tela.onNodeWithText("PRIORIDADE ALTA").assertExists()
        assertTrue(tela.onNodeWithText("A1").fetchSemanticsNode().positionInRoot.y < tela.onNodeWithText("B1").fetchSemanticsNode().positionInRoot.y)
        tela.onNodeWithText("A1").performClick(); esperar("Despachar para"); shadowOf(tela.activity).let { while (it.nextStartedActivity != null) Unit }
        tela.onNodeWithText("Equipe 1", substring = true).performScrollTo().performClick(); esperar("Marcar como concluída")
        assertNull("não abre o WhatsApp", shadowOf(tela.activity).nextStartedActivity); tela.onNodeWithText("Você enviou a OS?").assertDoesNotExist()
        assertEquals(Situacao.DESPACHADA, banco.ordem(a)!!.situacao); tela.onNodeWithText("Trocar de equipe").assertExists()
    }

    @Test fun relatorioNaTela() {
        val t = System.currentTimeMillis()
        banco.salvar(Ordem(numero = "R1", endereco = "Rua A, 1", prioridade = "Alta", situacao = Situacao.CONCLUIDA, equipe = "Equipe 1", criadaEm = t - 3_000, despachadaEm = t - 2_000, iniciadaEm = t - 2_000, encerradaEm = t), "x")
        banco.salvar(Ordem(numero = "R2", endereco = "Rua A, 2"), "x"); banco.salvar(Ordem(numero = "R3", endereco = "Rua A, 3", remetente = SIMULACAO), "x")
        esperar("Novas (2)"); tela.onNodeWithContentDescription("Abrir relatório").performClick(); tela.onNodeWithText("Fechamento do dia").performClick()
        esperar("Fechamento de"); foto("16-relatorio"); tela.onNodeWithText("1 abertas · 1 fechadas · 0 em aberto").assertExists()
        tela.onNodeWithText("Incluir testes (1)").performClick(); tela.waitForIdle()
        tela.onNodeWithText("Copiar").performScrollTo().performClick()
        val c = ctx.getSystemService(android.content.ClipboardManager::class.java).primaryClip!!.getItemAt(0).text.toString()
        assertTrue(c, "Abertas no período: 3\nFechadas no período: 1\nEm aberto no fim: 2" in c)
    }

    @Test fun leituraParadaReligaSemPerderNada() {
        val pm = ctx.packageManager; val servico = android.content.ComponentName(ctx, GroupListener::class.java)
        GroupListener.religar(ctx); if (BuildConfig.LEITURA) assertEquals(android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED, pm.getComponentEnabledSetting(servico))
        Ajustes(ctx).grupo = "Entrada OS"
        GroupListener.tratar(ctx, aviso("Entrada OS Nova", 1L to os1)); assertEquals(0, banco.ordens().size); assertEquals("Entrada OS Nova", Ajustes(ctx).grupoParecido)
        GroupListener.tratar(ctx, aviso("Família", 1L to "nome: a\nend: b\ntel: c")); assertEquals("Entrada OS Nova", Ajustes(ctx).grupoParecido)
        GroupListener.tratar(ctx, aviso("Entrada OS", 1L to os1)); assertEquals(1, banco.ordens().size); assertEquals("", Ajustes(ctx).grupoParecido)
    }

    @Test fun prioridadeAltaFuraAFila() {
        fun os(n: String, p: String) = banco.salvar(Ordem(numero = n, prioridade = p, endereco = "Rua A, 1"), "x")
        fun fila() = filas(banco.ordens())["Equipe 1"]!!.map { it.numero }
        fun mandar(id: Long) { Thread.sleep(3); banco.mudar(listOf(id), Situacao.DESPACHADA, "Equipe 1") }
        val a = os("A", "Baixa"); mandar(a); mandar(os("B", "Média")); mandar(os("C", "")); mandar(os("D", "ALTA"))
        assertEquals("fura a fila sem interromper o atendimento", listOf("A", "D", "B", "C"), fila())
        mandar(os("E", "Alta")); assertEquals("entre altas, vale a ordem do despacho", listOf("A", "D", "E", "B", "C"), fila())
        banco.mudar(listOf(a), Situacao.CONCLUIDA); assertEquals(listOf("D", "E", "B", "C"), fila())
        assertEquals(listOf("D"), banco.ordens().filter { it.situacao == Situacao.DESPACHADA && it.iniciadaEm > 0 }.map { it.numero })
        banco.salvar(banco.ordens().first { it.numero == "C" }.copy(prioridade = "Alta"), "x"); assertEquals("mudou para alta, sobe", listOf("D", "C", "E", "B"), fila())
    }

    @Test fun etiquetaDeReferencia() {
        val ids = (1..3).map { banco.salvar(Ordem(numero = "T$it", endereco = "Rua A, $it"), "x") }
        fun ref() = referencias(banco.ordens()).map { banco.ordem(it)!!.numero }
        banco.mudar(ids.take(2), Situacao.DESPACHADA, "Equipe 1"); assertEquals(listOf("T2"), ref())
        esperar("Em atendimento (1)"); tela.onNodeWithText("Em atendimento (1)").performClick(); esperar("REFERÊNCIA DE DISTÂNCIA"); foto("17-referencia"); tela.onAllNodesWithText("REFERÊNCIA DE DISTÂNCIA").assertCountEquals(1)
        tela.onNodeWithText("T1").performClick(); esperar("Usar como referência de distância"); tela.onNodeWithText("Usar como referência de distância").performClick(); esperar("REFERÊNCIA DE DISTÂNCIA"); foto("18-referencia-os")
        assertEquals("escolhida à mão", listOf("T1"), ref())
        banco.importar(banco.exportar()); assertEquals("a cópia guarda a escolha", listOf("T1"), ref())
        val novos = banco.ordens().associate { it.numero to it.id }; Thread.sleep(5)
        banco.mudar(listOf(novos["T3"]!!), Situacao.DESPACHADA, "Equipe 1"); assertEquals("novo despacho leva a etiqueta", listOf("T3"), ref())
        banco.mudar(listOf(novos["T3"]!!), Situacao.CONCLUIDA); assertEquals("encerrada, volta para a escolhida", listOf("T1"), ref())
        banco.usarComoReferencia(novos["T3"]!!); assertEquals("só vale OS aberta", listOf("T1"), ref())
    }

    private val coladas = "[31/12, 21:54] Cris: DESPACHO DE OCORRÊNCIA\nCAD: X-1\nEnd - Rua dos Andradas, 1001 - Centro Histórico\nDescrição Telha solta\n[01/01, 12:30] Cris: ok, recebido\n" +
        "[01/01, 12:35] Cris: DESPACHO DE OCORRÊNCIA\nCAD: X-2\nEnd - Estr. do Exemplo, 701 - Belém Velho\nDescrição A árvore caiu sobre o telhado?\nsim\n\nDESPACHO DE OCORRÊNCIA\nCAD: X-3\nEnd - Av. Ipiranga, 1200 - Azenha"

    @Test fun colarVariasCriaUmaOsParaCada() {
        banco.salvar(Ordem(numero = "X-2", endereco = "Rua Z, 1"), "x")
        tela.runOnUiThread { MainActivity::class.java.getDeclaredMethod("onNewIntent", Intent::class.java).apply { isAccessible = true }.invoke(tela.activity, Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, coladas)) }
        esperar("Encontrei 3 ocorrências"); foto("19-varias"); tela.onNodeWithText("Cadastrar 2").performClick(); esperar("Novas (3)")
        val l = banco.ordens().associateBy { it.numero }
        assertEquals(setOf("X-1", "X-2", "X-3"), l.keys); assertEquals("Rua Z, 1", l["X-2"]!!.endereco); assertEquals("Azenha", l["X-3"]!!.bairro); assertEquals("Telha solta", l["X-1"]!!.servico)
    }

    @Test fun separaOsQueJaJuntou() {
        val id = banco.salvar(Ordem(numero = "X-1", endereco = "tudo junto", mensagem = coladas, equipe = "Equipe 1", situacao = Situacao.DESPACHADA, despachadaEm = 5), "x")
        esperar("Em atendimento (1)"); tela.onNodeWithText("Em atendimento (1)").performClick(); esperar("X-1"); tela.onNodeWithText("X-1").performClick()
        esperar("Separar em 3 OS"); tela.onNodeWithText("Separar em 3 OS").performClick(); esperar("Separar em 3 OS?"); tela.onNodeWithText("Separar").performClick()
        tela.waitUntil(5000) { banco.ordens().size == 3 }; val o = banco.ordem(id)!!
        assertEquals("Rua dos Andradas, 1001 - Centro Histórico", o.endereco); assertEquals(Situacao.DESPACHADA, o.situacao); assertEquals("Equipe 1", o.equipe); tela.waitForIdle()
        tela.waitUntil(5000) { tela.onAllNodesWithText("Separar em 3 OS").fetchSemanticsNodes().isEmpty() }; assertEquals(0, banco.separar(id, "")); assertTrue(banco.eventos(id).any { "ok, recebido" in it.texto })
    }

    @Test fun grupoComVariasNumaMensagem() {
        Ajustes(ctx).grupo = "Entrada OS"
        GroupListener.tratar(ctx, aviso("Entrada OS", 1L to coladas)); GroupListener.tratar(ctx, aviso("Entrada OS", 1L to coladas))
        assertEquals(listOf("X-1", "X-2", "X-3"), banco.ordens().map { it.numero }.sorted())
    }

    @Test fun avisaComSomQuandoEntraOs() {
        val central = ctx.getSystemService(android.app.NotificationManager::class.java)
        fun avisos() = central.activeNotifications.map { it.notification }
        Ajustes(ctx).grupo = "Entrada OS"
        val baixa = "DESPACHO DE OCORRÊNCIA\nCAD: N-1\nEnd - Rua dos Andradas, 1001 - Centro Histórico\nNome: Fulana de Tal"
        GroupListener.tratar(ctx, aviso("Entrada OS", 1L to os1, 2L to baixa, 3L to "ok")); GroupListener.tratar(ctx, aviso("Entrada OS", 1L to os1, 2L to baixa))
        if (!BuildConfig.LEITURA) { assertEquals(0, avisos().size); return }
        assertEquals(mapOf("os_alta" to 1, "os_nova" to 1), avisos().groupingBy { it.channelId }.eachCount())
        assertEquals(android.app.NotificationManager.IMPORTANCE_HIGH, central.getNotificationChannel("os_alta").importance)
        val alta = avisos().single { it.channelId == "os_alta" }; assertEquals("PRIORIDADE ALTA", alta.extras.getString(Notification.EXTRA_TITLE))
        assertFalse(avisos().any { n -> listOf("Maria", "99876", "Fulana").any { it in n.extras.toString() } })
        // Tocar no aviso abre a própria OS; o de uma OS já excluída não abre tela vazia.
        fun tocar(i: Intent) = tela.runOnUiThread { MainActivity::class.java.getDeclaredMethod("onNewIntent", Intent::class.java).apply { isAccessible = true }.invoke(tela.activity, i) }
        tocar(Intent().putExtra(Avisos.ORDEM, 999L)); esperar("Novas (2)")
        tocar(shadowOf(alta.contentIntent).savedIntent); esperar("Despachar para"); tela.onNodeWithText("4521").assertExists()
        Avisos.limpar(ctx); Ajustes(ctx).avisarNova = false
        GroupListener.tratar(ctx, aviso("Entrada OS", 9L to baixa.replace("N-1", "N-9"))); assertEquals(0, avisos().size); assertEquals(3, banco.ordens().size)
    }

    @Test fun mapaDasOcorrencias() {
        org.junit.Assume.assumeFalse("base de ruas não gerada", Mapa.de(ctx).vazio)
        val agora = System.currentTimeMillis()
        val l = listOf("Av. Ipiranga, 1200" to "Azenha", "Av. Ipiranga, 1210" to "Azenha", "Rua dos Andradas, 1001" to "Centro Histórico", "Av. Assis Brasil, 3000" to "Cristo Redentor", "Av. Cavalhada, 2500" to "Cavalhada", "Av. Protásio Alves, 5000" to "Petrópolis", "Av. Manoel Elias 1500" to "Mário Quintana", "Rua Que Não Existe Xyzw, 5" to "")
        l.forEachIndexed { i, (e, b) -> banco.salvar(Ordem(numero = "M$i", endereco = e, bairro = b, criadaEm = agora, prioridade = if (i % 3 == 0) "Alta" else "Baixa", situacao = if (i % 2 == 0) Situacao.CONCLUIDA else Situacao.NOVA, encerradaEm = if (i % 2 == 0) agora else 0), "x") }
        banco.salvar(Ordem(numero = "V", endereco = "Rua dos Andradas, 1", criadaEm = agora - 90 * 86_400_000L), "x")
        val m = desenharMapa(banco.ordens().filter { it.numero != "V" }, "Fechamento de 01/01/2027", Mapa.de(ctx))!!
        assertEquals(7, m.noMapa); assertEquals(1, m.semPosicao)
        System.getenv("FOTOS")?.let { f -> File(f, "21-mapa.png").outputStream().use { m.imagem.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        assertNull(desenharMapa(listOf(Ordem(endereco = "Rua Que Não Existe Xyzw, 5")), "x", Mapa.de(ctx)))
        esperar("Novas ("); tela.onNodeWithContentDescription("Abrir relatório").performClick(); esperar("Fechamento do dia"); tela.onNodeWithText("Fechamento do dia").performClick()
        esperar("Gerar mapa das ocorrências"); tela.onNodeWithText("Gerar mapa das ocorrências").performScrollTo().performClick()
        tela.waitUntil(15_000) { tela.onAllNodesWithText("Compartilhar mapa").fetchSemanticsNodes().isNotEmpty() }
        tela.onNodeWithContentDescription("Mapa com 7 ocorrências").assertExists(); tela.onNodeWithText("Compartilhar mapa").performScrollTo(); foto("22-relatorio-mapa")
        tela.onNodeWithText("Compartilhar mapa").performClick(); tela.waitForIdle()
        @Suppress("DEPRECATION") val envio = shadowOf(tela.activity).nextStartedActivity.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        assertEquals("image/png", envio.type); assertTrue(ctx.contentResolver.openInputStream(envio.clipData!!.getItemAt(0).uri)!!.use { it.readBytes().size } > 10_000)
    }

    @Test fun comparaTrajetosDasEquipes() {
        org.junit.Assume.assumeFalse("base de ruas não gerada", Mapa.de(ctx).vazio)
        Ajustes(ctx).equipes = listOf(Equipe("Equipe 1"), Equipe("Equipe 2"), Equipe("Equipe 3"), Equipe("Equipe 4"))
        fun os(n: String, e: String, b: String, eq: String) = banco.salvar(Ordem(numero = n, endereco = e, bairro = b, equipe = eq, situacao = Situacao.DESPACHADA, despachadaEm = 5), "x")
        os("C1", "Av. Assis Brasil, 3000", "Cristo Redentor", "Equipe 1"); os("C2", "Av. Getúlio Vargas, 900", "", "Equipe 2"); os("C3", "Av. Cavalhada, 2500", "Cavalhada", "Equipe 3")
        banco.salvar(Ordem(numero = "C9", endereco = "Av. Icaraí, 1500"), "x")
        esperar("Novas (1)"); tela.onNodeWithText("C9").performClick(); esperar("Comparar trajetos no mapa")
        tela.onNodeWithText("Ver trajeto de todas no Google Maps").performScrollTo().performClick(); tela.waitForIdle()
        val u = shadowOf(tela.activity).nextStartedActivity.data!!; val os9 = "Av. Icaraí, 1500, Porto Alegre - RS"
        assertEquals("Av. Cavalhada, 2500, Porto Alegre - RS", u.getQueryParameter("origin")); assertEquals("Av. Assis Brasil, 3000, Cristo Redentor, Porto Alegre - RS", u.getQueryParameter("destination"))
        assertEquals("$os9|Av. Getúlio Vargas, 900, Porto Alegre - RS|$os9", u.getQueryParameter("waypoints"))
        val o9 = banco.ordens().single { it.numero == "C9" }
        assertEquals(os9, android.net.Uri.parse(linkTodosTrajetos(listOf("A", "B"), o9)).getQueryParameter("waypoints"))
        assertEquals(9, android.net.Uri.parse(linkTodosTrajetos(List(8) { "E$it" }, o9)).getQueryParameter("waypoints")!!.split('|').size)
        tela.onNodeWithText("Comparar trajetos no mapa").performScrollTo(); foto("24-despachar"); tela.onNodeWithText("Comparar trajetos no mapa").performClick()
        tela.waitUntil(15_000) { tela.onAllNodesWithContentDescription("Mapa com a OS e as equipes").fetchSemanticsNodes().isNotEmpty() }
        tela.onNodeWithText("(Equipe 4) posição desconhecida").assertExists()
        val ordem = tela.onAllNodesWithText(". (Equipe", substring = true).fetchSemanticsNodes().sortedBy { it.positionInRoot.y }.map { n -> n.config[androidx.compose.ui.semantics.SemanticsProperties.Text].first().text }
        assertEquals(listOf("1. (Equipe 3) Av. Cavalhada, 2500", "2. (Equipe 2) Av. Getúlio Vargas, 900", "3. (Equipe 1) Av. Assis Brasil, 3000, Cristo Redentor").sorted(), ordem.sorted()); assertEquals(3, ordem.size)
        tela.onNodeWithText("2. (Equipe 2) Av. Getúlio Vargas, 900").performScrollTo().performClick(); tela.waitForIdle()
        assertTrue(shadowOf(tela.activity).nextStartedActivity.dataString!!.let { "origin=Av.%20Get" in it && "Equipe" !in it })
        val m = Mapa.de(ctx); val s = sugerirEquipes(banco.ordens().single { it.numero == "C9" }, Ajustes(ctx).equipes, banco.ordens(), m)
        val b = desenharTrajetos(s[0].para!!, "Av. Icaraí, 1500, Porto Alegre", s.map { Trajeto(it.equipe.nome, it.de, if (it.de == null) "" else it.origem, it.km?.let { k -> "~${distancia(k)}" }.orEmpty()) }, m)
        System.getenv("FOTOS")?.let { f -> File(f, "23-trajetos.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }

    @Test fun rotaDeAtendimentoDaEquipe() {
        org.junit.Assume.assumeFalse("base de ruas não gerada", Mapa.de(ctx).vazio)
        val aj = Ajustes(ctx); aj.equipes = listOf(Equipe("Equipe 1", base = "Centro Histórico"), Equipe("Equipe 2"))
        aj.temposPorTipo = listOf(TempoDoTipo("Vistoria técnica", 40)); aj.tempoPadrao = 50
        val t = System.currentTimeMillis() - 5 * 60_000
        fun os(n: String, e: String, b: String, tipo: String, prio: String = "") = banco.salvar(Ordem(numero = n, endereco = e, bairro = b, tipo = tipo, prioridade = prio, criadaEm = t, equipe = "Equipe 1", situacao = Situacao.DESPACHADA, despachadaEm = t + n.last().code), "x")
        val r1 = os("R1", "Av. Ipiranga, 1200", "Azenha", "Vistoria técnica"); os("R2", "Av. Assis Brasil, 3000", "Cristo Redentor", "Poda"); os("R3", "Av. Protásio Alves, 5000", "Petrópolis", "Vistoria técnica", "Alta"); os("R4", "Rua Que Não Existe Xyzw, 5", "", "")
        // Aba Em atendimento mostra a previsão e leva à rota.
        esperar("Em atendimento (1)"); tela.onNodeWithText("Em atendimento (1)").performClick(); esperar("Início previsto"); tela.onNodeWithText("Rota").performClick()
        esperar("Libera às"); esperar("2. R3"); tela.onNodeWithText("Equipe 2: livre").assertExists()
        tela.waitUntil(15_000) { tela.onAllNodesWithContentDescription("Mapa da rota da Equipe 1").fetchSemanticsNodes().isNotEmpty() }; foto("25-rota")
        tela.onNodeWithText("Ver rota no Google Maps").performScrollTo().performClick(); tela.waitForIdle()
        val u = shadowOf(tela.activity).nextStartedActivity.data!!
        assertEquals("Centro Histórico, Porto Alegre - RS", u.getQueryParameter("origin")); assertEquals(3, u.getQueryParameter("waypoints")!!.split('|').size); assertTrue("Xyzw" in u.getQueryParameter("destination")!!)
        val p = programacoes(ctx, banco.ordens(), System.currentTimeMillis())[0]; assertEquals(listOf("R1", "R3", "R2", "R4"), p.etapas.map { it.ordem.numero })
        desenharRota(p, System.currentTimeMillis(), Mapa.de(ctx))!!.let { b -> System.getenv("FOTOS")?.let { f -> File(f, "26-mapa-da-rota.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } } }
        assertTrue(p.texto(System.currentTimeMillis()).let { "*2. R3* (prioridade alta)" in it && "Previsão de término" in it })
        // A previsão informada na OS vale mais que a do tipo.
        tela.onNodeWithText("1. R1").performScrollTo().performClick(); esperar("40 min (média de Vistoria técnica)")
        tela.onNodeWithContentDescription("Editar").performClick(); esperar("Vazio: 40 min, média de Vistoria técnica.")
        tela.onNodeWithText("Previsão de atendimento (min)").performScrollTo().performTextInput("90"); foto("27-editar-previsao"); tela.onNodeWithText("Salvar").performClick()
        esperar("1h30 (informado na OS)"); assertEquals(90, banco.ordem(r1)!!.previsao)
        val copia = JSONArray(banco.exportar().toString()); banco.importar(copia); assertEquals(90, banco.ordens().single { it.numero == "R1" }.previsao)
    }

    @Test fun despachaPorLiberacao() {
        org.junit.Assume.assumeFalse("base de ruas não gerada", Mapa.de(ctx).vazio)
        Ajustes(ctx).equipes = listOf(Equipe("Equipe 1"), Equipe("Equipe 2"), Equipe("Equipe 3", base = "Restinga")); val t = System.currentTimeMillis() - 60_000
        fun os(n: String, e: String, b: String, eq: String, min: Int) = banco.salvar(Ordem(numero = n, endereco = e, bairro = b, equipe = eq, previsao = min, criadaEm = t, situacao = Situacao.DESPACHADA, despachadaEm = t), "x")
        os("L1", "Av. Ipiranga, 1200", "Azenha", "Equipe 1", 300); os("L2", "Av. Assis Brasil, 3000", "Cristo Redentor", "Equipe 2", 30)
        val alta = banco.salvar(Ordem(numero = "L9", endereco = "Av. Ipiranga, 1300", bairro = "Azenha"), "x")
        esperar("Novas (1)"); tela.onNodeWithText("L9").performClick(); esperar("Equipe 1 · mais próxima"); esperar("Libera às")
        fun ordem() = tela.onAllNodesWithText("Equipe ", substring = true).fetchSemanticsNodes().sortedBy { it.positionInRoot.y }.map { n -> n.config[androidx.compose.ui.semantics.SemanticsProperties.Text].first().text }.filter { Regex("^Equipe \\d").containsMatchIn(it) }.map { it.take(8) }.distinct()
        assertEquals(listOf("Equipe 1", "Equipe 2", "Equipe 3"), ordem())
        tela.onNodeWithText("Libera antes").performScrollTo().performClick(); esperar("Equipe 3 · libera antes"); esperar("Da equipe que libera antes"); tela.onNodeWithText("Da mais próxima", substring = true).assertDoesNotExist(); foto("29-liberacao")
        assertEquals(listOf("Equipe 3", "Equipe 2", "Equipe 1"), ordem()); assertTrue(Ajustes(ctx).porLiberacao)
        // Ao reabrir, a lista já nasce na ordem escolhida; se mudasse depois, um toque rápido iria para a equipe errada.
        tela.onNodeWithContentDescription("Voltar").performClick(); esperar("Novas (1)"); tela.mainClock.autoAdvance = false
        tela.onNodeWithText("L9").performClick()
        var vistas = 0
        repeat(400) { tela.mainClock.advanceTimeByFrame(); shadowOf(android.os.Looper.getMainLooper()).idle(); if (tela.onAllNodesWithText("Despachar para").fetchSemanticsNodes().isNotEmpty()) { vistas++; assertEquals(listOf("Equipe 3", "Equipe 2", "Equipe 1"), ordem()) } else Thread.sleep(5) }
        assertTrue(vistas > 0); tela.mainClock.autoAdvance = true
        val agora = System.currentTimeMillis(); val l = liberacoes(ctx, banco.ordem(alta)!!, banco.ordens(), agora)
        assertTrue(l["Equipe 3"]!!.livre); assertEquals(agora, l["Equipe 3"]!!.livreEm); assertTrue(l["Equipe 1"]!!.inicio > l["Equipe 1"]!!.livreEm)
        // Alta fura a fila: começa antes do término do último atendimento.
        os("L3", "Av. Ipiranga, 1500", "Azenha", "Equipe 1", 60)
        liberacoes(ctx, banco.ordem(alta)!!.copy(prioridade = "Alta"), banco.ordens(), agora)["Equipe 1"]!!.let { assertTrue(it.inicio < it.livreEm) }
    }

    @Test fun cadastroDeTempoPorTipo() {
        banco.salvar(Ordem(numero = "T1", endereco = "Rua A, 1", tipo = "Queda de árvore"), "x")
        tela.onNodeWithContentDescription("Ajustes").performClick(); tela.onNodeWithText("Tempo médio por tipo de ocorrência").performScrollTo().performClick()
        esperar("+ Queda de árvore"); tela.onNodeWithText("+ Queda de árvore").performScrollTo().performClick(); tela.waitForIdle()
        tela.onNodeWithText("Min").performTextReplacement("120"); tela.waitForIdle(); foto("28-tempos")
        assertEquals(listOf(TempoDoTipo("Queda de árvore", 120)), Ajustes(ctx).temposPorTipo)
        tela.onNodeWithContentDescription("Remover Queda de árvore").performClick(); tela.waitForIdle(); assertEquals(0, Ajustes(ctx).temposPorTipo.size)
    }

    @Test fun rotaComTransitoReordena() {
        org.junit.Assume.assumeFalse("base de ruas não gerada", Mapa.de(ctx).vazio)
        val antes = Rotas.buscar; val urls = java.util.Collections.synchronizedList(mutableListOf<String>())
        fun resposta(seg: Int, m: Int) = 200 to "{\"routes\":[{\"summary\":{\"lengthInMeters\":$m,\"travelTimeInSeconds\":$seg,\"trafficDelayInSeconds\":9}}]}"
        try {
            // A Equipe 1 está mais perto em linha reta, mas presa no trânsito; a Equipe 3 fica sem resposta.
            Rotas.buscar = { u -> urls += u; if ("calculateRoute/-30.1" in u) resposta(900, 8200) else resposta(3000, 4100) }
            // Chave preenchida, mas consulta desligada: só a estimativa, com a porcentagem escolhida.
            Ajustes(ctx).chaveRotas = "abc"; assertFalse(Ajustes(ctx).usarRotas); Ajustes(ctx).acrescimo = 26; Ajustes(ctx).equipes = listOf(Equipe("Equipe 1", base = "Sarandi"), Equipe("Equipe 2", base = "Restinga"), Equipe("Equipe 3"))
            banco.salvar(Ordem(numero = "P9", endereco = "Av. Manoel Elias 1500", bairro = "Mário Quintana"), "x")
            esperar("Novas (1)"); tela.onNodeWithText("P9").performClick(); esperar("Equipe 1 · mais próxima"); esperar("linha reta mais 26%"); assertEquals(0, urls.size)
            tela.onNodeWithContentDescription("Voltar").performClick(); Ajustes(ctx).usarRotas = true
            esperar("Novas (1)"); tela.onNodeWithText("P9").performClick(); esperar("Equipe 2 · chega antes"); tela.onNodeWithText("Ver equipes e informar posição").performScrollTo(); foto("20-rota")
            tela.onNodeWithText("15 min · 8,2 km", substring = true).assertExists(); tela.onNodeWithText("50 min · 4,1 km", substring = true).assertExists()
            assertEquals("uma consulta por equipe com posição", 2, urls.size); assertTrue(urls.all { it.startsWith("https://api.tomtom.com/routing/1/calculateRoute/-") && it.endsWith("key=abc") })
            val t = { c: Int -> Rotas.buscar = { c to "" }; kotlinx.coroutines.runBlocking { Rotas.testar("abc") } }
            assertTrue(t(403).contains("recusou")); assertTrue(t(429).contains("limite")); Rotas.buscar = { throw java.io.IOException() }; assertTrue(kotlinx.coroutines.runBlocking { Rotas.testar("abc") }.contains("internet"))
        } finally { Rotas.buscar = antes }
    }

    @Test fun respondeCitando() {
        val e = Equipe("Equipe 1", "51 99999-0000", "Ana", citar = true)
        assertEquals("Favor atender: Equipe 1 @Ana", respostaCurta(Ordem(), e, Ajustes(ctx).frase))
        tela.runOnUiThread { assertFalse(tela.activity.enviarParaEquipe(Ordem(numero = "1"), e)) }
        shadowOf(ctx.packageManager).installPackage(android.content.pm.PackageInfo().apply { packageName = "com.whatsapp" })
        val abre = android.content.ComponentName("com.whatsapp", "com.whatsapp.Main")
        shadowOf(ctx.packageManager).addActivityIfNotPresent(abre)
        shadowOf(ctx.packageManager).addIntentFilterForActivity(abre, android.content.IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
        tela.runOnUiThread { assertTrue(tela.activity.enviarParaEquipe(Ordem(numero = "1"), e)) }
        assertEquals("com.whatsapp", shadowOf(tela.activity).nextStartedActivity.component!!.packageName)
        assertEquals("Favor atender: Equipe 1 @Ana", ctx.getSystemService(android.content.ClipboardManager::class.java).primaryClip!!.getItemAt(0).text.toString())
    }

    @Test fun selecionaVarias() {
        for (i in 1..3) banco.salvar(Ordem(numero = "N$i", endereco = "Rua A, $i"), "x")
        banco.salvar(Ordem(numero = "C1", situacao = Situacao.CONFERIR), "x")
        esperar("Novas (3)")
        tela.onNodeWithContentDescription("Selecionar várias").performClick()
        tela.onNodeWithText("N1").performClick(); tela.onNodeWithText("N2").performClick(); esperar("2 marcadas"); foto("9-selecao")
        tela.onNodeWithContentDescription("Mudar situação").performClick(); tela.onNodeWithText("Despachar para Equipe 2").performClick(); esperar("Em atendimento (1)")
        assertEquals(setOf("N1", "N2"), banco.ordens().filter { it.equipe == "Equipe 2" && it.situacao == Situacao.DESPACHADA }.map { it.numero }.toSet())
        tela.onNodeWithText("Em atendimento (1)").performClick(); tela.onNodeWithContentDescription("Selecionar várias").performClick()
        tela.onNodeWithText("Marcar todas (2)").performClick(); tela.onNodeWithContentDescription("Excluir marcadas").performClick(); tela.onNodeWithText("Excluir").performClick()
        esperar("Nenhuma OS aqui.")
        assertEquals(setOf("N3", "C1"), banco.ordens().map { it.numero }.toSet())
        assertEquals(0, banco.mudar(banco.ordens().filter { it.numero == "C1" }.map { it.id }, Situacao.DESPACHADA, "Equipe 1"))
    }

    @Test fun importaMuitas() {
        val n = 1500
        val m = List(n) { MensagemExportada(it.toLong(), "c", "*DESPACHO DE OCORRÊNCIA*\n\n*Protocolo CAD:* X$it\n\n*End:* Rua A $it Azenha") }
        val t = System.nanoTime()
        assertEquals(n, banco.recuperar("g", m))
        val k = banco.conhecidas(); assertTrue(m.all { k.tem(Leitor.ler(it.texto).numero, "", it.texto) })
        val ms = (System.nanoTime() - t) / 1_000_000
        assertTrue("levou $ms ms", ms < 15_000)
        val id = banco.ordens().first().id; assertEquals(1, banco.mudar(listOf(id), Situacao.DESPACHADA, "Equipe 1")); assertEquals(Situacao.DESPACHADA, banco.ordem(id)!!.situacao)
        System.getenv("FOTOS")?.let { File(it, "../muitas.txt").writeText("$ms ms") }
    }

    /** Quem instalou a 1.0 não perde as ordens ao atualizar. */
    @Test fun atualizaBancoDaVersao1() {
        Banco.fecharParaTeste()
        ctx.deleteDatabase("despacho.db"); ctx.getDatabasePath("despacho.db").parentFile!!.mkdirs()
        val textos = "numero cliente telefone endereco bairro cidade servico alerta equipe mensagem remetente".split(' ')
        android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(ctx.getDatabasePath("despacho.db"), null).use { db ->
            db.execSQL("CREATE TABLE ordem(id INTEGER PRIMARY KEY AUTOINCREMENT, situacao TEXT NOT NULL, criada_em INTEGER NOT NULL, despachada_em INTEGER NOT NULL, encerrada_em INTEGER NOT NULL, " + textos.joinToString { "$it TEXT NOT NULL" } + ")")
            db.execSQL("CREATE TABLE evento(ordem INTEGER NOT NULL REFERENCES ordem(id) ON DELETE CASCADE, quando INTEGER NOT NULL, texto TEXT NOT NULL)")
            db.execSQL("CREATE TABLE lida(chave TEXT PRIMARY KEY, quando INTEGER NOT NULL)")
            db.execSQL("INSERT INTO ordem VALUES(7,'NOVA',1,0,0," + textos.joinToString { "'$it'" } + ")")
            fun aberta(id: Int, quando: Int) = db.execSQL("INSERT INTO ordem VALUES($id,'DESPACHADA',1,$quando,0," + textos.joinToString { "'$it'" } + ")")
            aberta(8, 30); aberta(9, 20); db.execSQL("INSERT INTO ordem VALUES(10,'CONCLUIDA',1,5,25," + textos.joinToString { "'$it'" } + ")")
            db.version = 1
        }
        assertEquals(listOf(9L to 25L, 8L to 0L), filas(banco.ordens())["equipe"]!!.map { it.id to it.iniciadaEm }); assertEquals(5L, banco.ordem(10)!!.iniciadaEm)
        val o = banco.ordem(7)!!
        assertEquals("endereco", o.endereco); assertEquals("", o.prioridade)
        banco.salvar(o.copy(prioridade = "Alta"), "x"); assertEquals("Alta", banco.ordem(7)!!.prioridade)
    }

    @Test fun copiaDeSeguranca() {
        val id = banco.salvar(Ordem(numero = "1", endereco = "Rua A, 1"), "Criada")
        val copia = JSONArray(banco.exportar().toString())
        banco.excluir(listOf(id)); banco.salvar(Ordem(numero = "2"), "x")
        runCatching { banco.importar(JSONArray("[{}]")) }
        assertEquals("2", banco.ordens().single().numero)
        banco.importar(copia)
        val o = banco.ordens().single()
        assertEquals("Rua A, 1", o.endereco); assertEquals("Criada", banco.eventos(o.id).single().texto)
    }
}
