package br.com.despachoos

import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.GZIPOutputStream

class MapaTest {
    private fun mapa(vararg linhas: String) = Mapa(ByteArrayOutputStream().also { o -> GZIPOutputStream(o).use { it.write(linhas.joinToString("\n").toByteArray()) } }.toByteArray().inputStream())
    private val m = mapa(
        "R\trua exemplo chaves\t125 1000 1000 5;175 1010 1000 9;325 1040 1000 9", "R\trua dos andradas\t1025 2700 1700 9", "R\trua vinte e quatro de outubro\t125 2000 2000 9",
        "R\trua um\t25 1000 1000 9;25 2600 2600 9", "R\tavenida doutor carlos gomes\t225 2500 2500 9", "B\tcristal\t1010 1010", "B\tsarandi\t2610 2610",
    )

    @Test fun separaNomeENumero() {
        fun p(s: String, b: String = "") = Mapa.partir(s, b).let { it.first.joinToString(" ") to it.second }
        assertEquals("rua exemplo chaves" to 170, p("Rua Exemplo chaves 170 Santa Rosa de Lima"))
        assertEquals("rua vinte quatro outubro" to 100, p("R. 24 de Outubro, nº 100 apto 302"))
        assertEquals("rua 7151" to 20, p("Rua 7151, 20"))
        assertEquals("avenida ipiranga" to null, p("Av Ipiranga s/n"))
        assertEquals("avenida ipiranga" to null, p("Av. Ipiranga Azenha", "Azenha"))
        assertEquals("rua a" to 10, p("Rua A, 10 (portão azul) CEP 90010-000"))
        assertEquals("rua primeiro maio" to 5, p("Rua 1º de Maio 5"))
        assertEquals("" to null, p("Azenha", "Azenha"))
    }

    @Test fun localiza() {
        val l = m.localizar("Rua Exemplo chaves 170")!!
        assertEquals(-30.199, l.lat, 1e-6); assertTrue(l.exato)
        assertTrue(m.localizar("Rua Andradas 1001")!!.exato); assertNotNull(m.localizar("Av. Dr. Carlos Gomes, 222")); assertNotNull(m.localizar("Carlos Gomes 222"))
        assertNotNull(m.localizar("R 24 de outubro 120"))
        assertFalse(m.localizar("Rua Exenplo Chaves 170")!!.exato)
        assertFalse(m.localizar("Rua Inexistente Qualquer 5, Cristal")!!.exato)
        assertNull(m.localizar("Rua Inexistente Qualquer 5")); assertNull(m.localizar(""))
        assertEquals(-30.05, m.localizar("https://maps.google.com/?q=-30.0500%2C-51.2000")!!.lat, 1e-6)
    }

    @Test fun ruasDeMesmoNome() {
        assertNull("sem bairro não dá para saber qual", m.localizar("Rua Um, 20"))
        assertEquals(-30.2, m.localizar("Rua Um, 20", "Cristal")!!.lat, 1e-6); assertEquals(-30.04, m.localizar("Rua Um 20 Sarandi")!!.lat, 1e-6)
    }

    @Test fun ordenaEquipes() {
        val agora = 1_000_000_000_000L; val h = 3_600_000L
        val alvo = Ordem(id = 1, endereco = "Rua Exemplo chaves 170")
        val eq = listOf(Equipe("A", base = "Sarandi"), Equipe("B"), Equipe("C", base = "Cristal"), Equipe("D"))
        fun os(id: Long, e: String, end: String, s: Situacao, quando: Long, r: String = "") = Ordem(id = id, equipe = e, endereco = end, situacao = s, despachadaEm = quando, encerradaEm = quando, remetente = r)
        val campo = os(2, "A", "Rua Exemplo chaves 330", Situacao.DESPACHADA, agora - h)
        val r = sugerirEquipes(alvo, eq, listOf(campo, os(3, "B", "Rua dos Andradas 1001", Situacao.CONCLUIDA, agora - h), os(4, "D", "Rua Exemplo chaves 170", Situacao.CONCLUIDA, agora - 20 * h)), m, agora)
        assertEquals(listOf("C", "A", "B", "D"), r.map { it.equipe.nome })
        assertNull(r.last().km); assertEquals(1, r.first { it.equipe.nome == "A" }.abertas); assertTrue(r.first { it.equipe.nome == "B" }.motivo.startsWith("concluiu a última em Rua dos Andradas"))
        // A referência é sempre a última despachada, mesmo que a em atendimento esteja mais perto ou uma tenha terminado agora.
        val perto = os(6, "B", "Rua Exemplo chaves 170", Situacao.DESPACHADA, agora - 3 * h); val longe = os(7, "B", "Rua dos Andradas 1001", Situacao.DESPACHADA, agora - h)
        for (antiga in listOf(perto, perto.copy(situacao = Situacao.CONCLUIDA, encerradaEm = agora))) {
            val x = sugerirEquipes(alvo, listOf(eq[1]), listOf(antiga, longe), m, agora).single()
            assertTrue(x.motivo, x.motivo.endsWith("em Rua dos Andradas 1001")); assertTrue(x.km!! > 10)
        }
        // Prioridade alta fura a fila, mas a distância continua saindo da referência, que pode ser trocada à mão.
        val alta = sugerirEquipes(alvo.copy(prioridade = "Alta"), listOf(eq[1]), listOf(perto, longe), m, agora).single()
        assertEquals(1, alta.entra); assertEquals(2, alta.abertas); assertTrue(alta.km!! > 10)
        assertTrue(sugerirEquipes(alvo, listOf(eq[1]), listOf(perto.copy(referenciaEm = agora), longe), m, agora).single().km!! < 0.1)
        // Posição informada só vale com a fila vazia; simulação também ocupa a fila.
        val movida = sugerirEquipes(alvo, listOf(eq[0].copy(onde = "Sarandi", ondeEm = agora - 1)), listOf(campo.copy(situacao = Situacao.CONCLUIDA)), m, agora).single()
        assertTrue(sugerirEquipes(alvo, listOf(eq[0].copy(onde = "Sarandi", ondeEm = agora - 1)), listOf(campo), m, agora).single().motivo.startsWith("referência em"))
        assertTrue(movida.motivo.startsWith("informada")); assertTrue(movida.km!! > 10)
        assertEquals(1, sugerirEquipes(alvo, listOf(eq[1]), listOf(os(5, "B", "Rua dos Andradas 1", Situacao.DESPACHADA, agora, SIMULACAO)), m, agora).single().abertas)
        assertTrue(sugerirEquipes(Ordem(endereco = "Rua Nenhuma 1"), eq, listOf(campo), m, agora).all { it.km == null })
        assertEquals("8,2 km", distancia(kmPelasRuas(6.5, 26))); assertEquals(20, minutosDeDeslocamento(6.5, 25, 26)); assertEquals("800 m", distancia(0.85)); assertEquals("3,2 km", distancia(3.21)); assertEquals(listOf(1, 16, 32), listOf(minutosDeDeslocamento(0.0, 25), minutosDeDeslocamento(5.0, 25), minutosDeDeslocamento(10.0, 25)))
        assertEquals("Sarandi, Porto Alegre", r.first { it.equipe.nome == "C" }.origem.replace("Cristal", "Sarandi"))
    }

    @Test fun temposEResumo() {
        val min = 60_000L; val agora = java.util.Calendar.getInstance().apply { set(2027, 0, 1, 15, 0, 0) }.timeInMillis
        val nova = Ordem(criadaEm = agora - 35 * min); assertEquals(35 * min, nova.espera(agora)); assertNull(nova.atendimento(agora))
        val campo = Ordem(id = 1, situacao = Situacao.DESPACHADA, equipe = "A", criadaEm = agora - 90 * min, despachadaEm = agora - 80 * min, iniciadaEm = agora - 70 * min)
        assertEquals(90 * min, campo.copy(iniciadaEm = 0).espera(agora)); assertNull(campo.copy(iniciadaEm = 0).atendimento(agora))
        assertEquals(20 * min, campo.espera(agora)); assertEquals(70 * min, campo.atendimento(agora))
        val feita = campo.copy(id = 2, situacao = Situacao.CONCLUIDA, encerradaEm = agora - 40 * min); assertEquals(30 * min, feita.atendimento(agora))
        assertEquals(listOf("menos de 1 min", "35 min", "1h10", "2h", "1d 2h"), listOf(1L, 35 * min, 70 * min, 120 * min, 26 * 60 * min).map(::duracao))
        assertEquals("14:25", horario(agora - 35 * min, agora)); assertEquals("31/12 15:00", horario(agora - 24 * 60 * min, agora))
        val ontem = feita.copy(id = 3, encerradaEm = agora - 24 * 60 * min)
        val r = resumir(listOf("A", "B"), listOf(campo, feita, ontem, campo.copy(id = 4, equipe = "Antiga")), agora)
        assertEquals(listOf("A", "B", "Antiga"), r.map { it.equipe }); assertEquals(listOf(1, 0, 1), r.map { it.fila.size })
        assertEquals(1, r[0].concluidasHoje); assertEquals(30 * min, r[0].mediaHoje); assertNull(r[1].mediaHoje)
    }

    @Test fun contasDoRelatorio() {
        val h = 3_600_000L; val de = 100 * h; val ate = 124 * h - 1; val agora = 110 * h
        fun o(s: Situacao, criada: Long, fim: Long = 0, p: String = "", e: String = "") = Ordem(situacao = s, criadaEm = criada, encerradaEm = fim, prioridade = p, equipe = e, despachadaEm = if (e.isEmpty()) 0 else criada + h, iniciadaEm = if (e.isEmpty()) 0 else criada + h)
        val l = listOf(
            o(Situacao.CONCLUIDA, 90 * h, 102 * h, "Alta", "A"), o(Situacao.CONCLUIDA, 101 * h, 104 * h, "", "A"), o(Situacao.CONCLUIDA, 80 * h, 95 * h, "", "B"),
            o(Situacao.NOVA, 105 * h, p = "URGENTE"), o(Situacao.DESPACHADA, 106 * h, e = "B"), o(Situacao.CANCELADA, 103 * h, 104 * h), o(Situacao.CONFERIR, 107 * h),
        )
        val r = relatorio(l, listOf("A", "B"), de, ate, agora)
        assertEquals(listOf(4, 2, 1, 2), listOf(r.abertas, r.fechadas, r.canceladas, r.pendentes)); assertEquals(listOf(1, 1, 1), listOf(r.altasAbertas, r.altasFechadas, r.altasPendentes)); assertEquals(1, r.conferir)
        assertEquals(listOf(LinhaDaEquipe("A", 2, (11 * h + 2 * h) / 2, 0), LinhaDaEquipe("B", 0, null, 1)), r.equipes); assertEquals(h, r.mediaEspera)
        // Período passado: conta o que estava aberto naquele momento, mesmo que já tenha sido fechado.
        val antes = relatorio(l, listOf("A", "B"), 76 * h, 100 * h - 1, agora); assertEquals(listOf(2, 1, 1), listOf(antes.abertas, antes.fechadas, antes.pendentes))
        assertEquals(listOf(0, 0, 1, 1, 2, 3), listOf("Urgente", "Muito alta", "ALTA", "Prioridade alta!", "Média", "baixa").map { Ordem(prioridade = it).ordemDePrioridade })
    }

    /** Com a base de verdade, quando gerada. */
    @Test fun ruasReais() {
        val f = File("src/main/assets/poa.bin"); assumeTrue(f.exists())
        val t = System.nanoTime(); val r = Mapa(f.inputStream()); val carga = (System.nanoTime() - t) / 1_000_000
        fun ver(s: String, lat: Double, lon: Double, km: Double = 0.4) { val l = r.localizar(s); assertNotNull(s, l); assertTrue("$s $l", l!!.exato && l.km(Lugar(lat, lon)) < km) }
        ver("Rua dos Andradas 1001, Centro Histórico", -30.0303, -51.2308)
        ver("Av. Assis Brasil, 11150", -29.9733, -51.1155); ver("Av Carlos Gomes 222", -30.0241, -51.1837); ver("Av. Ipiranga, 1200 - Azenha", -30.0487, -51.2160, 0.8)
        val b = listOf("Restinga", "Cristal", "Sarandi", "Centro", "Lomba do Pinheiro", "Azenha"); for (x in b) assertNotNull(x, r.localizar(x))
        assertTrue("carga $carga ms", carga < 5000)
    }

    @Test fun previsaoPorTipo() {
        val l = listOf(TempoDoTipo("Vistoria", 20), TempoDoTipo("Vistoria técnica", 40), TempoDoTipo("Poda", 0), TempoDoTipo("", 99))
        assertEquals(40, prever(0, "VISTORIA TECNICA", l, 60).minutos); assertEquals(40, prever(0, "Vistoria técnica no telhado", l, 60).minutos); assertEquals(20, prever(0, "Vistoria geral", l, 60).minutos)
        assertEquals(60, prever(0, "Poda", l, 60).minutos); assertEquals(60, prever(0, "", l, 60).minutos); assertEquals(60, prever(0, "Revistoria", l, 60).minutos); assertEquals(15, prever(15, "Vistoria", l, 60).minutos)
    }

    @Test fun horariosDaRota() {
        // Sem base de ruas, as coordenadas bastam para o cálculo.
        val m = Mapa(null); val min = 60_000L; val agora = 1_000 * min
        fun os(id: Long, e: String, ini: Long = 0) = Ordem(id = id, endereco = e, equipe = "A", situacao = Situacao.DESPACHADA, despachadaEm = id, iniciadaEm = ini)
        val a = "-30.0300,-51.2000"; val b = "-30.0300,-51.1500"; val eq = Equipe("A", base = "-30.0300,-51.2100")
        fun rota(agora: Long, vararg l: Ordem) = programar(eq, l.toList(), m, agora, 30, 0) { Previsao(30, "") }
        // 0,96 km a 30 km/h: 2 min; 4,8 km: 10 min.
        val r = rota(agora, os(1, a, agora - 10 * min), os(2, b), os(3, "lugar nenhum"), os(4, a))
        assertEquals(listOf(2, 10, null, 10), r.etapas.map { it.deslocamento })
        assertEquals(listOf(-8L, 32L, 62L, 102L), r.etapas.map { (it.inicio - agora) / min }); assertEquals(listOf(22L, 62L, 92L, 132L), r.etapas.map { (it.fim - agora) / min }); assertFalse(r.etapas[0].atrasada)
        // Atrasada: a próxima conta a partir de agora, não do fim que já passou.
        val t = rota(agora, os(1, a, agora - 90 * min), os(2, b)); assertTrue(t.etapas[0].atrasada); assertEquals(agora + 10 * min, t.etapas[1].inicio)
        assertEquals(0, rota(agora).etapas.size)
    }
}
