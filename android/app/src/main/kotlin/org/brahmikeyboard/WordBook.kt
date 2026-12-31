package org.brahmikeyboard

/**
 * The words the user has typed, kept per typing context (for example "lc:English", "lc:Hindi", "br", "pb"),
 * so the keyboard can offer them as suggestions. Pure Kotlin: the keyboard saves and loads it as text.
 * Nothing here is ever sent anywhere; the keyboard has no internet permission.
 */
class WordBook(private val maxPerContext: Int = 3000) {
    private val words = HashMap<String, HashMap<String, Int>>()

    /** Remember a typed word (call once per finished word). Ignores digits only, very short or very long input. */
    fun learn(ctx: String, word: String) {
        val w = word.trim()
        if (w.codePointCount(0, w.length) < 2 || w.length > 40) return
        if (w.any { it.isWhitespace() || it == '\t' || it == '\n' }) return
        if (w.all { it in '0'..'9' }) return
        val m = words.getOrPut(ctx) { HashMap() }
        val k = w.lowercase()
        m[k] = (m[k] ?: 0) + 1
        if (m.size > maxPerContext) prune(m)
    }

    private fun prune(m: HashMap<String, Int>) {
        // Drop the rarest tenth, so one-off typos fade away.
        val keep = m.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(maxPerContext * 9 / 10)
        val k = keep.associate { it.key to it.value }
        m.clear(); m.putAll(k)
    }

    /**
     * Up to [n] words that start with [prefix] (never the prefix itself): the words you typed before come first,
     * most used first (at most a third of the list), then the built-in [bundled] words in the order given (most common first).
     */
    fun suggest(ctx: String, prefix: String, n: Int = 3, bundled: List<String> = emptyList()): List<String> {
        if (prefix.isEmpty()) return emptyList()
        val p = prefix.lowercase()
        val capital = prefix[0].isUpperCase()
        fun show(w: String) = if (capital) w.replaceFirstChar { it.uppercase() } else w
        val out = ArrayList<String>(); val seen = HashSet<String>()
        words[ctx]?.let { m ->
            m.entries.asSequence().filter { it.key.startsWith(p) && it.key != p }
                .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key.length }.thenBy { it.key })
                .take(maxOf(1, n / 3)).forEach { if (seen.add(it.key)) out.add(show(it.key)) }
        }
        for (w in bundled) {
            if (out.size >= n) break
            val k = w.lowercase()
            if (k.startsWith(p) && k != p && seen.add(k)) out.add(show(w))
        }
        // Not enough built-in words: top up with more of the learned ones.
        if (out.size < n) words[ctx]?.let { m ->
            m.entries.asSequence().filter { it.key.startsWith(p) && it.key != p }
                .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
                .forEach { if (out.size < n && seen.add(it.key)) out.add(show(it.key)) }
        }
        return out
    }

    fun clear() = words.clear()
    fun size(): Int = words.values.sumOf { it.size }

    /** One line per word: context, word, count, separated by tabs. */
    fun serialize(): String {
        val sb = StringBuilder()
        for ((c, m) in words) for ((w, n) in m) sb.append(c).append('\t').append(w).append('\t').append(n).append('\n')
        return sb.toString()
    }

    fun load(text: String) {
        words.clear()
        for (line in text.lineSequence()) {
            val p = line.split('\t')
            if (p.size != 3) continue
            val n = p[2].toIntOrNull() ?: continue
            words.getOrPut(p[0]) { HashMap() }[p[1]] = n
        }
    }
}
