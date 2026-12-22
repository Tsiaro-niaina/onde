#!/usr/bin/env bash
set -eu
mkdir -p build/deps
cd build/deps
fetch(){
 local repo=https://repo.maven.apache.org/maven2
 local ext=${4:-jar}
 if [[ $ext = aar || $1 = com/google/firebase ]]; then repo=https://dl.google.com/dl/android/maven2; fi
 local file=$2.$ext
 if [[ ! -s $file ]]; then
 curl -fsSL --retry 3 "$repo/$1/$2/$3/$2-$3.$ext" -o "$file.tmp"
 mv "$file.tmp" "$file"
 fi
 if [[ $ext = aar ]]; then unzip -p "$file" classes.jar > "$2.jar"; fi
}
for name in tasks-core tasks-vision; do fetch com/google/mediapipe "$name" 0.10.21 aar; done
for name in flogger flogger-system-backend; do fetch com/google/flogger "$name" 0.6; done
fetch com/google/guava guava 27.0.1-android
fetch com/google/guava failureaccess 1.0.1
fetch com/google/protobuf protobuf-javalite 4.26.1
fetch com/google/auto/value auto-value-annotations 1.8.1
fetch javax/inject javax.inject 1
fetch com/google/android/datatransport transport-api 3.0.0 aar
for name in transport-backend-cct transport-runtime; do fetch com/google/android/datatransport "$name" 3.1.0 aar; done
fetch com/google/firebase firebase-encoders 17.0.0
fetch com/google/firebase firebase-encoders-proto 16.0.0
fetch com/google/firebase firebase-encoders-json 18.0.0 aar
sha256sum -c ../../scripts/checksums
