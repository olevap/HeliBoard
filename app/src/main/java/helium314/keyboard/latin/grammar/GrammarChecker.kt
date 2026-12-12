// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.grammar

import android.content.Context
import android.os.Handler
import android.os.Looper
import helium314.keyboard.latin.utils.Log
import org.languagetool.JLanguageTool
import org.languagetool.Languages
import org.languagetool.rules.spelling.SpellingCheckRule
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Tastiera BB: controllo grammaticale offline con LanguageTool (LGPL), per ora solo in italiano.
 * LanguageTool viene caricato al primo controllo in un thread separato (meno di un secondo) e resta in memoria.
 */
object GrammarChecker {
    private const val TAG = "GrammarChecker"
    val SUPPORTED_LANGUAGES = setOf("it")

    class Issue(
        val from: Int,
        val to: Int,
        val message: String,
        val replacements: List<String>,
        val ruleId: String,
        val isSpelling: Boolean,
    )

    private val executor = Executors.newSingleThreadExecutor { r -> Thread(r, "TastieraBB-grammar").apply { isDaemon = true } }
    private val mainHandler = Handler(Looper.getMainLooper())
    private val tools = HashMap<String, JLanguageTool>() // guarded by synchronized(tools); built only on the executor thread

    fun isSupported(locale: Locale) = locale.language.lowercase(Locale.ROOT) in SUPPORTED_LANGUAGES

    fun isLoaded(locale: Locale) = synchronized(tools) { tools.containsKey(locale.language.lowercase(Locale.ROOT)) }

    fun interface Callback {
        /** issues è null se c'è stato un errore */
        fun onResult(issues: List<Issue>?, error: Throwable?)
    }

    /**
     * Carica LanguageTool in background qualche secondo dopo l'avvio della tastiera, così il primo
     * "Controlla frase" è immediato (il caricamento richiede alcuni secondi e circa 30 MB di memoria).
     */
    fun preload(context: Context, locale: Locale) {
        if (!isSupported(locale) || isLoaded(locale)) return
        val appContext = context.applicationContext
        mainHandler.postDelayed({
            executor.execute {
                runCatching { getTool(appContext, locale.language.lowercase(Locale.ROOT)) }
                    .exceptionOrNull()?.let { Log.e(TAG, "grammar preload failed", it) }
            }
        }, 8000)
    }

    /** Controlla [text] in background; [callback] viene chiamato sul thread principale. */
    fun check(context: Context, text: String, locale: Locale, callback: Callback) {
        val appContext = context.applicationContext
        executor.execute {
            val result = runCatching {
                val lt = getTool(appContext, locale.language.lowercase(Locale.ROOT))
                lt.check(text).filterNot { m -> isEmoticon(text, m.rule.id, m.toPos) }.map { m ->
                    Issue(
                        m.fromPos, m.toPos,
                        cleanMessage(m.shortMessage?.takeIf { it.isNotBlank() } ?: m.message),
                        m.suggestedReplacements.take(5),
                        m.rule.id,
                        m.rule is SpellingCheckRule,
                    )
                }
            }
            result.exceptionOrNull()?.let { Log.e(TAG, "grammar check failed", it) }
            mainHandler.post { callback.onResult(result.getOrNull(), result.exceptionOrNull()) }
        }
    }

    private fun getTool(context: Context, language: String): JLanguageTool {
        synchronized(tools) { tools[language] }?.let { return it }
        val lt = JLanguageTool(Languages.getLanguageForShortCode(language))
        val ignore = loadWordList(context, "grammar/anglicismi_$language.txt")
        if (ignore.isNotEmpty()) {
            lt.allActiveRules.filterIsInstance<SpellingCheckRule>().forEach { it.addIgnoreTokens(ignore) }
        }
        synchronized(tools) { tools[language] = lt }
        return lt
    }

    private fun loadWordList(context: Context, asset: String): List<String> = runCatching {
        context.assets.open(asset).bufferedReader(Charsets.UTF_8).useLines { lines ->
            lines.map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
                .flatMap { it.split(' ') }
                .flatMap { listOf(it, it.replaceFirstChar { c -> c.titlecase(Locale.ROOT) }) }
                .distinct().toList()
        }
    }.getOrDefault(emptyList())

    /** ":)" e simili non sono punteggiatura da correggere */
    private fun isEmoticon(text: String, ruleId: String, to: Int): Boolean {
        if (!ruleId.startsWith("WHITESPACE") && !ruleId.startsWith("COMMA")) return false
        val next = text.getOrNull(to) ?: return false
        return next in ")(DPpOo|/\\*3-'"
    }

    private fun cleanMessage(message: String) =
        message.replace("<suggestion>", "«").replace("</suggestion>", "»")
}
