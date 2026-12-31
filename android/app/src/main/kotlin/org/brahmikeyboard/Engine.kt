package org.brahmikeyboard

/** Result of typing one key in Brahmi or Pure Brahmi mode. */
data class AddResult(val pop: String? = null, val warn: String? = null)

/**
 * Pure conversion engine. No Android classes, so it runs in plain JVM unit tests.
 * It is a line-by-line port of the web prototype (web/index.html); data/tests.json is
 * generated from the prototype and must pass here unchanged.
 */
class BrahmiEngine(private val t: Tables) {
    var mode = "lc"          // "lc" local | "br" Brahmi | "pb" Pure Brahmi  ("en" = plain passthrough, tests only)
    /** Local mode: what the user types with ("English" = roman letters, otherwise a language's own keys) and what comes out. */
    var lcIn = "English"
    var lcOut = "English"
    var lang = "Hindi"
    var script = ""
    var smart = false
    var buf = ""
        private set

    // ---------- helpers ----------
    private fun cps(s: String): List<Int> = s.codePoints().toArray().toList()
    private fun str(c: Int) = String(Character.toChars(c))
    private fun lastCp(s: String): Int? = if (s.isEmpty()) null else s.codePointBefore(s.length)

    // ---------- roman -> Devanagari ----------
    private fun has(k: String) = k in t.cons || k in t.vow || k in t.sign

    fun toDev(input: String): String {
        val s = input.map { if (it in "AEIOU") it.lowercaseChar() else it }.joinToString("")
        val o = StringBuilder(); var pc = false; var i = 0
        while (i < s.length) {
            var k: String? = if (i + 2 <= s.length) s.substring(i, i + 2) else s.substring(i)
            if (!has(k!!)) k = if (has(s[i].toString())) s[i].toString() else null
            if (k == null) { o.append(s[i++]); pc = false; continue }
            i += k.length
            if (k in t.cons) {
                if (pc) o.append(0x94D.toChar())
                o.append(t.cons[k]!!.toChar()); pc = true
            } else if (k in t.vow) {
                val (v, m) = t.vow[k]!!
                if (pc) { if (m != 0) o.append(m.toChar()) } else o.append(v.toChar())
                pc = false
            } else { o.append(t.sign[k]!!.toChar()); pc = false }
        }
        return o.toString()
    }

    // ---------- Devanagari <-> Brahmi ----------
    fun fold(s: String): String {
        var a = s
        for ((x, y) in t.fold) a = a.replace(x, y)
        return a
    }
    fun toBr(s: String) = buildString { for (c in cps(s)) append(str(t.devToBrahmi[c] ?: c)) }
    fun fromBr(s: String) = buildString { for (c in cps(s)) append(str(t.brahmiToDev[c] ?: c)) }

    // ---------- Devanagari -> preferred script ----------
    private fun resolvedScript(l: String): String =
        if (script.isNotEmpty() && l == lang && mode != "lc") script else (t.scripts[l] ?: l)

    private fun tbl(dev: String, tb: ScriptTable): String {
        val a = cps(dev); val o = StringBuilder(); var i = 0
        while (i < a.size) {
            val n = a[i]
            val c = tb.c[n]
            if (c != null) {
                o.append(c)
                val y = if (i + 1 < a.size) a[i + 1] else null
                val mm = if (y != null) tb.m[y] else null
                if (mm != null) { o.append(mm); i++ }
                else if (y == 0x94D) { o.append(tb.s[0x94D] ?: ""); i++ }
                else if (tb.inherent.isNotEmpty() && ((y != null && y != 0) || tb.full)) o.append(tb.inherent)
            } else if (tb.v[n] != null) o.append(tb.v[n])
            else if (tb.s[n] != null) o.append(tb.s[n])
            else if (n in 0x966..0x96F) o.append(str(tb.digitBase + n - 0x966))
            else o.append(str(n))
            i++
        }
        return o.toString()
    }

    fun toScript(devIn: String, l: String): String {
        val sc = resolvedScript(l)
        var dev = devIn
        if (sc == "Tamil" || sc == "Gurmukhi") for ((x, y) in t.fold.take(8)) dev = dev.replace(x, y)
        t.langTable[sc]?.let { return "⁨" + tbl(dev, t.tables[it]!!) + "⁩" }
        val b = t.langOffset[sc] ?: 0x900
        val o = StringBuilder()
        for (c in cps(dev)) {
            var n = c
            if (n < 0x900 || n > 0x97F) { o.append(str(c)); continue }
            if (b > 0xFFFF && n >= 0x964) { o.append(str(c)); continue }
            if (sc == "Tamil") t.tamilFold[n]?.let { n = it }
            o.append(str(b + n - 0x900))
        }
        return o.toString()
    }

    // ---------- numerals ----------
    private fun ashNum(s: String): String {
        val n = s.toIntOrNull() ?: return s
        if (!(n in 1..9999)) return s
        fun d(k: Int) = str(0x11052 + k - 1)
        val j = str(0x1107F)
        val th = n / 1000; val h = n % 1000 / 100; val te = n % 100 / 10; val u = n % 10
        val o = StringBuilder()
        // Unicode 14.1.1: the 100 or 1000 sign comes first, then the number joiner, then the multiplier digit.
        if (th > 0) { o.append(str(0x11065)); if (th > 1) o.append(j).append(d(th)) }
        if (h > 0) { o.append(str(0x11064)); if (h > 1) o.append(j).append(d(h)) }
        if (te > 0) o.append(str(if (te == 1) 0x1105B else 0x1105C + te - 2))
        if (u > 0) o.append(d(u))
        return o.toString()
    }
    private val digits = Regex("[0-9]+")
    fun num2br(s: String) = digits.replace(s) { ashNum(it.value) }

    // ---------- what gets sent / shown ----------
    fun conv(b: String): String = when (mode) {
        "br" -> toBr(num2br(fold(toDev(b))))
        "lc" -> lcConvert(b)
        "pb" -> num2br(b)
        else -> b
    }

    private val isolates = Regex("[\u2068\u2069]")
    private fun clean(s: String) = isolates.replace(s, "")

    /** Local mode. Typed text is held as Devanagari (the pivot) and written out in the chosen script. */
    private fun lcConvert(b: String): String {
        val dev = if (lcIn == "English") toDev(b) else b
        if (lcOut == "English") return if (lcIn == "English") b else clean(toScript(dev, "IAST"))
        return clean(toScript(dev, lcOut))
    }

    /** Languages whose own letters can be used as a typing layout (scripts that share the Unicode Indic block layout). */
    fun nativeLanguages(): List<String> = t.languages.filter { l ->
        val sc = t.scripts[l]; sc != null && (t.langOffset[sc] ?: 0) in 1..0xFFFF
    }
    fun commitText(): String = conv(buf)

    /** How a suggestion is shown: in the script being typed (local letters, Brahmi, English), not in the output script. */
    fun suggestLabel(w: String): String = when {
        mode == "lc" && lcIn != "English" -> clean(toScript(w, lcIn))
        mode == "lc" -> w
        else -> conv(w)
    }

    /** A word written in [lang]'s own script, as the Devanagari letters the keys send (null if that script can't be shifted). */
    fun nativeToDev(w: String, lang: String): String? {
        val sc = t.scripts[lang] ?: return null
        val b = t.langOffset[sc] ?: return null
        if (b !in 1..0xFFFF) return null
        val o = StringBuilder()
        for (c in cps(w)) { if (c in b..(b + 0x7F)) o.append(str(c - b + 0x900)) else return null }
        return o.toString()
    }

    fun preview(): String = when (mode) {
        "br" -> if (buf.isEmpty()) "" else { val d = toDev(buf); toScript(d, lang) + " → " + toBr(num2br(fold(d))) }
        "pb" -> if (buf.isEmpty()) "" else num2br(buf) + " → " + toScript(fromBr(buf), lang)
        "lc" -> when {
            buf.isEmpty() -> ""
            lcIn == "English" && lcOut == "English" -> buf
            lcIn == "English" -> buf + " → " + toScript(toDev(buf), lcOut)
            else -> toScript(buf, lcIn) + " → " + toScript(buf, if (lcOut == "English") "IAST" else lcOut)
        }
        else -> buf
    }

    // ---------- typing rules ----------
    private val voc = Regex("[ऋऌॠॡृॄॢॣ]")
    private val absRe = Regex("[ँः़॒॑ऽॅॆॉॊऍऎऑऒ]")
    private val wRe = Regex("[शषऐऔैौ]")
    private val raRe = Regex("्र|र्")
    private val raMsg = "Not in Ashokan Brahmi: conjuncts with ra, such as kra, tra and rka, cannot be typed."
    private val t2 = mapOf("ऐ" to "ए", "औ" to "ओ", "ै" to "े", "ौ" to "ो")
    private val mt = mapOf(
        0x11006 to 0x11038, 0x11007 to 0x1103A, 0x11008 to 0x1103B, 0x11009 to 0x1103C, 0x1100A to 0x1103D,
        0x1100B to 0x1103E, 0x1100C to 0x1103F, 0x1100D to 0x11040, 0x1100E to 0x11041, 0x1100F to 0x11042,
        0x11010 to 0x11043, 0x11011 to 0x11044, 0x11012 to 0x11045,
    )
    /** What a vowel sign may stand on: a consonant (Brahmi or Devanagari), a nukta, or a roman letter (English keys with the sign row). */
    private fun carriesSign(c: Int) = c in 0x11013..0x11034 || c in 0x0915..0x0939 || c in 0x0958..0x095F || c in 0x0978..0x097F ||
        c == 0x093C || c in 'a'.code..'z'.code || c in 'A'.code..'Z'.code
    private fun isVirama(c: Int) = c == 0x094D || c == 0x11046
    private fun isNasalMark(c: Int) = c in 0x0901..0x0903 || c in 0x11000..0x11002
    private fun isVowelLetter(c: Int) = c in 0x11005..0x11012 || c in 0x0904..0x0914 || c == 0x0960 || c == 0x0961
    private fun isVowelSign(c: Int) = c in 0x11038..0x11045 || c in 0x093E..0x094C || c == 0x0962 || c == 0x0963
    private fun isCons(c: Int) = c in 0x11013..0x11034

    /** Type one key (already upper-cased by the UI when Shift is on). Returns a pop-up or warning to show. */
    fun add(ch: String): AddResult {
        // Signs need a letter in front of them, in every mode: no Indic script writes them on their own.
        //  - a vowel sign: only on a consonant, and only one per letter
        //  - the joiner (virama): only on a consonant
        //  - anusvara, candrabindu, visarga: on a consonant, a vowel sign or a vowel letter
        if (ch.isNotEmpty()) {
            val c = ch.codePointAt(0); val l = lastCp(buf)
            if (isVowelSign(c)) {
                if (l != null && isVowelSign(l)) return AddResult(pop = "A letter takes only one vowel sign.")
                if (l == null || !carriesSign(l)) return AddResult(pop = "A vowel sign must follow a consonant.")
            } else if (isVirama(c)) {
                if (l == null || !carriesSign(l)) return AddResult(pop = "The joiner must follow a consonant.")
            } else if (isNasalMark(c)) {
                if (l == null || !(carriesSign(l) || isVowelSign(l) || isVowelLetter(l))) return AddResult(pop = "This mark must follow a letter.")
            }
        }
        if (mode == "lc") { buf += ch; return AddResult() }
        if (mode == "pb" && smart) {
            val cp = ch.codePointAt(0); val l = lastCp(buf)
            if ((mt[cp] != null || cp == 0x11005) && l != null && isCons(l)) {
                mt[cp]?.let { buf += str(it) }
                return AddResult()
            }
        }
        if (mode == "br") {
            val dn = toDev(buf + ch); val dp = toDev(buf)
            if (voc.containsMatchIn(dn) && !voc.containsMatchIn(dp)) return AddResult(pop = "Not in Ashokan Brahmi: ṛ and ḷ cannot be typed.")
            if (absRe.containsMatchIn(dn) && !absRe.containsMatchIn(dp))
                return AddResult(pop = "Not in Ashokan Pali: visarga, candrabindu, nukta, accents, avagraha and the candra and short vowels cannot be typed.")
        }
        if (mode == "br" || mode == "pb") numberRefusal(ch)?.let { return AddResult(pop = it) }
        if (mode == "br" && raRe.containsMatchIn(toDev(buf + ch)) && !raRe.containsMatchIn(toDev(buf))) return AddResult(pop = raMsg)
        if (mode == "pb") {
            val ra = str(0x1102D); val vir = str(0x11046)
            if ((ch == ra && buf.endsWith(vir)) || (ch == vir && buf.endsWith(ra))) return AddResult(pop = raMsg)
        }
        var warn: String? = null
        if (mode == "br" || mode == "pb") {
            val wa = if (mode == "br") toDev(buf + ch) else fromBr(buf + ch)
            val wb = if (mode == "br") toDev(buf) else fromBr(buf)
            if (wRe.findAll(wa).count() > wRe.findAll(wb).count()) {
                val wc = wRe.findAll(wa).last().value
                val sign = wc == "ै" || wc == "ौ"
                fun lab(c: String) = (if (sign) "◌" else "") + toScript(c, lang)
                val to = t2[wc]
                warn = if (to != null) "Ashokan script treats ${lab(wc)} as ${lab(to)}. You still get the actual ${lab(wc)}."
                else "Post-Ashokan: ${lab(wc)} is not found in Ashokan script. You can still type it."
            }
        }
        buf += ch
        return AddResult(warn = warn)
    }

    private val tooBig = "Ashokan numerals here go up to 9999."

    /** Ashokan Brahmi has no zero and these numerals stop at 9999. Returns the message when the key must be refused. */
    private fun numberRefusal(ch: String): String? {
        if (ch.length == 1 && ch[0] in '0'..'9') {
            val n = (Regex("[0-9]*$").find(buf)!!.value + ch).toLong()
            if (n == 0L) return "Ashokan Brahmi has no zero."
            if (n > 9999) return tooBig
        }
        // Brahmi numeral signs (Pure Brahmi keys): add up the run of signs at the end of the word.
        val c = if (ch.isEmpty()) 0 else ch.codePointAt(0)
        if (c in 0x11052..0x11065 || c == 0x1107F) {
            val run = ArrayList<Int>()
            for (x in cps(buf + ch).reversed()) { if (x in 0x11052..0x11065 || x == 0x1107F) run.add(x) else break }
            if (brahmiNumberValue(run.reversed()) > 9999) return tooBig
        }
        return null
    }

    /** Value of a run of Ashokan numeral signs: signs add up; a digit, the number joiner and 100 or 1000 multiply. */
    private fun brahmiNumberValue(run: List<Int>): Int {
        fun v(c: Int) = when (c) { in 0x11052..0x1105B -> c - 0x11052 + 1; in 0x1105C..0x11063 -> (c - 0x1105C + 2) * 10; 0x11064 -> 100; 0x11065 -> 1000; else -> 0 }
        var total = 0; var i = 0
        while (i < run.size) {
            if (i + 2 < run.size && (run[i] == 0x11064 || run[i] == 0x11065) && run[i + 1] == 0x1107F && run[i + 2] in 0x11052..0x1105A) {
                total += v(run[i]) * v(run[i + 2]); i += 3
            } else { total += v(run[i]); i++ }
        }
        return total
    }

    fun backspace() { if (buf.isNotEmpty()) buf = buf.substring(0, buf.offsetByCodePoints(buf.length, -1)) }
    fun clear() { buf = "" }
    /** Replace the waiting word (used when a suggestion is tapped). */
    fun setWord(w: String) { buf = w }
}
