import collections
final={}
for l in open('it_new.tsv',encoding='utf-8'):
    p=l.rstrip('\n').split('\t')
    if p[0]=='W': final[p[1]]=int(p[2])
bad={}
for l in open('cand_spell.tsv',encoding='utf-8'):
    w,c,ok=l.rstrip('\n').split('\t')
    if ok=='0' and int(c)>=30 and w not in final: bad[w]=int(c)
acc={'a':['à'],'e':['è','é'],'i':['ì'],'o':['ò'],'u':['ù'],'è':['é'],'é':['è'],'à':[],'ò':[],'ì':[],'ù':[]}
table={}
for w,c in bad.items():
    base=w[:-1] if w.endswith("'") else w
    if not base or base[-1] not in acc: continue
    opts=[base[:-1]+x for x in acc[base[-1]]]
    opts=[o for o in opts if o in final and o!=w]
    if not opts: continue
    best=max(opts,key=lambda o:final[o])
    if final[best] < 60: continue
    table[w]=best
manual={"pò":"po'","qual'è":"qual è","qual'era":"qual era","fà":"fa","stà":"sta","và":"va","nè":"né","sè":"sé","poichè":"poiché","affinchè":"affinché","benchè":"benché","finchè":"finché","nonchè":"nonché","sicchè":"sicché","perciò":"perciò","ventitrè":"ventitré","trentatrè":"trentatré","un'altro":"un altro","qualcun'altro":"qualcun altro","daccordo":"d'accordo","propio":"proprio","propia":"propria","propi":"propri","propie":"proprie","sopratutto":"soprattutto","aereoporto":"aeroporto","areoporto":"aeroporto","metereologico":"meteorologico","pultroppo":"purtroppo","purtoppo":"purtroppo","entusiamo":"entusiasmo","obbiettivo":"obiettivo","ingegniere":"ingegnere","cosidetto":"cosiddetto","efficenza":"efficienza","sufficente":"sufficiente","insufficente":"insufficiente","coscenza":"coscienza","scenza":"scienza","celebrale":"cerebrale","propietà":"proprietà","propietario":"proprietario","eccetera":"eccetera","ecc.":"ecc.","xchè":"perché","xché":"perché","perchè":"perché","nn":None,"cmq":"comunque","tvb":"ti voglio bene","grz":"grazie","qlc":"qualche","qlcs":"qualcosa","sl":None,"x":None}
for k,v in manual.items():
    if v and k!=v: table[k]=v
for k in list(table):
    if k in final: del table[k]   # never override a real dictionary word
items=sorted(table.items(), key=lambda kv:-bad.get(kv[0],1000))
print(len(items)); print(items[:70])
with open('autocorrect_it.txt','w',encoding='utf-8') as o:
    o.write('# Correzione stile word processor per l\'italiano: errato<TAB>corretto\n')
    for k,v in sorted(table.items()): o.write(f'{k}\t{v}\n')
