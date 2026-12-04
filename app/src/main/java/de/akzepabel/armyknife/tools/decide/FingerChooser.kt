package de.akzepabel.armyknife.tools.decide

import androidx.annotation.StringRes
import de.akzepabel.armyknife.R
import kotlin.random.Random

/** What the finger chooser does once everyone's finger is down. */
enum class FingerMode(@param:StringRes val label: Int, val counts: IntRange) {
    /** Picks this many fingers (who starts, who washes up). */
    Pick(R.string.fingers_pick, 1..3),

    /** Splits everyone into this many teams. */
    Teams(R.string.fingers_teams, 2..4),

    /** Numbers everyone in a random order. */
    Order(R.string.fingers_order, 1..1);

    /** How many fingers have to be down before it starts counting. */
    fun minFingers(count: Int): Int = when (this) {
        Pick -> count + 1
        Teams -> count
        Order -> 2
    }
}

/** The outcome for each finger, by pointer id. */
sealed interface FingerResult {
    data class Picked(val winners: Set<Long>) : FingerResult

    /** Team index (0-based) per finger. */
    data class Teams(val teamOf: Map<Long, Int>) : FingerResult

    /** Place (1-based) per finger. */
    data class Order(val placeOf: Map<Long, Int>) : FingerResult
}

object FingerChooser {
    /**
     * Chooses among [fingers] (pointer ids). Teams are dealt from a shuffle, so their sizes differ
     * by at most one; a pick always leaves at least one finger out.
     */
    fun choose(fingers: List<Long>, mode: FingerMode, count: Int, random: Random = Random.Default): FingerResult {
        val shuffled = fingers.shuffled(random)
        return when (mode) {
            FingerMode.Pick -> FingerResult.Picked(shuffled.take(count.coerceIn(1, (fingers.size - 1).coerceAtLeast(1))).toSet())
            FingerMode.Teams -> {
                val teams = count.coerceIn(1, fingers.size.coerceAtLeast(1))
                FingerResult.Teams(shuffled.withIndex().associate { (i, id) -> id to i % teams })
            }
            FingerMode.Order -> FingerResult.Order(shuffled.withIndex().associate { (i, id) -> id to i + 1 })
        }
    }
}
