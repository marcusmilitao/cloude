package br.com.swinglivre.core

import kotlin.math.abs
import kotlin.random.Random

/** Placar: games até 4 com vantagem no tênis e padel; 11 pontos com diferença de 2 no pickleball. */
class Score(private val sport: Sport) {
    var me = 0; private set
    var them = 0; private set
    var myGames = 0; private set
    var theirGames = 0; private set
    var iServe = true; private set
    val over get() = if (sport == Sport.PICKLEBALL) wins(me, them, 11) || wins(them, me, 11)
        else myGames == GAMES || theirGames == GAMES
    val iWon get() = if (sport == Sport.PICKLEBALL) me > them else myGames > theirGames

    fun point(mine: Boolean) {
        if (over) return
        if (mine) me++ else them++
        if (sport == Sport.PICKLEBALL) {
            iServe = mine // quem vence o ponto saca
            return
        }
        if (wins(me, them, 4) || wins(them, me, 4)) {
            if (me > them) myGames++ else theirGames++
            me = 0; them = 0
            iServe = !iServe
        }
    }

    fun text(): String {
        if (sport == Sport.PICKLEBALL) return "$me – $them"
        val points = when {
            me >= 3 && them >= 3 -> when { me == them -> "40 – 40"; me > them -> "V – 40"; else -> "40 – V" }
            else -> "${NAMES[me]} – ${NAMES[them]}"
        }
        return "$points   (games $myGames–$theirGames)"
    }

    private fun wins(a: Int, b: Int, target: Int) = a >= target && a - b >= 2

    private companion object {
        const val GAMES = 4
        val NAMES = listOf("0", "15", "30", "40")
    }
}

enum class Level(val label: String, val window: Double, val returnRate: Double, val pace: Double) {
    EASY("Fácil", 0.42, 0.62, 0.85),
    MEDIUM("Médio", 0.32, 0.76, 1.0),
    HARD("Difícil", 0.23, 0.88, 1.2),
}

/** Trajeto da bola com um quique. Metros; y = 0 é a rede, negativo é o lado do jogador. */
class BallPath(val from: Vec3, val bounce: Vec3, val to: Vec3, val duration: Double) {
    private val bounceFraction = abs(bounce.y - from.y) / (abs(bounce.y - from.y) + abs(to.y - bounce.y))

    fun at(time: Double): Vec3 {
        val f = (time / duration).coerceIn(0.0, 1.15)
        return if (f < bounceFraction) arc(from, bounce, f / bounceFraction, 1.5)
        else arc(bounce, to, (f - bounceFraction) / (1 - bounceFraction), 0.55)
    }

    private fun arc(a: Vec3, b: Vec3, f: Double, lift: Double): Vec3 {
        val p = a + (b - a) * f
        return Vec3(p.x, p.y, (p.z + lift * 4 * f * (1 - f)).coerceAtLeast(0.0))
    }
}

/**
 * Partida contra o computador. O jogador se move sozinho; o que vale é o tempo do golpe,
 * a velocidade e usar o lado certo. Bater cedo cruza a bola, bater tarde manda na paralela.
 */
class Match(
    val sport: Sport,
    private val level: Level,
    private val leftHanded: Boolean,
    private val random: Random = Random.Default,
) {
    enum class Phase { MY_SERVE, THEIR_SERVE, INCOMING, OUTGOING, POINT_OVER, OVER }

    val halfWidth = if (sport == Sport.TENNIS) 4.1 else if (sport == Sport.PADEL) 5.0 else 3.05
    val halfLength = if (sport == Sport.TENNIS) 11.9 else if (sport == Sport.PADEL) 10.0 else 6.7
    val score = Score(sport)
    var phase = Phase.MY_SERVE; private set
    var message = ""; private set
    var path: BallPath? = null; private set
    var time = 0.0; private set
    var rally = 0; private set
    var bestRally = 0; private set
    /** Lado em que a bola chega: FOREHAND ou BACKHAND. */
    var expected = ShotType.FOREHAND; private set
    private var landsIn = true
    private var opponentReturns = true
    private var incomingTooEarly = false

    val ball get() = path?.at(time)

    init { nextPoint() }

    fun tick(dt: Double) {
        time += dt
        when (phase) {
            Phase.THEIR_SERVE -> if (time > 1.6) sendToPlayer(0.0)
            Phase.INCOMING -> if (time > path!!.duration + level.window)
                endPoint(false, if (incomingTooEarly) "Cedo demais" else "Passou!")
            Phase.OUTGOING -> {
                val p = path!!
                if (!landsIn && time > p.duration * 0.75) endPoint(false, "Fora!")
                else if (time > p.duration) {
                    if (opponentReturns) sendToPlayer(p.to.x) else endPoint(true, "Ponto seu!")
                }
            }
            Phase.POINT_OVER -> if (time > 2.0) nextPoint()
            else -> {}
        }
    }

    fun onShot(shot: Shot) {
        when (phase) {
            Phase.MY_SERVE -> sendToOpponent(shot, random.nextDouble(-0.5, 0.5), 0.0, SERVE_RETURN_BONUS)
            Phase.INCOMING -> {
                val timing = (time - path!!.duration) / level.window
                if (timing < -1) {
                    incomingTooEarly = true
                    return
                }
                val sideless = shot.type == ShotType.VOLLEY || shot.type == ShotType.OVERHEAD
                val penalty = if (sideless || shot.type == expected) 0.0 else 0.25
                val side = if ((expected == ShotType.FOREHAND) != leftHanded) 1 else -1
                message = when { timing < -0.4 -> "Cedo"; timing > 0.4 -> "Tarde"; else -> "Na hora!" }
                if (penalty > 0) message += " · lado trocado"
                sendToOpponent(shot, side * timing, penalty)
            }
            else -> {}
        }
    }

    private fun sendToOpponent(shot: Shot, direction: Double, penalty: Double, returnBonus: Double = 0.0) {
        val error = abs(direction) + penalty
        val start = ball ?: Vec3(0.6, -halfLength, 2.4)
        rally++
        bestRally = maxOf(bestRally, rally)
        landsIn = error <= 0.92
        // Bola forte e no canto é mais difícil de devolver.
        val power = ((shot.ballKmh - 40) / 100).coerceIn(0.0, 1.0)
        val chance = level.returnRate + returnBonus - 0.3 * power - 0.25 * error.coerceAtMost(0.92) + 0.3 * penalty
        opponentReturns = random.nextDouble() < chance.coerceIn(0.05, 0.95)
        val x = direction * halfWidth * if (landsIn) 0.95 else 1.25
        val seconds = (2 * halfLength / (shot.ballKmh / 3.6 * 0.6)).coerceIn(0.75, 1.8)
        fly(start, Vec3(x, halfLength * 0.72, 0.0), Vec3(x * 1.1, halfLength + 0.5, 0.9), seconds, Phase.OUTGOING)
    }

    private fun sendToPlayer(fromX: Double) {
        val side = if (random.nextBoolean()) 1 else -1
        expected = if ((side == 1) != leftHanded) ShotType.FOREHAND else ShotType.BACKHAND
        incomingTooEarly = false
        message = ""
        val x = side * halfWidth * random.nextDouble(0.25, 0.8)
        val seconds = random.nextDouble(1.5, 2.0) / level.pace
        fly(Vec3(fromX, halfLength, 1.2), Vec3(x * 0.9, -halfLength * 0.6, 0.0), Vec3(x, -halfLength, 0.9), seconds, Phase.INCOMING)
    }

    private fun fly(from: Vec3, bounce: Vec3, to: Vec3, seconds: Double, next: Phase) {
        path = BallPath(from, bounce, to, seconds)
        phase = next
        time = 0.0
    }

    private fun endPoint(mine: Boolean, text: String) {
        score.point(mine)
        message = text
        time = 0.0
        path = null
        phase = if (score.over) Phase.OVER else Phase.POINT_OVER
    }

    private fun nextPoint() {
        time = 0.0
        rally = 0
        phase = if (score.iServe) Phase.MY_SERVE else Phase.THEIR_SERVE
        message = if (score.iServe) "Seu saque: faça o golpe" else "Prepare-se para receber"
    }

    private companion object {
        /** O saque sozinho não deve bastar para vencer. */
        const val SERVE_RETURN_BONUS = 0.25
    }
}
