package br.com.acordazumbi.core

import kotlin.random.Random

/** [need] nulo: qualquer golpe acorda. */
enum class Foe(val need: Cut?, val hits: Int, val label: String, val hint: String) {
    ZOMBIE(null, 1, "Zumbi de pijama", "Qualquer golpe acorda!"),
    BAT(Cut.HORIZONTAL, 1, "Morcego-travesseiro", "Corte de lado!"),
    MUSHROOM(Cut.VERTICAL, 1, "Cogumelo roncador", "Corte de cima para baixo!"),
    SPIDER(Cut.DIAGONAL, 1, "Aranha-novelo", "Corte na diagonal!"),
    PILLOW(null, 1, "Almofada voadora", "Espada em pé e parada, para defender!"),
    POT(null, 2, "Zumbi de panela", "Precisa de dois golpes!"),
    JELLY(Cut.THRUST, 1, "Geleia-bolha", "Estocada! Empurre a espada para a frente!"),
}

enum class World(val label: String, val boss: String) {
    VILLAGE("Vila Soneca", "Prefeito Cochilo"),
    FOREST("Bosque dos Roncos", "Urso Ronca-Ronca"),
    LIBRARY("Biblioteca Flutuante", "Traça Sonâmbula"),
    FACTORY("Fábrica de Travesseiros", "Travesseirão 3000"),
    CASTLE("Castelo do Bocejo", "Rei Bocejo"),
}

enum class Difficulty(val label: String, val detail: String, val pace: Double) {
    EASY("Fácil", "Qualquer golpe vale e ninguém perde", 0.8),
    NORMAL("Normal", "Cada bicho pede o golpe certo", 1.0),
    HARD("Difícil", "Tudo mais rápido, para gente grande", 1.4),
}

class Spawn(val at: Double, val foe: Foe, val lane: Double, val look: Int, val wave: Int)

/** [travel] é o tempo, em segundos, que o bicho leva para chegar até quem joga. */
class Stage(
    val index: Int, val spawns: List<Spawn>, val travel: Double, val newFoe: Foe?,
    val bossHits: Int, val bossCuts: List<Cut>, val bossPause: Double,
) {
    val world get() = World.entries[index / PER_WORLD]
    val number get() = index % PER_WORLD + 1
    val isBoss get() = bossHits > 0
    val title get() = if (isBoss) world.boss else "${world.label} $number"

    companion object {
        const val PER_WORLD = 5
        val COUNT = World.entries.size * PER_WORLD
        const val LOOKS = 6 // vizinhos por mundo

        /** O que cada fase apresenta; o que já foi apresentado continua aparecendo. */
        private val debut = mapOf(
            0 to Foe.ZOMBIE, 1 to Foe.BAT, 2 to Foe.MUSHROOM, 5 to Foe.SPIDER, 6 to Foe.PILLOW, 7 to Foe.POT, 10 to Foe.JELLY,
        )

        fun build(index: Int, players: Int = 1, difficulty: Difficulty = Difficulty.NORMAL): Stage {
            require(index in 0 until COUNT)
            val world = index / PER_WORLD
            val step = index % PER_WORLD
            val random = Random(1000 + index)
            val known = debut.filterKeys { it <= index }.values.toList()
            val fresh = debut[index]
            val pace = difficulty.pace
            if (step == PER_WORLD - 1) {
                val cuts = listOf(Cut.HORIZONTAL, Cut.VERTICAL) + (if (world >= 1) listOf(Cut.DIAGONAL) else emptyList()) +
                    (if (world >= 2) listOf(Cut.THRUST) else emptyList())
                val hits = 14 + 2 * world + if (players > 1) 6 else 0
                return Stage(index, emptyList(), 3.6 / pace, null, hits, List(hits) { cuts[(it + random.nextInt(cuts.size)) % cuts.size] },
                    (3.6 - 0.3 * world) / pace)
            }
            val count = ((18 + 3 * step + 2 * world) * if (players > 1) 1.5 else 1.0).toInt()
            val interval = (2.4 - 0.15 * step - 0.18 * world) / pace / if (players > 1) 1.5 else 1.0
            var t = 0.8
            var lane = 0.0
            var wave = 1
            val spawns = List(count) { i ->
                if (i > 0) t += interval * random.nextDouble(0.8, 1.2)
                if (i > 0 && i % ((count + 2) / 3) == 0) { t += WAVE_BREAK; wave++ }
                // Os primeiros são sempre a novidade da fase, sozinhos, para dar tempo de aprender.
                val foe = when {
                    fresh != null && i < 3 -> fresh
                    fresh != null && random.nextDouble() < 0.35 -> fresh
                    random.nextDouble() < 0.35 -> Foe.ZOMBIE
                    else -> known[random.nextInt(known.size)]
                }
                lane = generateSequence { random.nextInt(-2, 3) * 0.42 }.first { it != lane }
                Spawn(t, foe, lane, world * LOOKS + random.nextInt(LOOKS), wave)
            }
            return Stage(index, spawns, (6.2 - 0.45 * world - 0.15 * step) / pace, fresh, 0, emptyList(), 0.0)
        }

        const val WAVE_BREAK = 2.5
    }
}
