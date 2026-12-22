#!/usr/bin/env bash
# Lancer depuis la racine avec un appareil de développement connecté.
set -eu
adb install --no-incremental -r Onde.apk
adb shell am start -W -n fr.onde/.Main
mkdir -p build/mesures
dir=build/mesures/$(date +%Y%m%d-%H%M%S)
mkdir "$dir"
adb shell getprop ro.product.model >"$dir/appareil.txt"
adb shell getconf PAGE_SIZE >>"$dir/appareil.txt"
adb shell dumpsys gfxinfo fr.onde reset > /dev/null
sleep "${1:-60}"
adb shell dumpsys gfxinfo fr.onde framestats >"$dir/frames.txt"
adb shell dumpsys thermalservice >"$dir/thermique.txt"
adb shell dumpsys media.audio_flinger >"$dir/audio.txt"
adb shell dumpsys meminfo fr.onde >"$dir/memoire.txt"
adb shell pidof fr.onde
echo "$dir"
