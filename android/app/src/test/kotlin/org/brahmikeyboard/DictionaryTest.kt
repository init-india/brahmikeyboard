package org.brahmikeyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DictionaryTest {
    private fun engine(mode: String) = BrahmiEngine(Tables(File("../../data/tables.json").readText())).also { it.mode = mode; it.lang = "Hindi" }
    private fun words(name: String) = File("../../data/dict/$name.txt").readLines().filter { it.isNotEmpty() }

    @Test fun nativeScriptWordsBecomeTheKeysLetters() {
        val e = engine("br")
        assertEquals("बांला", e.nativeToDev("বাংলা", "Bengali"))
        assertEquals("नमस्ते", e.nativeToDev("नमस्ते", "Hindi"))
        assertEquals(null, e.nativeToDev("hello", "Hindi"))
    }

    @Test fun suggestionsAreShownInTheScriptBeingTyped() {
        val e = engine("lc"); e.lcIn = "Hindi"; e.lcOut = "English"
        assertEquals("हिंसा", e.suggestLabel("हिंसा"))
        e.lcIn = "Bengali"; assertEquals("বাংলা", e.suggestLabel("बांला"))
        e.lcIn = "English"; assertEquals("hello", e.suggestLabel("hello"))
        val br = engine("br"); assertEquals(br.toBr("धम्म"), br.suggestLabel("धम्म"))
    }

    @Test fun everyListHasWords() {
        for (n in listOf("en", "hi", "bn", "ta", "te", "ml", "ashokan")) assertTrue("$n is empty", words(n).size >= 100)
    }

    @Test fun everyAshokanWordCanBeTypedInBrahmiAndPureBrahmiMode() {
        val br = engine("br"); val pb = engine("pb")
        for (w in words("ashokan")) {
            br.clear(); pb.clear()
            for (ch in w.codePoints().toArray()) assertEquals("br $w", null, br.add(String(Character.toChars(ch))).pop)
            for (ch in br.toBr(w).codePoints().toArray()) assertEquals("pb $w", null, pb.add(String(Character.toChars(ch))).pop)
        }
    }

    @Test fun nativeWordsOfEachListConvertToTheKeysLetters() {
        val e = engine("br")
        for ((code, lang) in listOf("hi" to "Hindi", "bn" to "Bengali", "ta" to "Tamil", "te" to "Telugu", "ml" to "Malayalam")) {
            val ok = words(code).count { e.nativeToDev(it, lang) != null }
            assertTrue("$lang: only $ok of ${words(code).size} words convert", ok == words(code).size)
        }
    }
}
