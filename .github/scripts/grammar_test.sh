#!/bin/bash
# Tastiera BB: prova il controllo frase (LanguageTool) sull'emulatore
set -u
PKG=olevap.tastierabb.debug
adb install -r app/build/outputs/apk/debug/TastieraBB_*-debug.apk
# HeliBoard kills its own process on BOOT_COMPLETED: let the fresh emulator finish its boot broadcasts first
adb shell am wait-for-broadcast-idle || true
sleep 20
adb logcat -c
ok=1
for attempt in 1 2 3; do
  adb shell am start -W -n $PKG/helium314.keyboard.latin.grammar.GrammarSelfTestActivity
  sleep 1
  PID=$(adb shell pidof $PKG | tr -d '\r')
  for i in $(seq 1 36); do
    sleep 5
    if adb logcat -d -s TastieraBBGrammar:* | grep -q "RESULT"; then ok=0; break 2; fi
    if [ -z "$(adb shell pidof $PKG | tr -d '\r')" ]; then echo "process gone, retrying (attempt $attempt)"; break; fi
  done
done
echo "===== grammar log ====="
adb logcat -d -s TastieraBBGrammar:* TastieraBBRegex:* AndroidRuntime:E
echo "===== app log (pid $PID) ====="
adb logcat -d | grep -E " $PID +[0-9]+ " | grep -vE "TastieraBBRegex" | tail -120
echo "===== regex fallbacks ====="
adb logcat -d -s TastieraBBRegex:* | tail -40
echo "===== crash / kill ====="
adb logcat -d | grep -iE "fatal signal|backtrace|DEBUG   :|lowmemorykiller.*kill|ANR in|has died" | tail -40
echo "===== exit info ====="
adb shell dumpsys activity exit-info $PKG | head -40
if [ $ok -ne 0 ]; then echo "no result in 180 s"; exit 1; fi
adb logcat -d -s TastieraBBGrammar:* | grep -q "RESULT OK"
