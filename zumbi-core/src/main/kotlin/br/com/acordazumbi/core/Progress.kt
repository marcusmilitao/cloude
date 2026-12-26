package br.com.acordazumbi.core

enum class BladeKind(val label: String, val detail: String, val stars: Int) {
    FIREFLY("Espada-Vagalume", "Brilha e faz plim", 0),
    COMET("Sabre-Cometa", "Deixa um rastro de estrelas", 6),
    THUNDER("Varinha-Trovão", "Solta faíscas azuis", 18),
    SPOON("Colher de Pau Gigante", "Faz TOC! na sopa e no sono", 32),
}

/** Resultado de uma fase para uma pessoa; viaja como texto até o segundo celular. */
data class StageResult(
    val stage: Int, val stars: Int, val duo: Boolean, val difficulty: Difficulty, val score: Int, val woken: Int,
    val blocks: Int, val specials: Int, val bestCombo: Int, val cuts: List<Int>, val looks: List<Int>,
) {
    fun encode() = listOf(stage, stars, if (duo) 1 else 0, difficulty.ordinal, score, woken, blocks, specials, bestCombo,
        cuts.joinToString(","), looks.joinToString(",")).joinToString(";")

    companion object {
        fun decode(text: String): StageResult? = runCatching {
            val f = text.split(";")
            fun n(i: Int) = f[i].toInt()
            fun list(i: Int) = f[i].split(",").filter { it.isNotEmpty() }.map { it.toInt() }
            StageResult(n(0), n(1).coerceIn(0, 3), n(2) == 1, Difficulty.entries[n(3)], n(4), n(5), n(6), n(7), n(8), list(9), list(10))
                .takeIf { it.stage in 0 until Stage.COUNT && it.cuts.size == Cut.entries.size && it.looks.all { l -> l in 0 until Progress.LOOKS } }
        }.getOrNull()
    }
}

enum class Award(val label: String, val detail: String, val test: (Progress, StageResult) -> Boolean) {
    FIRST("Bom dia!", "Termine a primeira fase", { _, r -> r.stars > 0 }),
    PERFECT("Olhos bem abertos", "Termine uma fase com 3 estrelas", { _, r -> r.stars == 3 }),
    COMBO15("Ninja de Pantufa", "Faça uma sequência de 15", { _, r -> r.bestCombo >= 15 }),
    COMBO40("Furacão de Pijama", "Faça uma sequência de 40", { _, r -> r.bestCombo >= 40 }),
    WAKE50("Galo da Vila", "Acorde 50 no total", { p, _ -> p.woken >= 50 }),
    WAKE300("Despertador Humano", "Acorde 300 no total", { p, _ -> p.woken >= 300 }),
    WAKE1000("Nascer do Sol", "Acorde 1000 no total", { p, _ -> p.woken >= 1000 }),
    SIDE("Limpa-Trilhos", "Faça 60 cortes de lado certeiros", { p, _ -> p.cuts[Cut.HORIZONTAL.ordinal] >= 60 }),
    CHOP("Picador de Ronco", "Faça 60 cortes de cima para baixo certeiros", { p, _ -> p.cuts[Cut.VERTICAL.ordinal] >= 60 }),
    SLASH("Corta-Novelo", "Faça 40 cortes na diagonal certeiros", { p, _ -> p.cuts[Cut.DIAGONAL.ordinal] >= 40 }),
    POKE("Fura-Bolhas", "Acerte 30 estocadas", { p, _ -> p.cuts[Cut.THRUST.ordinal] >= 30 }),
    BLOCK("Escudo Fofo", "Defenda 25 almofadas", { p, _ -> p.blocks >= 25 }),
    DAWN("Alvorada", "Use a Alvorada pela primeira vez", { p, _ -> p.specials >= 1 }),
    DUO("Dupla Dinâmica", "Vença uma fase em dupla", { _, r -> r.duo && r.stars > 0 }),
    HARD("Café Forte", "Vença uma fase no difícil", { _, r -> r.difficulty == Difficulty.HARD && r.stars > 0 }),
    ALBUM("Amigo de Todos", "Encontre os 30 vizinhos do álbum", { p, _ -> p.looks.size >= Progress.LOOKS }),
    KING("Boa noite, Rei Bocejo", "Vença o Rei Bocejo", { p, _ -> p.stars[Stage.COUNT - 1] > 0 }),
    ALL_STARS("Céu Estrelado", "Consiga todas as estrelas", { p, _ -> p.totalStars == Stage.COUNT * 3 }),
}

/** Acessórios do avatar: cada um é liberado por uma conquista. */
enum class Hat(val label: String, val award: Award?) {
    NONE("Sem nada", null), CAP("Touca de dormir", null), BAND("Faixa de ninja", Award.COMBO15), ROOSTER("Crista de galo", Award.WAKE50),
    POT("Panela", Award.BLOCK), CROWN("Coroa", Award.KING), HELMET("Elmo", Award.PERFECT), SUN("Sol", Award.DAWN);
    fun unlocked(p: Progress) = award == null || award in p.awards
}

class Unlocks(val awards: List<Award>, val blades: List<BladeKind>)

class Progress(
    val stars: IntArray = IntArray(Stage.COUNT), var woken: Int = 0, var blocks: Int = 0, var specials: Int = 0, var bestCombo: Int = 0,
    val cuts: IntArray = IntArray(Cut.entries.size), val looks: MutableSet<Int> = sortedSetOf(), val awards: MutableSet<Award> = linkedSetOf(),
) {
    val totalStars get() = stars.sum()
    fun open(stage: Int) = stage == 0 || stars[stage - 1] > 0
    fun unlocked(b: BladeKind) = totalStars >= b.stars

    fun apply(r: StageResult): Unlocks {
        val blades = BladeKind.entries.filterNot(::unlocked)
        stars[r.stage] = maxOf(stars[r.stage], r.stars)
        woken += r.woken
        blocks += r.blocks
        specials += r.specials
        bestCombo = maxOf(bestCombo, r.bestCombo)
        r.cuts.forEachIndexed { i, n -> cuts[i] += n }
        looks += r.looks
        val fresh = Award.entries.filter { it !in awards && it.test(this, r) }
        awards += fresh
        return Unlocks(fresh, blades.filter(::unlocked))
    }

    fun encode() = listOf(stars.joinToString(","), woken, blocks, specials, bestCombo, cuts.joinToString(","),
        looks.joinToString(","), awards.joinToString(",") { it.name }).joinToString(";")

    companion object {
        const val LOOKS = 30

        /** Dado ilegível vira progresso vazio, em vez de impedir o app de abrir. */
        fun decode(text: String): Progress = runCatching {
            val f = text.split(";")
            fun list(i: Int) = f[i].split(",").filter { it.isNotEmpty() }
            fun ints(i: Int, size: Int) = list(i).map { it.toInt() }.toIntArray().also { require(it.size == size) }
            Progress(ints(0, Stage.COUNT), f[1].toInt(), f[2].toInt(), f[3].toInt(), f[4].toInt(), ints(5, Cut.entries.size),
                list(6).map { it.toInt() }.toSortedSet(), list(7).mapNotNull { n -> Award.entries.find { it.name == n } }.toMutableSet())
        }.getOrElse { Progress() }
    }
}
