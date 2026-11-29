// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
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
    private val assigned = LinkedHashMap<Int, SuggestedWordInfo>()

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; isFakeBoldText = true }
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fretPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    fun clear() {
        assigned.clear()
    }

    fun update(words: SuggestedWords?) {
        assigned.clear()
        if (words == null || words.isEmpty() || words is PunctuationSuggestions) return
        val style = words.inputStyle
        if (style != InputStyle.TYPING && style != InputStyle.PREDICTION
            && style != InputStyle.BEGINNING_OF_SENTENCE_PREDICTION) return
        val typed = if (words.isPrediction) "" else (words.typedWordInfo?.word ?: "")
        for (i in 0 until words.size) {
            if (assigned.size >= MAX_WORDS) break
            val info = words.getInfo(i)
            if (info.isKindOf(SuggestedWordInfo.KIND_TYPED)) continue
            val word = info.word
            if (word.length <= typed.length) continue
            if (word.equals(typed, ignoreCase = true)) continue
            if (!word.startsWith(typed, ignoreCase = true)) continue
            val next = baseLetter(word.codePointAt(typed.length)) ?: continue
            if (assigned.containsKey(next)) continue
            assigned[next] = info
        }
    }

    private fun baseLetter(codePoint: Int): Int? {
        if (!Character.isLetter(codePoint)) return null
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

    /** Linee sottili tra le file di tasti ("fret") e parole suggerite sopra i tasti. */
    fun draw(canvas: Canvas, keyboard: Keyboard, colors: Colors, paddingLeft: Int, paddingTop: Int) {
        val keys = keyboard.sortedKeys
        if (keys.isEmpty()) return

        // fret
        val hint = colors.get(ColorType.KEY_HINT_TEXT)
        fretPaint.color = ColorUtils.setAlphaComponent(hint, 70)
        fretPaint.strokeWidth = maxOf(1f, keyboard.mVerticalGap / 4f)
        val rows = keys.map { it.y }.distinct().sorted()
        val left = paddingLeft.toFloat()
        val right = (paddingLeft + keyboard.mOccupiedWidth).toFloat()
        for (rowY in rows.drop(1)) {
            val lineY = paddingTop + rowY - keyboard.mVerticalGap / 2f
            canvas.drawLine(left, lineY, right, lineY, fretPaint)
        }

        if (assigned.isEmpty() || !keyboard.mId.element.isAlphabet) return
        val keyText = colors.get(ColorType.KEY_TEXT)
        val keyBg = colors.get(ColorType.KEY_BACKGROUND)
        val accent = colors.get(ColorType.GESTURE_TRAIL)
        for ((letter, info) in assigned) {
            val key = keys.firstOrNull { keyLetter(it.code) == letter && it.label != null } ?: continue
            val textSize = key.height * 0.27f
            textPaint.textSize = textSize
            textPaint.color = keyText
            val label = info.word
            val textWidth = textPaint.measureText(label)
            val cx = paddingLeft + key.drawX + key.drawWidth / 2f
            val top = paddingTop + key.y - textSize * 0.55f
            val padH = textSize * 0.45f
            rect.set(cx - textWidth / 2 - padH, top, cx + textWidth / 2 + padH, top + textSize * 1.35f)
            // tieni la pillola dentro la tastiera
            if (rect.left < left) rect.offset(left - rect.left, 0f)
            if (rect.right > right) rect.offset(right - rect.right, 0f)
            if (rect.top < paddingTop) rect.offset(0f, paddingTop - rect.top)
            bgPaint.color = ColorUtils.blendARGB(keyBg, accent, 0.35f)
            canvas.drawRoundRect(rect, rect.height() / 2, rect.height() / 2, bgPaint)
            val baseline = rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2
            canvas.drawText(label, rect.centerX(), baseline, textPaint)
        }
    }
}
