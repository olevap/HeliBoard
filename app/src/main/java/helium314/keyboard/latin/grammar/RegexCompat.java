// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.grammar;

import android.util.Log;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Tastiera BB: LanguageTool è scritto per le espressioni regolari di Java desktop, Android usa quelle di ICU.
 * Al momento della compilazione dell'APK le chiamate a Pattern.compile, Pattern.matches e ai metodi regex di String
 * dentro LanguageTool vengono reindirizzate qui (vedi app/build.gradle.kts, RegexCompatFactory).
 * Qui si tolgono le opzioni che ICU non accetta, come "(?U)": su Android le classi di caratteri sono già Unicode.
 * Se un'espressione resta comunque non valida, quella sola regola viene disattivata invece di bloccare tutto.
 */
public final class RegexCompat {
    private static final String TAG = "TastieraBBRegex";
    private static final int UNSUPPORTED_FLAGS = Pattern.UNICODE_CHARACTER_CLASS | Pattern.CANON_EQ;
    private static final Pattern NEVER = Pattern.compile("(?!)");
    private static final Map<String, Pattern> sCache = new ConcurrentHashMap<>();

    private RegexCompat() {}

    public static Pattern compile(final String regex) {
        return compile(regex, 0);
    }

    public static Pattern compile(final String regex, final int flags) {
        final String fixed = sanitize(regex);
        try {
            return Pattern.compile(fixed, flags & ~UNSUPPORTED_FLAGS);
        } catch (PatternSyntaxException e) {
            Log.w(TAG, "regex disabled: " + regex + " (" + e.getDescription() + ")");
            return NEVER;
        }
    }

    public static boolean matches(final String regex, final CharSequence input) {
        return cached(regex).matcher(input).matches();
    }

    // replacements for String methods; the receiver becomes the first parameter
    public static boolean s_matches(final String self, final String regex) {
        return cached(regex).matcher(self).matches();
    }

    public static String s_replaceAll(final String self, final String regex, final String replacement) {
        return cached(regex).matcher(self).replaceAll(replacement);
    }

    public static String s_replaceFirst(final String self, final String regex, final String replacement) {
        return cached(regex).matcher(self).replaceFirst(replacement);
    }

    public static String[] s_split(final String self, final String regex) {
        return s_split(self, regex, 0);
    }

    public static String[] s_split(final String self, final String regex, final int limit) {
        // keep the platform fast path for single plain characters
        if (regex.length() == 1 && ".$|()[{^?*+\\".indexOf(regex.charAt(0)) == -1) return self.split(regex, limit);
        return cached(regex).split(self, limit);
    }

    private static Pattern cached(final String regex) {
        Pattern p = sCache.get(regex);
        if (p == null) {
            p = compile(regex, 0);
            if (sCache.size() < 2000) sCache.put(regex, p);
        }
        return p;
    }

    /** Removes the U flag (UNICODE_CHARACTER_CLASS) from inline flag groups like (?U), (?iU), (?U:...). */
    static String sanitize(final String regex) {
        if (regex == null || regex.indexOf("(?") < 0 || regex.indexOf('U') < 0) return regex;
        final StringBuilder sb = new StringBuilder(regex.length());
        boolean inClass = false;
        final int n = regex.length();
        for (int i = 0; i < n; i++) {
            final char c = regex.charAt(i);
            if (c == '\\' && i + 1 < n) { // escaped char, copy both
                sb.append(c).append(regex.charAt(++i));
                continue;
            }
            if (inClass) {
                if (c == ']') inClass = false;
                sb.append(c);
                continue;
            }
            if (c == '[') {
                inClass = true;
                sb.append(c);
                continue;
            }
            if (c == '(' && i + 1 < n && regex.charAt(i + 1) == '?') {
                int j = i + 2;
                while (j < n && (Character.isLetter(regex.charAt(j)) || regex.charAt(j) == '-')) j++;
                if (j < n && j > i + 2 && (regex.charAt(j) == ')' || regex.charAt(j) == ':')) {
                    final String flags = regex.substring(i + 2, j);
                    if (flags.indexOf('U') >= 0) {
                        final String kept = flags.replace("U", "");
                        final boolean emptyFlags = kept.isEmpty() || kept.equals("-");
                        if (regex.charAt(j) == ')') {
                            if (!emptyFlags) sb.append("(?").append(kept).append(')');
                        } else {
                            sb.append("(?").append(emptyFlags ? "" : kept).append(':');
                        }
                        i = j;
                        continue;
                    }
                }
            }
            sb.append(c);
        }
        return sb.toString();
    }
}
