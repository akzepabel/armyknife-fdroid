package de.akzepabel.armyknife

/** Extracts exactly one minor version, stopping before the next version heading. */
object WhatsNew {
    fun section(changelog: String, version: String): String {
        val headings = Regex("(?m)^## (\\d+\\.\\d+)\\b")
        val matches = headings.findAll(changelog).toList()
        val index = matches.indexOfFirst { it.groupValues[1] == version }
        if (index < 0) return ""
        return changelog.substring(matches[index].range.first,
            matches.getOrNull(index + 1)?.range?.first ?: changelog.length).trim()
    }
}
