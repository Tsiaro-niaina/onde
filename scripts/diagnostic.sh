#!/usr/bin/env bash
# Collecte locale pour une installation existante de fr.onde.
set -euo pipefail
umask 077
cd "$(dirname "$0")/.."
duration=${1:-60}
label=${2:-essai}
[[ $duration =~ ^[1-9][0-9]{0,3}$ && $label =~ ^[a-zA-Z0-9_-]+$ ]] || { echo "Usage : $0 secondes nom_sans_espace"; exit 2; }
command -v adb >/dev/null || { echo "Installer android-tools avec dnf."; exit 1; }
adb get-state >/dev/null || exit 1
adb shell pm path fr.onde | grep -q '^package:' || { echo "Installer Onde.apk avant le test."; exit 1; }
mkdir -p build/mesures
dir=$(mktemp -d "build/mesures/$(date +%Y%m%d-%H%M%S)-$label-XXXX")
echo "Dossier local : $dir"
logpid=
stoplog(){
  if [[ -n $logpid ]]; then
    kill "$logpid" 2>/dev/null || true
    wait "$logpid" 2>/dev/null || true
    logpid=
  fi
}
trap stoplog EXIT
dump(){
  local name=$1
  shift
  adb shell dumpsys "$@" >"$dir/$name.txt" 2>>"$dir/erreurs.txt" || echo "Indisponible : $name" >>"$dir/erreurs.txt"
}
{
  for prop in ro.product.model ro.build.version.release ro.build.version.sdk ro.product.cpu.abilist; do
    printf '%s ' "$prop"
    adb shell getprop "$prop"
  done
  printf 'PAGE_SIZE '
  adb shell getconf PAGE_SIZE || true
  echo "Essai $label, durée prévue $duration s"
} >"$dir/appareil.txt"
echo "Lancement d’Onde. Pour un démarrage à froid, fermer l’application avant ce script."
adb shell am start -W -n fr.onde/.Main | tee "$dir/lancement.txt"
pid=$(adb shell pidof -s fr.onde | tr -d '\r' || true)
if [[ ! $pid =~ ^[0-9]+$ ]]; then
  echo "Processus absent. Dernières erreurs ciblées dans demarrage.txt."
  adb logcat -d -t 500 -v threadtime | grep -Ei 'fr\.onde|[[:space:]]Onde[[:space:]]*:' >"$dir/demarrage.txt" || true
  exit 1
fi
adb logcat --pid="$pid" -T 500 -v threadtime >"$dir/logcat.txt" 2>>"$dir/erreurs.txt" &
logpid=$!
echo "Choisir le profil, activer Réglages → Mesures, revenir au jeu libre."
read -r -p "Appuyer sur Entrée pour commencer. " _
dump thermique-debut thermalservice
dump memoire-debut meminfo fr.onde
dump reset gfxinfo fr.onde reset
first=$(wc -l < "$dir/logcat.txt")
echo "Jouer pendant $duration s. Garder Onde au premier plan."
start=$SECONDS
while (( SECONDS-start < duration )); do
  current=$(adb shell pidof -s fr.onde | tr -d '\r' || true)
  if [[ $current != "$pid" ]]; then
    echo "Onde interrompu ou appareil déconnecté." | tee -a "$dir/erreurs.txt"
    break
  fi
  remaining=$((duration-SECONDS+start))
  if (( remaining > 5 )); then sleep 5; elif (( remaining > 0 )); then sleep "$remaining"; fi
done
echo "Durée observée $((SECONDS-start)) s" >>"$dir/appareil.txt"
last=$(wc -l < "$dir/logcat.txt")
if (( last > first )); then
  sed -n "$((first+1)),${last}p" "$dir/logcat.txt" | grep 'OndeStats' > "$dir/stats.log" || true
fi
dump frames gfxinfo fr.onde framestats
dump memoire-fin meminfo fr.onde
dump thermique-fin thermalservice
dump audio media.audio_flinger
stoplog
if [[ -s "$dir/stats.log" ]]; then
  python3 scripts/stats.py < "$dir/stats.log" | tee "$dir/resume.txt"
fi
grep -Ei 'Total frames rendered|Janky frames|percentile:|TOTAL PSS' "$dir/frames.txt" "$dir/memoire-fin.txt" || true
echo "Collecte terminée : $dir"
echo "Relire les fichiers avant partage. audio.txt et les relevés thermiques concernent tout le système."
