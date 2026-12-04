package de.akzepabel.armyknife.ui.text

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * Numbers are computed, stored and typed with a '.' decimal point everywhere in the app; only what
 * is shown swaps it for the reader's separator (',' in German). Grouping uses thin spaces, which
 * read correctly in both languages, so '.' in a formatted number is always the decimal point.
 */
fun localizeDecimal(text: String, separator: Char): String = if (separator == '.') text else text.replace('.', separator)

/** The decimal separator of the app's current language. */
fun decimalSeparator(locale: Locale): Char = DecimalFormatSymbols.getInstance(locale).decimalSeparator

@Composable
fun rememberDecimalSeparator(): Char {
    val locale = LocalConfiguration.current.locales[0]
    return remember(locale) { decimalSeparator(locale) }
}

/** [localizeDecimal] with the current language's separator. */
@Composable
fun localized(text: String): String = localizeDecimal(text, rememberDecimalSeparator())
