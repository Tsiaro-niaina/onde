#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")/.."
cargo test --locked
cargo build --locked --release --features host-jni
javac -d build/test tests/Main.java
java -Xcheck:jni -ea -Djava.library.path=target/release -cp build/test fr.onde.Main
javac -d build/test app/src/main/java/fr/onde/Policy.java tests/PolicyTest.java
java -ea -cp build/test fr.onde.PolicyTest
javac -cp build/test -d build/test tests/host/android/{media,os}/*.java app/src/main/java/fr/onde/Sound.java tests/host/AudioTest.java
java -Xcheck:jni -ea -Djava.library.path=target/release -cp build/test fr.onde.AudioTest
javac -cp build/test -d build/test app/src/main/java/fr/onde/CameraGeometry.java tests/CameraGeometryTest.java
java -Xcheck:jni -ea -Djava.library.path=target/release -cp build/test fr.onde.CameraGeometryTest
javac -d build/test-stats tests/host/android/util/Log.java tests/host/TelemetryTest.java app/src/main/java/fr/onde/{CameraGeometry,Telemetry}.java
java -ea -cp build/test-stats fr.onde.TelemetryTest >build/test-stats/sample.log
python3 scripts/stats.py --direct <build/test-stats/sample.log
python3 scripts/stats.py <build/test-stats/sample.log >build/test-stats/report.txt
grep -q '90° sensible mixte' build/test-stats/report.txt
grep -q '270° standard vide' build/test-stats/report.txt
javac -d build/test app/src/main/java/fr/onde/GlassOptics.java tests/GlassOpticsTest.java
java -ea -cp build/test fr.onde.GlassOpticsTest
