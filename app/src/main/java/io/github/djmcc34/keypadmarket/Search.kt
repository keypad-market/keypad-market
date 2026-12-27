package io.github.djmcc34.keypadmarket

import java.text.Normalizer
import kotlin.math.abs

private val ACCENTS = Regex("\\p{M}+")
private val APOSTROPHES = Regex("['’]")
private val SEPARATORS = Regex("[^\\p{L}\\p{N}]+")

private fun words(text: String): List<String> =
    Normalizer.normalize(text, Normalizer.Form.NFD).replace(ACCENTS, "").lowercase()
        .replace(APOSTROPHES, "").split(SEPARATORS).filter { it.isNotEmpty() }

private const val FIELD = 10 // more than any score within a field
private const val TYPO = 1000 // more than any score without a typo

/**
 * The apps that have every word of the query, best first: by name, then category, then description. Parts of words
 * count, and so does one small typo in the whole query, below everything that matches exactly.
 */
fun search(apps: List<StoreApp>, query: String): List<StoreApp> {
    val wanted = words(query)
    if (wanted.isEmpty()) return emptyList()
    return apps.mapNotNull { app ->
        val fields = listOf(app.name, app.category, app.description).map(::words)
        // "beathopper" and "beat hopper" are both Beat Hopper.
        val joined = fields[0].joinToString("").indexOf(wanted.joinToString(""))
        val score = if (joined == 0) 0 else wanted.sumOf { word ->
            fields.withIndex().minOf { (i, field) -> i * FIELD + (field.minOfOrNull { wordScore(it, word) } ?: NO_MATCH) }
        }
        if (score < 2 * TYPO) app to score else null
    }.sortedBy { it.second }.map { it.first }
}

private const val NO_MATCH = 2 * TYPO

private fun wordScore(word: String, wanted: String): Int = when {
    word == wanted -> 1
    word.startsWith(wanted) -> 2
    wanted in word -> 3
    // In shorter words, one letter off is another word.
    wanted.length >= 4 && startsWithTypo(word, wanted) -> TYPO
    else -> NO_MATCH
}

/** Whether some beginning of the word is one wrong, missing, extra or swapped letter away from what was typed. */
fun startsWithTypo(word: String, typed: String): Boolean =
    (typed.length - 1..minOf(typed.length + 1, word.length)).any { oneOff(word.take(it), typed) }

private fun oneOff(a: String, b: String): Boolean {
    if (abs(a.length - b.length) > 1) return false
    val start = a.commonPrefixWith(b).length
    val restA = a.drop(start)
    val restB = b.drop(start)
    return restA.drop(1) == restB.drop(1) || restA.drop(1) == restB || restA == restB.drop(1) ||
        (restA.length >= 2 && restB.length >= 2 && restA[0] == restB[1] && restA[1] == restB[0] && restA.drop(2) == restB.drop(2))
}

const val MAX_RECENT = 6

/** The newest first, each search once. */
fun addRecent(recent: List<String>, query: String): List<String> {
    val new = query.trim()
    return (listOf(new) + recent.filter { !it.equals(new, ignoreCase = true) }).filter { it.isNotEmpty() }.take(MAX_RECENT)
}
