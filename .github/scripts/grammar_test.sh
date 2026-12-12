#!/bin/bash
# Tastiera BB: prova il controllo frase (LanguageTool) sull'emulatore
set -u
PKG=olevap.tastierabb.debug
adb install -r app/build/outputs/apk/debug/TastieraBB_*-debug.apk
adb logcat -c
adb shell am start -W -n $PKG/helium314.keyboard.latin.grammar.GrammarSelfTestActivity
ok=1
for i in $(seq 1 36); do
  sleep 5
  if adb logcat -d -s TastieraBBGrammar:* | grep -q "RESULT"; then ok=0; break; fi
done
echo "===== grammar log ====="
adb logcat -d -s TastieraBBGrammar:* TastieraBBRegex:* AndroidRuntime:E
PID=$(adb shell pidof $PKG | tr -d '\r')
echo "===== app log (pid $PID) ====="
if [ -n "$PID" ]; then adb logcat -d --pid=$PID | tail -150; else adb logcat -d | grep -iE "tastierabb|FATAL|ANR|lowmemory|OutOfMemory" | tail -80; fi
if [ $ok -ne 0 ]; then echo "no result in 180 s"; exit 1; fi
adb logcat -d -s TastieraBBGrammar:* | grep -q "RESULT OK"
