#!/usr/bin/env python3
"""Arricchisce il dizionario italiano della Tastiera BB (secondo passaggio, incrementale).

Parte dal main_it.dict attuale e aggiunge le parole che hanno una frequenza d'uso reale
(wordfreq: Wikipedia, sottotitoli, notizie, Google Books, web, Twitter, Reddit; FrequencyWords/OpenSubtitles)
e che sono parole italiane valide (Hunspell it_IT di LibreOffice, oppure forme verbali del lessico
Morph-it! distribuito con spaCy: le altre tabelle di spaCy contengono errori come "piu" o "citta").
Aggiunge anche i nomi dei comuni italiani di una sola parola (elenco ISTAT, comuni-json).

- le forme letterarie o antiche entrano solo se valide e con la loro frequenza (bassa); le forme
  tronche della poesia ("eran", "saran", "posson", da Morph-it) hanno un tetto ancora più basso:
  la tastiera le riconosce ma non le propone prima delle parole comuni;
- i nomi propri (Milano, Salvini...) entrano con la maiuscola e solo se abbastanza frequenti;
- le parole volgari nuove vengono segnate come offensive (si possono nascondere dalle impostazioni);
- le frequenze delle parole esistenti vengono ritoccate con wordfreq (più fonti, più equilibrato);
- le parole scritte senza accento o con l'accento sbagliato ("piu", "perchè") non entrano nel
  dizionario ma vanno nella tabella di correzione automatica.

Uso: enrich_it.py <main_it.dict> <autocorrect/it.txt> <anglicismi_it.txt> <cartella fonti> <uscita.tsv> <uscita_autocorrect.txt>
"""
import bisect, glob, gzip, json, math, re, sys, time

import wordfreq
from spylls.hunspell import Dictionary

import dictdump

DICT, AUTOCORR, ANGLI, SRC, OUT_TSV, OUT_AC = sys.argv[1:7]

# ---- parametri (alzarli rende il dizionario più piccolo) ---------------------------------
MIN_ZIPF_WORD = 1.0      # forme comuni minuscole (1.0 = circa una volta ogni 100 milioni di parole)
MIN_ZIPF_PROPER = 2.3    # nomi propri
MIN_ZIPF_TYPO = 2.5      # errori di accento da mettere in correzione automatica
NEW_WORD_MALUS = 6       # le parole nuove partono un po' più in basso di quanto direbbe la frequenza
PROPER_MALUS = 10
BLEND_UP, BLEND_DOWN = 0.3, 0.1   # peso di wordfreq nel ritocco: alza più di quanto abbassi, perché
                                  # wordfreq è scritto e sottostima il parlato da chat ("richiamami")
MAX_SHIFT = 12           # spostamento massimo di una frequenza esistente
OLD_FORM_CAP = 15        # forme letterarie tronche ("eran", "posson"): riconosciute, quasi mai proposte
ANGLI_FLOOR = 105        # gli anglicismi comuni restano visibili nei suggerimenti

# errori di accento finiti nel dizionario AOSP: escono dal dizionario e diventano correzioni
TYPOS_IN_BASE = {'perche': 'perché', 'sara': 'sarà', 'nè': 'né', 'fara': 'farà', 'liberta': 'libertà',
                 'andro': 'andrò', 'agira': 'agirà', 'sessantatre': 'sessantatré',
                 'settantatre': 'settantatré', "l'attivita": "l'attività"}

# ---- dizionario attuale -----------------------------------------------------------------
header, nodes, bigrams_raw, _ = dictdump.decode(DICT)
if header.get('enrichedBy') == 'enrich_it':
    sys.exit('questo dizionario è già arricchito: parti dalla versione precedente (BASE_DICT=..., vedi README)')
cur = {w: f for w, f, _ in nodes.values() if w not in TYPOS_IN_BASE}
offensive = {w for w, _, fl in nodes.values() if fl & 1}
bigrams = [(nodes[s][0], nodes[t][0], dictdump.bigram_probability(nodes[t][1], f))
           for s, t, f in bigrams_raw if s in nodes and t in nodes]
bigrams = [b for b in bigrams if b[0] in cur and b[1] in cur]
cur_lower = {w.lower() for w in cur}
print(f'dizionario attuale: {len(cur)} parole, {len(bigrams)} bigrammi', file=sys.stderr)

# ---- fonti ------------------------------------------------------------------------------
hun = Dictionary.from_files(f'{SRC}/it_IT')

verbs = json.load(gzip.open(f'{SRC}/spacy_lookups_data/data/it_lemma_lookup_verb.json.gz'))
morphit = set(verbs) | {v for v in verbs.values() if isinstance(v, str)}
comuni = json.load(open(f'{SRC}/comuni.json', encoding='utf-8'))

VULGAR = re.compile(r'^(vaf)?fancul|cazz|minchi|stronz|puttan|coglion|^incul|^froci|^merd[aeo]|^porn[oi]|'
                    r'mignott|zoccol|bocchin|pompin|ninfett|^troi[ae]$')
def is_english(w, z_it):
    return wordfreq.zipf_frequency(w, 'en') > z_it + 1.0

zipf = {}
for w in wordfreq.iter_wordlist('it', wordlist='large'):
    zipf[w] = wordfreq.zipf_frequency(w, 'it', wordlist='large')
os_counts = {}
for line in open(f'{SRC}/it_full.txt', encoding='utf-8'):
    w, c = line.split()
    os_counts[w] = int(c)
os_total = sum(os_counts.values())
for w, c in os_counts.items():      # parole presenti solo nei sottotitoli
    if w not in zipf and c >= 5:
        zipf[w] = round(math.log10(c / os_total * 1e9), 2)
print(f'fonti: {len(zipf)} parole con frequenza, {len(morphit)} forme verbali Morph-it, {len(comuni)} comuni',
      file=sys.stderr)

# ---- zipf -> frequenza 0..255, imparata sulle parole già presenti in entrambi -------------
pairs = sorted((zipf[w.lower()], f) for w, f in cur.items() if w.lower() in zipf and w not in offensive)
zs = [z for z, _ in pairs]
fs = sorted(f for _, f in pairs)
def mapped(z):
    q = bisect.bisect_left(zs, z) / len(zs)
    return fs[min(len(fs) - 1, int(q * len(fs)))]

# ---- tabella di correzione esistente: le sue voci restano errori, non diventano parole ----
table = {}
for line in open(AUTOCORR, encoding='utf-8'):
    if line.startswith('#') or '\t' not in line:
        continue
    k, v = line.rstrip('\n').split('\t')
    table[k] = v
table.update(TYPOS_IN_BASE)

# ---- parole nuove -----------------------------------------------------------------------
letters = re.compile(r'^[a-zàâäçèéêëìíîïòóôöùúûü]+$')
roman = re.compile(r'^[ivxlcdm]+$')
names_lower = ({c['nome'].lower() for c in comuni} |
               {w.lower() for w in cur if w[:1].isupper()})   # niente copie minuscole di nomi propri
final = dict(cur)
added = {'forme': 0, 'nomi propri': 0, 'comuni': 0, 'offensive': 0}
typos = {}
for w, z in zipf.items():
    if not letters.match(w) or len(w) < 2 or w in cur_lower or roman.match(w) or w in table:
        continue
    in_hun = hun.lookup(w)
    if in_hun or w in morphit:
        if z < MIN_ZIPF_WORD or w in names_lower or (not in_hun and is_english(w, z)):
            continue
        f = max(1, min(200, mapped(z) - NEW_WORD_MALUS))
        final[w] = f if in_hun else min(f, OLD_FORM_CAP)
        added['forme'] += 1
        if VULGAR.search(w):
            offensive.add(w); added['offensive'] += 1
    elif hun.lookup(w.capitalize()) and w.capitalize() not in cur:
        if z < MIN_ZIPF_PROPER or is_english(w, z):
            continue
        final[w.capitalize()] = max(1, min(180, mapped(z) - PROPER_MALUS))
        added['nomi propri'] += 1
    elif z >= MIN_ZIPF_TYPO:
        typos[w] = z

# comuni italiani (una parola sola, anche con apostrofo: L'Aquila); frequenza da wordfreq o dalla popolazione
for c in comuni:
    name = c['nome']
    if ' ' in name or '-' in name or '/' in name or name in final or name.lower() in cur_lower:
        continue
    pop = max(int(c.get('popolazione') or 0), 100)
    f = int(min(60, max(10, 20 + 8 * math.log10(pop / 1000))))
    z = zipf.get(name.lower())
    if z is not None and not is_english(name.lower(), z):
        f = max(f, min(180, mapped(z) - PROPER_MALUS))
    final[name] = f
    added['comuni'] += 1
print('aggiunte:', added, file=sys.stderr)

# ---- ritocco delle frequenze esistenti --------------------------------------------------
angli = {l.strip() for l in open(ANGLI, encoding='utf-8') if l.strip() and not l.startswith('#')}
changed = 0
for w, f in cur.items():
    z = zipf.get(w.lower())
    if z is None or w in offensive:
        continue
    # wordfreq non distingue maiuscole: se esistono "Chiamalo" e "chiamalo", o "codacons" e "Codacons",
    # la sua frequenza vale per una sola delle due forme, quindi non si ritoccano
    if (w != w.lower() and w.lower() in cur) or (w == w.lower() and w.capitalize() in cur):
        continue
    target = mapped(z)
    nf = round(f + (BLEND_UP if target > f else BLEND_DOWN) * (target - f))
    nf = max(f - MAX_SHIFT, min(f + MAX_SHIFT, nf))
    if w in angli:
        nf = max(nf, ANGLI_FLOOR)
    if nf != f:
        final[w] = nf; changed += 1
print(f'frequenze ritoccate: {changed}', file=sys.stderr)

# ---- correzione automatica: accento mancante o sbagliato --------------------------------
ACC = {'a': 'à', 'e': 'èé', 'i': 'ì', 'o': 'ò', 'u': 'ù', 'è': 'é', 'é': 'è', 'ò': '', 'à': '', 'ì': '', 'ù': ''}
before = len(table)
for w, z in typos.items():
    if w in table or w[-1] not in ACC:
        continue
    opts = [w[:-1] + c for c in ACC[w[-1]] if w[:-1] + c in final]
    if opts:
        best = max(opts, key=final.get)
        if final[best] >= 60:
            table[w] = best
table = {k: v for k, v in table.items() if k not in final}   # mai correggere una parola vera
print(f'correzione automatica: {before} -> {len(table)} voci', file=sys.stderr)

# ---- scrittura --------------------------------------------------------------------------
with open(OUT_TSV, 'w', encoding='utf-8') as o:
    o.write('H\tdescription\tItaliano (Tastiera BB esteso)\nH\tlocale\tit\nH\tdictionary\tmain:it\n')
    o.write(f'H\tdate\t{int(time.time())}\nH\tversion\t{int(header.get("version", 100)) + 1}\n')
    o.write('H\tenrichedBy\tenrich_it\n')
    for w, f in final.items():
        o.write(f'W\t{w}\t{min(254, max(1, f))}\t{1 if w in offensive else 0}\n')
    for p, n, f in bigrams:
        o.write(f'B\t{p}\t{n}\t{max(f, min(255, final[n] + 8))}\n')
with open(OUT_AC, 'w', encoding='utf-8') as o:
    o.write("# Correzione stile word processor per l'italiano: errato<TAB>corretto\n")
    for k, v in sorted(table.items()):
        o.write(f'{k}\t{v}\n')
print(f'totale: {len(final)} parole', file=sys.stderr)
