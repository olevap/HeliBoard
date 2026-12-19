#!/usr/bin/env python3
"""Build the enlarged Italian word list + bigram language model for Tastiera BB."""
import math, os, re, bisect, collections, time

D = os.environ.get('DATA', 'data') + '/'
ASSETS = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../../../app/src/main/assets')
old, oldflags = {}, {}
for l in open('it_old.tsv', encoding='utf-8'):
    p = l.rstrip('\n').split('\t')
    if p[0] == 'W':
        old[p[1]] = int(p[2]); oldflags[p[1]] = int(p[3])

counts = {}
for l in open(D + 'it_full.txt', encoding='utf-8'):
    w, c = l.split()
    counts[w] = int(c)
total = sum(counts.values())

# --- quantile mapping log(count) -> 0..255 frequency, learned on words present in both lists
pairs = sorted((counts[w], f) for w, f in old.items() if w in counts and counts[w] >= 3)
cvals = [c for c, _ in pairs]
fsorted = sorted(f for _, f in pairs)
def mapped(c):
    i = bisect.bisect_left(cvals, c)
    q = i / len(cvals)
    return fsorted[min(len(fsorted) - 1, int(q * len(fsorted)))]

final = {}
for w, f in old.items():
    if w in counts:
        final[w] = round(0.5 * f + 0.5 * mapped(counts[w]))
    else:
        final[w] = f

added = 0
for l in open('cand_spell.tsv', encoding='utf-8'):
    w, c, ok = l.rstrip('\n').split('\t')
    if ok != '1' or len(w) < 2 or "'" in w:
        continue
    final[w] = max(1, mapped(int(c)) - 4)   # slightly conservative for new words
    added += 1

# modern words and anglicisms common in Italian chats
modern = """whatsapp instagram facebook tiktok youtube telegram selfie ok okay wifi smartphone app online offline chat
link password login logout weekend email mail post story stories follower followers like social influencer
streaming podcast playlist download upload backup cloud browser tablet notebook laptop smartwatch bluetooth
emoji gif meme hashtag tag spam newsletter webinar smartworking coworking startup brand marketing feedback
call meeting team manager deadline report budget business news shopping outlet delivery rider bonus
green pass lockdown covid vaccino tampone boomer cringe spoiler trend top flop fake hater crush random
ciaone tvb tvtb cmq xké nn ke grz pls thx raga bro"""
slang_skip = {'tvb', 'tvtb', 'cmq', 'xké', 'nn', 'ke', 'grz', 'pls', 'thx'}
for w in modern.split():
    if w in slang_skip:
        continue
    if w not in final:
        final[w] = max(110, mapped(counts.get(w, 50)))
        added += 1

# anglicisms common in Italian (shared list with the grammar checker)
for l in open(ASSETS + '/grammar/anglicismi_it.txt', encoding='utf-8'):
    w = l.strip()
    if not w or w.startswith('#') or ' ' in w:
        continue
    if w not in final and w.lower() not in final:
        final[w] = max(105, min(170, mapped(counts.get(w.lower(), 30)) - 2))
        added += 1
    elif final.get(w, 999) < 105:
        final[w] = 105   # keep anglicisms visible in suggestions

# common words the AOSP list is missing although they are basic Italian
for w in ["po'", "be'"]:
    if w not in final and w in counts:
        final[w] = mapped(counts[w]); added += 1

print('old', len(old), 'added', added, 'total', len(final))

# --- linear fit freq ~ a + b*ln(P) for bigram scaling
xs, ys = [], []
for w, f in final.items():
    c = counts.get(w)
    if c and c >= 20:
        xs.append(math.log(c / total)); ys.append(f)
mx, my = sum(xs) / len(xs), sum(ys) / len(ys)
b = sum((x - mx) * (y - my) for x, y in zip(xs, ys)) / sum((x - mx) ** 2 for x in xs)
a = my - b * mx
print('fit freq = %.1f + %.2f ln P' % (a, b))

# --- bigram language model from corpora
lower_ok = {w.lower(): w for w in final if w == w.lower()}
tok_re = re.compile(r"[A-Za-zÀ-ÖØ-öø-ÿ]+(?:'[A-Za-zÀ-ÖØ-öø-ÿ]+)*|[^\sA-Za-zÀ-ÖØ-öø-ÿ]")
def sentences():
    for f, wt in [('europarl_it.txt', 1), ('ud_it.txt', 2)]:   # conversational/news text counts double
        for line in open(D + f, encoding='utf-8'):
            yield line, wt
uni = collections.Counter(); big = collections.Counter()
for line, wt in sentences():
    prev = None
    for t in tok_re.findall(line):
        w = t if t in final else (t.lower() if t.lower() in final else None)
        if w is None:
            # elided forms like "l'uomo": keep the part after the apostrophe as next word, no context
            if "'" in t:
                tail = t.split("'")[-1]
                w = tail if tail in final else tail.lower() if tail.lower() in final else None
                prev = None
            if w is None:
                prev = None
                continue
        uni[w] += wt
        if prev is not None:
            big[(prev, w)] += wt
        prev = w
ntok = sum(uni.values())
print('corpus tokens', ntok, 'distinct bigrams', len(big))

by_prev = collections.defaultdict(list)
for (p, w), c in big.items():
    if c < 3:
        continue
    pc = uni[p]
    pcond = (c - 0.75) / pc                      # absolute discounting
    punig = max(counts.get(w.lower(), 1) / total, 1e-9)
    if pcond < 2.5 * punig:                      # must be clearly more likely in context
        continue
    by_prev[p].append((pcond, w, c))

out = open('it_new.tsv', 'w', encoding='utf-8')
out.write('H\tdescription\tItaliano (Tastiera BB esteso)\nH\tlocale\tit\nH\tdictionary\tmain:it\n')
out.write('H\tdate\t%d\nH\tversion\t100\n' % int(time.time()))
for w, f in final.items():
    out.write(f'W\t{w}\t{min(254, max(1, f))}\t{1 if oldflags.get(w, 0) & 1 else 0}\n')
nb = 0
for p, lst in by_prev.items():
    lst.sort(reverse=True)
    for pcond, w, c in lst[:12]:
        bf = round(a + b * math.log(pcond))
        bf = max(min(final[w] + 8, 255), min(255, bf))
        out.write(f'B\t{p}\t{w}\t{bf}\n'); nb += 1
print('bigrams written', nb, 'contexts', len(by_prev))
