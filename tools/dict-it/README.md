# Dizionario italiano esteso — Tastiera BB

Strumenti usati per generare `app/src/main/assets/dicts/main_it.dict` e `app/src/main/assets/autocorrect/it.txt`.

- `dictdump.py` legge un .dict v202 (parole, frequenze, bigrammi).
- `spell.py` controlla le parole con Hunspell it_IT (LibreOffice) tramite `spylls`.
- `build_it.py` unisce il dizionario AOSP originale (172.831 parole) con le parole verificate della
  lista di frequenza FrequencyWords/OpenSubtitles (+40.770, forme con pronomi come "parlarti", "dirmelo")
  e ricalcola le frequenze; costruisce il modello di linguaggio a bigrammi (≈37.000 coppie) da Europarl
  e dai corpora Universal Dependencies italiani (notizie e tweet).
- `BuildDict.java` scrive il .dict con l'encoder di HeliBoard (`latin/makedict`), compilato con stub Android.
- `autocorr.py` genera la tabella della correzione stile word processor (accenti mancanti o sbagliati, errori comuni).
