package de.akzepabel.armyknife.tools.money

import de.akzepabel.armyknife.tools.converter.convert
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class CurrencyTest {
    private val ecb = """
        <?xml version="1.0" encoding="UTF-8"?>
        <gesmes:Envelope xmlns:gesmes="http://www.gesmes.org/xml/2002-08-01" xmlns="http://www.ecb.int/vocabulary/2002-08-01/eurofxref">
            <gesmes:subject>Reference rates</gesmes:subject>
            <Cube>
                <Cube time='2026-10-09'>
                    <Cube currency='USD' rate='1.0823'/>
                    <Cube currency='JPY' rate='171.25'/>
                    <Cube currency='GBP' rate='0.84105'/>
                    <Cube currency='CHF' rate='0.9421'/>
                </Cube>
            </Cube>
        </gesmes:Envelope>
    """.trimIndent()

    private val rates = Rates.parseEcb(ecb)!!
    private val cat = Currencies.category(rates)
    private fun u(code: String) = cat.unit(code)!!

    @Test fun parsesTheEcbFile() {
        assertEquals(LocalDate.of(2026, 10, 9), rates.date)
        assertEquals(1.0823, rates.perEuro.getValue("USD"), 0.0)
        assertEquals(4, rates.perEuro.size)
        assertNull(Rates.parseEcb("<html>Service unavailable</html>"))
    }

    @Test fun survivesBeingStored() = assertEquals(rates, Rates.decode(rates.encode()))

    @Test fun convertsThroughTheEuro() {
        assertEquals(108.23, convert(100.0, u("EUR"), u("USD")), 1e-9)
        assertEquals(0.84105 / 1.0823 * 50, convert(50.0, u("USD"), u("GBP")), 1e-9)
    }

    @Test fun commonCurrenciesFirst() = assertEquals(listOf("EUR", "USD", "GBP", "CHF", "JPY"), cat.units.map { it.id })
}
