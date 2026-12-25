#!/bin/bash
# Builds simple-hotspot.apk with the Android SDK tools directly (no Gradle).
set -euo pipefail
cd "$(dirname "$0")"
SDK="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
BT="$SDK/build-tools/36.0.0"
JAR="$SDK/platforms/android-36/android.jar"
export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@17}"
export PATH="$JAVA_HOME/bin:$PATH"
rm -rf build && mkdir -p build/classes build/stubs
"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link -I "$JAR" --manifest AndroidManifest.xml --java build/gen -o build/app.apk build/res.zip
javac -nowarn -source 11 -target 11 -d build/stubs stubs/android/net/ConnectivityManager.java
javac -nowarn -source 11 -target 11 -classpath "build/stubs:$JAR" -d build/classes $(find src build/gen -name '*.java')
find build/classes -name '*.class' -print0 | xargs -0 "$BT/d8" --release --min-api 28 --lib "$JAR" --classpath build/stubs --output build
(cd build && zip -q app.apk classes.dex)
"$BT/zipalign" -f 4 build/app.apk build/aligned.apk
"$BT/apksigner" sign --ks "$HOME/.android/debug.keystore" --ks-pass pass:android --out simple-hotspot.apk build/aligned.apk
echo "Built simple-hotspot.apk"
