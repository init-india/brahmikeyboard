package org.brahmikeyboard

import org.junit.Assert.assertEquals
import org.junit.Test

class WordBookTest {
    @Test fun suggestsMostUsedFirst() {
        val b = WordBook()
        repeat(3) { b.learn("lc:English", "hello") }; b.learn("lc:English", "help"); repeat(2) { b.learn("lc:English", "helmet") }
        assertEquals(listOf("hello", "helmet", "help"), b.suggest("lc:English", "hel"))
    }
    @Test fun neverSuggestsWhatIsAlreadyTyped() {
        val b = WordBook(); b.learn("br", "नमस्ते")
        assertEquals(emptyList<String>(), b.suggest("br", "नमस्ते")); assertEquals(listOf("नमस्ते"), b.suggest("br", "नम"))
    }
    @Test fun capitalLetterIsKept() {
        val b = WordBook(); b.learn("lc:English", "world")
        assertEquals(listOf("World"), b.suggest("lc:English", "Wo"))
    }
    @Test fun contextsAreSeparate() {
        val b = WordBook(); b.learn("lc:English", "namaste"); b.learn("pb", "\uD804\uDC26\uD804\uDC2B")
        assertEquals(emptyList<String>(), b.suggest("lc:Hindi", "na")); assertEquals(listOf("namaste"), b.suggest("lc:English", "na"))
    }
    @Test fun ignoresNumbersAndOneLetterWords() {
        val b = WordBook(); b.learn("lc:English", "12345"); b.learn("lc:English", "a"); b.learn("lc:English", "two words")
        assertEquals(0, b.size())
    }
    @Test fun survivesSaveAndLoad() {
        val b = WordBook(); repeat(2) { b.learn("lc:Hindi", "भारत") }; b.learn("lc:English", "india")
        val c = WordBook(); c.load(b.serialize())
        assertEquals(listOf("भारत"), c.suggest("lc:Hindi", "भा")); assertEquals(listOf("india"), c.suggest("lc:English", "in"))
    }
    @Test fun keepsOnlyTheMostUsedWhenFull() {
        val b = WordBook(maxPerContext = 20)
        repeat(5) { b.learn("c", "keeper") }
        for (i in 0 until 40) b.learn("c", "word$i")
        assertEquals(true, b.size() <= 20); assertEquals(listOf("keeper"), b.suggest("c", "keep"))
    }
    @Test fun builtInWordsFillTheRowAfterLearnedOnes() {
        val b = WordBook(); repeat(2) { b.learn("lc:English", "hellfire") }
        val dict = listOf("hello", "help", "held", "hell", "world")
        assertEquals(listOf("hellfire", "hello", "help", "held"), b.suggest("lc:English", "hel", 4, dict))
        assertEquals(listOf("Hello", "Help"), b.suggest("lc:Hindi", "He", 2, dict))
    }
    @Test fun builtInWordsNeverRepeatOrEchoTheTypedWord() {
        val b = WordBook(); b.learn("c", "hello")
        assertEquals(listOf("hello", "help"), b.suggest("c", "hel", 5, listOf("hello", "help", "hel")))
    }
}
