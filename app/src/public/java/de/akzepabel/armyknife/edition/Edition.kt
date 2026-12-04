package de.akzepabel.armyknife.edition

import androidx.compose.runtime.Composable
import de.akzepabel.armyknife.home.LicenceComponent
import de.akzepabel.armyknife.tools.lookup.EmergencyScreen

/** What the Notfall tool opens, and what the licences screen adds to the shared list. */
object Edition {
    /** The Notfall tool: the emergency call page. */
    @Composable
    fun EmergencyTool(onBack: () -> Unit) = EmergencyScreen(onBack)

    /** Licences of further components, after the shared ones. */
    val licences = emptyList<LicenceComponent>()

    /** Sources without a licence file, as (title, lines) cards at the end of the licences screen. */
    val sourceCards = emptyList<Pair<Int, List<Int>>>()
}
