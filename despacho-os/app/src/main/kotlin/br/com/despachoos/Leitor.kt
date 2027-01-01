package br.com.despachoos

import java.text.Normalizer

/** Tira acentos e maiúsculas sem mudar o tamanho do texto, para as posições continuarem valendo. */
fun norm(s: String): String = buildString(s.length) {
    for (c in s) append(if (c.code < 128) c.lowercaseChar() else Normalizer.normalize(c.toString(), Normalizer.Form.NFD)[0].lowercaseChar())
}

data class Lido(
    val numero: String = "",
    val cliente: String = "",
    val telefone: String = "",
    val endereco: String = "",
    val bairro: String = "",
    val cidade: String = PORTO_ALEGRE,
    val servico: String = "",
    val prioridade: String = "",
    val tipo: String = "",
    val protocolo156: String = "",
    val data: String = "",
    /** Motivo para alguém conferir antes de despachar; vazio quando está tudo certo. */
    val alerta: String = "",
) {
    val foraDaArea get() = cidade != PORTO_ALEGRE
}

const val PORTO_ALEGRE = "Porto Alegre"

/** Transforma o texto livre de uma mensagem do grupo nos campos de uma OS. */
object Leitor {
    private enum class Campo { NUMERO, CLIENTE, TELEFONE, CONTATO, ENDERECO, COMPLEMENTO, BAIRRO, CIDADE, CEP, SERVICO, PRIORIDADE, TIPO, TURBINA, DATA }

    private val rotulos = mapOf(
        Campo.NUMERO to "protocolo cad|cad|numero da os|n[ºo°.]* da os|n[ºo°.]* os|ordem de servico|os n[ºo°.]*|o\\.s\\.?|os|protocolo|chamado",
        Campo.CLIENTE to "nome do cliente|cliente|nome|solicitante|morador[a]?",
        Campo.TELEFONE to "telefone|tel\\.?|fone|celular|cel\\.?|whatsapp|whats|zap",
        Campo.CONTATO to "contato",
        Campo.ENDERECO to "endereco|end\\.?|local|logradouro",
        Campo.COMPLEMENTO to "ponto de referencia|referencia|ref\\.?|complemento|compl\\.?",
        Campo.BAIRRO to "bairro",
        Campo.CIDADE to "cidade|municipio",
        Campo.CEP to "cep",
        Campo.SERVICO to "servico|descricao|problema|defeito|demanda|motivo|solicitacao|observacoes|observacao|obs\\.?",
        Campo.PRIORIDADE to "prioridade",
        Campo.TIPO to "tipo de ocorrencia|tipo de servico|tipo",
        Campo.TURBINA to "protocolo turbina 156|protocolo turbina|turbina 156|protocolo 156",
        Campo.DATA to "data",
    )
    private val rotulo = Regex(
        "(?<![\\p{L}\\d])(?:" + rotulos.entries.joinToString("|") { "(${it.value})" } + ")\\s*:[\\s:]*"
    )
    private val numeroSolto = Regex("(?<![\\p{L}\\d])(?:ordem de servico|o\\.s\\.?|os|protocolo|chamado)\\s*(?:n[ºo°.]*|#)?\\s*[-#]?\\s*(\\d[\\d./-]*\\d|\\d)")
    private val fone = Regex("(?<!\\d)(?:\\+?55[ -]?)?(?:\\(?\\d{2}\\)?[ -]?)?(?:9[ .]?\\d{4}|[2-5]\\d{3})[ .-]?\\d{4}(?!\\d)")
    private val cep = Regex("(?<!\\d)(\\d{2})\\.?(\\d{3})-?(\\d{3})(?!\\d)")
    private val via = Regex("(?<![\\p{L}\\d])(?:rua|avenida|av\\.?|travessa|trav\\.?|tv\\.|estrada|estr\\.?|beco|praca|alameda|rodovia|rod\\.?|largo|acesso|r\\.)\\s*\\p{L}")
    private val viaCurta = Regex("^\\W*r\\s+\\p{L}")
    private val saudacao = Regex("^\\W*(?:(?:ola|oi|bom dia|boa tarde|boa noite|pessoal|gente|segue|segue a os|nova os|nova demanda|nova ordem de servico)\\W*)+$")

    /** Modelo curto: "End - Rua Tal", "Descrição caiu um galho". No começo da linha, vale como rótulo com dois-pontos. */
    private val semDoisPontos = Regex("^\\s*(?:(?:protocolo cad|cad|endereco|end|bairro|nome|tel|telefone|prioridade|data|tipo de ocorrencia|descricao)\\s*(?=[-–]\\s)|descricao(?=\\s+[^\\s:-]))")
    private fun comDoisPontos(t: String) = t.lines().joinToString("\n") { l ->
        semDoisPontos.find(norm(l))?.let { m -> l.substring(0, m.range.last + 1).trimEnd() + ": " + l.substring(m.range.last + 1).trimStart(' ', '-', '–') } ?: l
    }

    data class Pedaco(val texto: String, val quando: Long?, val remetente: String)
    /** [ignoradas]: trechos da cópia que não são comunicado. */
    data class Separadas(val ocorrencias: List<Pedaco>, val ignoradas: List<String>)

    // "[01/01, 12:35] Nome: " ao copiar várias no celular; "[12:35, 01/01/2027] Nome: " no computador.
    private val copiada = Regex("(?m)^[\u200e\u200f]*\\[(?:(\\d{1,2})/(\\d{1,2})(?:/(\\d{2,4}))?,? (\\d{1,2}):(\\d{2})(?::\\d{2})?|(\\d{1,2}):(\\d{2})(?::\\d{2})?, (\\d{1,2})/(\\d{1,2})(?:/(\\d{2,4}))?)] ([^:\\n]{1,80}): ?")

    /** Divide um texto com várias mensagens copiadas juntas, uma por ocorrência. */
    fun separar(texto: String, agora: Long = System.currentTimeMillis()): Separadas {
        val marcas = copiada.findAll(texto).toList()
        val mensagens = mutableListOf(Pedaco(texto.substring(0, marcas.firstOrNull()?.range?.first ?: texto.length), null, ""))
        marcas.forEachIndexed { i, m ->
            val g = m.groupValues
            val (dia, mes, ano) = if (g[1].isNotEmpty()) Triple(g[1], g[2], g[3]) else Triple(g[8], g[9], g[10])
            mensagens += Pedaco(texto.substring(m.range.last + 1, marcas.getOrNull(i + 1)?.range?.first ?: texto.length), momento(dia, mes, ano, g[4] + g[6], g[5] + g[7], agora), g[11].trim())
        }
        // Dentro de uma mensagem, cada novo título "DESPACHO DE OCORRÊNCIA" começa outra.
        val partes = mensagens.flatMap { p ->
            val blocos = mutableListOf(StringBuilder()); var titulo = false
            for (l in p.texto.lines()) {
                val eTitulo = norm(l).trim { !it.isLetter() }.let { n -> cabecalhos.any { n.startsWith(it) } }
                if (eTitulo && titulo) blocos += StringBuilder()
                titulo = titulo || eTitulo
                blocos.last().append(l).append('\n')
            }
            blocos.map { p.copy(texto = it.toString().trim()) }
        }.filter { it.texto.isNotEmpty() }
        return partes.partition { ehComunicado(it.texto) }.let { (sim, nao) -> Separadas(sim, nao.map { it.texto }) }
    }

    private fun momento(dia: String, mes: String, ano: String, hora: String, min: String, agora: Long): Long {
        val c = java.util.Calendar.getInstance().apply { timeInMillis = agora }
        val a = when (ano.length) { 0 -> c[java.util.Calendar.YEAR]; 2 -> 2000 + ano.toInt(); else -> ano.toInt() }
        c.clear(); c.set(a, mes.toInt() - 1, dia.toInt(), hora.toInt(), min.toInt())
        if (ano.isEmpty() && c.timeInMillis > agora + 86_400_000) c.add(java.util.Calendar.YEAR, -1)
        return minOf(c.timeInMillis, agora)
    }

    fun ler(original: String): Lido {
        val texto = comDoisPontos(original.replace(Regex("[*_~`\u200e\u200f]"), "").replace("\r", "").trim())
        val campos = mutableMapOf<Campo, MutableList<String>>()
        val soltas = mutableListOf<String>()

        // Endereço e descrição podem continuar nas linhas seguintes, até o próximo rótulo.
        var aberto: Campo? = null
        for (linha in texto.lines()) {
            val achados = rotulo.findAll(norm(linha)).toList()
            if (achados.isEmpty()) {
                val valores = campos[aberto]
                when {
                    linha.isBlank() -> if (aberto == Campo.ENDERECO && !valores?.last().isNullOrEmpty()) aberto = null
                    valores != null -> valores[valores.lastIndex] = listOf(valores.last(), linha.trim()).filter { it.isNotEmpty() }.joinToString(if (aberto == Campo.SERVICO) "\n" else ", ")
                    norm(linha).trim() !in cabecalhos -> soltas += linha.trim()
                }
                continue
            }
            linha.take(achados[0].range.first).trim(' ', '-', ',', ';').let { if (it.any(Char::isLetterOrDigit)) soltas += it }
            achados.forEachIndexed { i, m ->
                val campo = Campo.entries[m.groupValues.drop(1).indexOfFirst { it.isNotEmpty() }]
                val fim = achados.getOrNull(i + 1)?.range?.first ?: linha.length
                campos.getOrPut(campo) { mutableListOf() } += linha.substring(m.range.last + 1, fim).trim(' ', '-', ',', ';', '|')
                aberto = campo.takeIf { it == Campo.ENDERECO || it == Campo.SERVICO }
            }
        }
        // "Endereço:" sozinho, com o valor na linha de baixo.
        for ((campo, valores) in campos) if (valores.all { it.isEmpty() }) {
            val linhas = texto.lines()
            val i = linhas.indexOfLast { l -> rotulo.findAll(norm(l)).any { m -> Campo.entries[m.groupValues.drop(1).indexOfFirst { it.isNotEmpty() }] == campo } }
            val prox = linhas.drop(i + 1).firstOrNull { it.isNotBlank() }?.trim()
            if (prox != null && soltas.remove(prox)) valores += prox
        }
        fun valor(c: Campo) = campos[c].orEmpty().filter { it.isNotBlank() }.joinToString(" · ")

        var numero = valor(Campo.NUMERO)
        var servicoDoNumero = ""
        if (numero.isNotEmpty() && numero.none { it.isDigit() }) { servicoDoNumero = numero; numero = "" }
        if (numero.isEmpty()) for (i in soltas.indices) {
            val m = numeroSolto.find(norm(soltas[i])) ?: continue
            numero = m.groupValues[1]
            soltas[i] = soltas[i].removeRange(m.range).trim(' ', '-', ':', ',', '.')
            break
        }

        val contato = valor(Campo.CONTATO)
        var telefone = valor(Campo.TELEFONE)
        var cliente = valor(Campo.CLIENTE)
        if (contato.isNotEmpty()) {
            val m = fone.find(contato)
            if (m != null && telefone.isEmpty()) telefone = m.value.trim()
            val nome = (if (m != null) contato.removeRange(m.range) else contato).trim(' ', '-', '(', ')', ',', '/')
            if (cliente.isEmpty()) cliente = nome
        }

        var textoCep = valor(Campo.CEP)
        var endereco = valor(Campo.ENDERECO)
        if (endereco.isEmpty()) for (i in soltas.indices) {
            val n = norm(soltas[i])
            val m = viaCurta.find(n)?.takeIf { n.any(Char::isDigit) } ?: via.find(n)?.takeIf { n.any(Char::isDigit) || "s/n" in n || it.range.first < 3 } ?: continue
            val inicio = if (m.value.first().isLetter()) m.range.first else m.range.first + m.value.indexOfFirst { it.isLetter() }
            val resto = soltas[i].substring(inicio)
            // Depois do número, um ponto final encerra o endereço e começa a descrição.
            val corte = Regex("\\d\\w*\\.\\s+(?=\\p{L})").find(resto)?.range?.let { it.last } ?: resto.length
            endereco = resto.take(corte).trim(' ', '.', ',', '-')
            soltas[i] = soltas[i].take(inicio).trim().replace(Regex("\\s+(na|no|em)$"), "")
            resto.drop(corte).trim().let { if (it.isNotEmpty()) soltas.add(i + 1, it) }
            break
        }
        if (telefone.isEmpty()) {
            fone.find(endereco)?.let { telefone = it.value.trim(); endereco = endereco.removeRange(it.range).trim(' ', '-', ',', '/') }
        }
        if (telefone.isEmpty()) for (i in soltas.indices) {
            val m = fone.find(soltas[i]) ?: continue
            telefone = m.value.trim()
            soltas[i] = soltas[i].removeRange(m.range).trim(' ', '-', ',', '/')
            break
        }
        if (textoCep.isEmpty()) textoCep = cep.find(endereco)?.value ?: soltas.firstNotNullOfOrNull { cep.find(it)?.value }.orEmpty()

        val onde = listOf(endereco, valor(Campo.BAIRRO)) + soltas
        val cidade = valor(Campo.CIDADE).ifEmpty { null }?.let(::nomeDaCidade) ?: onde.firstNotNullOfOrNull(::cidadeNoTexto)
            ?: cep.find(textoCep)?.let { if (it.groupValues[1].toInt() in 90..91) PORTO_ALEGRE else "Fora de Porto Alegre (CEP ${it.value})" }
            ?: PORTO_ALEGRE
        val bairro = valor(Campo.BAIRRO).ifEmpty { if (cidade == PORTO_ALEGRE) onde.firstNotNullOfOrNull(::bairroNoTexto).orEmpty() else "" }
        val complemento = valor(Campo.COMPLEMENTO)
        if (complemento.isNotEmpty() && endereco.isNotEmpty()) endereco += " ($complemento)"

        val restante = soltas.filter { l -> l.any(Char::isLetterOrDigit) && !saudacao.matches(norm(l)) && cidadeNoTexto(l) == null && norm(l).trim() != norm(bairro) }
        val servico = (listOf(servicoDoNumero, valor(Campo.SERVICO)) + restante).filter { it.isNotBlank() }.joinToString("\n")

        val alerta = when {
            endereco.isEmpty() -> "Não encontrei o endereço na mensagem"
            campos[Campo.ENDERECO].orEmpty().size > 1 -> "A mensagem parece ter mais de um endereço"
            cidade != PORTO_ALEGRE -> "Endereço fora de Porto Alegre"
            else -> ""
        }
        return Lido(
            numero, cliente, telefone, endereco, bairro, cidade, servico,
            valor(Campo.PRIORIDADE), valor(Campo.TIPO), valor(Campo.TURBINA), valor(Campo.DATA), alerta,
        )
    }

    /** Só o comunicado no modelo do grupo vira OS; conversa, foto e áudio são ignorados. */
    fun ehComunicado(original: String): Boolean {
        val n = norm(comDoisPontos(original.replace(Regex("[*_~`\u200e\u200f]"), "")))
        return cabecalhos.any { it in n } || rotulo.findAll(n).map { m -> m.groupValues.drop(1).indexOfFirst { it.isNotEmpty() } }.distinct().count() >= 3
    }

    fun temCabecalho(original: String): Boolean = norm(original.replace(Regex("[*_~`\u200e\u200f]"), "")).let { n -> cabecalhos.any { it in n } }

    private val cabecalhos = setOf("despacho de ocorrencias", "despacho de ocorrencia")

    /** "Rua Tal 170 Santa Rosa de Lima": nome no fim, sem vírgula, depois do número da casa. */
    private fun noFim(s: String, nomes: List<String>): String? {
        val n = norm(s).trim(' ', '.', ',')
        return nomes.filter { n.endsWith(" " + norm(it)) && n.dropLast(it.length).any(Char::isDigit) }.maxByOrNull { it.length }
    }

    fun bairro(s: String): String? = bairroNoTexto(s)

    private fun nomeDaCidade(s: String): String {
        val n = norm(s)
        if (Regex("(?<!\\p{L})(porto alegre|poa)(?!\\p{L})").containsMatchIn(n)) return PORTO_ALEGRE
        return cidades.firstOrNull { norm(it) in n } ?: s
    }

    /** Só vale como cidade um trecho isolado: "Rua Viamão, 10" continua em Porto Alegre. */
    private fun cidadeNoTexto(s: String): String? {
        val trechos = norm(s).split(Regex("[,;()\\n·]|\\s[-–]\\s|[-/]\\s*rs(?!\\p{L})")).map { it.replace(Regex("\\d{2}\\.?\\d{3}-?\\d{3}|cep"), "").trim(' ', '.', '-', '/') }
        if (trechos.any { it == "porto alegre" || it == "poa" || it == "porto alegre rs" }) return PORTO_ALEGRE
        return cidades.firstOrNull { c -> trechos.any { it == norm(c) || it == norm(c) + " rs" } } ?: trechos.firstNotNullOfOrNull { noFim(it, cidades) }
    }

    private fun bairroNoTexto(s: String): String? {
        val trechos = norm(s).split(Regex("[,;()\\n·/]|\\s*[-–]\\s+")).map { it.trim(' ', '.').removePrefix("bairro ").trim() }
        return bairros.firstOrNull { b -> trechos.any { it == norm(b) } } ?: trechos.firstNotNullOfOrNull { noFim(it.removeSuffix(" porto alegre"), bairros) }
    }

    private val cidades = listOf(
        "Alvorada", "Arroio dos Ratos", "Cachoeirinha", "Campo Bom", "Canoas", "Charqueadas", "Eldorado do Sul", "Estância Velha",
        "Esteio", "Glorinha", "Gravataí", "Guaíba", "Montenegro", "Nova Santa Rita", "Novo Hamburgo", "Portão", "Santo Antônio da Patrulha",
        "São Jerônimo", "São Leopoldo", "Sapiranga", "Sapucaia do Sul", "Sapucaia", "Taquara", "Triunfo", "Viamão", "Caxias do Sul", "Osório", "Tramandaí",
    )
    internal val bairros = listOf(
        "Aberta dos Morros", "Agronomia", "Anchieta", "Arquipélago", "Auxiliadora", "Azenha", "Bela Vista", "Belém Novo", "Belém Velho",
        "Boa Vista do Sul", "Boa Vista", "Bom Fim", "Bom Jesus", "Camaquã", "Campo Novo", "Cascata", "Cavalhada", "Cel. Aparício Borges",
        "Centro Histórico", "Centro", "Chácara das Pedras", "Chapéu do Sol", "Cidade Baixa", "Coronel Aparício Borges", "Costa e Silva", "Cristal", "Cristo Redentor",
        "Espírito Santo", "Extrema", "Farrapos", "Farroupilha", "Floresta", "Glória", "Guarujá", "Higienópolis", "Hípica", "Humaitá", "Independência",
        "Ipanema", "Jardim Botânico", "Jardim Carvalho", "Jardim do Salso", "Jardim Europa", "Jardim Floresta", "Jardim Isabel", "Jardim Itu",
        "Jardim Leopoldina", "Jardim Lindóia", "Jardim Sabará", "Jardim São Pedro", "Lageado", "Lajeado", "Lami", "Lomba do Pinheiro", "Marcílio Dias", "Mário Quintana",
        "Medianeira", "Menino Deus", "Moinhos de Vento", "Mont'Serrat", "Montserrat", "Morro Santana", "Navegantes", "Nonoai", "Parque Santa Fé", "Partenon", "Passo da Areia",
        "Passo das Pedras", "Pedra Redonda", "Petrópolis", "Pitinga", "Ponta Grossa", "Praia de Belas", "Restinga", "Rio Branco", "Rubem Berta",
        "Santa Cecília", "Santa Maria Goretti", "Santa Rosa de Lima", "Santa Tereza", "Santana", "Santo Antônio", "São Caetano", "São Geraldo", "São João",
        "São José", "São Sebastião", "Sarandi", "Serraria", "Sétimo Céu", "Teresópolis", "Três Figueiras", "Tristeza", "Vila Assunção",
        "Vila Conceição", "Vila Ipiranga", "Vila Jardim", "Vila João Pessoa", "Vila Nova", "Vila São José",
    )
}

/** Confere se o título da notificação é do grupo configurado ("Grupo", "Grupo (3 mensagens)", "Grupo: Fulano", "Fulano @ Grupo"). */
fun mesmoGrupo(titulo: String, grupo: String): Boolean {
    val g = espacos(norm(grupo)); val t = espacos(norm(titulo))
    if (g.isEmpty()) return false
    return t == g || t.endsWith(" @ $g") || (t.startsWith(g) && Regex("(?: \\(\\d+ [^)]*\\))?(?:: .*)?").matches(t.substring(g.length)))
}

fun limparTitulo(t: String) = t.replace(Regex(" \\(\\d+ (?:novas? )?(?:mensage|message|new )[^)]*\\)"), "").trim()
private fun espacos(s: String) = s.replace(Regex("[\u200e\u200f]"), "").replace(Regex("[–—]"), "-").replace(Regex("\\s+"), " ").trim()
