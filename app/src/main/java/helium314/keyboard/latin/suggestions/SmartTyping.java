// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.suggestions;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Tastiera BB: sceglie la parola giusta tra i candidati del motore, soprattutto quando manca uno spazio.
 * <p>
 * Ogni candidato ha un costo = quanto è rara la parola nel contesto + quanto è improbabile l'errore di
 * battitura che la spiega. Gli errori si pesano con la posizione vera dei tocchi: "cosavdevi" diventa
 * "cosa devi" perché la v tocca la barra spaziatrice. Ai candidati del motore si aggiungono le
 * separazioni trovate qui ("viaroma" -> "via Roma", "cianocpiazza" -> "ciano piazza") e i comuni italiani.
 * <p>
 * Nessuna dipendenza da Android, così si può provare su PC (vedi tools/typing-bench).
 */
public final class SmartTyping {
    private SmartTyping() {}

    /** Accesso ai dizionari. Le frequenze vanno da 0 a 255, -1 se la parola non c'è. */
    public interface Lexicon {
        int frequency(String word);
        /** frequenza massima ignorando maiuscole e accenti */
        int frequencyIgnoringCaseAndAccents(String word);
        /** frequenza della parola dopo prev, uguale o minore di frequency() se la coppia non è nota */
        int frequencyAfter(String prev, String word);
    }

    /** Posizione dei tasti, in pixel. */
    public static final class Geometry {
        final Map<Integer, float[]> centers = new HashMap<>();
        final float keyWidth, keyHeight;
        float spaceLeft, spaceRight = -1, spaceTop;

        public Geometry(float keyWidth, float keyHeight) {
            this.keyWidth = keyWidth;
            this.keyHeight = keyHeight;
        }

        public void addKey(int code, float x, float y, float width, float height) {
            if (code == ' ') {
                spaceLeft = x;
                spaceRight = x + width;
                spaceTop = y;
            } else if (Character.isLetter(code)) {
                centers.put(Character.toLowerCase(code), new float[]{x + width / 2, y + height / 2});
            }
        }
    }

    public static final class Result {
        /** candidati dal migliore al peggiore; vuoto se non c'è nulla di meglio della parola digitata */
        public final List<String> ranked;
        /** true se il primo candidato è abbastanza sicuro da sostituire la parola digitata */
        public final boolean autoCorrect;

        Result(List<String> ranked, boolean autoCorrect) {
            this.ranked = ranked;
            this.autoCorrect = autoCorrect;
        }
    }

    // ---- pesi, regolati con tools/typing-bench -------------------------------------------------
    static double RARITY = 0.092;             // costo per punto di frequenza
    static double BIGRAM_BONUS = 1.2;       // coppia di parole nota
    static double UNKNOWN_BASE = 11, UNKNOWN_PER_LETTER = 1.7; // parola digitata che non esiste
    static double EXTRA = 6.5, EXTRA_DOUBLE = 3.8, MISSING = 4.5, MISSING_DOUBLE = 2.4, SWAP = 3.3;
    static double ACCENT = 0.8, WRONG_ACCENT = 2, APOSTROPHE = 2, CAPITAL = 0.8, ACRONYM = 3;
    static double TOUCH = 0.3, TOUCH_BASE = 0.6, TOUCH_MAX = 12;
    static double SPACE_MISSING = 5.5, SPACE_TOUCHED = 1.6, SPACE_TOUCH_SIGMA = 0.28;
    static double MARGIN_UNKNOWN = 0.65, MARGIN_KNOWN = 4.5;
    static double SHORT_WORD = 2;           // parole di 1-2 lettere insolite dentro una separazione
    static double ONE_LETTER = 1.5;         // "i" e "o" dentro una separazione: quasi sempre un tasto sbagliato
    static double EXACT_SPLIT = 4.5;        // vantaggio di una separazione che lascia intatte tutte le lettere
    static double EXACT_REPLACED = 1.5;     // un po' meno se una lettera è stata presa per spazio
    static double EXACT_STREET = 4;         // in più se c'è "via", "piazza"...: "viadeimille"
    private static final int EXACT_MIN_FREQUENCY = 70;
    static double NOT_A_NAME = 12;
    static double WANTED_CAPITAL = 6;       // maiuscola scritta apposta a metà frase: probabile nome proprio
    static double STREET_NAME_BONUS = 2.5;

    private static final double IMPOSSIBLE = 1e6;
    private static final int MAX_SEGMENT = 24;

    private static final Set<String> STREETS = new HashSet<>(Arrays.asList("via", "viale", "piazza", "piazzale",
            "piazzetta", "corso", "largo", "vicolo", "strada", "contrada", "località", "frazione", "borgo",
            "salita", "lungomare", "circonvallazione", "traversa", "vico", "rione", "quartiere"));
    /** dopo queste parole è facile trovare un luogo */
    private static final Set<String> BEFORE_PLACE = new HashSet<>(Arrays.asList("a", "ad", "da", "di", "per", "tra",
            "fra", "verso", "comune", "città", "provincia", "paese", "stazione", "aeroporto", "ospedale", "in"));
    /** "abito a", "vado a": quello che segue è un luogo */
    private static final Set<String> MOVING = new HashSet<>(Arrays.asList("abito", "abita", "abitiamo", "abitano",
            "abitare", "vivo", "vive", "viviamo", "vivono", "vivere", "vado", "vai", "va", "andiamo", "vanno", "andare",
            "andato", "andata", "andati", "sono", "siamo", "nato", "nata", "arrivo", "arriva", "arrivi", "arriviamo",
            "arrivato", "arrivata", "arrivati", "lavoro", "lavora", "lavorare", "torno", "torna", "torniamo", "tornare",
            "fino", "vicino", "residente", "parto", "partiamo", "parte", "passo", "stato", "stata", "stati"));
    /** parole di 1-2 lettere che possono stare in una separazione */
    private static final Set<String> SHORT = new HashSet<>(Arrays.asList("a", "e", "è", "o", "i", "ad", "ai", "al",
            "ce", "ci", "da", "di", "ed", "fa", "fu", "già", "ha", "ho", "il", "in", "io", "la", "le", "li", "lì",
            "là", "lo", "ma", "me", "mi", "ne", "né", "no", "se", "sé", "si", "sì", "so", "sa", "sta", "su", "te",
            "ti", "tu", "un", "va", "ve", "vi", "do", "dà", "dì", "ok", "po"));
    /** dopo queste parole "e" è quasi sempre "è" */
    private static final Set<String> BEFORE_VERB = new HashSet<>(Arrays.asList("non", "mi", "ti", "ci", "vi", "gli",
            "ne", "lo", "chi", "qual", "dov", "com", "cos"));
    /** dopo queste parole "e stato" è sempre "è stato" */
    private static final Set<String> BEFORE_HAS_BEEN = new HashSet<>(Arrays.asList("non", "mi", "ti", "ci", "vi", "gli",
            "ne", "lui", "chi", "che", "cosa", "come", "dove", "quando", "perché", "questo", "quello", "c'", "ce", "se",
            "mai", "sempre", "già", "poi", "anche", "ieri", "oggi", "invece", "forse"));
    private static final Set<String> AFTER_HAS_BEEN = new HashSet<>(Arrays.asList("un", "uno", "una", "molto", "bello",
            "bellissimo", "brutto", "bravo", "bravissimo", "difficile", "facile", "davvero", "proprio", "fatto", "detto",
            "messo", "preso", "scritto", "letto", "visto", "chiuso", "aperto", "deciso", "scelto", "risolto", "rimosso",
            "perso", "speso", "corretto", "rotto", "ucciso", "trasmesso", "ammesso", "promosso", "prodotto", "tolto"));
    /** nomi comuni che dopo "via", "piazza"... diventano il nome della strada */
    private static final Map<String, String> STREET_NAMES = new HashMap<>();
    static {
        for (String name : new String[]{"Duomo", "Nazionale", "Risorgimento", "Repubblica", "Indipendenza", "Libertà",
                "Vittoria", "San", "Santa", "Santo", "Unità", "Dante", "Verdi", "Rossi", "Leopardi", "Municipio"})
            STREET_NAMES.put(name.toLowerCase(Locale.ITALIAN), name);
    }

    // ---- comuni ---------------------------------------------------------------------------------
    private static final class Place {
        final String name;
        final int frequency;
        Place(String name, int frequency) {
            this.name = name;
            this.frequency = frequency;
        }
    }

    /** chiave senza spazi, accenti e apostrofi ("poggiopicenze", "laquila") */
    private static volatile Map<String, Place> places = Collections.emptyMap();
    /** parole dei comuni con più parole: "poggio picenze" -> "Picenze" */
    private static volatile Map<String, String> placeParts = Collections.emptyMap();
    /** comuni di più parole, in minuscolo: "rocca di mezzo" -> "Rocca di Mezzo" */
    private static volatile Map<String, String> longPlaces = Collections.emptyMap();
    /** comuni di più parole che sono anche parole comuni: "la cassa", "oltre il colle" */
    private static volatile Set<String> ambiguousPlaces = Collections.emptySet();
    private static final int[] PLACE_FREQUENCY = {75, 88, 100, 114, 130, 145};

    /** Righe "nome TAB importanza (0-5)", più "?" se il nome è fatto di parole comuni; quelle che iniziano con # sono commenti. */
    public static void setPlaces(Collection<String> lines) {
        final Map<String, Place> byKey = new HashMap<>(lines.size() * 2);
        final Map<String, String> parts = new HashMap<>();
        final Map<String, String> longNames = new HashMap<>();
        final Set<String> ambiguous = new HashSet<>();
        for (String line : lines) {
            final int tab = line.indexOf('\t');
            if (tab <= 0 || line.charAt(0) == '#') continue;
            final String name = line.substring(0, tab);
            final int rank = Math.max(0, Math.min(5, line.charAt(tab + 1) - '0'));
            byKey.put(placeKey(name), new Place(name, PLACE_FREQUENCY[rank]));
            final String[] words = name.split(" ");
            if (words.length > 1) longNames.put(strip(name), name);
            if (line.endsWith("?")) ambiguous.add(strip(name));
            if (words.length > 2 && words[0].startsWith("San")) { // "San Demetrio ne' Vestini" si scrive San Demetrio
                final String shortName = words[0] + " " + words[1];
                byKey.putIfAbsent(placeKey(shortName), new Place(shortName, PLACE_FREQUENCY[rank]));
                longNames.putIfAbsent(strip(shortName), shortName);
            }
            for (int i = 1; i < words.length && !line.endsWith("?"); i++) {
                if (Character.isUpperCase(words[i].charAt(0)))
                    parts.put(strip(words[i - 1]) + " " + strip(words[i]), words[i]);
            }
        }
        places = byKey;
        placeParts = parts;
        ambiguousPlaces = ambiguous;
        longPlaces = longNames;
    }

    /**
     * Come {@link #fixWithPreviousWords}, partendo dal testo prima del cursore.
     * @return il testo da mettere al posto di altrettanti caratteri prima del cursore, o null
     */
    public static String fixTextBeforeCursor(String text) {
        int end = text.length();
        final List<String> words = new ArrayList<>(4); // dalla più vicina al cursore
        for (int i = text.length() - 1; i >= -1 && words.size() < 4; i--) {
            final char c = i < 0 ? ' ' : text.charAt(i);
            if (Character.isLetter(c) || c == '\'') continue;
            if (i + 1 == end) break; // due separatori di fila
            words.add(text.substring(i + 1, end));
            if (c != ' ') break;
            end = i;
        }
        if (words.size() < 2) return null;
        final String fixed = fixWithPreviousWords(words.get(0), words.subList(1, words.size()));
        return fixed == null || fixed.length() > text.length() || text.endsWith(fixed) ? null : fixed;
    }

    /**
     * Correzioni che riguardano anche le parole prima di quella appena scritta: comuni di più parole
     * ("rocca di mezzo" -> "Rocca di Mezzo") e "e stata" -> "è stata".
     * @param previousWords parole precedenti, dalla più vicina
     * @return il testo giusto, con lo stesso numero di lettere, o null se non c'è nulla da cambiare
     */
    public static String fixWithPreviousWords(String typed, List<String> previousWords) {
        if (previousWords.size() > 1 && "e".equals(previousWords.get(0)) && previousWords.get(1) != null
                && (typed.equals("stata") || (typed.equals("stato") || typed.equals("stati"))
                    && BEFORE_HAS_BEEN.contains(previousWords.get(1).toLowerCase(Locale.ITALIAN))))
            return "è " + typed;
        // "mercato e stato" può essere giusto: dopo un nome si decide con la parola che segue, "il lavoro e stato fatto"
        if (previousWords.size() > 2 && "stato".equals(previousWords.get(0)) && "e".equals(previousWords.get(1))
                && previousWords.get(2) != null && isAfterHasBeen(typed))
            return "è stato " + typed;
        // città che sono anche parole comuni: "abito a prato", "comune di fossa"
        if (previousWords.size() > 1 && previousWords.get(0) != null && previousWords.get(1) != null) {
            final Place place = places.get(placeKey(typed));
            if (place != null && place.name.toLowerCase(Locale.ITALIAN).equals(typed)) {
                final String near = previousWords.get(0), far = previousWords.get(1).toLowerCase(Locale.ITALIAN);
                if ((near.equals("a") || near.equals("ad") || near.equals("da")) && MOVING.contains(far) && place.frequency >= 114
                        || near.equals("di") && (far.equals("comune") || far.equals("provincia") || far.equals("sindaco")))
                    return near + " " + place.name;
            }
        }
        final Map<String, String> names = longPlaces;
        if (names.isEmpty() || typed.length() < 2) return null;
        String text = typed;
        String found = null;
        for (int i = 0; i < Math.min(3, previousWords.size()); i++) {
            final String word = previousWords.get(i);
            if (word == null || word.isEmpty()) break;
            text = word + " " + text;
            final String name = names.get(strip(text));
            if (name == null || name.equals(text)) continue;
            if (ambiguousPlaces.contains(strip(text)) && !isPlaceContext(previousWords, i + 1)) continue;
            found = name;
        }
        return found;
    }

    /** true se le parole da index in poi annunciano di sicuro un luogo: "a", "da", "via", "comune di" */
    private static boolean isPlaceContext(List<String> previousWords, int index) {
        final String near = index < previousWords.size() ? previousWords.get(index) : null;
        if (near == null) return false;
        final String before = near.toLowerCase(Locale.ITALIAN);
        if (before.equals("a") || before.equals("ad") || before.equals("da") || STREETS.contains(before)) return true;
        final String far = index + 1 < previousWords.size() ? previousWords.get(index + 1) : null;
        return before.equals("di") && "comune".equalsIgnoreCase(far);
    }

    /** parole che possono seguire "è stato" ma non il nome "stato": "fatto", "deciso", "bello", "un" */
    private static boolean isAfterHasBeen(String word) {
        return AFTER_HAS_BEEN.contains(word)
                || word.length() > 4 && (word.endsWith("ato") || word.endsWith("uto") || word.endsWith("ito"));
    }

    public static boolean hasPlaces() {
        return !places.isEmpty();
    }

    /** true se la parola è un comune (di una sola parola), scritto con o senza maiuscola */
    public static boolean isPlace(String word) {
        final Place p = places.get(placeKey(word));
        return p != null && p.name.equalsIgnoreCase(word);
    }

    public static boolean expectsPlace(String previousWord) {
        if (previousWord == null) return false;
        final String prev = previousWord.toLowerCase(Locale.ITALIAN);
        return BEFORE_PLACE.contains(prev) || STREETS.contains(prev);
    }

    // ---- scelta ---------------------------------------------------------------------------------

    /**
     * @param typed parola digitata, senza spazi
     * @param xs ys posizione dei tocchi, un elemento per carattere; negativo se non si conosce
     * @param previousWord parola prima, null a inizio frase
     * @param engineCandidates parole proposte dal motore, dalla migliore
     * @param isKnown true se la parola digitata è valida (dizionario, contatti, parole imparate)
     * @param caution 1 = normale; più alto = corregge meno
     * @return null se qui non si applica (numeri, simboli, una sola lettera): vale la logica normale
     */
    public static Result rank(String typed, int[] xs, int[] ys, String previousWord, List<String> engineCandidates,
                              boolean isKnown, Geometry geometry, Lexicon lexicon, double caution) {
        final Result nothing = new Result(Collections.emptyList(), false);
        final int length = typed.length();
        if (length == 1 && Character.isLetter(typed.charAt(0))) {
            // una lettera sola non si corregge, tranne "e" dove può stare solo il verbo: "non e", "mi e"
            final boolean verb = typed.equals("e") && previousWord != null && BEFORE_VERB.contains(previousWord.toLowerCase(Locale.ITALIAN));
            return verb ? new Result(Collections.singletonList("è"), true) : nothing;
        }
        if (length < 2 || length >= 48 || typed.charAt(length - 1) == '\'') return null;
        for (int i = 0; i < length; i++) {
            final char c = typed.charAt(i);
            if (!Character.isLetter(c) && c != '\'') return null;
        }
        if (typed.equals(typed.toUpperCase(Locale.ITALIAN))) { // tutto maiuscolo: si ragiona in minuscolo
            final List<String> candidates = new ArrayList<>(engineCandidates.size());
            for (String c : engineCandidates) candidates.add(c.toLowerCase(Locale.ITALIAN));
            final Result r = rank(typed.toLowerCase(Locale.ITALIAN), xs, ys, previousWord, candidates, isKnown, geometry, lexicon, caution);
            if (r == null) return null;
            final Set<String> upper = new java.util.LinkedHashSet<>();
            for (String word : r.ranked) upper.add(word.toUpperCase(Locale.ITALIAN));
            upper.remove(typed);
            return new Result(new ArrayList<>(upper), r.autoCorrect && !upper.isEmpty());
        }
        final String lower = typed.toLowerCase(Locale.ITALIAN);
        final String prev = previousWord == null || previousWord.isEmpty() ? null : previousWord;
        final Costs costs = new Costs(lexicon, prev, Character.isUpperCase(typed.charAt(0)), isKnown);

        final Map<String, Double> scored = new LinkedHashMap<>();
        for (String candidate : engineCandidates) {
            if (candidate.equals(typed) || scored.containsKey(candidate)) continue;
            scored.put(candidate, candidateCost(typed, lower, xs, ys, candidate, geometry, costs));
        }
        // comune scritto attaccato, in minuscolo o con una lettera al posto dello spazio
        for (Place place : findPlaces(lower, xs, ys, geometry)) {
            scored.computeIfAbsent(place.name, n -> candidateCost(typed, lower, xs, ys, n, geometry, costs));
        }
        final String part = prev == null ? null : placeParts.get(strip(prev) + " " + strip(lower));
        if (part != null) scored.put(part, 6 + (typed.equals(lower) ? CAPITAL : 0));
        final String streetName = prev != null && STREETS.contains(prev.toLowerCase(Locale.ITALIAN)) ? STREET_NAMES.get(lower) : null;
        if (streetName != null && !streetName.equals(typed)) return new Result(Collections.singletonList(streetName), true);
        if (!isKnown && length >= 4) {
            for (String found : split(lower, xs, ys, geometry, costs)) {
                final String split = !Character.isUpperCase(typed.charAt(0)) ? found
                        : Character.toUpperCase(found.charAt(0)) + found.substring(1);
                scored.computeIfAbsent(split, s -> candidateCost(typed, lower, xs, ys, s, geometry, costs));
            }
        }
        scored.remove(typed);
        final boolean wantedCapital = prev != null && Character.isUpperCase(typed.charAt(0)) && !typed.equals(typed.toUpperCase(Locale.ITALIAN));
        if (wantedCapital) { // un nome scritto apposta con la maiuscola può diventare solo un altro nome
            for (Map.Entry<String, Double> e : scored.entrySet()) {
                final int end = e.getKey().indexOf(' ');
                if (!costs.isName(end < 0 ? e.getKey() : e.getKey().substring(0, end))) e.setValue(e.getValue() + NOT_A_NAME);
            }
        }
        if (scored.isEmpty()) return nothing;

        final List<Map.Entry<String, Double>> order = new ArrayList<>(scored.entrySet());
        order.sort((a, b) -> Double.compare(a.getValue(), b.getValue())); // stabile: a parità vale l'ordine del motore
        final List<String> ranked = new ArrayList<>(order.size());
        for (Map.Entry<String, Double> e : order) if (e.getValue() < IMPOSSIBLE) ranked.add(e.getKey());
        if (ranked.isEmpty()) return nothing;

        final double unknownCost = UNKNOWN_BASE + UNKNOWN_PER_LETTER * length + (wantedCapital ? -WANTED_CAPITAL : 0);
        final double typedCost = isKnown ? Math.min(costs.word(typed, prev), unknownCost) : unknownCost;
        final double margin = (isKnown ? MARGIN_KNOWN : MARGIN_UNKNOWN) * caution;
        return new Result(ranked, order.get(0).getValue() + margin < typedCost);
    }

    /** Rarità delle parole nel contesto, con memoria per non interrogare due volte il dizionario. */
    private static final class Costs {
        final Lexicon lexicon;
        final String prev;
        final HashMap<String, Integer> frequencies = new HashMap<>();
        final HashMap<String, Integer> looseFrequencies = new HashMap<>();

        final boolean typedCapital, typedKnown;

        Costs(Lexicon lexicon, String prev, boolean typedCapital, boolean typedKnown) {
            this.typedKnown = typedKnown;
            this.typedCapital = typedCapital;
            this.lexicon = lexicon;
            this.prev = prev;
        }

        int frequency(String word) {
            return frequencies.computeIfAbsent(word, lexicon::frequency);
        }

        int looseFrequency(String word) {
            return looseFrequencies.computeIfAbsent(word, lexicon::frequencyIgnoringCaseAndAccents);
        }

        boolean allCommon(String phrase) {
            for (String w : phrase.split(" ")) if (frequency(w) < EXACT_MIN_FREQUENCY && !places.containsKey(placeKey(phrase))) return false;
            return true;
        }

        boolean isName(String word) {
            final String capital = Character.toUpperCase(word.charAt(0)) + word.substring(1);
            final Place place = places.get(placeKey(word));
            return frequency(capital) > 0 || place != null && place.name.equals(capital);
        }

        double word(String word, String before) {
            int f = frequency(word);
            final Place place = places.get(placeKey(word));
            final String beforeLower = before == null ? "" : before.toLowerCase(Locale.ITALIAN);
            final boolean street = STREETS.contains(beforeLower);
            if (place != null && place.name.equals(word)) {
                // dopo "a", "da", "via"... un comune vale molto di più; altrove i paesini non rubano il posto alle parole
                final int inContext = street || BEFORE_PLACE.contains(beforeLower) ? 25 : place.frequency >= 114 ? 5 : -15;
                f = Math.max(f, place.frequency) + inContext;
            }
            if (typedCapital && Character.isUpperCase(word.charAt(0))) { // "Europea", "Lei": a inizio frase o in un nome
                final int lower = frequency(word.toLowerCase(Locale.ITALIAN));
                if (lower > 0) f = Math.max(f, lower - 5);
            }
            if (f < 0) return 21; // non dovrebbe succedere: candidato senza frequenza (parole imparate, contatti)
            double cost = 3.7 + RARITY * (202 - Math.min(f, 202));
            if (before != null) {
                final int after = lexicon.frequencyAfter(before, word);
                if (after > f) cost = Math.min(cost, 3.7 + RARITY * (202 - Math.min(after, 202))) - BIGRAM_BONUS;
            }
            if (street && Character.isUpperCase(word.charAt(0))) cost -= STREET_NAME_BONUS;
            return Math.max(cost, 1);
        }

        /** costo di una o più parole separate da spazi */
        double phrase(String phrase) {
            final Place place = places.get(placeKey(phrase));
            if (place != null && place.name.equals(phrase)) return word(phrase, prev);
            double sum = 0;
            String before = prev;
            int start = 0;
            while (start < phrase.length()) {
                int end = phrase.indexOf(' ', start);
                if (end < 0) end = phrase.length();
                if (end > start) {
                    final String w = phrase.substring(start, end);
                    sum += word(w, before);
                    if (phrase.length() > end - start) sum += shortWordCost(w);
                    before = w;
                }
                start = end + 1;
            }
            return sum;
        }
    }

    /** le parole cortissime rendono separabile quasi tutto: contano solo se plausibili */
    private static double shortWordCost(String word) {
        if (word.length() > 2) return 0;
        if (!SHORT.contains(word)) return SHORT_WORD;
        return word.equals("i") || word.equals("o") ? ONE_LETTER : 0;
    }

    private static double candidateCost(String typed, String lower, int[] xs, int[] ys, String candidate,
                                        Geometry geometry, Costs costs) {
        double cost = costs.phrase(candidate) + typingCost(lower, xs, ys, candidate, geometry);
        if (!costs.typedKnown && candidate.indexOf(' ') > 0 && costs.allCommon(candidate)) {
            final int replacedLetters = lettersReplacedBySpaces(lower, candidate);
            if (replacedLetters >= 0) // "viaventi" è più "via venti" che "via enti"
                cost -= EXACT_SPLIT - (replacedLetters > 0 ? EXACT_REPLACED : 0) + (hasStreet(candidate) ? EXACT_STREET : 0);
        }
        // maiuscole che l'utente non ha scritto
        final boolean typedCapital = Character.isUpperCase(typed.charAt(0));
        boolean first = true;
        for (String word : candidate.split(" ")) {
            if (word.isEmpty()) continue;
            if (word.length() > 1 && word.equals(word.toUpperCase(Locale.ITALIAN)) && !typed.equals(typed.toUpperCase(Locale.ITALIAN)))
                cost += ACRONYM;
            else if (Character.isUpperCase(word.charAt(0)) && !(first && typedCapital))
                cost += CAPITAL;
            first = false;
        }
        return cost;
    }

    /**
     * Mentre si scrivono le prime lettere, mette davanti le parole che seguono spesso quella precedente e i
     * comuni più grandi dopo "a", "da", "via"...
     * @param completions candidati del motore, dal migliore
     * @param afterPrevious parole che di solito seguono la precedente, dalla più probabile
     */
    public static List<String> orderCompletions(String typed, String previousWord, List<String> completions,
                                                List<String> afterPrevious) {
        final String lower = typed.toLowerCase(Locale.ITALIAN);
        final Set<String> result = new java.util.LinkedHashSet<>();
        int taken = 0;
        for (String word : afterPrevious) {
            if (taken >= CONTEXT_FIRST) break;
            if (word.length() > typed.length() && word.toLowerCase(Locale.ITALIAN).startsWith(lower)) {
                result.add(word);
                taken++;
            }
        }
        if (expectsPlace(previousWord)) {
            for (String word : completions) {
                final Place p = word.length() > typed.length() ? places.get(placeKey(word)) : null;
                if (p != null && p.name.equals(word) && p.frequency >= 114) result.add(word);
            }
        }
        result.addAll(completions);
        return new ArrayList<>(result);
    }
    static int CONTEXT_FIRST = 2;

    // ---- quanto è probabile digitare "typed" volendo scrivere "candidate" --------------------------

    static double typingCost(String typed, int[] xs, int[] ys, String candidate, Geometry g) {
        final String wanted = candidate.toLowerCase(Locale.ITALIAN);
        final int n = typed.length(), m = wanted.length();
        final double[][] d = new double[n + 1][m + 1];
        for (int i = 0; i <= n; i++) {
            for (int j = 0; j <= m; j++) {
                if (i == 0 && j == 0) continue;
                double best = IMPOSSIBLE;
                if (i > 0 && j > 0) {
                    best = d[i - 1][j - 1] + touchCost(typed.charAt(i - 1), at(xs, i - 1), at(ys, i - 1), wanted.charAt(j - 1), g);
                    if (i > 1 && j > 1 && typed.charAt(i - 1) != typed.charAt(i - 2)
                            && sameLetter(typed.charAt(i - 1), wanted.charAt(j - 2))
                            && sameLetter(typed.charAt(i - 2), wanted.charAt(j - 1)))
                        best = Math.min(best, d[i - 2][j - 2] + SWAP);
                }
                if (i > 0) // lettera di troppo
                    best = Math.min(best, d[i - 1][j] + (i > 1 && typed.charAt(i - 1) == typed.charAt(i - 2) ? EXTRA_DOUBLE : EXTRA));
                if (j > 0) { // lettera mancante
                    final char c = wanted.charAt(j - 1);
                    final double missing = c == ' ' ? SPACE_MISSING : c == '\'' || c == '-' ? APOSTROPHE
                            : j > 1 && wanted.charAt(j - 2) == c ? MISSING_DOUBLE : MISSING;
                    best = Math.min(best, d[i][j - 1] + missing);
                }
                d[i][j] = best;
            }
        }
        return d[n][m];
    }

    private static boolean hasStreet(String phrase) {
        for (String word : phrase.split(" ")) if (STREETS.contains(word.toLowerCase(Locale.ITALIAN))) return true;
        return false;
    }

    /**
     * Se tolti gli spazi il testo è quello digitato, accenti a parte: quante lettere stanno al posto di uno spazio.
     * -1 se cambia anche altro.
     */
    private static int lettersReplacedBySpaces(String typed, String candidate) {
        final String wanted = candidate.toLowerCase(Locale.ITALIAN);
        int i = 0, replaced = 0;
        for (int j = 0; j < wanted.length(); j++) {
            final char c = wanted.charAt(j);
            if (c == ' ') {
                // lettera al posto dello spazio, se dopo il testo riprende
                if (j + 1 < wanted.length() && i + 1 < typed.length() && !matches(typed, i, wanted, j + 1)
                        && matches(typed, i + 1, wanted, j + 1)) {
                    // "lana" non è "la a": con una lettera cambiata servono parole vere da tutte e due le parti
                    if (j + 2 >= wanted.length() || wanted.charAt(j + 2) == ' ' || j < 2 || wanted.charAt(j - 2) == ' ') return -1;
                    i++;
                    replaced++;
                }
            } else if (i < typed.length() && sameLetter(typed.charAt(i), c)) {
                i++;
            } else {
                return -1;
            }
        }
        return i == typed.length() ? replaced : -1;
    }

    /** la parola che inizia in wanted[j] si legge in typed[i]? */
    private static boolean matches(String typed, int i, String wanted, int j) {
        while (j < wanted.length() && wanted.charAt(j) != ' ') {
            if (i >= typed.length() || !sameLetter(typed.charAt(i), wanted.charAt(j))) return false;
            i++;
            j++;
        }
        return true;
    }

    private static double touchCost(char typed, int x, int y, char wanted, Geometry g) {
        if (typed == wanted) return 0;
        if (wanted == ' ') return spaceTouchCost(typed, x, y, g);
        if (typed == ' ' || wanted == '\'' || typed == '\'') return TOUCH_MAX;
        if (base(typed) == base(wanted)) return typed < 0x80 ? ACCENT : WRONG_ACCENT;
        final float[] target = g == null ? null : g.centers.get((int) base(wanted));
        final float[] pressed = g == null ? null : g.centers.get((int) base(typed));
        if (target == null || pressed == null) return TOUCH_MAX;
        final float px = x >= 0 ? x : pressed[0], py = y >= 0 ? y : pressed[1];
        final double dx = (px - target[0]) / g.keyWidth, dy = (py - target[1]) / g.keyHeight;
        return Math.min(TOUCH_MAX, TOUCH_BASE + (dx * dx + dy * dy) / (2 * TOUCH * TOUCH));
    }

    /** la lettera digitata poteva essere la barra spaziatrice? Vale solo per i tasti appena sopra */
    private static double spaceTouchCost(char typed, int x, int y, Geometry g) {
        if (g == null || g.spaceRight < 0) return IMPOSSIBLE;
        final float[] pressed = g.centers.get((int) base(typed));
        if (pressed == null || pressed[1] < g.spaceTop - 1.2f * g.keyHeight || pressed[1] > g.spaceTop) return IMPOSSIBLE;
        final float px = x >= 0 ? x : pressed[0], py = y >= 0 ? y : pressed[1];
        if (px < g.spaceLeft - 0.3f * g.keyWidth || px > g.spaceRight + 0.3f * g.keyWidth) return IMPOSSIBLE;
        final double distance = Math.max(0, g.spaceTop - py) / g.keyHeight;
        return SPACE_TOUCHED + distance * distance / (2 * SPACE_TOUCH_SIGMA * SPACE_TOUCH_SIGMA);
    }

    /** parole che una separazione automatica non deve mai far comparire */
    private static final java.util.regex.Pattern VULGAR = java.util.regex.Pattern.compile(
            "^(vaf)?fancul|^caz+[oi]|^minchi|^stronz|^puttan|^coglion|^merd[ae]|^froci|^troi[ae]$|^figa$|^culo$|^culi$");

    // ---- separazione delle parole attaccate -------------------------------------------------------

    private static final class Path {
        final String text, lastWord;
        final double cost;
        Path(String text, String lastWord, double cost) {
            this.text = text;
            this.lastWord = lastWord;
            this.cost = cost;
        }
    }

    /** Le migliori separazioni in parole esistenti (le lettere devono essere giuste, accenti e maiuscole no). */
    private static List<String> split(String typed, int[] xs, int[] ys, Geometry g, Costs costs) {
        final int n = typed.length();
        @SuppressWarnings("unchecked") final List<Path>[] paths = new List[n + 1];
        for (int start = 0; start < n; start++) {
            final List<Path> from = new ArrayList<>();
            if (start == 0) {
                from.add(new Path("", costs.prev, 0));
            } else {
                if (paths[start] != null) for (Path p : paths[start]) from.add(new Path(p.text, p.lastWord, p.cost + SPACE_MISSING));
                if (paths[start - 1] != null && start > 1) {
                    final double touched = spaceTouchCost(typed.charAt(start - 1), at(xs, start - 1), at(ys, start - 1), g);
                    if (touched < IMPOSSIBLE) for (Path p : paths[start - 1]) from.add(new Path(p.text, p.lastWord, p.cost + touched));
                }
            }
            if (from.isEmpty()) continue;
            for (int end = start + 1; end <= Math.min(n, start + MAX_SEGMENT); end++) {
                if (start == 0 && end == n) break; // parola intera: non è una separazione
                for (String word : forms(typed.substring(start, end), costs)) {
                    final double shortPenalty = shortWordCost(word);
                    for (Path p : from) {
                        final double cost = p.cost + shortPenalty + costs.word(word, p.lastWord)
                                + (word.length() == end - start && word.equals(typed.substring(start, end)) ? 0 : ACCENT);
                        if (paths[end] == null) paths[end] = new ArrayList<>(4);
                        insert(paths[end], new Path(p.text.isEmpty() ? word : p.text + " " + word, word, cost));
                    }
                }
            }
        }
        final List<String> result = new ArrayList<>(3);
        if (paths[n] != null) for (Path p : paths[n]) result.add(p.text);
        return result;
    }

    private static void insert(List<Path> list, Path path) {
        int i = list.size();
        while (i > 0 && list.get(i - 1).cost > path.cost) i--;
        if (i >= 3) return;
        list.add(i, path);
        if (list.size() > 3) list.remove(3);
    }

    /** Come si può scrivere davvero questo pezzo: "roma" -> Roma, "perche" -> perché, "laquila" -> L'Aquila */
    private static List<String> forms(String piece, Costs costs) {
        final List<String> result = new ArrayList<>(2);
        final Place place = piece.length() > 2 ? places.get(strip(piece)) : null;
        if (place != null) result.add(place.name);
        if (costs.looseFrequency(piece) <= 0 || VULGAR.matcher(piece).find()) return result;
        if (costs.frequency(piece) > 0) result.add(piece);
        if (piece.length() > 2) {
            final String capital = Character.toUpperCase(piece.charAt(0)) + piece.substring(1);
            if (!result.contains(capital) && costs.frequency(capital) > 0) result.add(capital);
        }
        final String accents;
        switch (piece.charAt(piece.length() - 1)) {
            case 'a': accents = "à"; break;
            case 'e': accents = "éè"; break;
            case 'i': accents = "ì"; break;
            case 'o': accents = "ò"; break;
            case 'u': accents = "ù"; break;
            default: accents = "";
        }
        for (int i = 0; i < accents.length(); i++) {
            final String accented = piece.substring(0, piece.length() - 1) + accents.charAt(i);
            if (costs.frequency(accented) > 0) result.add(accented);
        }
        return result;
    }

    private static List<Place> findPlaces(String typed, int[] xs, int[] ys, Geometry g) {
        final List<Place> result = new ArrayList<>(2);
        final String key = placeKey(typed);
        if (key.length() < 2) return result;
        final Place exact = places.get(key);
        if (exact != null) result.add(exact);
        for (int i = 2; i < typed.length() - 2; i++) { // "poggiovpicenze"
            if (spaceTouchCost(typed.charAt(i), at(xs, i), at(ys, i), g) >= IMPOSSIBLE) continue;
            final Place p = places.get(placeKey(typed.substring(0, i) + typed.substring(i + 1)));
            if (p != null && p.name.indexOf(' ') > 0) result.add(p);
        }
        return result;
    }

    // ---- lettere ------------------------------------------------------------------------------------

    private static int at(int[] a, int i) {
        return a != null && i < a.length ? a[i] : -1;
    }

    private static boolean sameLetter(char a, char b) {
        return a == b || base(a) == base(b);
    }

    private static char base(char c) {
        if (c < 0x80) return c;
        switch (c) {
            case 'à': case 'á': case 'â': case 'ä': return 'a';
            case 'è': case 'é': case 'ê': case 'ë': return 'e';
            case 'ì': case 'í': case 'î': case 'ï': return 'i';
            case 'ò': case 'ó': case 'ô': case 'ö': return 'o';
            case 'ù': case 'ú': case 'û': case 'ü': return 'u';
            case '’': return '\'';
            default: return c;
        }
    }

    private static String strip(String word) {
        final String lower = word.toLowerCase(Locale.ITALIAN);
        boolean ascii = true;
        for (int i = 0; i < lower.length(); i++) if (lower.charAt(i) >= 0x80) ascii = false;
        return ascii ? lower : Normalizer.normalize(lower, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
    }

    private static String placeKey(String name) {
        final String s = strip(name);
        StringBuilder sb = null;
        for (int i = 0; i < s.length(); i++) {
            final char c = s.charAt(i);
            if (c >= 'a' && c <= 'z') {
                if (sb != null) sb.append(c);
            } else if (sb == null) {
                sb = new StringBuilder(s.substring(0, i));
            }
        }
        return sb == null ? s : sb.toString();
    }
}
