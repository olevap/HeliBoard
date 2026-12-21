#!/usr/bin/env python3
"""Terzo passaggio sul dizionario italiano: suggerimenti dal parlato e luoghi.

- coppie di parole (bigrammi) ricalcolate da frasi colloquiali: Tatoeba (CC BY 2.0 FR) e sottotitoli XED
  (CC BY 4.0). Quelle del primo passaggio, prese in gran parte dal Parlamento europeo, restano solo se il
  parlato non dice nulla su quella parola, oppure con un peso minore;
- parole comuni presenti solo con la maiuscola ("Aspettami") anche in minuscolo, se valide per Hunspell;
- frequenza dei comuni più grandi e di quelli abruzzesi alzata quanto basta per proporli.

Uso: refine_it.py <main_it.dict> <it_IT hunspell senza estensione> <places/it.txt> <it_full.txt> <uscita.tsv> <frasi>...
Le frasi sono righe di testo; un file .tsv di Tatoeba-Challenge ha l'italiano in una delle ultime due colonne.
"""
import collections, math, re, sys
import dictdump
from spylls.hunspell import Dictionary

DICT, HUN, PLACES, COUNTS, OUT = sys.argv[1:6]
header, nodes, bigrams_raw, _ = dictdump.decode(DICT)
words = {w: f for w, f, _ in nodes.values()}
off = {w for w, _, fl in nodes.values() if fl & 1}
if header.get('refinedBy'):
    sys.exit('dizionario già passato da refine_it')
old = collections.defaultdict(dict)
for s, t, f in bigrams_raw:
    if s in nodes and t in nodes:
        old[nodes[s][0]][nodes[t][0]] = dictdump.bigram_probability(nodes[t][1], f)

# frequenza <-> probabilità, imparata sulle parole comuni
counts = {}
for l in open(COUNTS, encoding='utf-8'):
    w, c = l.split(); counts[w] = int(c)
tot = sum(counts.values())
xy = [(math.log(counts[w] / tot), f) for w, f in words.items() if counts.get(w, 0) > 200]
mx = sum(x for x, _ in xy) / len(xy); my = sum(y for _, y in xy) / len(xy)
b = sum((x - mx) * (y - my) for x, y in xy) / sum((x - mx) ** 2 for x, _ in xy); a = my - b * mx
print(f'frequenza = {a:.1f} + {b:.2f} ln P', file=sys.stderr)

hun = Dictionary.from_files(HUN)
VERB_OR_PEOPLE = re.compile(r'(mi|ti|ci|vi|lo|la|li|le|ne|si|ese|esi)$')
places = {l.split('\t')[0].lower() for l in open(PLACES, encoding='utf-8')}
added = []
for w, f in list(words.items()):
    lo = w.lower()
    if len(w) > 3 and w[0].isupper() and w[1:] == lo[1:] and lo not in words and len(w) > 5 \
            and VERB_OR_PEOPLE.search(lo) and lo not in places and hun.lookup(lo):
        c = counts.get(lo, 0)
        if c >= 3:
            words[lo] = max(1, min(170, round(a + b * math.log(c / tot)) - 6)); added.append(lo)
            if w in off: off.add(lo)
print(f'minuscole aggiunte: {len(added)}', added[:12], file=sys.stderr)

FLOOR = {5: 138, 4: 122, 3: 100, 2: 75}
for l in open(PLACES, encoding='utf-8'):
    if l.startswith('#') or '\t' not in l: continue
    n, k = l.rstrip('\n').split('\t'); k = int(k)
    if n in words and k in FLOOR and n.lower() not in words:
        words[n] = max(words[n], FLOOR[k])

# ---- bigrammi dal parlato
tok = re.compile(r"[A-Za-zÀ-ÖØ-öø-ÿ]+(?:'(?:[A-Za-zÀ-ÖØ-öø-ÿ]+)?)*|[.,;:!?]")
NAMES = {'Tom', 'Mary', 'Maria', 'Marie', 'Boston', 'Australia', 'John', 'Jim', 'Ken', 'Bob', 'Esperanto', 'esperanto'}
uni = collections.Counter(); big = collections.defaultdict(collections.Counter)
seen = set()
for path in sys.argv[6:]:
    for l in open(path, encoding='utf-8'):
        s = l.rstrip('\n').replace('’', "'").replace('\u00a0', ' ')
        if s in seen: continue
        seen.add(s)
        prev = None
        for i, t in enumerate(tok.findall(s)):
            if not t[0].isalpha(): prev = None; continue
            w = t.lower() if t.lower() in words else t if t in words else None
            if w is None or w in NAMES: prev = None; continue
            uni[w] += 1
            if prev: big[prev][w] += 1
            prev = w
print(f'frasi {len(seen)}, parole {sum(uni.values())}', file=sys.stderr)
ntok = sum(uni.values())
MAXN = 14
out = []
for p in set(old) | set(big):
    if p not in words: continue
    n = uni[p]; cand = {}
    trust = n / (n + 60)          # quanto fidarsi del parlato per questa parola
    for w, f in old.get(p, {}).items():
        if w in words: cand[w] = (1 - trust) * math.exp((f - a) / b)
    for w, c in big.get(p, {}).items():
        if c < 2 or w in off: continue
        pc = trust * (c - 0.8) / n
        if pc < 1.5 * uni[w] / ntok and w not in cand: continue
        cand[w] = cand.get(w, 0) + pc
    lst = sorted(cand.items(), key=lambda x: -x[1])
    lst = [(w, q) for w, q in lst if q > 2e-4][:MAXN]
    for w, q in lst:
        f = round(a + b * math.log(q))
        out.append((p, w, max(min(words[w] + 8, 255), min(255, f))))
print(f'bigrammi {sum(len(v) for v in old.values())} -> {len(out)}', file=sys.stderr)
with open(OUT, 'w', encoding='utf-8') as o:
    for k, v in header.items():
        if k not in ('version', 'refinedBy'): o.write(f'H\t{k}\t{v}\n')
    o.write(f"H\tversion\t{int(header.get('version', 100)) + 1}\nH\trefinedBy\trefine_it\n")
    for w, f in words.items(): o.write(f'W\t{w}\t{min(254, max(1, f))}\t{1 if w in off else 0}\n')
    for p, w, f in out: o.write(f'B\t{p}\t{w}\t{f}\n')
