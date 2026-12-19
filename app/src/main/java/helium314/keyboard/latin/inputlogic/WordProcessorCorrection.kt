// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.inputlogic

import android.content.Context
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Tastiera BB: correzione automatica in stile word processor.
 *
 * Si applica alla parola appena digitata, quando si preme spazio o punteggiatura:
 *  1. tabella di sostituzioni per la lingua (assets/autocorrect/<lingua>.txt), es. "piu" -> "più",
 *     "perchè" -> "perché", "e'" -> "è", "qual'è" -> "qual è";
 *  2. "DUe MAiuscole iniziali" -> "Due Maiuscole iniziali";
 *  3. bLOC MAIUSC premuto per errore: "cIAO" -> "Ciao".
 * Le maiuscole della parola digitata vengono mantenute nella sostituzione.
 * Il backspace subito dopo annulla la correzione, come per la correzione normale.
 */
object WordProcessorCorrection {
    private val tables = ConcurrentHashMap<String, Map<String, String>>()

    private fun table(context: Context, language: String): Map<String, String> =
        tables.getOrPut(language) {
            runCatching {
                context.assets.open("autocorrect/$language.txt").bufferedReader(Charsets.UTF_8).useLines { lines ->
                    lines.filter { it.isNotBlank() && !it.startsWith("#") }
                        .mapNotNull { l -> l.split('\t').takeIf { it.size >= 2 }?.let { it[0] to it[1] } }
                        .toMap()
                }
            }.getOrDefault(emptyMap())
        }

    /** Carica la tabella in anticipo (in background), così il primo spazio non legge file. */
    fun preload(context: Context, locale: Locale) {
        val language = locale.language.lowercase(Locale.ROOT)
        if (!tables.containsKey(language)) Thread { table(context.applicationContext, language) }.start()
    }

    /**
     * @param isKnownWord true se la parola esiste così com'è nei dizionari (es. "iOS", "mRNA", "Sara"): le
     *   regole sulle maiuscole e la tabella non la toccano
     * @return the corrected word, or null if nothing should change
     */
    fun correct(context: Context, typed: String, locale: Locale, isKnownWord: (String) -> Boolean): String? {
        if (typed.isEmpty() || typed.any { it.isDigit() }) return null
        val language = locale.language.lowercase(Locale.ROOT)

        // 1. replacement table, case-insensitive with case restored
        val lower = typed.lowercase(locale)
        table(context, language)[lower]?.let { replacement ->
            // un nome con la maiuscola che esiste nel dizionario resta com'è: "Sara" non diventa "Sarà"
            if (typed != lower && isKnownWord(typed)) return null
            return applyCase(typed, replacement, locale)
        }

        val letters = typed.count { it.isLetter() }
        if (letters < 3 || !hasMixedCase(typed) || isKnownWord(typed)) return null

        // 2. two initial capitals: "CIao" -> "Ciao" (ma non sigle al plurale come "PCs")
        val rest = typed.substring(2)
        if (typed[0].isUpperCase() && typed[1].isUpperCase() && rest != "s"
            && rest.any { it.isLowerCase() } && rest.none { it.isUpperCase() }) {
            return typed.substring(0, 1) + typed.substring(1).lowercase(locale)
        }

        // 3. accidental caps lock: "cIAOne" no, "cIAONE" -> "Ciaone"; parole corte come "iOS" o "eBAY" escluse
        if (letters >= 5 && typed[0].isLowerCase() && typed.substring(1).all { !it.isLetter() || it.isUpperCase() }) {
            return typed.substring(0, 1).uppercase(locale) + typed.substring(1).lowercase(locale)
        }
        return null
    }

    private fun hasMixedCase(s: String) = s.any { it.isUpperCase() } && s.any { it.isLowerCase() }

    private fun applyCase(typed: String, replacement: String, locale: Locale): String {
        val typedLetters = typed.filter { it.isLetter() }
        return when {
            typedLetters.length > 1 && typedLetters.all { it.isUpperCase() } -> replacement.uppercase(locale)
            typed.firstOrNull()?.isUpperCase() == true ->
                replacement.replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
            else -> replacement
        }
    }
}
