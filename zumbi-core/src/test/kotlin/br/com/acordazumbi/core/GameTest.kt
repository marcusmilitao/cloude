package br.com.acordazumbi.core

import br.com.swinglivre.core.Vec3
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

fun strikeOf(cut: Cut, power: Double = 0.5): Strike {
    if (cut == Cut.THRUST) return Strike(true, 0.0, 0.0, 0.0, 0.0, power)
    val a = when (cut) { Cut.HORIZONTAL -> 0.0; Cut.VERTICAL -> Math.PI / 2; else -> Math.PI / 4 }
    return Strike(false, cos(a) / 2, sin(a) / 2, -cos(a) / 2, -sin(a) / 2, power)
}

val AHEAD = BladePose(Vec3.Y, 0.0, 0.0)
val GUARD = BladePose(Vec3(0.0, 0.1, 0.99), 0.0, 1.0)

/** Joga bem: espera o alcance, dá o golpe pedido e defende. */
class Bot(private val game: () -> Game?, private val strike: (Strike) -> Unit) {
    private var rest = 0.0
    fun pose(): BladePose = game()?.let { g ->
        if (g.light >= 1 || g.actors.any { it.foe == Foe.PILLOW && it.depth < 0.5 }) GUARD else AHEAD
    } ?: AHEAD
    fun act(dt: Double) {
        val g = game() ?: return
        rest -= dt
        if (rest > 0) return
        val a = g.actors.filter { it.foe != Foe.PILLOW && it.depth < 0.38 && it.dizzy <= 0 }.minByOrNull { it.depth }
        val need = if (a != null) a.foe.need ?: Cut.VERTICAL else if (g.bossMark != null && g.actors.isEmpty()) g.bossMark else null
        if (need != null) { strike(strikeOf(need)); rest = 0.4 }
    }
}

class GameTest {
    private val events = mutableListOf<GameEvent>()
    private fun game(index: Int, d: Difficulty = Difficulty.NORMAL, players: Int = 1) = Game(Stage.build(index, players, d), d, players) { events += it }

    private fun run(g: Game, bots: Boolean) {
        val all = List(g.players) { p -> Bot({ g }, { g.strike(p, it) }) }
        repeat(60 * 400) {
            if (g.over) return
            if (bots) all.forEach { b -> b.act(1 / 60.0) }
            g.tick(1 / 60.0, all.map { b -> if (bots) b.pose() else AHEAD })
        }
        fail("a fase ${g.stage.title} não termina")
    }

    @Test fun everyStageCanBeWonWithThreeStars() {
        for (d in Difficulty.entries) for (players in 1..2) for (i in 0 until Stage.COUNT) {
            val g = game(i, d, players)
            run(g, true)
            assertTrue("${g.stage.title} $d $players: perdeu ${g.lost}", g.won && g.stars == 3)
            assertTrue("ondas", g.stage.isBoss || g.wave == 3)
            assertTrue("${g.stage.title} $d durou ${g.time}", g.time in 14.0..120.0)
        }
    }

    @Test fun standingStillLosesExceptOnEasy() {
        for (i in listOf(0, 4)) {
            game(i).let { run(it, false); assertFalse(it.won) }
        }
        val easy = game(0, Difficulty.EASY)
        run(easy, false)
        assertTrue(easy.won)
        assertEquals(1, easy.stars)
    }

    private fun Game.until(foe: Foe, depth: Double): Actor {
        while (true) {
            tick(0.02, listOf(AHEAD))
            actors.firstOrNull { it.foe == foe && it.depth < depth }?.let { return it }
            assertFalse(over)
        }
    }

    @Test fun wrongCutOnlyMakesItDizzyAndEasyAcceptsAnything() {
        val g = game(1)
        val bat = g.until(Foe.BAT, 0.4)
        g.strike(0, strikeOf(Cut.VERTICAL))
        assertTrue(bat in g.actors && bat.dizzy > 0)
        repeat(30) { g.tick(0.02, listOf(AHEAD)) }
        g.strike(0, strikeOf(Cut.HORIZONTAL))
        assertFalse(bat in g.actors)
        val e = game(1, Difficulty.EASY)
        val other = e.until(Foe.BAT, 0.4)
        e.strike(0, strikeOf(Cut.THRUST))
        assertFalse(other in e.actors)
    }

    @Test fun farAwayFoesAreOutOfReach() {
        val g = game(0)
        val z = g.until(Foe.ZOMBIE, 0.8)
        g.strike(0, strikeOf(Cut.VERTICAL))
        assertTrue(z in g.actors)
    }

    @Test fun newFoeOpensItsStage() {
        val shown = (0 until Stage.COUNT).mapNotNull { Stage.build(it).newFoe }
        assertEquals(Foe.entries.toSet(), shown.toSet())
        for (i in 0 until Stage.COUNT) {
            val s = Stage.build(i)
            val seen = (0..i).mapNotNull { Stage.build(it).newFoe }.toSet()
            assertTrue(s.spawns.all { it.foe in seen })
            if (s.newFoe != null) assertTrue(s.spawns.take(3).all { it.foe == s.newFoe })
        }
    }

    @Test fun progressUnlocksAndSurvivesStorage() {
        val p = Progress()
        assertFalse(p.open(1))
        val r = StageResult(0, 3, true, Difficulty.HARD, 300, 60, 25, 1, 16, listOf(60, 0, 0, 0), listOf(1, 4))
        assertEquals(r, StageResult.decode(r.encode()))
        assertNull(StageResult.decode("99;1"))
        val fresh = p.apply(r).awards
        assertTrue(fresh.containsAll(listOf(Award.FIRST, Award.PERFECT, Award.DUO, Award.HARD, Award.WAKE50, Award.SIDE, Award.BLOCK, Award.DAWN, Award.COMBO15)))
        assertTrue(p.open(1))
        assertTrue(p.apply(r.copy(stars = 1)).awards.isEmpty())
        assertEquals("repetir a fase não tira estrelas", 3, p.stars[0])
        assertTrue(BladeKind.COMET in p.apply(r.copy(stage = 1)).blades)
        val back = Progress.decode(p.encode())
        assertEquals(p.encode(), back.encode())
        assertEquals(0, Progress.decode("estragado").totalStars)
    }

    @Test fun cartoonKeepsSizeAndReducesTones() {
        val n = 64
        val src = IntArray(n * n) { val v = (it % n) * 4; (255 shl 24) or (v shl 16) or (v shl 8) or v }
        val out = Cartoon.draw(src, n)
        assertEquals(src.size, out.size)
        assertTrue(out.all { it ushr 24 == 255 })
    }
}
