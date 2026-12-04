package de.akzepabel.armyknife.tools.lookup

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.components.holdToCopy
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors
import java.util.Locale

/**
 * Schifffahrt's "Kennungen": type an MMSI, IMO number, ENI or call sign (or a country) and see what kind
 * it is and which country it points to; an IMO number's check digit is checked, also inside an ENI.
 */
@Composable
internal fun ColumnScope.ShipIdsPane(query: String, onQuery: (String) -> Unit) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val ids = remember { ShipIds.get(context) }
    val found = remember(query, locale) { ids.read(query, locale) }
    LookupSearchField(query, onQuery, stringResource(R.string.ship_ids_hint), Modifier.padding(top = 16.dp), caps = KeyboardCapitalization.Characters)
    LazyColumn(
        Modifier.weight(1f), contentPadding = PaddingValues(top = 12.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(found) { ShipIdCard(it, locale) }
        if (found.isEmpty() && query.isNotBlank()) item {
            Text(stringResource(R.string.lookup_nothing, query.trim()), style = AppType.label, color = appColors.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
        }
        item { Text(stringResource(R.string.ship_ids_sources), style = AppType.small, color = appColors.muted) }
    }
}

@Composable
private fun ShipIdCard(id: ShipId, locale: Locale) {
    val dark = appColors.isDark
    fun countries(cs: List<ShipCountry>) = cs.map { it.name(locale) }.distinct().joinToString(", ")
    val countryWord = stringResource(R.string.ship_country)
    val (code, kind, rows) = when (id) {
        is ShipId.Mmsi -> Triple(
            id.number, stringResource(R.string.ship_mmsi) + " · " + stringResource(mmsiKind(id.kind)),
            listOfNotNull(
                id.mid?.let { "MID" to it },
                id.countries.takeIf { it.isNotEmpty() }?.let { countryWord to countries(it) },
            ),
        )
        is ShipId.Imo -> Triple(
            "IMO " + id.number, stringResource(R.string.ship_imo),
            listOf(stringResource(R.string.ship_check_digit) to if (id.valid) stringResource(R.string.ship_check_ok) else stringResource(R.string.ship_check_wrong, id.check)),
        )
        is ShipId.Eni -> Triple(
            id.number, stringResource(R.string.ship_eni),
            listOfNotNull(
                id.countries.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.ship_eni_issued) to countries(it) },
                (if (id.kind == EniKind.RHINE) stringResource(R.string.ship_eni_rhine) else null)?.let { stringResource(R.string.ship_origin) to it },
                id.imo?.let { stringResource(R.string.ship_origin) to "IMO " + it.number + " · " + if (it.valid) stringResource(R.string.ship_check_ok) else stringResource(R.string.ship_check_wrong, it.check) },
            ),
        )
        is ShipId.Call -> Triple(
            id.call, stringResource(R.string.ship_call),
            listOf(stringResource(R.string.ship_series) to id.series.label, countryWord to id.series.country.name(locale)),
        )
        is ShipId.Mid -> Triple(id.mid, "MID", listOf(countryWord to countries(id.countries)))
        is ShipId.Country -> Triple(
            id.country.iso.ifEmpty { "–" }, id.country.name(locale),
            listOfNotNull(
                id.mids.takeIf { it.isNotEmpty() }?.let { "MID" to it.joinToString(", ") },
                id.calls.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.ship_call) to it.joinToString(", ") { c -> c.label } },
                id.enis.takeIf { it.isNotEmpty() }?.let { "ENI" to it.joinToString(", ") },
            ),
        )
    }
    val copy = (listOf("$code · $kind") + rows.map { "${it.first}: ${it.second}" }).joinToString("\n")
    Column(
        Modifier.holdToCopy { copy }.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(LookupPalette.tint(dark)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(code, style = AppType.title.copy(fontSize = 24.sp, letterSpacing = 1.sp), color = LookupPalette.ink(dark))
            Text(kind, style = AppType.label.copy(hyphens = Hyphens.Auto), color = appColors.text)
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            rows.forEach { (label, value) ->
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(label, style = AppType.label, color = LookupPalette.ink(dark), modifier = Modifier.width(96.dp))
                    Text(value, style = AppType.label, color = appColors.text, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

private fun mmsiKind(k: MmsiKind): Int = when (k) {
    MmsiKind.SHIP -> R.string.ship_mmsi_ship
    MmsiKind.GROUP -> R.string.ship_mmsi_group
    MmsiKind.COAST -> R.string.ship_mmsi_coast
    MmsiKind.SAR_AIRCRAFT -> R.string.ship_mmsi_sar
    MmsiKind.HANDHELD -> R.string.ship_mmsi_handheld
    MmsiKind.SART -> R.string.ship_mmsi_sart
    MmsiKind.MOB -> R.string.ship_mmsi_mob
    MmsiKind.EPIRB -> R.string.ship_mmsi_epirb
    MmsiKind.CRAFT -> R.string.ship_mmsi_craft
    MmsiKind.ATON -> R.string.ship_mmsi_aton
}
