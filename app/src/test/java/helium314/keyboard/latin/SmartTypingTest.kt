// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import helium314.keyboard.latin.suggestions.SmartTyping
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SmartTypingTest {
    private val words = mapOf("ciano" to 78, "ciao" to 160, "piazza" to 134, "via" to 160, "casa" to 163, "lana" to 100,
        "la" to 200, "a" to 202, "cosa" to 180, "devi" to 160, "fare" to 180, "vado" to 125, "vada" to 125)
    private val lexicon = object : SmartTyping.Lexicon {
        override fun frequency(word: String) = words[word] ?: -1
        override fun frequencyIgnoringCaseAndAccents(word: String) = words[word.lowercase()] ?: -1
        override fun frequencyAfter(prev: String, word: String) = frequency(word)
    }
    private val geometry = SmartTyping.Geometry(108f, 135f).apply {
        listOf("qwertyuiop" to 0, "asdfghjkl" to 54, "zxcvbnm" to 162).forEachIndexed { row, (keys, left) ->
            keys.forEachIndexed { i, c -> addKey(c.code, left + i * 108f, row * 135f, 108f, 135f) }
        }
        addKey(' '.code, 270f, 405f, 540f, 135f)
    }

    @BeforeTest fun setPlaces() =
        SmartTyping.setPlaces(listOf("# commento", "Roma\t5", "Barisciano\t3", "Rocca di Mezzo\t2", "Prato\t4", "La Cassa\t1?", "La Spezia\t4"))

    private fun rank(typed: String, prev: String? = null, known: Boolean = false, candidates: List<String> = emptyList()) =
        SmartTyping.rank(typed, null, null, prev, candidates, known, geometry, lexicon, 1.0)!!

    private fun assertCorrected(expected: String, typed: String, prev: String? = null) {
        val result = rank(typed, prev)
        assertEquals(expected, result.ranked.firstOrNull())
        assertTrue(result.autoCorrect)
    }

    @Test fun `letter instead of space`() {
        assertCorrected("ciano piazza", "cianocpiazza")
        assertCorrected("cosa devi fare", "cosavdevifare")
    }

    @Test fun `missing space and towns`() {
        assertCorrected("via Roma", "viaroma")
        assertCorrected("Barisciano", "barisciano", "a")
        assertCorrected("Rocca di Mezzo", "roccadimezzo", "a")
        assertCorrected("vado a", "vadoa")
    }

    @Test fun `known words are left alone`() = assertFalse(rank("lana", "la", known = true).autoCorrect)

    @Test fun `fixes with previous words`() {
        assertEquals("Rocca di Mezzo", SmartTyping.fixTextBeforeCursor("vado a rocca di mezzo"))
        assertEquals("a Prato", SmartTyping.fixTextBeforeCursor("abito a prato"))
        assertEquals("è stata", SmartTyping.fixTextBeforeCursor("la riunione e stata"))
        assertNull(SmartTyping.fixTextBeforeCursor("vado a Rocca di Mezzo"))
        assertNull(SmartTyping.fixTextBeforeCursor("un bel prato"))
    }

    @Test fun `common words are not towns`() {
        assertNull(SmartTyping.fixTextBeforeCursor("dov'è la cassa"))
        assertNull(SmartTyping.fixTextBeforeCursor("la cassa"))
        assertFalse(rank("cassa", "la", known = true).autoCorrect)
        assertEquals("La Cassa", SmartTyping.fixTextBeforeCursor("abito a la cassa"))
        assertEquals("La Cassa", SmartTyping.fixTextBeforeCursor("comune di la cassa"))
        assertEquals("La Spezia", SmartTyping.fixTextBeforeCursor("bella la spezia"))
    }

    @Test fun `stato can be a noun`() {
        assertNull(SmartTyping.fixTextBeforeCursor("tra mercato e stato"))
        assertNull(SmartTyping.fixTextBeforeCursor("mercato e stato sociale"))
        assertEquals("è stato", SmartTyping.fixTextBeforeCursor("dove e stato"))
        assertEquals("è stato fatto", SmartTyping.fixTextBeforeCursor("il lavoro e stato fatto"))
    }
}
