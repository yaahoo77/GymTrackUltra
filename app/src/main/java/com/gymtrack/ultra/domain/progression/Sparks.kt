package com.gymtrack.ultra.domain.progression

import com.gymtrack.ultra.core.time.WeekMath
import com.gymtrack.ultra.domain.model.SessionSummary
import java.time.ZoneId

/** Wygląd Iskry odblokowywany za iskierki. [sparks] = ile iskierek łącznie trzeba uzbierać. */
enum class IskraSkin(val label: String, val sparks: Int) {
    CLASSIC("Klasyczna", 0),
    LIME("Limonkowa", 5),
    ICE("Lodowa", 15),
    PINK("Malinowa", 30),
    COPPER("Miedziana", 50),
    SEA("Morska", 75),
    VIOLET("Fioletowa", 105),
    SILVER("Srebrna", 140),
    GOLD("Złota", 185),
    COSMIC("Kosmiczna", 240),
    ;

    companion object {
        fun byName(name: String?): IskraSkin = entries.firstOrNull { it.name == name } ?: CLASSIC
    }
}

enum class ChestTier(val label: String, val sparks: Int) {
    COMMON("Zwykła skrzynka", 2),
    GOOD("Dobra skrzynka", 4),
    RARE("Rzadka skrzynka", 7),
    JACKPOT("Złota skrzynka", 15),
}

data class SparkReward(val tier: ChestTier, val before: Int, val after: Int) {
    val amount: Int get() = after - before
    val newSkins: List<IskraSkin> get() = IskraSkin.entries.filter { it.sparks in (before + 1)..after }
}

data class SparkState(val total: Int) {
    val unlocked: List<IskraSkin> get() = IskraSkin.entries.filter { it.sparks <= total }
    val next: IskraSkin? get() = IskraSkin.entries.firstOrNull { it.sparks > total }
    val missing: Int get() = next?.let { it.sparks - total } ?: 0
    val fraction: Float
        get() {
            val target = next ?: return 1f
            val from = unlocked.last().sparks
            return (total - from).toFloat() / (target.sparks - from)
        }

    fun isUnlocked(skin: IskraSkin): Boolean = skin.sparks <= total
}

/**
 * Skrzynka po treningu: losowa zawartość, ale zawsze jakaś. Liczona wprost z historii (bez nowej tabeli),
 * więc wcześniejsze treningi też się liczą, a ponowne otwarcie podsumowania pokazuje to samo.
 *
 * Granice, celowo: jedna skrzynka na dzień, tylko za ukończony trening. Nic nie przepada i nic nie da się
 * zdobyć samym wchodzeniem do aplikacji.
 */
object SparkBook {

    fun state(sessions: List<SessionSummary>, zone: ZoneId): SparkState =
        SparkState(rewarded(sessions, zone).sumOf { tierOf(it).sparks })

    /** Skrzynka za tę sesję; null, gdy tego dnia była już wcześniejsza. */
    fun rewardFor(sessionId: Long, sessions: List<SessionSummary>, zone: ZoneId): SparkReward? {
        val rewarded = rewarded(sessions, zone)
        val index = rewarded.indexOfFirst { it.id == sessionId }
        if (index < 0) return null
        val before = rewarded.take(index).sumOf { tierOf(it).sparks }
        val tier = tierOf(rewarded[index])
        return SparkReward(tier, before, before + tier.sparks)
    }

    /** 50% / 30% / 15% / 5%. */
    fun tierOf(session: SessionSummary): ChestTier = when (Math.floorMod(mix(session.startedAt.toEpochMilli()), 100L)) {
        in 0L..49L -> ChestTier.COMMON
        in 50L..79L -> ChestTier.GOOD
        in 80L..94L -> ChestTier.RARE
        else -> ChestTier.JACKPOT
    }

    private fun rewarded(sessions: List<SessionSummary>, zone: ZoneId): List<SessionSummary> =
        sessions.sortedBy { it.startedAt }.distinctBy { WeekMath.localDate(it.startedAt, zone) }

    /** SplitMix64: rozrzuca kolejne znaczniki czasu równomiernie. */
    private fun mix(seed: Long): Long {
        var z = seed + -0x61c8864680b583ebL
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
        return z xor (z ushr 31)
    }
}
