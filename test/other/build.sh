#!/bin/bash
# A pretend second app. usage: build.sh plain|links
set -e
cd "$(dirname "$0")"
BT=$ANDROID_HOME/build-tools/35.0.1; LIB=$ANDROID_HOME/platforms/android-35/android.jar; W=../../out/other-$1; rm -rf $W; mkdir -p $W/cls $W/dex; cp AndroidManifest.xml $W/
if [ "$1" = links ]; then python3 - $W/AndroidManifest.xml <<'P'
import sys; f=sys.argv[1]; s=open(f).read()
s=s.replace('<!--LINKS-->','<activity android:name=".Deep" android:exported="true"><intent-filter><action android:name="android.intent.action.VIEW"/><category android:name="android.intent.category.DEFAULT"/><category android:name="android.intent.category.BROWSABLE"/><data android:scheme="https"/><data android:host="sarrthiias.com" android:pathPrefix="/study-v2"/></intent-filter></activity>')
open(f,'w').write(s)
P
fi
$BT/aapt2 link -o $W/base.apk -I $LIB --manifest $W/AndroidManifest.xml --min-sdk-version 24 --target-sdk-version 35
javac -nowarn -source 11 -target 11 -classpath $LIB -d $W/cls $(find java -name '*.java') 2>/dev/null
$BT/d8 --release --min-api 24 --lib $LIB --output $W/dex $(find $W/cls -name '*.class')
(cd $W/dex && zip -q ../base.apk classes.dex); $BT/zipalign -f 4 $W/base.apk ../../out/other-$1.apk
