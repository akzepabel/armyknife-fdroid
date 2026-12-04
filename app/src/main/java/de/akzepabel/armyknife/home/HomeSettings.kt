package de.akzepabel.armyknife.home

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import de.akzepabel.armyknife.tools.lookup.LookupSection
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.homeStore by preferencesDataStore(name = "home")

enum class HomeOrder { MANUAL, RECENT }

/** The user's tool order, hidden tools, locally recorded use, and the order of the sections inside tools that have several. */
data class HomeLayout(
    val order: List<Tool>, val hidden: Set<Tool>,
    val mode: HomeOrder = HomeOrder.MANUAL,
    val used: Map<Tool, Long> = emptyMap(),
    val sections: List<LookupSection> = LookupSection.entries,
) {
    /** [tool]'s sections in the user's order (Unterwegs: Kennzeichen, Länder, …). */
    fun sectionsOf(tool: Tool): List<LookupSection> = sections.filter { it.tool == tool }

    fun visible(supported: (Tool) -> Boolean): List<Tool> {
        val shown = order.filter { it !in hidden && supported(it) }
        return if (mode == HomeOrder.RECENT) shown.sortedByDescending { used[it] ?: 0L } else shown
    }

    companion object {
        val Default = HomeLayout(Tool.entries.toList(), emptySet())

        /** Stored ids in stored order, then any tool added since (so new tools always appear). Old Look up becomes its tools, in its place. */
        fun fromStored(order: String?, hidden: Set<String>?, mode: String? = null, used: Map<Tool, Long> = emptyMap(), sections: String? = null): HomeLayout {
            val storedSections = sections.orEmpty().split(',').mapNotNull { id -> LookupSection.entries.firstOrNull { it.id == id } }.distinct()
            val stored = order.orEmpty().split(',').flatMap { id ->
                if (id == Tool.OLD_LOOKUP_ID) Tool.FromLookup else listOfNotNull(Tool.fromId(id))
            }.distinct()
            return HomeLayout(
                order = stored + Tool.entries.filter { it !in stored },
                hidden = hidden.orEmpty().flatMap { id ->
                    if (id == Tool.OLD_LOOKUP_ID) Tool.FromLookup else listOfNotNull(Tool.fromId(id))
                }.toSet(),
                mode = HomeOrder.entries.firstOrNull { it.name == mode } ?: HomeOrder.MANUAL,
                used = used,
                sections = storedSections + LookupSection.entries.filter { it !in storedSections },
            )
        }
    }
}

class HomeSettings(private val context: Context) {
    private val orderKey = stringPreferencesKey("order")
    private val hiddenKey = stringSetPreferencesKey("hidden")
    private val modeKey = stringPreferencesKey("mode")
    private val sectionsKey = stringPreferencesKey("sections")
    private val usedKeys = Tool.entries.associateWith { longPreferencesKey("used_${it.id}") }

    val layout: Flow<HomeLayout> = context.homeStore.data.map {
        HomeLayout.fromStored(it[orderKey], it[hiddenKey], it[modeKey],
            usedKeys.mapNotNull { (tool, key) -> it[key]?.let { time -> tool to time } }.toMap(), it[sectionsKey])
    }

    suspend fun save(layout: HomeLayout) {
        context.homeStore.edit {
            it[orderKey] = layout.order.joinToString(",") { t -> t.id }
            it[hiddenKey] = layout.hidden.map { t -> t.id }.toSet()
            it[sectionsKey] = layout.sections.joinToString(",") { s -> s.id }
        }
    }

    suspend fun setMode(mode: HomeOrder) {
        context.homeStore.edit { it[modeKey] = mode.name }
    }

    suspend fun record(tool: Tool) {
        context.homeStore.edit { it[usedKeys.getValue(tool)] = System.currentTimeMillis() }
    }
}
