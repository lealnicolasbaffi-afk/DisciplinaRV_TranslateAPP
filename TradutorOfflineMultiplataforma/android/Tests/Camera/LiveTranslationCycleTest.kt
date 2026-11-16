package br.edu.tradutoroffline.features.camera

import org.junit.Assert.*
import org.junit.Test

class LiveTranslationCycleTest {
    @Test fun firstSnapshotIsImmediateAndNextIsTwelveSecondsLater() {
        val cycle = LiveTranslationCycle()
        assertTrue(cycle.claim(100))
        assertFalse(cycle.claim(12_099))
        assertEquals(1L, cycle.remaining(12_099))
        assertTrue(cycle.claim(12_100))
    }
    @Test fun resettingOrFinishingLateNeverRequiresOcrConsensus() {
        val cycle = LiveTranslationCycle()
        assertTrue(cycle.claim(100))
        assertTrue(cycle.claim(30_000))
        assertEquals(12_000L, cycle.remaining(30_000))
        cycle.reset()
        assertTrue(cycle.claim(30_001))
    }
}
