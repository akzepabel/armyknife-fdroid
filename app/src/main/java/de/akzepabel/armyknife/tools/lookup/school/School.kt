package de.akzepabel.armyknife.tools.lookup.school

import android.content.Context
import de.akzepabel.armyknife.tools.worldclock.fold
import org.json.JSONArray
import org.json.JSONObject

data class LocalText(val de: String, val en: String) { fun of(german: Boolean) = if (german) de else en }
data class SchoolRun(val kind: String, val text: String)
data class SchoolPara(val kind: String, val runs: List<SchoolRun>, val tex: String?, val level: Int, val number: Int?)
data class SchoolCredit(val text: String, val url: String)
data class SchoolImage(val file: String, val alt: String, val credit: SchoolCredit)
data class SchoolBlock(val label: String?, val body: List<SchoolPara>, val credit: SchoolCredit, val orig: List<String>, val image: SchoolImage? = null)
data class SchoolTopic(
    val id: String, val subject: String, val area: LocalText, val title: LocalText,
    val keys: List<String>, val tex: String, val texEn: String, val fig: String?, val calc: String?,
    val de: List<SchoolBlock>, val en: List<SchoolBlock>, val legendDe: List<Pair<String, String>>,
    val legendEn: List<Pair<String, String>>,
) {
    fun blocks(german: Boolean) = if (german) de else en
    /** The rule box: English has the words translated and decimal points. */
    fun formula(german: Boolean) = if (german) tex else texEn
    fun legend(german: Boolean) = if (german) legendDe else legendEn
    fun subject(german: Boolean) = when (subject) {
        "Mathe" -> if (german) "Mathe" else "Maths"
        "Physik" -> if (german) "Physik" else "Physics"
        else -> if (german) "Chemie" else "Chemistry"
    }
}

class SchoolIndex(val topics: List<SchoolTopic>) {
    fun byId(id: String) = topics.firstOrNull { it.id == id }
    fun search(query: String): List<SchoolTopic> {
        val q = fold(query.trim())
        if (q.isEmpty()) return emptyList()
        return topics.mapIndexedNotNull { order, topic ->
            val titles = listOf(topic.title.de, topic.title.en).map(::fold)
            val areas = listOf(topic.area.de, topic.area.en).map(::fold)
            val rank = when {
                titles.any { it == q } -> 0
                titles.any { it.startsWith(q) } -> 1
                titles.any { it.contains(q) } -> 2
                topic.keys.any { fold(it).contains(q) } -> 3
                areas.any { it.contains(q) } -> 4
                else -> return@mapIndexedNotNull null
            }
            Triple(rank, order, topic)
        }.sortedWith(compareBy({ it.first }, { it.second })).map { it.third }
    }
    companion object {
        @Volatile private var cached: SchoolIndex? = null
        fun get(context: Context): SchoolIndex = cached ?: synchronized(this) {
            cached ?: parse(context.assets.open("lookup/school.json").bufferedReader().use { it.readText() }).also { cached = it }
        }
        fun parse(json: String): SchoolIndex {
            val array = JSONObject(json).getJSONArray("topics")
            return SchoolIndex((0 until array.length()).map { i ->
                val o = array.getJSONObject(i)
                fun local(k: String): LocalText = o.getJSONObject(k).let { LocalText(it.getString("de"), it.getString("en")) }
                fun strings(a: JSONArray) = (0 until a.length()).map(a::getString)
                fun blocks(k: String) = o.getJSONArray(k).let { a -> (0 until a.length()).map { j ->
                    val b = a.getJSONObject(j)
                    val ps = b.getJSONArray("body")
                    val credit = b.getJSONObject("credit")
                    SchoolBlock(b.optString("label").takeIf { !b.isNull("label") }, (0 until ps.length()).map { p ->
                        val po = ps.getJSONObject(p)
                        val runs = po.optJSONArray("runs")?.let { r -> (0 until r.length()).map { n -> r.getJSONArray(n).let { SchoolRun(it.getString(0), it.getString(1)) } } } ?: emptyList()
                        SchoolPara(po.getString("k"), runs, po.optString("tex").takeIf { po.has("tex") }, po.optInt("lv", 1), po.optInt("n").takeIf { po.has("n") })
                    }, SchoolCredit(credit.getString("text"), credit.getString("url")), b.optJSONArray("orig")?.let(::strings) ?: emptyList(),
                        b.optJSONObject("img")?.let { im -> im.getJSONObject("credit").let { c -> SchoolImage(im.getString("file"), im.getString("alt"), SchoolCredit(c.getString("text"), c.getString("url"))) } })
                } }
                fun legend(k: String) = o.getJSONObject("legend").getJSONArray(k).let { a -> (0 until a.length()).map { j -> a.getJSONArray(j).let { it.getString(0) to it.getString(1) } } }
                SchoolTopic(o.getString("id"), o.getString("subject"), local("area"), local("title"), strings(o.getJSONArray("keys")), o.getString("tex"), o.optString("texEn", o.getString("tex")), o.optString("fig").takeIf { !o.isNull("fig") }, o.optString("calc").takeIf { !o.isNull("calc") }, blocks("de"), blocks("en"), legend("de"), legend("en"))
            })
        }
    }
}
