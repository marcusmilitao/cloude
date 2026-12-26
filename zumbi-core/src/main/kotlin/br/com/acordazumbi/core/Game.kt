package br.com.acordazumbi.core

import kotlin.math.abs

/** Bicho em cena. [depth] vai de 1 (longe) a 0 (chegou). */
class Actor(val id: Int, val foe: Foe, val lane: Double, val look: Int, var hits: Int) {
    var depth = 1.0
    var age = 0.0
    /** Segundos de tontura depois de um golpe que não acordou. */
    var dizzy = 0.0
}

/** O que cada pessoa fez na fase. */
class Tally {
    var score = 0
    var woken = 0
    var blocks = 0
    var specials = 0
    var bossHits = 0
    val cuts = IntArray(Cut.entries.size)
    val looks = sortedSetOf<Int>()
}

/** Acontecimentos para som, voz e desenho. [x] e [depth] dizem onde foi. */
class GameEvent(val type: Type, val player: Int = -1, val foe: Foe? = null, val x: Double = 0.0, val depth: Double = 0.0, val value: Int = 0, val text: String = "") {
    enum class Type { SWISH, WAKE, BONK, CRACK, BLOCK, HURT, WAVE, SPECIAL, READY_SPECIAL, BOSS_HIT, BOSS_MARK, BOSS_THROW, WIN, LOSE }
}

/**
 * Uma fase em andamento, para uma ou duas pessoas do mesmo lado. Sem relógio próprio: quem chama dá o tempo.
 */
class Game(val stage: Stage, val difficulty: Difficulty, val players: Int, private val emit: (GameEvent) -> Unit) {
    val actors = mutableListOf<Actor>()
    val tallies = List(players) { Tally() }
    var hearts = HEARTS; private set
    var lost = 0; private set
    var combo = 0; private set
    var bestCombo = 0; private set
    /** De 0 a 1; cheia, libera a Alvorada (erguer a espada). */
    var light = 0.0; private set
    var time = 0.0; private set
    var wave = 1; private set
    var over = false; private set
    var won = false; private set
    var bossLeft = stage.bossHits; private set
    /** Golpe que o chefe pede agora; nulo enquanto ele arremessa ou está tonto. */
    var bossMark: Cut? = null; private set
    var bossDizzy = 0.0; private set
    private var bossTimer = 1.5
    private var next = 0
    private var ids = 0
    private var ending = -1.0

    val stars get() = when { !won -> 0; lost == 0 -> 3; lost <= 2 -> 2; else -> 1 }
    val progress get() = if (stage.isBoss) 1 - bossLeft.toDouble() / stage.bossHits else next.toDouble() / stage.spawns.size

    fun tick(dt: Double, blades: List<BladePose>) {
        if (over) return
        time += dt
        if (ending >= 0) {
            ending -= dt
            if (ending < 0) finish(true)
            return
        }
        if (stage.isBoss) tickBoss(dt) else spawn()
        val guard = blades.indexOfFirst { it.guarding }
        for (a in actors.toList()) {
            a.age += dt
            a.dizzy = (a.dizzy - dt).coerceAtLeast(0.0)
            if (a.dizzy > 0) continue
            a.depth -= dt / (if (a.foe == Foe.PILLOW) stage.travel * 0.6 else stage.travel)
            if (a.foe == Foe.PILLOW && a.depth < 0.14 && guard >= 0) block(a, guard)
            else if (a.depth <= 0) hurt(a)
            if (over) return
        }
        if (light >= 1) blades.indexOfFirst { it.raised }.let { if (it >= 0) special(it) }
        val done = if (stage.isBoss) bossLeft == 0 else next == stage.spawns.size && actors.isEmpty()
        if (done) ending = 1.6
    }

    private fun spawn() {
        while (next < stage.spawns.size && stage.spawns[next].at <= time) {
            val s = stage.spawns[next]
            if (s.wave != wave) {
                wave = s.wave
                emit(GameEvent(GameEvent.Type.WAVE, value = wave))
            }
            next++
            actors += Actor(++ids, s.foe, s.lane, s.look, s.foe.hits)
        }
    }

    private fun tickBoss(dt: Double) {
        if (bossDizzy > 0) {
            bossDizzy -= dt
            return
        }
        bossTimer -= dt
        if (bossTimer > 0) return
        val done = stage.bossHits - bossLeft
        if (bossMark == null) {
            if (actors.isNotEmpty()) return
            bossMark = stage.bossCuts[done]
            bossTimer = stage.bossPause
            emit(GameEvent(GameEvent.Type.BOSS_MARK, value = bossMark!!.ordinal))
        } else {
            bossMark = null
            bossTimer = 0.6
            actors += Actor(++ids, Foe.PILLOW, if (done % 2 == 0) -0.42 else 0.42, 0, 1).apply { depth = 0.8 }
            emit(GameEvent(GameEvent.Type.BOSS_THROW, foe = Foe.PILLOW))
        }
    }

    fun strike(player: Int, s: Strike) {
        if (over || ending >= 0) return
        emit(GameEvent(GameEvent.Type.SWISH, player, value = s.cut.ordinal))
        val easy = difficulty == Difficulty.EASY
        val mark = bossMark
        if (mark != null && actors.isEmpty()) {
            if (easy || s.matches(mark)) hitBoss(player, s) else emit(GameEvent(GameEvent.Type.BONK, player, depth = 0.3, text = mark.label))
            return
        }
        val near = actors.filter { it.depth < REACH && it.dizzy <= 0 }
        if (near.isEmpty()) return
        val fits = near.filter { a -> easy || a.foe.need == null || s.matches(a.foe.need) }
        if (fits.isEmpty()) {
            val a = near.minBy { it.depth }
            a.dizzy = 0.35
            emit(GameEvent(GameEvent.Type.BONK, player, a.foe, a.lane, a.depth, text = a.foe.need!!.label))
            return
        }
        // Corte de lado varre todos ao alcance; os outros pegam o mais perto do golpe e de quem joga.
        val hit = if (!s.thrust && s.cut == Cut.HORIZONTAL) fits
            else listOf(fits.minBy { it.depth + 0.25 * abs(it.lane - (s.fromX + s.toX) / 2) })
        hit.forEach { land(player, it, s) }
        if (hit.size > 1) tallies[player].score += 5 * hit.size
    }

    private fun land(player: Int, a: Actor, s: Strike) {
        a.hits--
        if (a.hits > 0) {
            a.dizzy = 0.5
            emit(GameEvent(GameEvent.Type.CRACK, player, a.foe, a.lane, a.depth))
        } else wake(player, a, s)
    }

    private fun wake(player: Int, a: Actor, s: Strike?) {
        actors -= a
        combo++
        bestCombo = maxOf(bestCombo, combo)
        val t = tallies[player]
        val points = 10 * multiplier + if (s != null) (s.power * 5).toInt() else 0
        t.score += points
        if (s != null) t.cuts[s.cut.ordinal]++
        if (a.foe != Foe.PILLOW) t.woken++
        if (a.foe == Foe.ZOMBIE || a.foe == Foe.POT) t.looks += a.look
        shine(0.06)
        emit(GameEvent(GameEvent.Type.WAKE, player, a.foe, a.lane, a.depth, points, a.look.toString()))
    }

    val multiplier get() = (1 + combo / 5).coerceAtMost(5)

    private fun shine(k: Double) {
        val before = light
        light = (light + k).coerceAtMost(1.0)
        if (before < 1 && light >= 1) emit(GameEvent(GameEvent.Type.READY_SPECIAL))
    }

    private fun block(a: Actor, player: Int) {
        actors -= a
        combo++
        bestCombo = maxOf(bestCombo, combo)
        tallies[player].blocks++
        tallies[player].score += 15
        shine(0.08)
        emit(GameEvent(GameEvent.Type.BLOCK, player, a.foe, a.lane, a.depth, 15))
    }

    private fun hurt(a: Actor) {
        actors -= a
        combo = 0
        lost++
        // No fácil a última estrela de energia nunca se apaga.
        hearts = (hearts - 1).coerceAtLeast(if (difficulty == Difficulty.EASY) 1 else 0)
        emit(GameEvent(GameEvent.Type.HURT, foe = a.foe, x = a.lane))
        if (hearts == 0) finish(false)
    }

    private fun special(player: Int) {
        light = 0.0
        tallies[player].specials++
        emit(GameEvent(GameEvent.Type.SPECIAL, player))
        actors.toList().forEach { wake(player, it, null) }
        light = 0.0
        if (stage.isBoss) repeat(2) { if (bossLeft > 0) hitBoss(player, null) }
    }

    private fun hitBoss(player: Int, s: Strike?) {
        bossLeft--
        combo++
        bestCombo = maxOf(bestCombo, combo)
        val t = tallies[player]
        t.score += 20 * multiplier
        t.bossHits++
        if (s != null) { t.cuts[s.cut.ordinal]++; shine(0.12) }
        bossMark = null
        bossDizzy = 0.7
        bossTimer = 0.3
        emit(GameEvent(GameEvent.Type.BOSS_HIT, player, value = bossLeft))
    }

    private fun finish(win: Boolean) {
        over = true
        won = win
        emit(GameEvent(if (win) GameEvent.Type.WIN else GameEvent.Type.LOSE, value = stars))
    }

    companion object {
        const val HEARTS = 5
        const val REACH = 0.45
    }
}
