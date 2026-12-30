#!/bin/bash
# Builds the app with the tools of the Android SDK, without Gradle.
# usage: build.sh release|test   ->  out/<kind>.apk  (aligned, not signed)
set -e
cd "$(dirname "$0")"
KIND=$1; CODE=$(cat version.txt)
BT=$ANDROID_HOME/build-tools/35.0.1; LIB=$ANDROID_HOME/platforms/android-35/android.jar
W=out/$KIND; rm -rf "$W"; mkdir -p "$W/src" "$W/cls" "$W/dex"
cp -r java res assets AndroidManifest.xml "$W/src/"
echo "package io.github.saim777.mypath; final class BuildInfo { static final int CODE = $CODE; }" > "$W/src/java/io/github/saim777/mypath/BuildInfo.java"
if [ "$KIND" = test ]; then
  sed -i 's#"https://saim777.github.io"#"http://localhost:8080"#; s/TEST = false/TEST = true/' "$W/src/java/io/github/saim777/mypath/MainActivity.java"
  sed -i 's/usesCleartextTraffic="false"/usesCleartextTraffic="true"/' "$W/src/AndroidManifest.xml"
fi
"$BT/aapt2" compile --dir "$W/src/res" -o "$W/res.zip"
"$BT/aapt2" link -o "$W/base.apk" -A "$W/src/assets" -I "$LIB" --manifest "$W/src/AndroidManifest.xml" --java "$W/src/java" --min-sdk-version 24 --target-sdk-version 35 --version-code "$CODE" --version-name "1.$CODE" "$W/res.zip"
javac -nowarn -source 11 -target 11 -classpath "$LIB" -d "$W/cls" $(find "$W/src/java" -name '*.java') 2>&1 | grep -v "warning\|^Note" || true
"$BT/d8" --release --min-api 24 --lib "$LIB" --output "$W/dex" $(find "$W/cls" -name '*.class')
(cd "$W/dex" && zip -q -X ../base.apk classes.dex)
"$BT/zipalign" -f -p 4 "$W/base.apk" "out/$KIND.apk"
ls -la "out/$KIND.apk"
