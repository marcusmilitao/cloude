package br.com.swinglivre.core

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

/** Gera leituras de um aparelho que gira em torno de um eixo fixo do mundo. */
class SensorSimulator(private val detector: SwingDetector, private var q: Quat) {
    private var nanos = 1_000_000_000L
    private val dt = 0.005

    fun rest(seconds: Double) = repeat((seconds / dt).toInt()) { step(Vec3.ZERO) }

    fun swing(axis: Vec3, peakRad: Double, seconds: Double) {
        val n = (seconds / dt).toInt()
        repeat(n) { step(axis.normalized() * (peakRad * sin(PI * it / n))) }
    }

    private fun step(omegaWorld: Vec3) {
        val inv = q.conjugate()
        detector.onSample(nanos, inv.rotate(omegaWorld), inv.rotate(Vec3(0.0, 0.0, 9.81)))
        q = (Quat.fromRotationVector(omegaWorld * dt) * q).normalized()
        nanos += 5_000_000
    }
}

class CoreTest {
    private val horizontal = Quat.IDENTITY
    private val shots = mutableListOf<Shot>()
    private val swings = mutableListOf<Swing>()

    private fun play(config: SwingConfig = SwingConfig(), start: Quat = horizontal, block: SensorSimulator.() -> Unit) {
        val detector = SwingDetector(config, { shots += it }, { swings += it })
        SensorSimulator(detector, start).apply { rest(0.5); block(); rest(1.0) }
    }

    @Test fun forehandAndBackhandFollowTheHand() {
        play { swing(Vec3.Z, 20.0, 0.35); rest(0.8); swing(Vec3.Z * -1.0, 20.0, 0.35) }
        play(SwingConfig(leftHanded = true)) { swing(Vec3.Z, 20.0, 0.35) }
        assertEquals(listOf(ShotType.FOREHAND, ShotType.BACKHAND, ShotType.BACKHAND), shots.map { it.type })
    }

    @Test fun speedMatchesRotation() {
        play { swing(Vec3.Z, 20.0, 0.35) }
        assertEquals(20 * 0.95 * 3.6, shots.single().headKmh, 2.0)
        assertFalse(shots.single().saturated)
    }

    @Test fun saturationIsReported() {
        play(SwingConfig(gyroLimit = 18.0)) { swing(Vec3.Z, 20.0, 0.35) }
        assertTrue(shots.single().saturated)
    }

    @Test fun overheadHasHeadUpAtContact() {
        // Começa atrás e abaixo da vertical e passa pelo alto no pico.
        val start = Quat.fromRotationVector(Vec3.X * (PI / 2 + 20 * 0.35 / PI))
        play(start = start) { swing(Vec3.X * -1.0, 20.0, 0.35) }
        assertEquals(ShotType.OVERHEAD, shots.single().type)
    }

    @Test fun shortSwingIsVolley() {
        play { swing(Vec3.Z, 13.0, 0.18) }
        assertEquals(ShotType.VOLLEY, shots.single().type)
    }

    @Test fun spinFollowsVerticalMotion() {
        for (tilt in listOf(1.0, -1.0)) {
            val axis = Vec3(tilt, 0.0, 1.5).normalized()
            // Recuado pelo ângulo percorrido até o pico, para a raquete estar na horizontal no impacto.
            play(start = Quat.fromRotationVector(axis * (-20.0 * 0.3 / PI))) { swing(axis, 20.0, 0.3) }
        }
        assertEquals(listOf(Spin.TOPSPIN, Spin.SLICE), shots.map { it.spin })
    }

    @Test fun slowMovementIsIgnoredAndSensitivityMatters() {
        play { swing(Vec3.Z, 7.5, 0.5) }
        assertTrue(shots.isEmpty())
        play(SwingConfig(sensitivity = Sensitivity.HIGH)) { swing(Vec3.Z, 7.5, 0.5) }
        assertEquals(1, shots.size)
    }

    @Test fun replayContactIsAtPeak() {
        play { swing(Vec3.Z, 20.0, 0.35) }
        val s = swings.single()
        assertEquals(s.samples.maxOf { it.speedKmh }, s.samples[s.contactIndex].speedKmh, 0.01)
        assertTrue(s.contactIndex in 10 until s.samples.size - 5)
    }

    @Test fun filterConvergesToGravity() {
        val f = OrientationFilter()
        f.update(Vec3.ZERO, Vec3(0.0, 9.81, 0.0), 0.005)
        repeat(1000) { f.update(Vec3.ZERO, Vec3(9.81, 0.0, 0.0), 0.005) }
        assertTrue(f.orientation.rotate(Vec3.X).z > 0.99)
    }

    @Test fun drillCountsRestsAndFinishes() {
        val said = mutableListOf<String>()
        val r = DrillRunner(Drill.custom(ShotType.FOREHAND, 2, 2, 5)) { said += it }
        r.start()
        assertFalse(r.onShot(ShotType.BACKHAND))
        repeat(2) { assertTrue(r.onShot(ShotType.FOREHAND)) }
        assertTrue(r.resting)
        assertFalse(r.onShot(ShotType.FOREHAND))
        r.tick(5000)
        assertFalse(r.resting)
        repeat(2) { r.onShot(ShotType.FOREHAND) }
        assertTrue(r.finished)
        assertEquals(1, r.wrong)
        assertEquals("Treino concluído. Muito bem!", said.last())
    }

    @Test fun tennisScoreHandlesDeuce() {
        val s = Score(Sport.TENNIS)
        repeat(3) { s.point(true); s.point(false) }
        assertTrue(s.text().startsWith("40 – 40"))
        s.point(true); assertTrue(s.text().startsWith("V – 40"))
        s.point(false); assertTrue(s.text().startsWith("40 – 40"))
        s.point(false); s.point(false)
        assertEquals(1, s.theirGames)
        assertFalse(s.iServe)
    }

    @Test fun pickleballNeedsTwoPointLead() {
        val s = Score(Sport.PICKLEBALL)
        repeat(10) { s.point(true); s.point(false) }
        s.point(true); assertFalse(s.over)
        s.point(true); assertTrue(s.over && s.iWon)
    }

    private fun playMatch(sport: Sport, level: Level, seed: Int, timing: Double): Match {
        val m = Match(sport, level, false, Random(seed))
        var guard = 0
        while (m.phase != Match.Phase.OVER) {
            assertTrue("partida não termina", guard++ < 2_000_000)
            m.tick(0.016)
            val due = m.phase == Match.Phase.INCOMING && m.time >= m.path!!.duration + timing
            if (due || m.phase == Match.Phase.MY_SERVE) m.onShot(Shot(m.expected, Spin.FLAT, 60.0, 81.0, false))
            m.ball?.let { assertTrue(abs(it.y) < 16 && it.z >= 0) }
        }
        return m
    }

    @Test fun goodTimingWinsAndMissingLoses() {
        for (sport in Sport.entries) for (seed in 1..5) {
            assertTrue(playMatch(sport, Level.HARD, seed, 0.0).score.iWon)
            assertFalse(playMatch(sport, Level.MEDIUM, seed, 5.0).score.iWon)
        }
    }
}
