package io.github.djmcc34.keypadmarket

import java.io.File
import java.security.MessageDigest
import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogTest {
    // Unit tests run in the app module folder.
    private val text = File("../catalog/catalog.json").readText()

    @Test
    fun realCatalogParses() {
        assertEquals("io.github.djmcc34.keypadmarket", parseCatalog(text).first().packageName)
    }

    @Test
    fun unsafeEntriesAreRejected() {
        val http = assertThrows(JSONException::class.java) { parseCatalog(text.replace("https://", "http://")) }
        assertTrue("Keypad Market" in http.message!!)
        val sha = parseCatalog(text).first().sha256
        assertThrows(JSONException::class.java) { parseCatalog(text.replace(sha, "abc")) }
        assertThrows(JSONException::class.java) { parseCatalog("<html>") }
    }

    @Test
    fun actionDependsOnInstalledVersion() {
        val app = parseCatalog(text).first().copy(versionCode = 5)
        assertEquals(Action.INSTALL, actionFor(app, null))
        assertEquals(Action.UPDATE, actionFor(app, 4))
        assertEquals(Action.OPEN, actionFor(app, 5))
        assertEquals(Action.OPEN, actionFor(app, 6))
    }

    @Test
    fun storeIsOnlyShownWhenItHasAnUpdate() {
        val (store, game) = parseCatalog(text).take(2).map { it.copy(versionCode = 5) }
        val apps = listOf(store, game)
        fun shown(installed: Long) = visible(apps, mapOf(store.packageName to installed), store.packageName)
        assertEquals(apps, shown(4))
        assertEquals(listOf(game), shown(5))
        assertEquals("Updates: ${store.name}", updateMessage(apps, mapOf(store.packageName to 4L)))
        assertEquals("", updateMessage(apps, mapOf(store.packageName to 5L, game.packageName to 6L)))
    }

    @Test
    fun categoriesAreOptionalAndKeepListOrder() {
        val apps = parseCatalog(text)
        assertEquals(listOf("Keypad Market"), apps.filter { it.category.isEmpty() }.map { it.name })
        assertEquals(listOf(ALL, "Puzzle", "Board & cards", "Action", "Tools"), categories(apps))
        val old = parseCatalog(text.replace("\"category\"", "\"other\""))
        assertEquals(listOf(ALL), categories(old))
    }

    @Test
    fun hexKeepsLeadingZeros() {
        assertEquals("000aff", byteArrayOf(0, 10, -1).toHex())
        assertEquals(64, MessageDigest.getInstance("SHA-256").digest(ByteArray(0)).toHex().length)
    }
}
