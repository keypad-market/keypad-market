package io.github.djmcc34.keypadmarket

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchTest {
    private val apps = parseCatalog(File("../catalog/catalog.json").readText())

    private fun names(query: String) = search(apps, query).map { it.name }

    @Test
    fun everyAppIsFoundFirstByItsName() {
        for (app in apps) {
            assertEquals(app.name, names(app.name).first())
            assertEquals(app.name, names(app.name.uppercase().replace(" ", "")).first())
        }
    }

    @Test
    fun everyAppIsFoundWhileItsNameIsTyped() {
        for (app in apps) for (length in 1..app.name.length) {
            assertTrue("${app.name.take(length)} for ${app.name}", app.name in names(app.name.take(length)))
        }
    }

    @Test
    fun everyAppIsFoundWithOneTypoInItsName() {
        for (app in apps) {
            val word = app.name.split(" ").maxBy { it.length }
            if (word.length < 5) continue
            val typos = listOf(word.removeRange(2, 3), word.replaceRange(2, 3, "q"), word.replaceRange(2, 2, "q"))
            for (typo in typos) assertTrue("$typo for ${app.name}", app.name in names(typo))
        }
        assertTrue("Chess" in names("chses"))
    }

    @Test
    fun nameBeatsCategoryBeatsDescription() {
        fun app(name: String, category: String, description: String) =
            StoreApp(name, name, 1, description, 1, "https://x", "", category)
        val list = listOf(
            app("A", "Games", "Has a puzzle"), app("B", "Puzzle", "Fun"), app("Puzzler", "Games", "Fun"),
            app("Puzle", "Games", "Fun"), app("D", "Games", "Fun"),
        )
        assertEquals(listOf("Puzzler", "B", "A", "Puzle"), search(list, "puzzle").map { it.name })
    }

    @Test
    fun caseAccentsAndPunctuationDontMatter() {
        assertEquals(names("solitare"), names("  SÓLITARÉ! "))
        assertEquals(names("board cards"), names("Board & cards"))
        assertTrue(names("board cards").isNotEmpty())
    }

    @Test
    fun allWordsMustMatch() {
        assertEquals("Dog Ear", names("read pdf").first())
        assertEquals(emptyList<String>(), names("chess xylophone"))
        assertEquals(emptyList<String>(), names("qqqqqq"))
        assertEquals(emptyList<String>(), names(" .,"))
    }

    @Test
    fun onlyOneTypoIsForgiven() {
        assertTrue(startsWithTypo("minesweeper", "mimes"))
        assertFalse(startsWithTypo("minesweeper", "mumes"))
        assertEquals(emptyList<String>(), names("pixle dephts"))
        assertEquals(listOf("Pixel Depths"), names("pixle depths"))
    }

    @Test
    fun recentSearchesAreShortAndUnique() {
        assertEquals(listOf("Chess", "b"), addRecent(listOf("b", "chess"), " Chess "))
        assertEquals(listOf("b"), addRecent(listOf("b"), "  "))
        assertEquals(MAX_RECENT, (1..20).fold(emptyList<String>()) { list, i -> addRecent(list, "$i") }.size)
    }
}
