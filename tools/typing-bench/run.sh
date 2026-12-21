#!/usr/bin/env bash
# Prova la correzione della Tastiera BB su PC con il motore nativo vero (serve g++ e JDK 17+).
#   run.sh frasi.txt 10        digita le frasi 10 volte con errori realistici e conta quelli rimasti
#   run.sh frasi.txt 1 show    mostra le frasi rimaste sbagliate
#   run.sh frasi.txt 1 clean   digita senza errori: ogni differenza è una correzione indebita
#   run.sh q cianocpiazza "a|sulmna"   prova singole parole; prima di | c'è la parola precedente
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"; MAIN="$HERE/../../app/src/main"; B="${TMPDIR:-/tmp}/tastierabb-bench"
mkdir -p "$B/obj" "$B/cls"
if [ ! -f "$B/libjni_latinime.so" ]; then
    JH="$(dirname "$(dirname "$(readlink -f "$(command -v javac)")")")"
    (cd "$MAIN/jni" && ls *.cpp && find src -name '*.cpp') | xargs -P "$(nproc)" -I{} sh -c \
        'g++ -std=c++17 -O2 -fPIC -w -I"$1" -I"$1/src" -I"$2/include" -I"$2/include/linux" -c -o "$3/$(echo "$4" | tr / _).o" "$1/$4"' _ "$MAIN/jni" "$JH" "$B/obj" {}
    g++ -shared -o "$B/libjni_latinime.so" "$B"/obj/*.o
fi
javac -nowarn -d "$B/cls" $(find "$HERE/src" -name '*.java') "$MAIN/java/helium314/keyboard/latin/suggestions/SmartTyping.java"
cd "$HERE"
java ${X:-} -Dstdout.encoding=UTF-8 -Dlib="$B/libjni_latinime.so" -Ddict="${DICT:-$MAIN/assets/dicts/main_it.dict}" \
    -Dtable="$MAIN/assets/autocorrect/it.txt" -Dplaces="$MAIN/assets/places/it.txt" -cp "$B/cls" Bench "$@"
