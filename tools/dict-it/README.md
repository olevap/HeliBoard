# Dizionario italiano esteso — Tastiera BB

Strumenti che generano `app/src/main/assets/dicts/main_it.dict` e `app/src/main/assets/autocorrect/it.txt`.
Servono solo quando si vuole rifare il dizionario: l'APK usa i file già pronti negli asset.

## Come è fatto

**Primo passaggio** (`storico/`, conservato per riferimento): dizionario AOSP originale (172.831 parole)
più 40.770 parole verificate da FrequencyWords/OpenSubtitles (forme con pronomi come "dirmelo"), con
frequenze ricalcolate; circa 37.000 bigrammi da Europarl e dai corpora Universal Dependencies; prima
tabella di correzione stile word processor.

**Secondo passaggio** (`enrich_it.py`):

| Fonte | Licenza | Uso |
|---|---|---|
| wordfreq (Wikipedia, sottotitoli, notizie, Google Books, web, Twitter, Reddit) | CC BY-SA 4.0 | frequenze d'uso |
| FrequencyWords / OpenSubtitles 2018 | CC BY-SA 4.0 | frequenze del parlato |
| Hunspell it_IT di LibreOffice | GPL-3 | controllo delle parole valide |
| Morph-it! (forme verbali, dal pacchetto spacy-lookups-data) | uso libero concesso dall'autore | forme verbali, anche letterarie |
| comuni-json (dati ISTAT) | MIT / ISTAT | nomi dei comuni |

Risultato: +8.800 forme, +1.350 comuni (Barisciano compreso), +44 nomi propri (Milano mancava),
frequenze ritoccate con prudenza, 10 errori di accento tolti dal dizionario ("perche", "sara", "nè"...)
e spostati nella correzione. Peso: 1,51 → 1,57 MB.

Regole principali:
- entra solo una parola valida per Hunspell o per Morph-it e con una frequenza d'uso reale;
- le forme letterarie e antiche entrano con la loro frequenza bassa; le forme tronche della poesia
  ("eran", "posson") hanno un tetto ancora più basso, quindi sono riconosciute ma quasi mai proposte;
- niente copie minuscole di nomi propri, niente numeri romani, niente parole inglesi spacciate per nomi;
- le parole volgari nuove sono segnate come offensive;
- le voci della tabella di correzione non diventano mai parole del dizionario.

Le altre tabelle di spaCy (nomi, aggettivi, avverbi) non si usano: contengono errori come "piu", "citta", "caffe".

## Rifarlo

```bash
git show c9a8d2b:app/src/main/assets/dicts/main_it.dict > /tmp/base_it.dict   # dizionario del primo passaggio
BASE_DICT=/tmp/base_it.dict tools/dict-it/make.sh            # scarica le fonti in tools/dict-it/data, genera e controlla
BASE_DICT=/tmp/base_it.dict tools/dict-it/make.sh --install  # in più copia i file negli asset
```

`enrich_it.py` rifiuta un dizionario già arricchito, così le frequenze non vengono ritoccate due volte.
I parametri (soglie di frequenza, tetti) sono in cima allo script: alzare le soglie riduce il peso.

## File

- `make.sh` — esegue tutto: fonti, arricchimento, compilazione, controlli.
- `fetch_sources.sh` — scarica le fonti (solo GitHub e PyPI).
- `enrich_it.py` — secondo passaggio.
- `dictdump.py` — legge un .dict v202 e lo riscrive in TSV (la ricompilazione dà un file identico).
- `build_dict.sh` + `BuildDict.java` + `stubs/` — compila l'encoder di HeliBoard (`latin/makedict`) per il PC.
- `check_dict.py` — controlli di qualità: peso, parole indispensabili, errori assenti, tabella coerente.
