package com.gymtrack.ultra.domain.progression

import com.gymtrack.ultra.domain.model.SessionSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class SparkBookTest {

    private val zone = ZoneOffset.UTC
    private val start = Instant.parse("2026-11-02T17:03:11.417Z")

    private fun session(id: Long, plusSeconds: Long) =
        SessionSummary(id, 1, "A", start.plusSeconds(plusSeconds), start.plusSeconds(plusSeconds + 3000), true, 100)

    private fun daily(n: Int) = List(n) { session(it + 1L, it * 86_400L + (it * 7919L) % 3600) }

    @Test
    fun `every workout gives something and the total adds up`() {
        val sessions = daily(40)
        val rewards = sessions.map { SparkBook.rewardFor(it.id, sessions, zone)!! }
        assertTrue(rewards.all { it.amount >= 2 })
        assertEquals(rewards.sumOf { it.amount }, SparkBook.state(sessions, zone).total)
        assertEquals(rewards.last().after, SparkBook.state(sessions, zone).total)
    }

    @Test
    fun `second workout on the same day has no chest`() {
        val sessions = listOf(session(1, 0), session(2, 3600))
        assertNull(SparkBook.rewardFor(2, sessions, zone))
        assertEquals(SparkBook.state(sessions.take(1), zone), SparkBook.state(sessions, zone))
    }

    @Test
    fun `chest odds are close to 50 30 15 5`() {
        val counts = daily(20_000).groupingBy { SparkBook.tierOf(it) }.eachCount()
        fun share(t: ChestTier) = (counts[t] ?: 0) / 20_000.0
        assertEquals(0.50, share(ChestTier.COMMON), 0.02)
        assertEquals(0.30, share(ChestTier.GOOD), 0.02)
        assertEquals(0.15, share(ChestTier.RARE), 0.02)
        assertEquals(0.05, share(ChestTier.JACKPOT), 0.01)
    }

    @Test
    fun `skins unlock exactly once when the threshold is crossed`() {
        assertEquals(listOf(IskraSkin.LIME), SparkReward(ChestTier.RARE, 4, 11).newSkins)
        assertEquals(emptyList<IskraSkin>(), SparkReward(ChestTier.COMMON, 5, 7).newSkins)
        assertEquals(listOf(IskraSkin.LIME, IskraSkin.ICE), SparkReward(ChestTier.JACKPOT, 0, 15).newSkins)
    }

    @Test
    fun `progress to the next skin`() {
        val s = SparkState(10)
        assertEquals(IskraSkin.ICE, s.next)
        assertEquals(5, s.missing)
        assertEquals(0.5f, s.fraction, 0.001f)
        assertNull(SparkState(500).next)
        assertEquals(1f, SparkState(500).fraction, 0.001f)
    }
}
