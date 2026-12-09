package de.akzepabel.armyknife.home

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Instant

class BackupFormatTest {
    private val time = Instant.parse("2026-11-07T12:00:00Z")

    @Test fun roundTripEveryGroup() {
        val values = BackupFormat.groups.associate { group ->
            group.id to group.files.mapValues { (file, keys) -> keys.associateWith { key ->
                (if (file to key in setOf("spots" to "spots", "counter" to "counters", "decide" to "lists", "codes" to "history")) "[]"
                else if (file == "timers" && key == "state") "{\"extras\":[],\"presets\":[]}"
                else if (file == "home" && key == "hidden") JSONArray()
                else if (file to key in BackupFormat.longFields) 3_000_000_000L
                else if (file to key in BackupFormat.numberFields) 2
                else if (file to key in BackupFormat.booleanFields) true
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

    /**
     * The format's types must match what the stores write: a key written with putInt but declared a
     * string made every backup that had it unreadable. Looks for put calls with the key as a literal in
     * the sources that open that preferences file.
     */
    @Test fun declaredTypesMatchTheStores() {
        val sources = File("src").walkTopDown().filter { it.isFile && it.extension == "kt" && "/test/" !in it.path }.map { it.readText() }.toList()
        assertTrue("no sources found from ${File("").absolutePath}", sources.size > 50)
        val wrong = BackupFormat.groups.flatMap { group -> group.files.flatMap { (file, keys) ->
            val stores = sources.filter { "getSharedPreferences(\"$file\"" in it }
            keys.mapNotNull { key ->
                val written = stores.flatMap { source -> Regex("""put(Int|Long|Float|Boolean|String|StringSet)\(\s*"${Regex.escape(key)}"""").findAll(source).map { it.groupValues[1] }.toList() }.toSet()
                val declared = when (file to key) {
                    in BackupFormat.floatFields -> "Float"
                    in BackupFormat.longFields -> "Long"
                    in BackupFormat.numberFields -> "Int"
                    in BackupFormat.booleanFields -> "Boolean"
                    else -> "String"
                }
                if (written.isEmpty() || written == setOf(declared)) null else "$file.$key: written as $written, declared $declared"
            }
        } }
        assertEquals(emptyList<String>(), wrong)
    }

    /** Pomodoro and Vortrag timers carry their plan and no name, as the app writes them; such files were refused before. */
    @Test fun pomodoroAndTalkTimersImport() {
        val state = JSONObject().put("mainSetMs", 0).put("nextId", 3).put("presets", JSONArray(listOf(60_000)))
            .put("extras", JSONArray()
                .put(JSONObject().put("id", 1).put("name", "").put("total", 1_500_000).put("paused", 900_000)
                    .put("pomo", JSONObject().put("work", 1_500_000).put("break", 300_000).put("long", 900_000).put("rounds", 4).put("phase", "work").put("round", 2)))
                .put(JSONObject().put("id", 2).put("name", "").put("total", 1_200_000).put("endsAt", 1L)
                    .put("talk", JSONObject().put("first", 300_000).put("last", 60_000))))
            .toString()
        val restored = BackupFormat.parse(BackupFormat.export(mapOf("timers" to mapOf("timers" to mapOf("state" to state))), setOf("timers"), time))
        val extras = JSONObject(restored.getValue("timers").getValue("timers").getValue("state") as String).getJSONArray("extras")
        assertEquals(2, extras.getJSONObject(0).getJSONObject("pomo").getInt("round"))
        assertEquals(60_000, extras.getJSONObject(1).getJSONObject("talk").getInt("last"))
        listOf<JSONObject.() -> Unit>({ put("phase", "lunch") }, { put("rounds", 1_000_000) }, { put("round", 5) }).forEach { forge ->
            val bad = JSONObject(state).apply { getJSONArray("extras").getJSONObject(0).getJSONObject("pomo").forge() }.toString()
            assertThrows(IllegalArgumentException::class.java) {
                BackupFormat.parse(BackupFormat.export(mapOf("timers" to mapOf("timers" to mapOf("state" to bad))), setOf("timers"), time))
            }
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
