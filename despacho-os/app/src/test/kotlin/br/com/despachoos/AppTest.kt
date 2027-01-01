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
        Ajustes(ctx).equipes = listOf(Equipe("Equipe 1", "51 99999-0000"), Equipe("Equipe 2"), Equipe("Equipe 3"))
        Ajustes(ctx).grupo = "Entrada OS"
        val agora = System.currentTimeMillis()
        GroupListener.tratar(ctx, aviso("Entrada OS", agora - 8_000_000 to os1, agora - 900_000 to "DESPACHO DE OCORRÊNCIA\nPrioridade: Baixa\nProtocolo CAD: 4522\nEnd: : Rua dos Andradas 1001 Centro Histórico\nDescrição: vazamento", agora - 60_000 to "DESPACHO DE OCORRÊNCIA\nEnd: Rua A, 10 - Canoas/RS"))
        esperar("Av. Ipiranga"); foto("1-inicio")
        tela.onNodeWithText("Av. Ipiranga", substring = true).performClick()
        esperar("Despachar para"); foto("2-ordem")
        tela.onNodeWithText("Equipe 1").performScrollTo().performClick()
        esperar("Você enviou a OS?")
        val i = shadowOf(tela.activity).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, i.action); assertTrue(i.dataString!!.startsWith("https://wa.me/5551999990000?text=")); assertTrue("Ipiranga" in i.dataString!!)
        assertTrue(mensagemParaEquipe(banco.ordens().first { it.numero == "4521" }).startsWith("*DESPACHO DE OCORRÊNCIA*\n\n*Prioridade:* Alta\n\n*Tipo de ocorrência:* Vistoria técnica\n\n*Protocolo CAD:* 4521"))
        tela.onNodeWithText("Não enviei").performClick(); tela.waitForIdle()
        assertEquals(Situacao.NOVA, banco.ordens().first { it.numero == "4521" }.situacao)
        tela.onNodeWithText("Equipe 1").performScrollTo().performClick()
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
        tela.onNodeWithContentDescription("Nova OS").performClick()
        tela.onNodeWithText("Salvar OS").performScrollTo().performClick()
        tela.onNodeWithText("Informe o endereço").assertExists()
        tela.onNodeWithText("Endereço em Porto Alegre *").performScrollTo().performTextInput("Rua Vicente da Fontoura, 20"); foto("5-nova")
        tela.onNodeWithText("Salvar OS").performScrollTo().performClick()
        esperar("Despachar para")
        assertEquals(Situacao.NOVA, banco.ordens().single().situacao)
        tela.onNodeWithContentDescription("Voltar").performClick()
        tela.onNodeWithContentDescription("Ajustes").performClick(); foto("6-ajustes")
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
        tela.onNodeWithText("Simular mensagem do grupo").performScrollTo().performClick()
        tela.onNodeWithText("Simular chegada no grupo").performScrollTo().performClick()
        esperar("Cadastrada em Novas."); foto("7-simular")
        val o = banco.ordens().single()
        assertTrue(o.simulada); assertEquals(0L, Ajustes(ctx).ultimaLeitura); assertTrue("NÃO ATENDER" in mensagemParaEquipe(o))
        // Uma ocorrência real com o mesmo protocolo não pode ser barrada pela simulação.
        GroupListener.tratar(ctx, aviso("Entrada OS", 5L to o.mensagem))
        assertEquals(2, banco.ordens().count { it.situacao == Situacao.NOVA })
        esperar("Apagar simulações (1)"); tela.onNodeWithText("Apagar simulações (1)").performScrollTo().performClick(); tela.waitForIdle()
        assertFalse(banco.ordens().single().simulada)
    }

    @Test fun recuperaPorPeriodo() {
        val hoje = java.text.SimpleDateFormat("dd/MM/yyyy").format(java.util.Date())
        fun msg(p: String) = "*DESPACHO DE OCORRÊNCIA*\n\n*Protocolo CAD:* $p\n\n*End:* : Rua A 1 Azenha"
        GroupListener.tratar(ctx, aviso("Entrada OS".also { Ajustes(ctx).grupo = it }, 1L to msg("P1")))
        val f = File(ctx.cacheDir, "conversa.txt").apply { writeText("01/01/2020 10:00 - Central: ${msg("P0")}\n$hoje 00:01 - Central: ${msg("P1")}\n$hoje 00:02 - Central: ${msg("P2")}\n$hoje 00:03 - Ana: ok") }
        val i = Intent(Intent.ACTION_SEND_MULTIPLE).setType("text/*").putParcelableArrayListExtra(Intent.EXTRA_STREAM, arrayListOf(android.net.Uri.fromFile(f)))
        tela.runOnUiThread { MainActivity::class.java.getDeclaredMethod("onNewIntent", Intent::class.java).apply { isAccessible = true }.invoke(tela.activity, i) }
        esperar("2 no período, 1 já no aplicativo."); foto("8-recuperar")
        tela.onNodeWithText("Cadastrar 1").performScrollTo().performClick()
        esperar("2 no período, 2 já no aplicativo."); esperar("1 ocorrência cadastrada.")
        assertEquals(listOf("P2", "P1"), banco.ordens().map { it.numero })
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
            db.version = 1
        }
        val o = banco.ordens().single()
        assertEquals("endereco", o.endereco); assertEquals("", o.prioridade)
        banco.salvar(o.copy(prioridade = "Alta"), "x"); assertEquals("Alta", banco.ordem(7)!!.prioridade)
    }

    @Test fun copiaDeSeguranca() {
        val id = banco.salvar(Ordem(numero = "1", endereco = "Rua A, 1"), "Criada")
        val copia = JSONArray(banco.exportar().toString())
        banco.excluir(id); banco.salvar(Ordem(numero = "2"), "x")
        runCatching { banco.importar(JSONArray("[{}]")) }
        assertEquals("2", banco.ordens().single().numero)
        banco.importar(copia)
        val o = banco.ordens().single()
        assertEquals("Rua A, 1", o.endereco); assertEquals("Criada", banco.eventos(o.id).single().texto)
    }
}
