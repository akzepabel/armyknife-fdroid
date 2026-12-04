package de.akzepabel.armyknife.tools.decide

import androidx.annotation.StringRes
import de.akzepabel.armyknife.R
import kotlin.random.Random

enum class DecideMode(@param:StringRes val label: Int, @param:StringRes val action: Int) {
    Coin(R.string.decide_coin, R.string.decide_flip),
    Dice(R.string.decide_dice, R.string.decide_roll),
    Number(R.string.decide_number, R.string.decide_pick),
    List(R.string.decide_list, R.string.decide_draw),
    Fingers(R.string.decide_fingers, R.string.decide_fingers),
}

/** A list of options to draw from ("Who pays?": Anna, Ben, Chris). */
data class ChoiceList(val name: String, val items: kotlin.collections.List<String> = emptyList())

/** Coin, dice, random number and the finger chooser's settings, with a short history of results (newest first). */
data class DecideState(
    val mode: DecideMode = DecideMode.Coin,
    val heads: Boolean = true,
    /** Counts coin flips, so each flip spins the coin a little further (animation key). */
    val flips: Int = 0,
    val diceCount: Int = 2,
    /** Faces per die: 4, 6, 8, 10, 12 or 20. */
    val sides: Int = 6,
    val dice: List<Int> = listOf(4, 2),
    /** Indices of dice kept out of the next roll. */
    val held: Set<Int> = emptySet(),
    val min: Int = 1,
    val max: Int = 100,
    val number: Int? = null,
    /** Numbers: draw each only once (a raffle) until all have come up. */
    val noRepeat: Boolean = false,
    /** Numbers drawn so far while [noRepeat], in order. */
    val drawn: List<Int> = emptyList(),
    val lists: List<ChoiceList> = emptyList(),
    val listIndex: Int = 0,
    /** Lists: draw each option only once until all have come up. */
    val listNoRepeat: Boolean = true,
    val listDrawn: List<String> = emptyList(),
    val listResult: String? = null,
    /** The whole list shuffled, after Order. */
    val listOrder: List<String>? = null,
    val fingerMode: FingerMode = FingerMode.Pick,
    val fingerCount: Int = 1,
    val history: List<String> = emptyList(),
) {
    val diceTotal: Int get() = dice.sum()

    val currentList: ChoiceList? get() = lists.getOrNull(listIndex)

    /** What a list draw can still pick. */
    val listPool: List<String>
        get() = currentList?.items.orEmpty().let { items -> if (listNoRepeat) items.filter { it !in listDrawn } else items }

    /** How many numbers are still to come while [noRepeat]. */
    val numbersLeft: Int get() = (max - min + 1) - drawn.size

    /** Every number (or option) has come up: the next draw starts over. */
    val allDrawn: Boolean
        get() = when (mode) {
            DecideMode.Number -> noRepeat && numbersLeft <= 0
            DecideMode.List -> listNoRepeat && currentList?.items?.isNotEmpty() == true && listPool.isEmpty()
            else -> false
        }

    fun withMode(m: DecideMode) = if (m == mode) this else copy(mode = m, history = emptyList())

    fun withDiceCount(n: Int): DecideState {
        val count = n.coerceIn(1, MAX_DICE)
        return copy(diceCount = count, dice = (dice + List(MAX_DICE) { 1 }).take(count), held = held.filterTo(mutableSetOf()) { it < count })
    }

    /** Keeps a die out of the next rolls, or puts it back in. */
    fun toggleHold(index: Int) = if (index !in dice.indices) this else copy(held = if (index in held) held - index else held + index)

    fun releaseAll() = copy(held = emptySet())

    /** The finger chooser's mode, keeping the count within what that mode allows. */
    fun withFingers(mode: FingerMode, count: Int = fingerCount) = copy(fingerMode = mode, fingerCount = count.coerceIn(mode.counts))

    fun withRange(newMin: Int, newMax: Int): DecideState {
        val lo = newMin.coerceIn(0, MAX_NUMBER - 1)
        val hi = newMax.coerceIn(lo + 1, MAX_NUMBER)
        // A new range is a new draw.
        return if (lo == min && hi == max) this else copy(min = lo, max = hi, drawn = emptyList())
    }

    fun withSides(n: Int) = if (n !in SIDES) this else copy(sides = n, dice = dice.map { it.coerceAtMost(n) }, held = emptySet())

    fun withNoRepeat(on: Boolean) = copy(noRepeat = on, drawn = emptyList())

    fun withListNoRepeat(on: Boolean) = copy(listNoRepeat = on, listDrawn = emptyList())

    /** Forgets what was drawn, so every number or option can come up again. */
    fun startOver() = copy(drawn = emptyList(), listDrawn = emptyList(), listResult = null, listOrder = null)

    fun selectList(i: Int) = if (i !in lists.indices) this else copy(listIndex = i, listDrawn = emptyList(), listResult = null, listOrder = null)

    fun addList(name: String) = name.trim().takeIf { it.isNotEmpty() }?.let { n ->
        copy(lists = lists + ChoiceList(n.take(MAX_NAME)), listIndex = lists.size, listDrawn = emptyList(), listResult = null, listOrder = null)
    } ?: this

    fun renameList(i: Int, name: String) = name.trim().takeIf { it.isNotEmpty() && i in lists.indices }?.let { n ->
        copy(lists = lists.mapIndexed { j, l -> if (j == i) l.copy(name = n.take(MAX_NAME)) else l })
    } ?: this

    fun deleteList(i: Int): DecideState {
        if (i !in lists.indices) return this
        val left = lists.filterIndexed { j, _ -> j != i }
        return copy(lists = left, listIndex = listIndex.let { if (it >= i) (it - 1).coerceAtLeast(0) else it }, listDrawn = emptyList(), listResult = null, listOrder = null)
    }

    /** Adds an option to the current list, or to a new one named [newListName] when there is none. */
    fun addItem(text: String, newListName: String): DecideState {
        val item = text.trim().take(MAX_NAME).takeIf { it.isNotEmpty() } ?: return this
        val base = if (currentList == null) addList(newListName) else this
        val list = base.currentList ?: return this
        if (item in list.items || list.items.size >= MAX_ITEMS) return base
        return base.copy(lists = base.lists.mapIndexed { j, l -> if (j == base.listIndex) l.copy(items = l.items + item) else l }, listOrder = null)
    }

    fun removeItem(item: String) = copy(
        lists = lists.mapIndexed { j, l -> if (j == listIndex) l.copy(items = l.items - item) else l },
        listDrawn = listDrawn - item,
        listResult = listResult.takeIf { it != item },
        listOrder = null,
    )

    /** The current list in a random order (who goes first, second…). */
    fun shuffle(random: Random = Random.Default): DecideState {
        val items = currentList?.items.orEmpty()
        if (items.isEmpty()) return this
        val order = items.shuffled(random)
        return copy(listOrder = order, listResult = null).record(order.joinToString(" → "))
    }

    /** Runs the current mode once. */
    fun go(random: Random = Random.Default): DecideState = when (mode) {
        DecideMode.Coin -> {
            val h = random.nextBoolean()
            copy(heads = h, flips = flips + 1).record(if (h) HEADS else TAILS)
        }
        DecideMode.Dice -> {
            val d = kotlin.collections.List(diceCount) { i -> if (i in held) dice[i] else random.nextInt(1, sides + 1) }
            copy(dice = d).record(
                when {
                    d.size == 1 -> "${d[0]}"
                    d.size <= 4 -> d.joinToString("+") + " = ${d.sum()}"
                    else -> "${d.size}$MANY_DICE${d.sum()}"
                },
            )
        }
        DecideMode.Number -> when {
            !noRepeat -> random.nextInt(min, max + 1).let { n -> copy(number = n).record("$n") }
            numbersLeft <= 0 -> copy(drawn = emptyList(), number = null)
            else -> {
                // The r-th number not drawn yet: step over the drawn ones below it.
                var n = min + random.nextInt(numbersLeft)
                for (d in drawn.sorted()) if (d <= n) n++
                copy(number = n, drawn = drawn + n).record("$n")
            }
        }
        DecideMode.List -> {
            val pool = listPool
            when {
                currentList?.items.isNullOrEmpty() -> this
                pool.isEmpty() -> startOver()
                else -> pool.random(random).let { pick -> copy(listResult = pick, listOrder = null, listDrawn = if (listNoRepeat) listDrawn + pick else listDrawn).record(pick) }
            }
        }
        // The finger chooser runs on its own screen, from touches.
        DecideMode.Fingers -> this
    }

    private fun record(result: String) = copy(history = (listOf(result) + history).take(HISTORY))

    companion object {
        const val MAX_DICE = 10
        val SIDES = listOf(4, 6, 8, 10, 12, 20)
        const val MAX_ITEMS = 50
        const val MAX_NAME = 40
        const val MAX_NUMBER = 1_000_000
        const val HISTORY = 6

        /**
         * History entries are digits and symbols, read the same in every language, apart from these
         * markers, which the screen puts into words: a coin's side, and "<n> dice = <sum>".
         */
        const val HEADS = "heads"
        const val TAILS = "tails"
        const val MANY_DICE = " dice = "

        /** Pip positions (0–8 on a 3×3 grid) for each die face. */
        val PIPS = mapOf(
            1 to listOf(4), 2 to listOf(0, 8), 3 to listOf(0, 4, 8),
            4 to listOf(0, 2, 6, 8), 5 to listOf(0, 2, 4, 6, 8), 6 to listOf(0, 2, 3, 5, 6, 8),
        )
    }
}
