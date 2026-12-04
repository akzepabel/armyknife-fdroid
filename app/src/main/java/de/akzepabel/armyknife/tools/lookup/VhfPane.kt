package de.akzepabel.armyknife.tools.lookup

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.components.FitText
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors

/**
 * Schifffahrt's VHF channels (Bundesnetzagentur, VVSB): every voice channel in the table's order, with the ship's
 * transmit and receive frequency and the conditions of use at sea and inland; found by channel or frequency.
 */
@Composable
internal fun ColumnScope.VhfPane(query: String, onQuery: (String) -> Unit) {
    val context = LocalContext.current
    val channels = remember { VhfChannels.get(context) }
    val found = remember(query) { channels.search(query) }
    LookupSearchField(query, onQuery, stringResource(R.string.vhf_hint), Modifier.padding(top = 16.dp), caps = KeyboardCapitalization.None)
    LazyColumn(
        Modifier.weight(1f), contentPadding = PaddingValues(top = 12.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(found, key = { it.channel }) { c ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(appColors.surface2).padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FitText(c.channel, style = AppType.title, color = LookupPalette.ink(appColors.isDark), modifier = Modifier.widthIn(min = 56.dp, max = 64.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        if (c.simplex) stringResource(R.string.vhf_simplex, c.transmit) else stringResource(R.string.vhf_duplex, c.transmit, c.receive),
                        style = AppType.button, color = appColors.text,
                    )
                    if (c.sea == c.inland) Text(stringResource(R.string.vhf_both, c.sea), style = AppType.small, color = appColors.text)
                    else {
                        Text(stringResource(R.string.vhf_sea, c.sea), style = AppType.small, color = appColors.text)
                        Text(stringResource(R.string.vhf_inland, c.inland), style = AppType.small, color = appColors.text)
                    }
                }
            }
        }
        if (found.isEmpty()) item {
            Text(stringResource(R.string.lookup_nothing, query.trim()), style = AppType.label, color = appColors.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
        }
        item { Text(stringResource(R.string.vhf_sources), style = AppType.small, color = appColors.muted) }
    }
}
