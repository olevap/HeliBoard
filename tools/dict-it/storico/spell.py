import os, sys, time
from spylls.hunspell import Dictionary
d = Dictionary.from_files(os.environ.get('DATA', 'data') + '/it_IT')
t=time.time(); n=0
words=[l.split('\t') for l in open(sys.argv[1],encoding='utf-8')]
lim=int(sys.argv[3]) if len(sys.argv)>3 else len(words)
with open(sys.argv[2],'w',encoding='utf-8') as o:
    for w,c in words[:lim]:
        ok = d.lookup(w)
        o.write(f"{w}\t{c.strip()}\t{int(ok)}\n"); n+=1
print(n, time.time()-t, file=sys.stderr)
