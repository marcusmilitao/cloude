package br.com.despachoos

import org.junit.Assert.*
import org.junit.Test

class LeitorTest {
    @Test fun mensagemComRotulos() {
        val l = Leitor.ler("*OS:* 4521\n*Cliente:* Maria Souza\n*Endereço:* Av. Ipiranga, 1200 - Azenha\n*Telefone:* (51) 99876-5432\n*Serviço:* Troca de medidor\n*Ref:* portão azul")
        assertEquals("4521", l.numero); assertEquals("Maria Souza", l.cliente); assertEquals("(51) 99876-5432", l.telefone)
        assertEquals("Av. Ipiranga, 1200 - Azenha (portão azul)", l.endereco); assertEquals("Azenha", l.bairro)
        assertEquals("Troca de medidor", l.servico); assertEquals("", l.alerta)
    }

    /** Mesmo formato do comunicado real, com dados fictícios. */
    private val modelo = "*DESPACHO DE OCORRÊNCIA* \n\n*Prioridade:* Alta\n\n*Data:* 31/12/2026\n\n*Tipo de ocorrência:* Vistoria técnica\n\n" +
        "*Protocolo CAD:* ABC20261231175320-147-OC\n\n*Protocolo Turbina 156:* \n\n*Nome:* : Fulano da Silva\n\n*Tel:* 199\n\n" +
        "*End:* : Rua Exemplo chaves 170 Santa Rosa de Lima\n\n*Descrição:* Telhas soltas com perigo de cair\n\nRua sem saída"

    @Test fun comunicado() {
        val l = Leitor.ler(modelo.substringBefore("\n\nRua sem"))
        assertEquals(
            Lido("ABC20261231175320-147-OC", "Fulano da Silva", "199", "Rua Exemplo chaves 170 Santa Rosa de Lima", "Santa Rosa de Lima", PORTO_ALEGRE,
                "Telhas soltas com perigo de cair", "Alta", "Vistoria técnica", "", "31/12/2026", ""), l)
        assertTrue(Leitor.ehComunicado(modelo))
        for (t in listOf("ok", "📷 Foto", "Equipe na Rua A, 10", "Mensagem apagada", "Nome: Ana")) assertFalse(t, Leitor.ehComunicado(t))
    }

    @Test fun modeloCurtoEMensagensJuntas() {
        val l = Leitor.ler("DESPACHO DE OCORRÊNCIA\nCAD: X-2\nEnd - Estr. do Exemplo, 701 - Belém Velho\nDescrição A árvore ou galho caiu?\ncaiu um galho")
        assertEquals("X-2", l.numero); assertEquals("Estr. do Exemplo, 701 - Belém Velho", l.endereco); assertEquals("Belém Velho", l.bairro); assertEquals("A árvore ou galho caiu?\ncaiu um galho", l.servico); assertEquals("", l.alerta)
        val agora = java.text.SimpleDateFormat("dd/MM/yyyy HH:mm").parse("01/01/2027 14:00")!!.time
        fun m(n: Int) = "*DESPACHO DE OCORRÊNCIA*\n\n*Protocolo CAD:* A$n\n\n*End:* : Rua A $n"
        val s = Leitor.separar("[31/12, 21:54] Ana: ${m(1)}\n[01/01, 12:35] Ana: bom dia\n[12:40, 01/01/2027] Bia: ${m(2)}", agora)
        assertEquals(listOf("A1", "A2"), s.ocorrencias.map { Leitor.ler(it.texto).numero }); assertEquals(listOf("bom dia"), s.ignoradas); assertEquals(listOf("Ana", "Bia"), s.ocorrencias.map { it.remetente })
        assertEquals(listOf("31/12/2026 21:54", "01/01/2027 12:40"), s.ocorrencias.map { java.text.SimpleDateFormat("dd/MM/yyyy HH:mm").format(it.quando) })
        assertEquals(1, Leitor.separar(m(1)).ocorrencias.size); assertEquals(0, Leitor.separar("oi, tudo bem?").ocorrencias.size)
    }

    @Test fun conversaExportada() {
        fun ms(t: String) = java.text.SimpleDateFormat("dd/MM/yyyy HH:mm").parse(t)!!.time
        fun msg(p: String) = "*DESPACHO DE OCORRÊNCIA*\n\n*Protocolo CAD:* $p\n\n*End:* : Rua A 1"
        val txt = "31/12/2026 08:00 - As mensagens são protegidas\n31/12/2026 09:10 - Central: ${msg("A1")}\n31/12/2026 09:11 - Ana: ok\n" +
            "31/12/2026 17:53 - +55 51 99999-0000: ${msg("B1")}\n01/01/2027 00:10 - Central: ${msg("C1")}\n"
        fun ler(t: ByteArray, de: String, ate: String) = Conversa.comunicados(t.inputStream(), ms(de), ms(ate))
        val dia = ler(txt.toByteArray(), "31/12/2026 09:10", "31/12/2026 23:59")!!
        assertEquals(listOf("A1", "B1"), dia.map { Leitor.ler(it.texto).numero }); assertEquals(ms("31/12/2026 17:53"), dia[1].quando); assertEquals("+55 51 99999-0000", dia[1].remetente)
        val zip = java.io.ByteArrayOutputStream().also { o -> java.util.zip.ZipOutputStream(o).use { z -> for ((n, c) in listOf("foto.jpg" to "x", "c.txt" to txt)) { z.putNextEntry(java.util.zip.ZipEntry(n)); z.write(c.toByteArray()) } } }.toByteArray()
        assertEquals(1, ler(zip, "01/01/2027 00:00", "01/01/2027 23:59")!!.size)
        val iphone = "[31/12/2026, 17:53:20] Central: ${msg("D1")}\n[31/12/2026, 17:54:00] Ana: ok"
        assertEquals(1, ler(iphone.toByteArray(), "31/12/2026 00:00", "31/12/2026 23:59")!!.size)
        assertEquals(1, ler("12/31/26, 5:53 PM - Central: ${msg("E1")}".toByteArray(), "31/12/2026 17:53", "31/12/2026 17:54")!!.size)
        assertNull(ler("lista de compras\n10/10".toByteArray(), "01/01/2020 00:00", "01/01/2030 00:00"))
    }

    @Test fun variacoesDoComunicado() {
        assertEquals("998877", Leitor.ler(modelo.replace("156:* ", "156:* 998877")).protocolo156)
        val fora = Leitor.ler(modelo.replace("Santa Rosa de Lima", "Canoas"))
        assertEquals("Canoas", fora.cidade); assertEquals("Endereço fora de Porto Alegre", fora.alerta)
        assertNotEquals("", Leitor.ler(modelo.replace("Rua Exemplo chaves 170 Santa Rosa de Lima", "")).alerta)
        assertEquals("linha um\n\nRua B sem luz".replace("\n\n", "\n"), Leitor.ler("End: Rua A 1\nDescrição: linha um\n\nRua B sem luz").servico)
        assertEquals("", Leitor.ler("End: Rua Santana 170").bairro)
    }

    @Test fun mensagemLivre() {
        val l = Leitor.ler("Bom dia pessoal\nOS 889 - vazamento na Rua dos Andradas 1001, Centro Histórico\nfalar com João 51 98888-7777")
        assertEquals("889", l.numero); assertEquals("Rua dos Andradas 1001, Centro Histórico", l.endereco)
        assertEquals("Centro Histórico", l.bairro); assertEquals("51 98888-7777", l.telefone)
        assertEquals("vazamento\nfalar com João", l.servico); assertEquals("", l.alerta)
    }

    @Test fun tudoNaMesmaLinha() {
        val l = Leitor.ler("Cliente: Ana End: Rua Silva Só, 55 Bairro: Santa Cecília Fone: 3333-4444 Problema: sem luz")
        assertEquals("Ana", l.cliente); assertEquals("Rua Silva Só, 55", l.endereco)
        assertEquals("Santa Cecília", l.bairro); assertEquals("3333-4444", l.telefone); assertEquals("sem luz", l.servico)
    }

    @Test fun valorNaLinhaDeBaixo() {
        val l = Leitor.ler("Endereço:\nRua Padre Cacique, 2000\nServiço:\nPoda")
        assertEquals("Rua Padre Cacique, 2000", l.endereco); assertEquals("Poda", l.servico)
    }

    @Test fun frasesDepoisDoEndereco() {
        val l = Leitor.ler("Av Assis Brasil, 3500. Cliente sem internet desde ontem")
        assertEquals("Av Assis Brasil, 3500", l.endereco); assertEquals("Cliente sem internet desde ontem", l.servico)
    }

    @Test fun foraDePortoAlegre() {
        for (t in listOf("Rua A, 10 - Canoas/RS", "Endereço: Rua A, 10, Viamão", "Endereço: Rua A, 10\nCidade: Gravataí", "Rua A, 10, CEP 92010-000"))
            assertTrue(t, Leitor.ler(t).foraDaArea)
        for (t in listOf("Rua Viamão, 10", "Rua A, 10 - Porto Alegre/RS", "Rua A, 10, CEP 90010-000", "Av. Alvorada, 30 - Sarandi", "Rua A, 10, POA"))
            assertFalse(t, Leitor.ler(t).foraDaArea)
    }

    @Test fun conversaNaoViraOs() {
        for (t in listOf("Bom dia", "ok, obrigado", "📷 Foto", "chego às 10", "os meninos já foram", "")) assertNotEquals(t, "", Leitor.ler(t).alerta)
        assertEquals("", Leitor.ler("os meninos já foram").numero)
    }

    @Test fun maisDeUmEndereco() =
        assertEquals("A mensagem parece ter mais de um endereço", Leitor.ler("Endereço: Rua A, 1\nEndereço: Rua B, 2").alerta)

    @Test fun tituloDoGrupo() {
        for (t in listOf("OS Entrada", "os entrada", "OS Entrada (3 mensagens)", "OS Entrada (2 mensagens): Ana", "OS Entrada: Ana", "Ana @ OS Entrada")) assertTrue(t, mesmoGrupo(t, "OS Entrada"))
        for (t in listOf("OS Entrada Norte", "Ana", "OS", "OS Entrada (antigo)")) assertFalse(t, mesmoGrupo(t, "OS Entrada"))
        assertTrue(mesmoGrupo("DESPACHO DE OCORRÊNCIAS – X (2 mensagens): Ana", "Despacho de Ocorrencias - X")); assertFalse(mesmoGrupo("", "")); assertEquals("OS Entrada", limparTitulo("OS Entrada (3 mensagens)"))
    }

    @Test fun telefoneParaWhats() {
        assertEquals("5551998765432", foneWhats("(51) 99876-5432")); assertEquals("5551998765432", foneWhats("99876-5432"))
        assertEquals("5551998765432", foneWhats("+55 51 99876-5432"))
    }
}
