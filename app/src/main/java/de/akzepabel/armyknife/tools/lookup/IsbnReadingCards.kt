package de.akzepabel.armyknife.tools.lookup

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors

/** The complete ISBN result, with an optional field between its number and facts. */
@Composable
fun IsbnReadingCards(reading: IsbnReading, between: @Composable () -> Unit = {}) {
    val locale = LocalConfiguration.current.locales[0]
    val german = locale.language == "de"
    val palette = LookupSection.ISBN.palette
    val uri = LocalUriHandler.current
    val parts = buildList {
        if (!reading.fromTen) add(NumberPart(reading.isbn13.take(3), stringResource(R.string.isbn_part_book)))
        if (reading.group != null && reading.publisher != null) {
            add(NumberPart(reading.group.prefix.drop(3), stringResource(R.string.isbn_part_group)))
            add(NumberPart(reading.publisher, stringResource(R.string.isbn_part_publisher)))
            add(NumberPart(reading.title.orEmpty(), stringResource(R.string.isbn_part_title)))
        } else add(NumberPart(reading.isbn13.substring(3, 12), stringResource(R.string.isbn_part_rest)))
        add(NumberPart((if (reading.fromTen) reading.typedCheck else reading.isbn13.last()).toString(),
            stringResource(R.string.isbn_part_check), wrong = !reading.ok))
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        NumberCard(palette, "ISBN", null, parts,
            if (reading.ok) stringResource(R.string.isbn_check_ok)
            else stringResource(R.string.isbn_check_bad, reading.computedCheck.toString(), reading.typedCheck.toString()),
            if (reading.ok) NumberCheck.OK else NumberCheck.BAD, reading.hyphenated)
        between()
        FactsCard(buildList {
            reading.group?.let { add(stringResource(R.string.isbn_fact_group) to Isbns.groupName(it.agency, locale)) }
            reading.publisherName?.let { add(stringResource(R.string.isbn_part_publisher) to it.name(german)) }
            reading.isbn10?.let { add("ISBN-10" to it) }
            add("ISBN-13" to reading.hyphenated)
        })
        if (reading.ok) Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp))
                .border(BorderStroke(1.5.dp, appColors.muted.copy(alpha = 0.5f)), RoundedCornerShape(24.dp))
                .pressable(role = Role.Button, label = stringResource(R.string.isbn_library, reading.library.name)) {
                    runCatching { uri.openUri(reading.libraryUrl) }
                }.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            Text(stringResource(R.string.isbn_library, reading.library.name), style = AppType.button.copy(fontSize = 14.sp), color = appColors.text, textAlign = TextAlign.Center)
            Icon(AppIcons.Open, null, Modifier.size(16.dp), tint = appColors.text)
        }
    }
}
