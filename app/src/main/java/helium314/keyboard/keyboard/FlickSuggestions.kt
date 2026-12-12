// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.TextUtils
import android.text.TextPaint
import androidx.core.graphics.ColorUtils
import helium314.keyboard.latin.InputStyle
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.common.Colors
import helium314.keyboard.latin.suggestions.PunctuationSuggestions
import helium314.keyboard.latin.suggestions.SuggestedWordInfo
import helium314.keyboard.latin.suggestions.SuggestedWords
import java.text.Normalizer

/**
 * Suggerimenti in stile BlackBerry: fino a [MAX_WORDS] parole disegnate sopra il tasto
 * della lettera che viene dopo quella già digitata. Un flick verso l'alto su quel tasto
 * inserisce la parola.
 */
object FlickSuggestions {
    const val MAX_WORDS = 3

    fun interface Picker {
        fun pick(info: SuggestedWordInfo)
    }

    var picker: Picker? = null

    /** lettera minuscola (senza accenti) -> suggerimento */
    private val assigned = LinkedHashMap<Int, SuggestedWordInfo>(MAX_WORDS * 2)

    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; isFakeBoldText = true }
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fretPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    // Dati ricavati dalla tastiera, ricalcolati solo quando cambia tastiera o larghezza
    // (prima venivano ricalcolati a ogni disegno, con molte allocazioni).
    private var cachedKeyboard: Keyboard? = null
    private var cachedWidth = -1
    private var rowLines = FloatArray(0)
    private val letterKeys = HashMap<Int, Key>()

    /** Svuota i suggerimenti. @return true se prima ce n'erano (serve ridisegnare). */
    fun clear(): Boolean {
        if (assigned.isEmpty()) return false
        assigned.clear()
        return true
    }

    /** Aggiorna i suggerimenti. @return true se sono cambiati (serve ridisegnare). */
    fun update(words: SuggestedWords?): Boolean {
        val before = if (assigned.isEmpty()) emptyList() else assigned.map { it.key to it.value.word }
        assigned.clear()
        if (words != null && !words.isEmpty() && words !is PunctuationSuggestions) {
            val style = words.inputStyle
            if (style == InputStyle.TYPING || style == InputStyle.PREDICTION
                || style == InputStyle.BEGINNING_OF_SENTENCE_PREDICTION) fill(words)
        }
        return before.size != assigned.size || before != assigned.map { it.key to it.value.word }
    }

    private fun fill(words: SuggestedWords) {
        val typed = if (words.isPrediction) "" else (words.typedWordInfo?.word ?: "")
        for (i in 0 until words.size) {
            if (assigned.size >= MAX_WORDS) break
            val info = words.getInfo(i)
            if (info.isKindOf(SuggestedWordInfo.KIND_TYPED)) continue
            val word = info.word
            if (word.length <= typed.length || !word.startsWith(typed, ignoreCase = true)) continue
            val next = baseLetter(word.codePointAt(typed.length)) ?: continue
            if (!assigned.containsKey(next)) assigned[next] = info
        }
    }

    private fun baseLetter(codePoint: Int): Int? {
        if (!Character.isLetter(codePoint)) return null
        // le lettere a-z (il caso più comune) non hanno bisogno della normalizzazione
        if (codePoint < 0x80) return Character.toLowerCase(codePoint)
        val s = Normalizer.normalize(String(Character.toChars(codePoint)), Normalizer.Form.NFD)
        if (s.isEmpty()) return null
        return Character.toLowerCase(s.codePointAt(0))
    }

    private fun keyLetter(code: Int): Int? = if (code > 0) baseLetter(code) else null

    fun hasSuggestions() = assigned.isNotEmpty()

    /** Chiamato dal flick verso l'alto. Restituisce true se ha inserito una parola. */
    fun pick(keyCode: Int): Boolean {
        val letter = keyLetter(keyCode) ?: return false
        val info = assigned[letter] ?: return false
        val p = picker ?: return false
        assigned.clear()
        p.pick(info)
        return true
    }

    private fun prepare(keyboard: Keyboard) {
        if (keyboard === cachedKeyboard && keyboard.mOccupiedWidth == cachedWidth) return
        cachedKeyboard = keyboard
        cachedWidth = keyboard.mOccupiedWidth
        val keys = keyboard.sortedKeys
        rowLines = keys.map { it.y }.distinct().sorted().drop(1)
            .map { it - keyboard.mVerticalGap / 2f }.toFloatArray()
        letterKeys.clear()
        if (keyboard.mId.element.isAlphabet) {
            for (key in keys) {
                if (key.label == null) continue
                val letter = keyLetter(key.code) ?: continue
                letterKeys.putIfAbsent(letter, key)
            }
        }
    }

    /** Linee sottili tra le file di tasti ("fret") e parole suggerite sopra i tasti. */
    fun draw(canvas: Canvas, keyboard: Keyboard, colors: Colors, paddingLeft: Int, paddingTop: Int) {
        if (keyboard.sortedKeys.isEmpty()) return
        prepare(keyboard)

        // fret
        fretPaint.color = ColorUtils.setAlphaComponent(colors.get(ColorType.KEY_HINT_TEXT), 70)
        fretPaint.strokeWidth = maxOf(1f, keyboard.mVerticalGap / 4f)
        val left = paddingLeft.toFloat()
        val right = (paddingLeft + keyboard.mOccupiedWidth).toFloat()
        for (y in rowLines) canvas.drawLine(left, paddingTop + y, right, paddingTop + y, fretPaint)

        if (assigned.isEmpty() || letterKeys.isEmpty()) return
        textPaint.color = colors.get(ColorType.KEY_TEXT)
        bgPaint.color = ColorUtils.blendARGB(colors.get(ColorType.KEY_BACKGROUND), colors.get(ColorType.GESTURE_TRAIL), 0.35f)
        for ((letter, info) in assigned) {
            val key = letterKeys[letter] ?: continue
            val textSize = key.height * 0.27f
            textPaint.textSize = textSize
            // le parole lunghe vengono accorciate con "…" invece di coprire mezza tastiera
            val label = TextUtils.ellipsize(info.word, textPaint, key.drawWidth * 2.6f, TextUtils.TruncateAt.END).toString()
            val textWidth = textPaint.measureText(label)
            val cx = paddingLeft + key.drawX + key.drawWidth / 2f
            val top = paddingTop + key.y - textSize * 0.55f
            val padH = textSize * 0.45f
            rect.set(cx - textWidth / 2 - padH, top, cx + textWidth / 2 + padH, top + textSize * 1.35f)
            // tieni la pillola dentro la tastiera
            if (rect.left < left) rect.offset(left - rect.left, 0f)
            if (rect.right > right) rect.offset(right - rect.right, 0f)
            if (rect.top < paddingTop) rect.offset(0f, paddingTop - rect.top)
            canvas.drawRoundRect(rect, rect.height() / 2, rect.height() / 2, bgPaint)
            val baseline = rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2
            canvas.drawText(label, rect.centerX(), baseline, textPaint)
        }
    }
}
