package de.akzepabel.armyknife.home

import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.converter.Units
import de.akzepabel.armyknife.tools.codes.historyFromJson
import de.akzepabel.armyknife.tools.codes.historyToJson
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

/** Only keys declared here can cross the file boundary. Add a tool by adding one entry. */
internal data class BackupGroup(
    val id: String,
    val title: Int,
    val files: Map<String, Set<String>>,
    val exportValue: (file: String, key: String, value: Any) -> Any = { _, _, value -> value },
    val addValue: (file: String, key: String, old: Any, incoming: Any) -> Any = { _, _, old, _ -> old },
) {
    companion object {
        fun file(name: String, vararg keys: String) = mapOf(name to keys.toSet())
    }
}

internal object BackupFormat {
    private fun JSONObject.fieldNames(): Set<String> = keys().asSequence().toSet()
    private fun f(name: String, vararg keys: String) = BackupGroup.file(name, *keys)
    val groups = listOf(
        BackupGroup("spots", R.string.backup_spots, f("spots", "spots", "next"), addValue = { _, key, old, incoming -> when (key) {
            "spots" -> mergeArray(JSONArray(old as String), JSONArray(incoming as String), null, "t", spots = true).toString()
            "next" -> maxOf((old as Number).toInt(), (incoming as Number).toInt())
            else -> old
        } }),
        BackupGroup("counters", R.string.backup_counters, f("counter", "counters", "active"), addValue = { _, key, old, incoming ->
            if (key == "counters") mergeArray(JSONArray(old as String), JSONArray(incoming as String), "name").toString() else old
        }),
        BackupGroup("decide", R.string.backup_decide, f("decide", "lists", "list", "list_no_repeat", "list_drawn", "mode", "dice", "min", "max", "finger_mode", "finger_count", "sides", "no_repeat", "drawn"), addValue = { _, key, old, incoming ->
            if (key == "lists") mergeArray(JSONArray(old as String), JSONArray(incoming as String), "name").toString() else old
        }),
        BackupGroup("timers", R.string.backup_timers, f("timers", "state"),
            exportValue = { _, _, value -> portableTimers(value as String) },
            addValue = { _, _, old, incoming -> mergeTimers(old as String, incoming as String) }),
        BackupGroup("worldclock", R.string.backup_worldclock, f("worldclock", "cities"), addValue = { _, _, old, incoming -> mergeComma(old as String, incoming as String) }),
        BackupGroup("codes", R.string.backup_codes, f("codes", "history"), addValue = { _, _, old, incoming ->
            val scans = (historyFromJson(old as String) + historyFromJson(incoming as String))
                .groupBy { it.format to it.payload }.values.map { entries -> entries.maxBy { it.at ?: Long.MIN_VALUE } }
                .sortedWith(compareByDescending { it.at ?: Long.MIN_VALUE })
            historyToJson(scans)
        }),
        BackupGroup("home", R.string.backup_home, f("home", "order", "hidden", "mode", "sections"), addValue = { _, key, old, incoming -> when (key) {
            "order", "sections" -> mergeComma(old as String, incoming as String)
            "hidden" -> JSONArray(((old as JSONArray).toStrings() + (incoming as JSONArray).toStrings()).distinct())
            else -> old
        } }),
        BackupGroup("appearance", R.string.backup_appearance, f("theme", "mode") + f("language", "tag")),
        BackupGroup("settings", R.string.backup_settings,
            f("vibration", "always") + f("location", "network", "address", "sun_map") +
                f("currency", "enabled") + f("timer_ui", "sound", "egg_yolk", "egg_grams", "egg_from", "pomo_work", "pomo_break", "pomo_long", "pomo_rounds", "talk_total", "talk_first", "talk_last") +
                f("torch", "strobe_hz", "auto_off") + f("sign", "text", "pair", "scroll", "speed", "recent") + f("ruler", "scale") +
                f("level", "zx", "zy", "ze") + f("sun", "place") +
                f("dates", "mode", "amount", "unit", "earlier", "state", "compare_state", "both_days", "saturdays", "calendars_open") +
                f("calculator", "page", "angle_degrees", "form_Everyday", "form_School", "form_Finance", "mode_school", "mode_finance", "int_kind", "int_solve", "int_yearly") +
                BackupGroup.file("converter", *(listOf("category", "units_bases") + Units.all.map { "units_${it.id}" }).toTypedArray()) +
                f("money", "mode", "cur_from", "cur_to", "tip_round") +
                f("kitchen", "mode", "oven_page", "oven_f", "from", "to", "amounts", "tin_recipe_shape", "tin_yours_shape", "cups_item", "cups_measure") + f("colours", "hex") +
                f("lookup", "alphabet", "morse_in", "morse_out", "morse_wpm", "morse_receive", "ipa_tab", "size_chart", "size_picks", "paper_group", "paper_picks", "cipher", "cipher_mode", "cipher_shift", "cipher_rails") +
                f("firstaid", "firstaid_voice"),
            addValue = { file, key, old, incoming -> if (file == "kitchen" && key == "amounts") mergeKitchenAmounts(old as String, incoming as String) else old }),
    )
    private val byId = groups.associateBy { it.id }

    fun export(data: Map<String, Map<String, Map<String, Any>>>, selected: Set<String>, now: Instant = Instant.now()): String {
        val body = JSONObject()
        groups.filter { it.id in selected }.forEach { group ->
            val files = JSONObject()
            group.files.forEach { (file, keys) ->
                val values = JSONObject()
                data[group.id]?.get(file)?.forEach { (key, value) -> if (key in keys) values.put(key, group.exportValue(file, key, value)) }
                files.put(file, values)
            }
            body.put(group.id, files)
        }
        return JSONObject().put("app", "armyknife").put("version", 1).put("exported", now.toString()).put("groups", body).toString(2)
    }

    /** Parse every field before any store is changed. Strict allowlists reject forged extra data. */
    fun parse(text: String): Map<String, Map<String, Map<String, Any>>> {
        require(text.length <= 10_000_000)
        val root = JSONObject(text)
        require(root.fieldNames() == setOf("app", "version", "exported", "groups"))
        require(root.get("app") == "armyknife" && root.get("version") is Number && root.getInt("version") == 1)
        Instant.parse(root.getString("exported"))
        val body = root.getJSONObject("groups")
        require(body.length() > 0 && body.fieldNames().all { it in byId })
        return body.fieldNames().associateWith { id ->
            val group = byId.getValue(id)
            val files = body.getJSONObject(id)
            require(files.fieldNames() == group.files.keys)
            files.fieldNames().associateWith { file ->
                val values = files.getJSONObject(file)
                require(values.fieldNames().all { it in group.files.getValue(file) })
                values.fieldNames().associateWith { key ->
                    val value = values.get(key)
                    val field = file to key
                    require(when {
                        field == ("home" to "hidden") -> value is JSONArray && (0 until value.length()).all { value.get(it) is String }
                        field in booleanFields -> value is Boolean
                        field in numberFields -> value is Number && value.toDouble().isFinite() && when (field) {
                            in floatFields -> kotlin.math.abs(value.toDouble()) <= Float.MAX_VALUE.toDouble()
                            in longFields -> kotlin.math.abs(value.toDouble()) <= 9.0e18 && value.toDouble() % 1.0 == 0.0
                            else -> value.toDouble() in Int.MIN_VALUE.toDouble()..Int.MAX_VALUE.toDouble() && value.toDouble() % 1.0 == 0.0
                        }
                        else -> value is String
                    })
                    if (value is String && (file to key) in jsonLists) {
                        val list = JSONArray(value)
                        for (i in 0 until list.length()) {
                            val item = list.getJSONObject(i)
                            when (file) {
                                "spots" -> { require(item.getLong("t") > 0 && item.getInt("n") > 0); require(item.getDouble("lat") in -90.0..90.0 && item.getDouble("lon") in -180.0..180.0); item.getDouble("acc"); item.getString("note") }
                                "counter" -> { require(item.getString("name").isNotBlank()); item.getInt("count") }
                                "decide" -> { require(item.getString("name").isNotBlank()); val entries = item.getJSONArray("items"); for (j in 0 until entries.length()) entries.getString(j) }
                                "codes" -> {
                                    com.google.zxing.BarcodeFormat.valueOf(item.getString("format")); item.getString("payload")
                                    if (item.has("at")) require(item.get("at") is Number)
                                }
                            }
                        }
                    }
                    if (file == "timers" && key == "state") validateTimers(JSONObject(value as String))
                    if (field == ("timer_ui" to "pomo_rounds")) require((value as Number).toInt() in 1..MAX_POMO_ROUNDS)
                    value
                }
            }
        }
    }

    private const val MAX_POMO_ROUNDS = 8
    private val jsonLists = setOf("spots" to "spots", "counter" to "counters", "decide" to "lists", "codes" to "history")
    /**
     * Each key's type, as its store writes it (putBoolean; putInt, putLong or putFloat); every other key is
     * a string. A key with the wrong type here makes every file that has it unreadable, so
     * BackupFormatTest checks these against the stores' put calls.
     */
    internal val booleanFields = setOf(
        "decide" to "no_repeat", "decide" to "list_no_repeat", "vibration" to "always",
        "location" to "network", "location" to "address", "location" to "sun_map",
        "currency" to "enabled", "dates" to "earlier", "dates" to "both_days",
        "dates" to "saturdays", "dates" to "calendars_open", "calculator" to "angle_degrees",
        "money" to "tip_round", "kitchen" to "oven_f", "lookup" to "morse_receive",
        "calculator" to "int_yearly",
        "firstaid" to "firstaid_voice", "sign" to "scroll",
    )
    /** Number fields written with putFloat, and with putLong (durations in milliseconds). */
    internal val floatFields = setOf("ruler" to "scale", "level" to "zx", "level" to "zy", "level" to "ze")
    internal val longFields = setOf(
        "timer_ui" to "pomo_work", "timer_ui" to "pomo_break", "timer_ui" to "pomo_long",
        "timer_ui" to "talk_total", "timer_ui" to "talk_first", "timer_ui" to "talk_last",
    )
    internal val numberFields = setOf(
        "spots" to "next", "counter" to "active", "decide" to "list", "decide" to "dice",
        "decide" to "min", "decide" to "max", "decide" to "finger_count", "decide" to "sides",
        "timer_ui" to "egg_yolk", "timer_ui" to "egg_grams", "timer_ui" to "egg_from",
        "torch" to "strobe_hz", "torch" to "auto_off", "ruler" to "scale",
        "level" to "zx", "level" to "zy", "level" to "ze", "dates" to "amount",
        "lookup" to "morse_wpm", "lookup" to "paper_group", "lookup" to "cipher_shift", "lookup" to "cipher_rails",
        "sign" to "speed", "timer_ui" to "pomo_rounds",
    ) + floatFields + longFields

    private fun portableTimers(raw: String): String = JSONObject(raw).apply {
        remove("main")
        val extras = optJSONArray("extras") ?: JSONArray()
        put("extras", JSONArray((0 until extras.length()).map { i -> JSONObject(extras.getJSONObject(i).toString()).apply {
            remove("endsAt"); put("paused", getLong("total"))
        } }))
    }.toString()

    private fun validateTimers(state: JSONObject) {
        require(state.fieldNames().all { it in setOf("mainSetMs", "extras", "presets", "nextId") })
        require(state.has("extras") && state.has("presets"))
        if (state.has("mainSetMs")) require(state.getLong("mainSetMs") >= 0)
        if (state.has("nextId")) require(state.getLong("nextId") > 0)
        val extras = state.getJSONArray("extras")
        for (i in 0 until extras.length()) {
            val timer = extras.getJSONObject(i)
            require(timer.fieldNames().all { it in setOf("id", "name", "total", "paused", "talk", "pomo") })
            // Pomodoro and Vortrag timers have no name of their own: the list shows their type or length.
            require(timer.getLong("id") > 0 && timer.getLong("total") > 0 && timer.get("name") is String)
            require(timer.optLong("paused", -1) >= 0 && !timer.has("endsAt"))
            // A Vortrag timer's signal times, and a Pomodoro's plan and where it stands (TimerRepository).
            if (timer.has("talk")) {
                val talk = timer.getJSONObject("talk")
                require(talk.fieldNames().all { it in setOf("first", "last") } && talk.fieldNames().all { talk.getLong(it) >= 0 })
            }
            if (timer.has("pomo")) {
                val pomo = timer.getJSONObject("pomo")
                require(pomo.fieldNames().all { it in setOf("work", "break", "long", "rounds", "phase", "round") })
                require(listOf("work", "break", "long").all { !pomo.has(it) || pomo.getLong(it) > 0 })
                // The timer draws a mark per round; the app sets 2 to 8.
                val rounds = if (pomo.has("rounds")) pomo.getInt("rounds") else 4
                require(rounds in 1..MAX_POMO_ROUNDS && (!pomo.has("round") || pomo.getInt("round") in 1..rounds))
                if (pomo.has("phase")) require(pomo.get("phase") in setOf("work", "break", "long"))
            }
        }
        val presets = state.getJSONArray("presets")
        for (i in 0 until presets.length()) require(presets.getLong(i) > 0)
    }

    fun combine(current: Map<String, Map<String, Map<String, Any>>>, incoming: Map<String, Map<String, Map<String, Any>>>, selected: Set<String>, replace: Boolean): Map<String, Map<String, Map<String, Any>>> =
        selected.associateWith { id ->
            val group = byId.getValue(id)
            val files = incoming.getValue(id)
            files.mapValues { (file, values) ->
                val old = current[id]?.get(file).orEmpty()
                val merged = if (replace) values else old + values.filterKeys { it !in old } + values.mapNotNull { (key, value) ->
                    val oldValue = old[key] ?: return@mapNotNull null
                    val merged = group.addValue(file, key, oldValue, value)
                    if (merged == oldValue) null else key to merged
                }.toMap()
                if (file == "spots" && "spots" in merged) {
                    val spots = JSONArray(merged.getValue("spots") as String)
                    val max = (0 until spots.length()).maxOfOrNull { spots.getJSONObject(it).getInt("n") } ?: 0
                    merged + ("next" to maxOf((merged["next"] as? Number)?.toInt() ?: 1, max + 1))
                } else merged
            }
        }

    private fun mergeComma(old: String, incoming: String) =
        (old.split(',') + incoming.split(',')).filter { it.isNotBlank() }.distinct().joinToString(",")

    private fun mergeKitchenAmounts(old: String, incoming: String): String {
        val rows = old.lines().filter { it.isNotBlank() }.toMutableList()
        incoming.lines().filter { it.isNotBlank() }.forEach { line ->
            if (line in rows) return@forEach
            val name = line.substringAfter('\t', "")
            var candidate = line
            if (name.isNotBlank()) {
                var n = 2
                while (rows.any { it.substringAfter('\t', "") == candidate.substringAfter('\t', "") }) {
                    candidate = line.substringBefore('\t') + "\t" + name + " ($n)"; n++
                }
            }
            if (rows.none { it == candidate || (it.substringBefore('\t') == line.substringBefore('\t') && it.substringAfter('\t').matches(Regex(Regex.escape(name) + " \\(\\d+\\)"))) }) rows += candidate
        }
        return rows.joinToString("\n")
    }

    private fun mergeTimers(old: String, incoming: String): String {
        val a = JSONObject(old); val b = JSONObject(incoming)
        val presets = (a.optJSONArray("presets") ?: JSONArray()).toLongs() + (b.optJSONArray("presets") ?: JSONArray()).toLongs()
        a.put("presets", JSONArray(presets.distinct()))
        val extras = mergeArray(a.optJSONArray("extras") ?: JSONArray(), b.optJSONArray("extras") ?: JSONArray(), "name", "id")
        a.put("extras", extras)
        a.put("nextId", maxOf(a.optLong("nextId", 1), extras.toObjects().maxOfOrNull { it.optLong("id", 0) + 1 } ?: 1))
        return a.toString()
    }

    private fun mergeArray(old: JSONArray, incoming: JSONArray, nameKey: String?, idKey: String? = null, spots: Boolean = false): JSONArray {
        val result = old.toObjects().toMutableList()
        incoming.toObjects().forEach { item ->
            if (result.any { sameContent(it, item, idKey) || (nameKey != null && it.optString(nameKey).startsWith(item.optString(nameKey) + " (") && sameContent(it, item, idKey, nameKey)) ||
                    (spots && listOf("lat", "lon", "acc").all { field -> it.opt(field)?.toString() == item.opt(field)?.toString() } &&
                        (it.optString("note") == item.optString("note") || it.optString("note").matches(Regex(Regex.escape(item.optString("note")) + " \\(\\d+\\)")))) }) return@forEach
            val copy = JSONObject(item.toString())
            if (nameKey != null && copy.optString(nameKey).isNotBlank()) {
                val base = copy.getString(nameKey)
                var name = base; var n = 2
                while (result.any { it.optString(nameKey) == name }) { name = "$base ($n)"; n++ }
                copy.put(nameKey, name)
            }
            if (spots && copy.optString("note").isNotBlank()) {
                val base = copy.getString("note")
                var name = base; var n = 2
                while (result.any { it.optString("note") == name }) { name = "$base ($n)"; n++ }
                copy.put("note", name)
            }
            if (idKey != null && result.any { it.optLong(idKey) == copy.optLong(idKey) })
                copy.put(idKey, (result.maxOfOrNull { it.optLong(idKey) } ?: 0) + 1)
            if (spots && result.any { it.optInt("n") == copy.optInt("n") })
                copy.put("n", (result.maxOfOrNull { it.optInt("n") } ?: 0) + 1)
            result += copy
        }
        return JSONArray(result)
    }

    private fun sameContent(a: JSONObject, b: JSONObject, ignored: String?, secondIgnored: String? = null): Boolean =
        (a.fieldNames() + b.fieldNames()).filter { it != ignored && it != secondIgnored }.all { a.opt(it)?.toString() == b.opt(it)?.toString() }
    private fun JSONArray.toObjects() = (0 until length()).map { getJSONObject(it) }
    private fun JSONArray.toStrings() = (0 until length()).map { getString(it) }
    private fun JSONArray.toLongs() = (0 until length()).map { getLong(it) }
}
