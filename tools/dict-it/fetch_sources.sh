#!/usr/bin/env bash
# Scarica le fonti libere usate da enrich_it.py nella cartella indicata (predefinita: data/).
set -euo pipefail
D="${1:-data}"
mkdir -p "$D"
cd "$D"
GH=https://raw.githubusercontent.com

# Hunspell it_IT di LibreOffice (GPL-3)
curl -sSfL -o it_IT.aff "$GH/LibreOffice/dictionaries/master/it_IT/it_IT.aff"
curl -sSfL -o it_IT.dic "$GH/LibreOffice/dictionaries/master/it_IT/it_IT.dic"
# frequenze dai sottotitoli OpenSubtitles 2018 (FrequencyWords, CC BY-SA 4.0)
curl -sSfL -o it_full.txt "$GH/hermitdave/FrequencyWords/master/content/2018/it/it_full.txt"
# comuni italiani (dati ISTAT, progetto comuni-json)
curl -sSfL -o comuni.json "$GH/matteocontrini/comuni-json/master/comuni.json"

# forme verbali di Morph-it! (via spacy-lookups-data, PyPI) e frequenze multi-fonte (wordfreq, PyPI)
if [ ! -d spacy_lookups_data ]; then
    pip download -q --no-deps spacy-lookups-data -d whl
    unzip -o -q whl/spacy_lookups_data-*.whl 'spacy_lookups_data/data/it_*'
    rm -rf whl
fi
python3 -c 'import wordfreq, spylls' 2>/dev/null || pip install -q wordfreq spylls
echo "fonti pronte in $D"
