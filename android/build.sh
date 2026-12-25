#!/usr/bin/env bash
# Build using JDK 21 and the official Android SDK command-line tools.
set -euo pipefail
cd "$(dirname "$0")"
sdk=${ANDROID_HOME:?Set ANDROID_HOME to your Android SDK}
tools=$sdk/build-tools/36.0.0
platform=$sdk/platforms/android-36/android.jar
export PATH="$tools:$JAVA_HOME/bin:$PATH"
mkdir -p build
work=$(mktemp -d "$PWD/build/work.XXXXXX")
mkdir -p "$work"/{classes,dex,generated}
kotlin_home=${KOTLIN_HOME:-$(dirname "$(dirname "$(realpath "$(command -v kotlinc)")")")}
aapt2 compile --dir res -o "$work/res.zip"
aapt2 link -I "$platform" --manifest AndroidManifest.xml -A assets --java "$work/generated" \
  -o "$work/base.apk" "$work/res.zip"
javac --release 17 -d "$work/classes" "$work/generated/app/knhub/android/R.java"
kotlinc src/app/knhub/android/*.kt -jvm-target 17 -classpath "$platform:$work/classes" -d "$work/kotlin.jar"
jar cf "$work/resources.jar" -C "$work/classes" .
d8 --lib "$platform" --min-api 28 --output "$work/dex" "$work/kotlin.jar" \
  "$work/resources.jar" "$kotlin_home/lib/kotlin-stdlib.jar"
(cd "$work/dex" && zip -q "$work/base.apk" classes.dex)
zipalign -f 4 "$work/base.apk" "$work/aligned.apk"
if [[ -n ${KH_KEYSTORE:-} ]]; then
  output=build/K-Hub.apk
  signing=(--ks "$KH_KEYSTORE" --ks-key-alias "${KH_KEY_ALIAS:?Set KH_KEY_ALIAS}")
else
  output=build/K-Hub-test.apk
  key=build/test.keystore
  if [[ ! -e $key ]]; then
    keytool -genkeypair -keystore "$key" -alias androiddebugkey -storepass android \
      -keypass android -keyalg RSA -keysize 2048 -validity 3650 -dname "CN=Android Debug,O=Android,C=US"
  fi
  signing=(--ks "$key" --ks-pass pass:android --ks-key-alias androiddebugkey)
fi
apksigner sign "${signing[@]}" --out "$output" "$work/aligned.apk"
apksigner verify --verbose "$output"
zipalign -c 4 "$output"
echo "Built $output"
