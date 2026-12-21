// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.utils

import android.content.Context
import helium314.keyboard.latin.suggestions.SmartTyping

/** Tastiera BB: carica l'elenco dei comuni italiani (assets/places/it.txt) per [SmartTyping]. */
object PlacesLoader {
    @JvmStatic
    @Synchronized
    fun load(context: Context) {
        if (SmartTyping.hasPlaces()) return
        try {
            SmartTyping.setPlaces(context.assets.open("places/it.txt").bufferedReader(Charsets.UTF_8).use { it.readLines() })
        } catch (e: Exception) {
            Log.w("PlacesLoader", "could not load places", e)
        }
    }
}
