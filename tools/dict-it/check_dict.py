#!/usr/bin/env python3
"""Controlli di qualità sul dizionario italiano e sulla tabella di correzione.
Uso: check_dict.py main_it.dict autocorrect_it.txt anglicismi_it.txt [dizionario_precedente.dict]
Esce con errore se qualcosa non va."""
import os, sys
import dictdump

dict_path, ac_path, angli_path = sys.argv[1:4]
header, nodes, bigrams, _ = dictdump.decode(dict_path)
words = {w: f for w, f, _ in nodes.values()}
errors = []

size = os.path.getsize(dict_path)
if size > 4_000_000:
    errors.append(f'dizionario troppo pesante: {size} byte')

for w in ['ciao', 'perché', 'comunque', 'dimmelo', 'Milano', "L'Aquila", 'Barisciano', 'whatsapp', 'weekend']:
    if w not in words:
        errors.append(f'manca la parola "{w}"')
for w in ['piu', 'citta', 'caffe', 'pò', 'perchè', 'perche', 'sara', 'xké', 'nn']:
    if w in words:
        errors.append(f'parola sbagliata nel dizionario: "{w}"')

table = dict(l.rstrip('\n').split('\t') for l in open(ac_path, encoding='utf-8') if '\t' in l and not l.startswith('#'))
for k, v in table.items():
    if k in words:
        errors.append(f'la correzione "{k}" -> "{v}" cambierebbe una parola valida')
    if ' ' not in v and v not in words:
        errors.append(f'la correzione "{k}" -> "{v}" porta a una parola che non è nel dizionario')

for l in open(angli_path, encoding='utf-8'):
    w = l.strip()
    if w and not w.startswith('#') and ' ' not in w and words.get(w, 999) < 100:
        errors.append(f'anglicismo poco visibile: "{w}" ({words[w]})')

if len(sys.argv) > 4:
    _, old_nodes, _, _ = dictdump.decode(sys.argv[4])
    old = {w for w, _, _ in old_nodes.values()}
    lost = old - set(words) - set(table)   # le parole spostate nella correzione non contano
    if lost:
        errors.append(f'{len(lost)} parole perse rispetto al dizionario precedente, es. {sorted(lost)[:10]}')

top = sorted(words, key=words.get, reverse=True)[:25]
print(f'{len(words)} parole, {len(bigrams)} bigrammi, {len(table)} correzioni, {size / 1e6:.2f} MB')
print('parole più frequenti:', ' '.join(top))
for e in errors:
    print('ERRORE:', e)
sys.exit(1 if errors else 0)
