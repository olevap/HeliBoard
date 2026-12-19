#!/usr/bin/env bash
# Rigenera il dizionario italiano arricchito e la tabella di correzione della Tastiera BB.
#   tools/dict-it/make.sh            prova: scrive i risultati in data/ e li controlla
#   tools/dict-it/make.sh --install  in più li copia negli asset dell'app
# Il dizionario di partenza è quello del primo passaggio (vedi README): enrich_it.py rifiuta un
# dizionario già arricchito, così le frequenze non vengono ritoccate due volte.
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
ASSETS="$HERE/../../app/src/main/assets"
D="${DATA:-$HERE/data}"
BASE="${BASE_DICT:-$ASSETS/dicts/main_it.dict}"

"$HERE/fetch_sources.sh" "$D"
cd "$HERE"
python3 enrich_it.py "$BASE" "$ASSETS/autocorrect/it.txt" "$ASSETS/grammar/anglicismi_it.txt" "$D" \
    "$D/it_new.tsv" "$D/autocorrect_it.txt"
"$HERE/build_dict.sh" "$D/it_new.tsv" "$D/main_it.dict"
python3 check_dict.py "$D/main_it.dict" "$D/autocorrect_it.txt" "$ASSETS/grammar/anglicismi_it.txt" "$BASE"

if [ "${1:-}" = "--install" ]; then
    cp "$D/main_it.dict" "$ASSETS/dicts/main_it.dict"
    cp "$D/autocorrect_it.txt" "$ASSETS/autocorrect/it.txt"
    echo "installati negli asset dell'app"
fi
