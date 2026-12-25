#!/usr/bin/env bash
set -eo pipefail
cd "$(dirname "$0")/.."
deps=${ROBOLECTRIC_HOME:-/workspace/kh-android/checks}
kotlin_home=${KOTLIN_HOME:-$(dirname "$(dirname "$(realpath "$(command -v kotlinc)")")")}
work=$(ls -td build/work.*/ | head -1)
cp="$deps/target/dependency/*:$deps/android-all-14-robolectric-10818077.jar:$work/kotlin.jar:$work/resources.jar:$kotlin_home/lib/kotlin-stdlib.jar"
mkdir -p build/tests/com/android/tools build/screens
cat >build/tests/com/android/tools/test_config.properties <<PROPS
android_merged_manifest=$PWD/AndroidManifest.xml
android_resource_apk=$PWD/${work}base.apk
android_custom_package=app.knhub.android
PROPS
javac -proc:none -classpath "$cp" -d build/tests tests/LayoutTest.java
java -Duser.home="$HOME" -Drobolectric.offline=true -Drobolectric.dependency.dir="$deps" \
    -Dscreens="$PWD/build/screens" -cp "build/tests:$cp" org.junit.runner.JUnitCore app.knhub.android.LayoutTest
