package br.com.swinglivre.core

import kotlin.random.Random

/** [type] nulo aceita qualquer golpe. */
data class DrillStep(val type: ShotType?, val reps: Int, val restSeconds: Int)

class Drill(val name: String, val description: String, val steps: (Random) -> List<DrillStep>) {
    companion object {
        private fun fixed(vararg steps: DrillStep): (Random) -> List<DrillStep> = { steps.toList() }

        fun custom(type: ShotType?, sets: Int, reps: Int, rest: Int) =
            Drill("Meu treino", "$sets × $reps ${type?.plural ?: "golpes livres"}, $rest s de descanso") {
                List(sets) { DrillStep(type, reps, rest) }
            }

        val ALL = listOf(
            Drill("Aquecimento", "10 forehands, 10 backhands e 5 saques, leves", fixed(
                DrillStep(ShotType.FOREHAND, 10, 15), DrillStep(ShotType.BACKHAND, 10, 15), DrillStep(ShotType.OVERHEAD, 5, 0))),
            Drill("Forehand sólido", "4 séries de 12 forehands") { List(4) { DrillStep(ShotType.FOREHAND, 12, 30) } },
            Drill("Backhand sólido", "4 séries de 12 backhands") { List(4) { DrillStep(ShotType.BACKHAND, 12, 30) } },
            Drill("Saque", "5 séries de 6 saques") { List(5) { DrillStep(ShotType.OVERHEAD, 6, 30) } },
            Drill("Mãos rápidas na rede", "4 séries de 15 voleios curtos") { List(4) { DrillStep(ShotType.VOLLEY, 15, 20) } },
            Drill("Alternado", "Forehand e backhand, um de cada, 30 golpes") {
                List(30) { DrillStep(if (it % 2 == 0) ShotType.FOREHAND else ShotType.BACKHAND, 1, 0) }
            },
            Drill("Reação", "A voz sorteia o golpe, 30 chamadas") { random ->
                List(30) { DrillStep(ShotType.entries.random(random), 1, 0) }
            },
            Drill("Resistência", "5 séries de 30 golpes livres") { List(5) { DrillStep(null, 30, 30) } },
        )
    }
}

/** Conduz um exercício. Não conhece relógio: quem usa informa a passagem do tempo em [tick]. */
class DrillRunner(drill: Drill, random: Random = Random.Default, private val say: (String) -> Unit) {
    val steps = drill.steps(random)
    var index = 0; private set
    var done = 0; private set
    var wrong = 0; private set
    var restLeftMs = 0L; private set
    val finished get() = index >= steps.size
    val current get() = steps.getOrNull(index)
    val resting get() = restLeftMs > 0

    fun start() = announce()

    /** Devolve true se o golpe contou. */
    fun onShot(type: ShotType): Boolean {
        val step = current ?: return false
        if (resting) return false
        if (step.type != null && step.type != type) {
            wrong++
            say("Foi ${type.label.substringBefore(" /")}")
            return false
        }
        done++
        if (done < step.reps) {
            say("$done")
            return true
        }
        index++
        done = 0
        if (finished) {
            say("Treino concluído. Muito bem!")
        } else if (step.restSeconds > 0) {
            restLeftMs = step.restSeconds * 1000L
            say("Boa! Descanse ${step.restSeconds} segundos")
        } else {
            announce()
        }
        return true
    }

    fun tick(ms: Long) {
        if (!resting || finished) return
        restLeftMs = (restLeftMs - ms).coerceAtLeast(0)
        if (!resting) announce()
    }

    private fun announce() {
        val step = current ?: return
        val single = step.type?.label?.substringBefore(" /") ?: "Golpe livre"
        say(if (step.reps == 1) single else "${step.reps} ${step.type?.plural ?: "golpes"}")
    }
}
