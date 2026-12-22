#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
sdk=${ANDROID_HOME:-$HOME/.cache/crv-sdk}
tools=${BUILD_TOOLS:-$sdk/build-tools/34.0.0}
jar=${ANDROID_JAR:-$sdk/platforms/android-24/android.jar}
export PATH="$tools:$PATH"
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
mkdir -p "$out/res/drawable" "$out/classes" build
cp ../app/src/main/res/drawable/ic_launcher_foreground.xml "$out/res/drawable/"
aapt package -M AndroidManifest.xml -I "$jar" -S "$out/res" -F "$out/app.apk"
javac --release 8 -classpath "$jar" -d "$out/classes" *.java
javac --release 8 -classpath "$out/classes" -d "$out/tests" test/SpeedTest.java
java -ea -cp "$out/classes:$out/tests" org.femto.crv.SpeedTest
d8 --lib "$jar" --min-api 24 --output "$out" "$out"/classes/org/femto/crv/*.class
zip -qj "$out/app.apk" "$out/classes.dex"
zipalign 4 "$out/app.apk" "$out/aligned.apk"
key="$HOME/.android/femto-debug.jks"
mkdir -p "$HOME/.android"
if [[ ! -f "$key" ]]; then
    keytool -genkeypair -keystore "$key" -storepass android -keypass android -alias debug \
        -keyalg RSA -validity 3650 -dname 'CN=Android Debug'
fi
apk=build/Femto-CRV.apk
apksigner sign --ks "$key" --ks-pass pass:android --out "$apk" "$out/aligned.apk"
apksigner verify --verbose --min-sdk-version 24 "$apk"
aapt dump badging "$apk" | sed -n "1,5p"
