package br.com.acordazumbi.core

import br.com.swinglivre.core.Vec3
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class BladeTest {
    private val strikes = mutableListOf<Strike>()
    private val tracker = BladeTracker { strikes += it }

    @Test fun eachCutIsRecognizedWhateverTheHeadingAndGrip() {
        for (heading in listOf(0.0, 2.0, -2.9)) for (roll in listOf(0.0, 1.5, 3.0)) for (flip in listOf(false, true)) for (cut in Cut.entries) {
            strikes.clear()
            val t = BladeTracker { strikes += it }
            val m = Motion(heading, roll, t::onSample)
            m.hold(0.5)
            t.recenter()
            m.hold(0.1)
            m.cut(cut, flip)
            assertEquals("$cut rumo $heading giro $roll", listOf(cut), strikes.map { it.cut })
            assertTrue(strikes.single().matches(cut))
        }
    }

    @Test fun backAndForthCountsAsTwo() {
        val m = Motion(sample = tracker::onSample)
        m.hold(0.3)
        m.to(0.8, 0.1, 0.6)
        strikes.clear()
        m.to(-0.8, 0.1, 0.2)
        m.to(0.8, 0.1, 0.2)
        assertEquals(listOf(Cut.HORIZONTAL, Cut.HORIZONTAL), strikes.map { it.cut })
        assertTrue(strikes[0].toX < strikes[0].fromX && strikes[1].toX > strikes[1].fromX)
    }

    @Test fun slowMovesAndTwistingTheGripAreNotStrikes() {
        val m = Motion(sample = tracker::onSample)
        m.hold(0.3)
        m.to(0.8, 0.8, 1.0)
        m.to(-0.8, 0.0, 1.0)
        var n = 5_000_000_000L
        val twist = BladeTracker { strikes += it }
        repeat(200) { n += 5_000_000; twist.onSample(n, Vec3(0.0, 12.0, 0.0), Vec3(0.0, 0.0, 9.81)) }
        assertTrue(strikes.isEmpty())
    }

    @Test fun recenterMakesTheBladePointForwardAndGuardNeedsStillness() {
        val m = Motion(heading = 1.2, sample = tracker::onSample)
        m.hold(0.2)
        m.to(0.6, 0.1, 0.8)
        assertEquals(0.56, tracker.pose.dir.x, 0.1)
        tracker.recenter()
        m.hold(0.05)
        assertEquals(0.0, tracker.pose.dir.x, 0.02)
        m.hold(1.0)
        assertTrue(tracker.pose.pointing)
        m.to(0.6, 1.3, 0.8)
        assertFalse(BladePose(tracker.pose.dir, 5.0, 0.0).guarding)
        m.hold(0.6)
        assertTrue(tracker.pose.guarding && tracker.pose.raised)
    }
}
