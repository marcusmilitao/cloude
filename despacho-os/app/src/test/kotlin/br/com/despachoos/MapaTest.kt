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
        assertNull(r.last().km); assertEquals(1, r.first { it.equipe.nome == "A" }.emCampo); assertTrue(r.first { it.equipe.nome == "B" }.motivo.startsWith("terminou"))
        // Posição informada depois da OS vale mais do que ela; simulação não conta para ocorrência real.
        val movida = sugerirEquipes(alvo, listOf(eq[0].copy(onde = "Sarandi", ondeEm = agora - 1)), listOf(campo), m, agora).single()
        assertTrue(movida.motivo.startsWith("informada")); assertTrue(movida.km!! > 10)
        assertEquals(0, sugerirEquipes(alvo, listOf(eq[1]), listOf(os(5, "B", "Rua dos Andradas 1", Situacao.DESPACHADA, agora, SIMULACAO)), m, agora).single().emCampo)
        assertTrue(sugerirEquipes(Ordem(endereco = "Rua Nenhuma 1"), eq, listOf(campo), m, agora).all { it.km == null })
        assertEquals("800 m", distancia(0.85)); assertEquals("3,2 km", distancia(3.21))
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
}
