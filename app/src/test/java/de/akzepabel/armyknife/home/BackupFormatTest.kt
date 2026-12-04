package de.akzepabel.armyknife.home

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.Instant

class BackupFormatTest {
    private val time = Instant.parse("2026-11-07T12:00:00Z")

    @Test fun roundTripEveryGroup() {
        val values = BackupFormat.groups.associate { group ->
            group.id to group.files.mapValues { (file, keys) -> keys.associateWith { key ->
                (if (file to key in setOf("spots" to "spots", "counter" to "counters", "decide" to "lists", "codes" to "history")) "[]"
                else if (file == "timers" && key == "state") "{\"extras\":[],\"presets\":[]}"
                else if (file == "home" && key == "hidden") JSONArray()
                else if (file to key in setOf("spots" to "next", "counter" to "active", "decide" to "list", "decide" to "dice", "decide" to "min", "decide" to "max", "decide" to "finger_count", "decide" to "sides", "timer_ui" to "egg_yolk", "timer_ui" to "egg_grams", "timer_ui" to "egg_from", "torch" to "strobe_hz", "torch" to "auto_off", "ruler" to "scale", "level" to "zx", "level" to "zy", "level" to "ze", "dates" to "amount", "lookup" to "morse_wpm", "lookup" to "paper_group", "lookup" to "cipher_shift", "lookup" to "cipher_rails", "calculator" to "di_basis")) 2
                else if (file to key in setOf("decide" to "no_repeat", "decide" to "list_no_repeat", "vibration" to "always", "location" to "network", "location" to "address", "location" to "sun_map", "currency" to "enabled", "dates" to "earlier", "dates" to "both_days", "dates" to "saturdays", "dates" to "calendars_open", "calculator" to "angle_degrees", "calculator" to "int_yearly", "money" to "tip_round", "kitchen" to "oven_f", "lookup" to "morse_receive", "firstaid" to "firstaid_voice")) true
                else "test-$key") as Any
            } }
        }
        values.forEach { (group, files) ->
            val restored = BackupFormat.parse(BackupFormat.export(values, setOf(group), time))
            assertEquals(setOf(group), restored.keys)
            files.forEach { (file, keys) -> keys.forEach { (key, value) ->
                val actual = restored[group]?.get(file)?.get(key)
                if (file == "timers" && key == "state") {
                    assertEquals(JSONObject(value.toString()).getJSONArray("extras").toString(), JSONObject(actual.toString()).getJSONArray("extras").toString())
                    assertEquals(JSONObject(value.toString()).getJSONArray("presets").toString(), JSONObject(actual.toString()).getJSONArray("presets").toString())
                } else assertEquals(value.toString(), actual?.toString())
            } }
        }
    }

    @Test fun invalidFilesCannotProduceChanges() {
        val source = BackupFormat.export(mapOf("counters" to mapOf("counter" to mapOf("counters" to "[]"))), setOf("counters"), time)
        val forged = JSONObject(source).put("app", "foreign").toString()
        val extra = JSONObject(source).apply { getJSONObject("groups").getJSONObject("counters").getJSONObject("counter").put("secret", "x") }.toString()
        val wrongType = JSONObject(source).apply { getJSONObject("groups").getJSONObject("counters").getJSONObject("counter").put("active", 1.5) }.toString()
        listOf(source.dropLast(8), forged, extra, wrongType, "{}").forEach { assertThrows(Exception::class.java) { BackupFormat.parse(it) } }
    }

    @Test fun codesHistoryPreservesTimesAndMergesLegacyEntries() {
        val legacy = """[{"format":"QR_CODE","payload":"same"},{"format":"QR_CODE","payload":"old"}]"""
        val timed = """[{"format":"QR_CODE","payload":"same","at":1000},{"format":"EAN_8","payload":"96385074","at":2000}]"""
        val current = mapOf("codes" to mapOf("codes" to mapOf("history" to legacy as Any)))
        val incoming = mapOf("codes" to mapOf("codes" to mapOf("history" to timed as Any)))
        val restored = BackupFormat.parse(BackupFormat.export(incoming, setOf("codes"), time))
        assertEquals(timed, restored.getValue("codes").getValue("codes").getValue("history"))
        val merged = BackupFormat.combine(current, restored, setOf("codes"), false)
        val scans = JSONArray(merged.getValue("codes").getValue("codes").getValue("history") as String)
        assertEquals(3, scans.length())
        assertEquals(2000L, scans.getJSONObject(0).getLong("at"))
        assertEquals(1000L, scans.getJSONObject(1).getLong("at"))
        assertEquals("old", scans.getJSONObject(2).getString("payload"))
        val invalid = JSONObject(BackupFormat.export(incoming, setOf("codes"), time)).apply {
            getJSONObject("groups").getJSONObject("codes").getJSONObject("codes")
                .put("history", """[{"format":"QR_CODE","payload":"x","at":"wrong"}]""")
        }
        assertThrows(Exception::class.java) { BackupFormat.parse(invalid.toString()) }
    }

    @Test fun addingTwiceDoesNotDuplicateOrRenameAgain() {
        val current = mapOf("counters" to mapOf("counter" to mapOf("counters" to """[{"name":"Travel","count":1}]""" as Any)))
        val imported = mapOf("counters" to mapOf("counter" to mapOf("counters" to """[{"name":"Travel","count":2}]""" as Any)))
        val once = BackupFormat.combine(current, imported, setOf("counters"), false)
        val twice = BackupFormat.combine(once, imported, setOf("counters"), false)
        val array = JSONArray(twice.getValue("counters").getValue("counter").getValue("counters") as String)
        assertEquals(2, array.length())
        assertEquals("Travel (2)", array.getJSONObject(1).getString("name"))
    }

    @Test fun addingSpotsAndTimersTwiceIsStable() {
        val oldSpot = """[{"t":1,"n":1,"lat":1,"lon":2,"acc":3,"note":"Home"}]"""
        val newSpot = """[{"t":1,"n":1,"lat":4,"lon":5,"acc":3,"note":"Home"}]"""
        val oldTimer = """{"extras":[{"id":1,"name":"Tea","total":1000,"paused":1000}],"presets":[1000],"nextId":2}"""
        val newTimer = """{"extras":[{"id":1,"name":"Tea","total":2000,"paused":2000}],"presets":[2000],"nextId":2}"""
        val current = mapOf(
            "spots" to mapOf("spots" to mapOf("spots" to oldSpot as Any, "next" to 2)),
            "timers" to mapOf("timers" to mapOf("state" to oldTimer as Any)),
        )
        val incoming = mapOf(
            "spots" to mapOf("spots" to mapOf("spots" to newSpot as Any, "next" to 2)),
            "timers" to mapOf("timers" to mapOf("state" to newTimer as Any)),
        )
        val once = BackupFormat.combine(current, incoming, incoming.keys, false)
        val twice = BackupFormat.combine(once, incoming, incoming.keys, false)
        assertEquals(2, JSONArray(twice.getValue("spots").getValue("spots").getValue("spots") as String).length())
        assertEquals(3, twice.getValue("spots").getValue("spots").getValue("next"))
        val timers = JSONObject(twice.getValue("timers").getValue("timers").getValue("state") as String)
        assertEquals(2, timers.getJSONArray("extras").length())
        assertEquals(2, timers.getJSONArray("presets").length())
    }
}
