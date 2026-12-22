#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${ANDROID_HOME:?Définir ANDROID_HOME}"
tools="${BUILD_TOOLS:-$ANDROID_HOME/build-tools/35.0.0}"
android="$ANDROID_HOME/platforms/android-35/android.jar"
scripts/deps.sh
echo 'fbc2a30080c3c557093b5ddfc334698132eb341044ccee322ccf8bcf3607cde1  app/src/main/assets/hands.task'|sha256sum -c -
cargo build --locked --release --target aarch64-linux-android
mkdir -p build/{classes,dex,generated,lib/arm64-v8a}
cp target/aarch64-linux-android/release/libonde.so build/lib/arm64-v8a/
unzip -p build/deps/tasks-vision.aar jni/arm64-v8a/libmediapipe_tasks_vision_jni.so >build/lib/arm64-v8a/libmediapipe_tasks_vision_jni.so
"$tools/aapt2" compile --dir app/src/main/res -o build/resources.zip
"$tools/aapt2" link --manifest app/src/main/AndroidManifest.xml -I "$android" \
  -A app/src/main/assets -0 task --java build/generated -o build/base.apk build/resources.zip
javac -encoding UTF-8 --release 11 -proc:none -cp "$android:build/deps/*" -d build/classes build/generated/fr/onde/R.java app/src/main/java/fr/onde/*.java
"$tools/d8" --min-api 28 --lib "$android" --output build/dex build/deps/*.jar build/classes/fr/onde/*.class
(cd build && zip -q base.apk lib/arm64-v8a/*.so && cd dex && zip -q ../base.apk classes*.dex)
"$tools/zipalign" -f 4 build/base.apk build/aligned.apk
if [[ ! -f debug.jks ]]; then
 keytool -genkeypair -keystore debug.jks -storepass android -keypass android -alias onde -keyalg RSA -keysize 2048 -validity 3650 -dname CN=Onde
fi
"$tools/apksigner" sign --ks debug.jks --ks-pass pass:android --out Onde.apk build/aligned.apk
"$tools/apksigner" verify --verbose Onde.apk
sha256sum Onde.apk > Onde.apk.sha256
