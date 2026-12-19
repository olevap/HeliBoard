#!/usr/bin/env bash
# Compila l'encoder dei dizionari di HeliBoard (app/.../latin/makedict) per il PC, con piccoli stub
# al posto delle classi Android, e scrive un .dict v202 da un file TSV.
# Uso: build_dict.sh ingresso.tsv uscita.dict
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
MAKEDICT="$HERE/../../app/src/main/java/helium314/keyboard/latin/makedict"
OUT="${TMPDIR:-/tmp}/tastierabb-builddict"

if [ ! -f "$OUT/BuildDict.class" ] || [ "$HERE/BuildDict.java" -nt "$OUT/BuildDict.class" ]; then
    rm -rf "$OUT" && mkdir -p "$OUT"
    SRC=()
    for f in FusionDictionary Ver2DictEncoder BinaryDictEncoderUtils BinaryDictDecoderUtils BinaryDictIOUtils \
             FormatSpec ProbabilityInfo WeightedString WordProperty NgramProperty DictEncoder UnsupportedFormatException; do
        SRC+=("$MAKEDICT/$f.java")
    done
    javac -nowarn -d "$OUT" "${SRC[@]}" "$HERE/BuildDict.java" $(find "$HERE/stubs" -name '*.java')
fi
java -Xmx3g -cp "$OUT" BuildDict "$1" "$2"
