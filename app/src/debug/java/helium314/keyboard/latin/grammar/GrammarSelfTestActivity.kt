// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.grammar

import android.app.Activity
import android.os.Bundle
import android.util.Log
import java.util.Locale

/**
 * Solo nella build debug: prova LanguageTool su Android (usata dal test sull'emulatore in GitHub Actions).
 * adb shell am start -n olevap.tastierabb.debug/helium314.keyboard.latin.grammar.GrammarSelfTestActivity
 */
class GrammarSelfTestActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val text = "Qual'è il problema? Aspetta un pò. A me mi piace il weekend :) Un'amico mi ha mandato un feedback su WhatsApp."
        val start = System.currentTimeMillis()
        Log.i(TAG, "START")
        GrammarChecker.check(this, text, Locale.ITALIAN) { issues, error ->
            if (error != null) {
                Log.e(TAG, "RESULT ERROR $error", error)
            } else {
                Log.i(TAG, "RESULT OK ${issues!!.size} issues in ${System.currentTimeMillis() - start} ms")
                issues.forEach { Log.i(TAG, "ISSUE [${it.ruleId}] '${text.substring(it.from, it.to)}' -> ${it.replacements} : ${it.message}") }
            }
            finish()
        }
    }

    companion object { const val TAG = "TastieraBBGrammar" }
}
