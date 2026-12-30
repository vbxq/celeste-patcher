package gg.celeste.links

/** Where a link of Celeste opens. The installer and the module in the app both ask here; links/links.json is the one list, links/check.py holds it against the site */
class Links(app: Array<String>, pages: Array<String>) {
    enum class Place {
        APP,
        BROWSER,

        /** one word nobody here knows: a server's own address, or a page younger than this list */
        MAYBE_A_SERVER,
    }

    private val inApp = app.map { it.split("/") }
    private val words = pages.toSet() + inApp.map { it[0] }

    fun place(path: List<String>): Place {
        val asked = path.filter { it.isNotEmpty() }.map { it.lowercase() }
        return when {
            inApp.any { opens(it, asked) } -> Place.APP
            asked.size != 1 || asked[0] in words || !CODE.matches(asked[0]) -> Place.BROWSER
            drawn(path.first { it.isNotEmpty() }) -> Place.APP
            else -> Place.MAYBE_A_SERVER
        }
    }

    // `*` is one word, `**` at the end is one or more
    private fun opens(pattern: List<String>, asked: List<String>): Boolean {
        val open = pattern.last() == "**"
        if (if (open) asked.size < pattern.size else asked.size != pattern.size) return false
        return pattern.withIndex().all { (i, word) -> word == "*" || word == "**" || word == asked[i] }
    }

    // eight letters and digits that no word looks like, as the site knows an invitation (drawn_as_a_code of ug2-client)
    private fun drawn(word: String) = word.length == 8 && '-' !in word && word.drop(1).any { it !in 'a'..'z' }

    private companion object {
        // what a server may choose (crates/ug-guild-entry/src/link.rs)
        val CODE = Regex("[a-z0-9-]{2,25}")
    }
}
