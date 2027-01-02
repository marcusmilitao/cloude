package br.com.despachoos

import android.content.Context
import java.io.InputStream
import java.util.zip.GZIPInputStream
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min

/** [exato]: achou a rua e o número; senão é aproximado (bairro, rua comprida sem número ou nome parecido). */
data class Lugar(val lat: Double, val lon: Double, val exato: Boolean = true) {
    /** Distância em linha reta, em km. Na escala da cidade, a conta plana erra menos de 1%. */
    fun km(o: Lugar) = hypot((lat - o.lat) * 111.2, (lon - o.lon) * 96.3)
}

/** Localiza endereços de Porto Alegre com a base que vem no app: nada sai do celular. */
class Mapa(entrada: InputStream?) {
    private class Rua(val tipo: String, val nome: List<String>, val pontos: String)
    private class Ponto(val numero: Int, val lugar: Lugar, val peso: Int)

    private val ruas = ArrayList<Rua>()
    private val bairros = HashMap<String, Lugar>()
    val vazio get() = ruas.isEmpty()

    init {
        if (entrada != null) GZIPInputStream(entrada).bufferedReader().forEachLine { l ->
            val c = l.split('\t')
            if (c[0] == "B") bairros[c[1]] = c[2].split(' ').let { lugar(it[0], it[1], false) }
            else palavras(c[1]).let { ruas += if (it[0] in TIPOS) Rua(it[0], it.drop(1), c[2]) else Rua("", it, c[2]) }
        }
    }
    private val porNome = ruas.groupBy { it.nome }

    /** Trechos de rua para desenhar: cada ponto da numeração ligado ao vizinho mais perto que vem antes na mesma rua. */
    val tracos: List<Pair<Lugar, Lugar>> by lazy {
        ruas.flatMap { r ->
            val pts = pontos(r).filter { it.numero >= 0 }.sortedBy { it.numero }
            pts.mapIndexedNotNull { i, p ->
                pts.subList(0, i).filter { p.numero - it.numero in 1..200 }.minByOrNull { it.lugar.km(p.lugar) }?.takeIf { it.lugar.km(p.lugar) < 0.35 }?.let { it.lugar to p.lugar }
            }
        }
    }
    val nomesDosBairros: List<Pair<String, Lugar>> by lazy { Leitor.bairros.mapNotNull { n -> bairros[norm(n)]?.let { n to it } }.distinctBy { it.second } }

    fun localizar(endereco: String, bairro: String = ""): Lugar? {
        COORDENADA.find(endereco.replace("%2C", ",", true))?.let { m ->
            return Lugar(m.groupValues[1].toDouble(), m.groupValues[2].toDouble()).takeIf { it.lat in -30.3..-29.9 && it.lon in -51.35..-51.0 }
        }
        val b = norm(bairro).trim().ifEmpty { Leitor.bairro(endereco)?.let(::norm).orEmpty() }
        val centro = bairros[b]
        val (nome, numero) = partir(endereco, b)
        if (nome.isEmpty()) return centro
        val (achadas, certeza) = procurar(nome)
        return escolher(achadas.flatMap(::pontos), numero, centro, certeza) ?: centro
    }

    private fun procurar(p: List<String>): Pair<List<Rua>, Boolean> {
        val tipo = p[0].takeIf { it in TIPOS }.orEmpty()
        val nome = if (tipo.isEmpty()) p else p.drop(1)
        if (nome.isEmpty()) return emptyList<Rua>() to false
        fun doTipo(l: List<Rua>) = l.filter { it.tipo == tipo }.ifEmpty { l }
        porNome[nome]?.let { return doTipo(it) to true }
        if (nome.sumOf { it.length } < 4) return emptyList<Rua>() to false
        // "Rua Andradas" para "Rua dos Andradas", "Carlos Gomes" para "Doutor Carlos Gomes".
        val contem = doTipo(ruas.filter { it.nome.containsAll(nome) })
        if (contem.isNotEmpty()) {
            val menor = contem.minOf { it.nome.size }
            return contem.filter { it.nome.size == menor }.let { it to (it.size == 1) }
        }
        val junto = nome.joinToString(" ")
        val limite = (junto.length / 6).coerceIn(0, 2)
        val parecidas = ruas.map { it to diferenca(junto, it.nome.joinToString(" "), limite) }.filter { it.second <= limite }
        val melhor = parecidas.minOfOrNull { it.second } ?: return emptyList<Rua>() to false
        return doTipo(parecidas.filter { it.second == melhor }.map { it.first }) to false
    }

    private fun pontos(r: Rua) = r.pontos.split(';').map { s -> s.split(' ').let { Ponto(it[0].toInt(), lugar(it[1], it[2], true), it[3].toInt()) } }

    private fun escolher(todos: List<Ponto>, numero: Int?, centro: Lugar?, certeza: Boolean): Lugar? {
        if (todos.isEmpty()) return null
        val perto = if (numero == null) 0 else todos.minOf { abs(it.numero - numero) }
        val candidatos = if (numero == null) todos else todos.filter { abs(it.numero - numero) <= perto + 50 }
        // Ruas com o mesmo nome em lugares diferentes formam grupos separados.
        val grupos = mutableListOf<List<Ponto>>()
        for (p in candidatos) {
            val (junto, longe) = grupos.partition { g -> g.any { it.lugar.km(p.lugar) < 1.0 } }
            grupos.clear(); grupos += longe; grupos += listOf(junto.flatten() + p)
        }
        fun meio(g: List<Ponto>): Lugar {
            val alvo = if (numero == null) g else g.minOf { abs(it.numero - numero) }.let { d -> g.filter { abs(it.numero - numero) == d } }
            return Lugar(alvo.map { it.lugar.lat }.sorted()[alvo.size / 2], alvo.map { it.lugar.lon }.sorted()[alvo.size / 2])
        }
        val g = when {
            grupos.size == 1 -> grupos[0]
            centro != null -> grupos.minBy { g -> g.minOf { it.lugar.km(centro) } }.takeIf { g -> g.minOf { it.lugar.km(centro) } < 4 }
            else -> grupos.maxBy { g -> g.sumOf { it.peso } }.takeIf { g -> g.sumOf { it.peso } >= 0.8 * candidatos.sumOf { it.peso } }
        } ?: return null
        val l = meio(g)
        val curta = g.all { it.lugar.km(l) < 0.7 }
        val exato = certeza && (if (numero == null) curta else perto <= 300) && (centro == null || l.km(centro) < 5)
        return l.copy(exato = exato)
    }

    companion object {
        private val COORDENADA = Regex("(-30\\.\\d{3,}|-29\\.9\\d{2,})\\s*,\\s*(-51\\.\\d{3,})")
        private val TIPOS = setOf("rua", "avenida", "travessa", "estrada", "beco", "praca", "alameda", "rodovia", "largo", "acesso", "passagem", "viela", "via", "escadaria")
        private val ABREVIACOES = mapOf(
            "r" to "rua", "av" to "avenida", "tv" to "travessa", "trav" to "travessa", "estr" to "estrada", "al" to "alameda", "pc" to "praca", "pca" to "praca",
            "rod" to "rodovia", "lgo" to "largo", "bc" to "beco", "ac" to "acesso", "dr" to "doutor", "dra" to "doutora", "prof" to "professor", "profa" to "professora",
            "cel" to "coronel", "gen" to "general", "mal" to "marechal", "cap" to "capitao", "ten" to "tenente", "sgt" to "sargento", "maj" to "major", "des" to "desembargador",
            "eng" to "engenheiro", "pe" to "padre", "sta" to "santa", "sto" to "santo", "sen" to "senador", "dep" to "deputado", "gov" to "governador", "pres" to "presidente",
            "ver" to "vereador", "alm" to "almirante", "brig" to "brigadeiro", "jr" to "junior", "sra" to "senhora",
        )
        private val IGNORADAS = setOf("de", "da", "do", "das", "dos", "e")
        private val NUMEROS = "zero um dois tres quatro cinco seis sete oito nove dez onze doze treze quatorze quinze dezesseis dezessete dezoito dezenove vinte".split(' ')
        private val PALAVRA = Regex("[a-z]+|\\d+")

        private fun lugar(a: String, b: String, exato: Boolean) = Lugar(a.toInt() / 1e4 - 30.3, b.toInt() / 1e4 - 51.4, exato)

        private fun porExtenso(p: String): List<String> = when (val n = p.toIntOrNull()) {
            null -> listOf(ABREVIACOES[p] ?: p)
            in 0..20 -> listOf(NUMEROS[n])
            in 21..29 -> listOf("vinte", NUMEROS[n - 20])
            30 -> listOf("trinta"); 31 -> listOf("trinta", "um")
            else -> listOf(p)
        }

        /** Nome de rua em forma comparável: sem acento, abreviação, preposição nem número em algarismo. */
        internal fun palavras(s: String): List<String> =
            PALAVRA.findAll(norm(s).replace(Regex("\\b1[ºo°]"), "primeiro")).map { it.value }.filter { it !in IGNORADAS }.flatMap(::porExtenso).map { if (it == "catorze") "quatorze" else it }.toList()

        /** Separa o nome da rua do número da casa, com ou sem vírgula: "Rua 24 de Outubro 100", "Av. X, nº 20". */
        internal fun partir(endereco: String, bairro: String): Pair<List<String>, Int?> {
            val s = norm(endereco).replace(Regex("\\([^)]*\\)|\\d{2}\\.?\\d{3}-\\d{3}|\\bcep\\b"), " ").replace(Regex("\\b1[ºo°]"), "primeiro")
            val partes = Regex("[a-z]+|\\d+|,| - ").findAll(s).toList()
            val primeiro = partes.firstOrNull()?.value ?: return emptyList<String>() to null
            val minimo = if ((ABREVIACOES[primeiro] ?: primeiro) in TIPOS) 2 else 1
            var fim = partes.indices.firstOrNull { i ->
                val v = partes[i].value
                v == "," || v == " - " || i >= minimo && (v[0].isDigit() && partes.getOrNull(i + 1)?.value != "de" ||
                    v in setOf("n", "no", "numero", "s") && (partes.getOrNull(i + 1)?.value?.get(0)?.isDigit() == true || s.startsWith("s/n", partes[i].range.first)))
            } ?: partes.size
            val numero = partes.drop(fim).takeWhile { it.value !in setOf("ap", "apto", "apartamento", "bloco", "casa", "lote", "sala") }
                .firstOrNull { it.value[0].isDigit() }?.value?.toIntOrNull()?.takeIf { it in 1..29_999 }
            var nome = palavras(partes.take(fim).joinToString(" ") { it.value })
            val b = palavras(bairro)
            if (numero == null && b.isNotEmpty() && nome.size > b.size + 1 && nome.takeLast(b.size) == b) nome = nome.dropLast(b.size)
            if (nome == b) nome = emptyList()
            return nome to numero
        }

        /** Quantas letras mudam de [a] para [b]; para de contar acima de [max]. */
        private fun diferenca(a: String, b: String, max: Int): Int {
            if (abs(a.length - b.length) > max) return max + 1
            var ant = IntArray(b.length + 1) { it }
            for (i in 1..a.length) {
                val cur = IntArray(b.length + 1); cur[0] = i
                for (j in 1..b.length) cur[j] = min(min(cur[j - 1], ant[j]) + 1, ant[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
                if (cur.min() > max) return max + 1
                ant = cur
            }
            return ant[b.length]
        }

        @Volatile private var unico: Mapa? = null
        /** Demora um instante na primeira vez; chame fora da tela principal. */
        fun de(c: Context): Mapa = unico ?: synchronized(this) { unico ?: Mapa(runCatching { c.applicationContext.assets.open("poa.bin") }.getOrNull()).also { unico = it } }
    }
}

/** O quanto uma equipe está perto de uma ocorrência e por quê. [km] nulo: não se sabe onde ela está. */
data class Sugestao(val equipe: Equipe, val km: Double?, val exato: Boolean, val motivo: String, val abertas: Int, val entra: Int = abertas, val origem: String = "", val de: Lugar? = null, val para: Lugar? = null)

private const val TURNO = 12 * 3_600_000L

/** De onde a equipe sai. [origem]: endereço para abrir no Google Maps. */
data class Partida(val ponto: Lugar?, val motivo: String, val origem: String)

private fun Ordem.onde() = bairro.ifBlank { endereco }

/** Onde a equipe estava em [quando], sem nenhuma OS aberta: posição informada ou última concluída no turno, a mais recente; senão, a base. */
fun partida(e: Equipe, ordens: List<Ordem>, mapa: Mapa, quando: Long): Partida {
    val concluida = ordens.filter { it.equipe == e.nome && it.situacao == Situacao.CONCLUIDA && quando - it.encerradaEm in 0 until TURNO }.maxByOrNull { it.encerradaEm }
    val informada = e.ondeEm.takeIf { e.onde.isNotBlank() && quando - it in 0 until TURNO } ?: 0
    fun doTexto(t: String, motivo: String) = Partida(mapa.localizar(t), motivo, "$t, $PORTO_ALEGRE")
    return when {
        informada > (concluida?.encerradaEm ?: 0) -> doTexto(e.onde, "informada em ${e.onde}")
        concluida != null -> Partida(mapa.localizar(concluida.endereco, concluida.bairro), "concluiu a última em ${concluida.onde()}", concluida.enderecoCompleto)
        e.base.isNotBlank() -> doTexto(e.base, "base em ${e.base}")
        else -> Partida(null, "", "")
    }
}

/**
 * Ordena as equipes da mais próxima para a mais distante, em linha reta.
 * A distância sai sempre da OS com a etiqueta de referência (ver [referencia]).
 * Com a fila vazia, vale a posição informada à mão ou a última concluída no turno, o que for mais recente; sem nada, a base.
 */
fun sugerirEquipes(alvo: Ordem, equipes: List<Equipe>, ordens: List<Ordem>, mapa: Mapa, agora: Long = System.currentTimeMillis()): List<Sugestao> {
    val destino = mapa.localizar(alvo.endereco, alvo.bairro)
    val validas = ordens.filter { it.id != alvo.id }
    val filas = filas(validas)
    return equipes.map { e ->
        val fila = filas[e.nome].orEmpty()
        val entra = fila.withIndex().count { (i, o) -> i == 0 || o.vez <= alvo.vez }
        val p = referencia(fila)?.let { Partida(mapa.localizar(it.endereco, it.bairro), "referência em ${it.onde()}", it.enderecoCompleto) } ?: partida(e, validas, mapa, agora)
        val ponto = p.ponto; val motivo = p.motivo
        val km = if (destino != null && ponto != null) ponto.km(destino) else null
        val texto = if (ponto == null && motivo.isNotEmpty()) "endereço não localizado: $motivo" else motivo
        Sugestao(e, km, destino?.exato == true && ponto?.exato == true, texto, fila.size, entra, p.origem, ponto, destino)
    }.sortedWith(compareBy({ it.km ?: Double.MAX_VALUE }, { it.abertas }))
}

/** Quanto o caminho pelas ruas costuma passar da linha reta, em %. Ajustável em Ajustes. */
const val ACRESCIMO = 30

/** Distância estimada pelas ruas, para quando não há consulta de rota. */
fun kmPelasRuas(linhaReta: Double, acrescimo: Int = ACRESCIMO) = linhaReta * (100 + acrescimo) / 100

/** Minutos estimados de carro, sem considerar o trânsito do momento. */
fun minutosDeDeslocamento(km: Double, velocidade: Int, acrescimo: Int = ACRESCIMO): Int = Math.ceil(kmPelasRuas(km, acrescimo) / velocidade.coerceAtLeast(1) * 60).toInt().coerceAtLeast(1)

fun distancia(km: Double): String = if (km < 1) "${(km * 10).toInt().coerceAtLeast(1) * 100} m" else String.format(java.util.Locale("pt", "BR"), "%.1f km", km)
