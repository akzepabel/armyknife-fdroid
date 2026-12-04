package de.akzepabel.armyknife.tools.codes

import com.google.zxing.BarcodeFormat
import org.junit.Assert.*
import org.junit.Test
import java.util.Locale

class CodesDataTest {
    @Test fun wifiRoundTrip() {
        val code = WifiCode("Cafe; guest", "p:a\\ss,word", "WPA")
        assertEquals(code, parseWifi(buildWifi(code)))
        assertEquals(WifiCode("slash\\", "", "nopass"), parseWifi(buildWifi(WifiCode("slash\\", "", "nopass"))))
    }
    @Test fun contactRoundTrips() {
        val code = ContactCode("Ada Lovelace", "+49 123", "ada@example.org")
        assertEquals(code, parseVCard(buildVCard(code)))
        assertEquals(code, parseMecard(buildMecard(code)))
    }
    @Test fun geoRoundTrip() {
        val code = GeoCode(52.52, 13.405)
        assertEquals(code, parseGeo(buildGeo(code)))
        assertNull(parseGeo("geo:91,0"))
    }
    @Test fun geoAcceptsAltitudeAndParameters() {
        assertEquals(GeoCode(47.4211, 10.9863), parseGeo("geo:47.4211,10.9863,2962"))
        assertEquals(GeoCode(48.2, 16.37), parseGeo("GEO:48.2,16.37;u=35;crs=wgs84"))
        assertEquals(GeoCode(1.0, 2.0), parseGeo("geo:1,2?z=12"))
        assertNull(parseGeo("geo:1,2,x"))
        assertNull(parseGeo("geo:1,2,3,4"))
    }
    @Test fun mecardNameIsFamilyCommaGiven() {
        assertEquals("Max Mustermann", parseMecard("MECARD:N:Mustermann,Max;TEL:+4930123456;EMAIL:max@example.org;;")?.name)
        assertEquals("Mustermann", parseMecard("MECARD:N:Mustermann,;;")?.name)
        assertEquals("Ada Lovelace", parseMecard("MECARD:N:Ada Lovelace;;")?.name)
    }
    @Test fun wifiHiddenFlag() {
        assertEquals(WifiCode("Gast", "", "nopass", true), parseWifi("WIFI:T:nopass;S:Gast;H:true;;"))
        assertFalse(parseWifi("WIFI:T:WPA;S:Testnetz;P:geheim123;;")!!.hidden)
    }
    @Test fun emailCodes() {
        assertEquals(EmailCode("info@example.org", "Test", ""), parseEmail("mailto:info@example.org?subject=Test"))
        assertEquals(EmailCode("a@b.de", "Grüße & mehr", "Zeile 1\nZeile 2"),
            parseEmail("MAILTO:a@b.de?Subject=Gr%C3%BC%C3%9Fe%20%26%20mehr&body=Zeile%201%0AZeile%202"))
        assertEquals(EmailCode("x+y@b.de", "Hi", "Text"), parseEmail("MATMSG:TO:x+y@b.de;SUB:Hi;BODY:Text;;"))
        assertNull(parseEmail("mailto:"))
        assertNull(parseEmail("mailto:no address"))
        assertEquals("mailto:x%2By@b.de?subject=Gr%C3%BC%C3%9Fe%20%26%20mehr", emailUri(EmailCode("x+y@b.de", "Grüße & mehr", "")))
        val labels = CodeHistoryLabels("Link", "WiFi", "Contact", "Location", "Phone", "ISBN", "GS1", "PZN", "Medicine", "Email")
        assertEquals("Email · info@example.org", historyRowTitle(CodeScan(BarcodeFormat.QR_CODE, "mailto:info@example.org"), labels))
    }
    @Test fun gs1DataMatrixLabelledD1() {
        val scan = CodeScan(BarcodeFormat.DATA_MATRIX, "01040063813339311727123110ABC123\u001d21XYZ987", "]d1")
        assertEquals(listOf("01", "17", "10", "21"), parseGs1(scan)?.map { it.ai })
        assertNull(parseGs1(CodeScan(BarcodeFormat.DATA_MATRIX, "Army Knife Data Matrix", "]d1")))
        assertNull(parseGs1(CodeScan(BarcodeFormat.DATA_MATRIX, "0123456789ABCDEF0123456789ABCDEF", "]d1")))
        assertNull(parseGs1(CodeScan(BarcodeFormat.QR_CODE, "0104006381333931", "]Q1")))
    }
    @Test fun scanConfirmationNeedsRepeatsFor1d() {
        val qr = CodeScan(BarcodeFormat.QR_CODE, "hi")
        val ean13 = CodeScan(BarcodeFormat.EAN_13, "4006381333931")
        val upce = CodeScan(BarcodeFormat.UPC_E, "01234565")
        ScanConfirmation().run { assertEquals(qr, offer(qr, 0)) }
        ScanConfirmation().run {
            assertNull(offer(ean13, 0)); assertEquals(ean13, offer(ean13, 100))
            assertNull(offer(ean13, 200)) // count restarts after a delivery
        }
        ScanConfirmation().run {
            assertNull(offer(upce, 0)); assertNull(offer(upce, 50)); assertEquals(upce, offer(upce, 100))
        }
        ScanConfirmation().run {
            assertNull(offer(upce, 0)); assertNull(offer(ean13, 50)); assertNull(offer(upce, 100)); assertNull(offer(upce, 150))
            assertEquals(upce, offer(upce, 200))
        }
        ScanConfirmation().run { assertNull(offer(ean13, 0)); assertNull(offer(ean13, 5000)) }
        ScanConfirmation().run { assertNull(offer(ean13, 0)); assertNull(offer(null, 10)); assertEquals(ean13, offer(ean13, 20)) }
    }
    @Test fun historyKeepsTwentyAndMovesRepeatToFront() {
        val old = (1..20).map { CodeScan(BarcodeFormat.QR_CODE, "$it") }
        val updated = pushHistory(old, old.last())
        assertEquals(20, updated.size)
        assertEquals(old.last(), updated.first())
        assertEquals(1, updated.count { it == old.last() })
        assertEquals(20, pushHistory(old, CodeScan(BarcodeFormat.QR_CODE, "21")).size)
        assertEquals(99L, pushHistory(old, old.last().copy(at = 99)).first().at)
    }
    @Test fun historyTimestampsAreOptional() {
        val old = """[{"format":"QR_CODE","payload":"old"}]"""
        assertNull(historyFromJson(old).single().at)
        val scans = listOf(CodeScan(BarcodeFormat.QR_CODE, "new", "]Q3", 1_234_567L))
        assertEquals(scans, historyFromJson(historyToJson(scans)))
        assertFalse(historyToJson(historyFromJson(old)).contains("\"at\""))
    }
    @Test fun historyTitlesUseKeyContent() {
        val labels = CodeHistoryLabels("Link", "WiFi", "Contact", "Location", "Phone", "ISBN", "GS1", "PZN", "Medicine", "Email")
        fun title(format: BarcodeFormat, payload: String, symbology: String? = null) =
            historyRowTitle(CodeScan(format, payload, symbology), labels)
        assertEquals("Link · example.org", title(BarcodeFormat.QR_CODE, "https://example.org/path"))
        assertEquals("WiFi · Cafe", title(BarcodeFormat.QR_CODE, buildWifi(WifiCode("Cafe", "secret", "WPA"))))
        assertFalse(title(BarcodeFormat.QR_CODE, buildWifi(WifiCode("Cafe", "secret", "WPA"))).contains("secret"))
        assertEquals("WiFi", title(BarcodeFormat.QR_CODE, "WIFI:P:secret"))
        assertEquals("Contact · Ada", title(BarcodeFormat.QR_CODE, buildVCard(ContactCode("Ada", "123", "a@b.c"))))
        assertEquals("Contact · 123", title(BarcodeFormat.QR_CODE, buildMecard(ContactCode("", "123", "a@b.c"))))
        assertEquals("Location · 52.5200, 13.4050", title(BarcodeFormat.QR_CODE, "geo:52.52,13.405"))
        assertEquals("Phone · +49123", title(BarcodeFormat.QR_CODE, "tel:+49123"))
        assertEquals("ISBN · 9783161484100", title(BarcodeFormat.EAN_13, "9783161484100"))
        assertEquals("ISBN · 978-3-16-148410-0", historyRowTitle(CodeScan(BarcodeFormat.EAN_13, "9783161484100"), labels, "978-3-16-148410-0"))
        assertEquals("EAN-13 · 4 006381 333931", title(BarcodeFormat.EAN_13, "4006381333931"))
        assertEquals("UPC-A · 0 36000 29145 2", title(BarcodeFormat.UPC_A, "036000291452"))
        assertEquals("GS1 · 13112345678906", title(BarcodeFormat.DATA_MATRIX, "(01)13112345678906(10)A12"))
        assertEquals("PZN · 27580899", title(BarcodeFormat.CODE_39, "-27580899"))
        val medicine = "[)>\u001e06\u001d9N111234567842\u001d1T1A234B5\u001dD151231\u001dS1234567890123456\u001e\u0004"
        assertEquals("Medicine · 12345678", title(BarcodeFormat.DATA_MATRIX, medicine))
        assertEquals("hello", title(BarcodeFormat.QR_CODE, "hello\nsecond line"))
    }
    @Test fun webUrlDetection() {
        assertTrue(isWebUrl("https://example.org/a?q=1"))
        assertTrue(isWebUrl("http://example.org"))
        assertFalse(isWebUrl("javascript:alert(1)"))
        assertFalse(isWebUrl("https://example.org/a b"))
        assertFalse(isWebUrl("https://user:pass@example.org"))
    }
    @Test fun gtinCheckAndGrouping() {
        val ean13 = CodeScan(BarcodeFormat.EAN_13, "4006381333931")
        val ean8 = CodeScan(BarcodeFormat.EAN_8, "96385074")
        val upca = CodeScan(BarcodeFormat.UPC_A, "036000291452")
        val upce = CodeScan(BarcodeFormat.UPC_E, "01234565")
        assertEquals("4 006381 333931", groupedGtin(ean13))
        assertEquals("9638 5074", groupedGtin(ean8))
        assertEquals("0 36000 29145 2", groupedGtin(upca))
        assertEquals("0 123456 5", groupedGtin(upce))
        listOf(ean13, ean8, upca, upce).forEach { assertEquals(it.toString(), true, gtinCheckValid(it)) }
        assertEquals(false, gtinCheckValid(ean13.copy(payload = "4006381333932")))
    }
    @Test fun isbnOnlyFromBooklandEan13() {
        assertTrue(isIsbnCode(CodeScan(BarcodeFormat.EAN_13, "9783161484100")))
        assertTrue(isIsbnCode(CodeScan(BarcodeFormat.EAN_13, "9791090636071")))
        assertFalse(isIsbnCode(CodeScan(BarcodeFormat.UPC_A, "978316148410")))
        assertFalse(isIsbnCode(CodeScan(BarcodeFormat.EAN_13, "4006381333931")))
    }
    @Test fun gs1ElementStrings() {
        // GS1 General Specifications 26.0, § 5.11.2, Figure 5-53, with an added separated serial.
        val scan = CodeScan(BarcodeFormat.DATA_MATRIX, "01131123456789061701061510A123456", "]d2")
        assertEquals(listOf("01", "17", "10"), parseGs1(scan)?.map { it.ai })
        assertEquals(listOf("01", "17", "10", "21"), parseGs1(scan.copy(payload = "01131123456789061701061510A123456\u001d21S1"))?.map { it.ai })
        assertEquals("06/2021", gs1Date("210600", Locale.GERMANY, 2026))
        assertEquals(listOf("01", "17", "10"), parseGs1(scan.copy(payload = "(01)13112345678906(17)010615(10)A123456", symbology = null))?.map { it.ai })
        assertNull(parseGs1(scan.copy(payload = "0404150123456782")))
        assertNull(parseGs1(scan.copy(payload = "010415012345678217219900")))
    }
    @Test fun gs1MeasureAndDatabar() {
        // GS1 General Specifications 26.0, § 5.11.8, Figure 5-65, (01)93712345678904(3103)001234.
        val scan = CodeScan(BarcodeFormat.RSS_EXPANDED, "01937123456789043103001234")
        val fields = parseGs1(scan)!!
        assertEquals("3103", fields.last().ai)
        assertEquals("1.234", gs1Decimal("3103", fields.last().value, Locale.US))
        assertNull(parseGs1(scan.copy(payload = "01937123456789043103012")))
        assertEquals("01", parseGs1(CodeScan(BarcodeFormat.RSS_14, "04150123456782"))?.single()?.ai)
    }
    @Test fun pznChecks() {
        // IFA Technische Hinweise zur PZN-Codierung, 26.01.2024, p. 1; PPN spec V3.06 § 4.1.2.
        assertEquals(PznCode("27580899", true), parsePzn(CodeScan(BarcodeFormat.CODE_39, "-27580899")))
        assertEquals(PznCode("27580898", false), parsePzn(CodeScan(BarcodeFormat.CODE_39, "-27580898")))
        assertEquals(PznCode("3752864", true), parsePzn(CodeScan(BarcodeFormat.CODE_39, "-3752864")))
    }
    @Test fun ifaDataMatrixAndHistory() {
        // IFA PPN specification V3.06, Annex C.5; IFA check digit notes 26.01.2024, p. 2.
        val payload = "[)>\u001e06\u001d9N111234567842\u001d1T1A234B5\u001dD151231\u001dS1234567890123456\u001e\u0004"
        val scan = CodeScan(BarcodeFormat.DATA_MATRIX, payload)
        val parsed = parseIfa(scan)!!
        assertEquals("12345678", parsed.pzn.number)
        assertTrue(parsed.pzn.valid)
        assertTrue(parsed.ppnValid)
        assertEquals("1A234B5", parsed.batch)
        assertEquals("151231", parsed.expiry)
        assertEquals("1234567890123456", parsed.serial)
        assertEquals(listOf(CodeScan(BarcodeFormat.QR_CODE, "hello")), historyFromJson("[{\"format\":\"QR_CODE\",\"payload\":\"hello\"}]"))
        assertEquals(listOf(scan.copy(symbology = "]d1")), historyFromJson(historyToJson(listOf(scan.copy(symbology = "]d1")))))
        assertEquals(1, pushHistory(listOf(scan), scan.copy(symbology = "]d1")).size)
    }
}
