#!/bin/bash
set -e
cd "$(dirname "$0")"
SDK=/opt/android; BT=$SDK/build-tools/35.0.0; AJ=$SDK/platforms/android-35/android.jar
rm -rf build && mkdir -p build/classes build/dex
$BT/aapt2 compile --dir res -o build/res.zip
$BT/aapt2 link -o build/base.apk -I $AJ --manifest AndroidManifest.xml -R build/res.zip --java build/gen --auto-add-overlay
javac --release 8 -nowarn -encoding UTF-8 -classpath $AJ -d build/classes $(find src build/gen -name '*.java') 2>&1 | grep -v "Picked up\|warning\|^Note" || true
test -f build/classes/com/deyan/evsaat/MainActivity.class
$BT/d8 --min-api 21 --lib $AJ --output build/dex $(find build/classes -name '*.class') 2>&1 | grep -v "Picked up" || true
cp build/base.apk build/unsigned.apk && (cd build/dex && zip -q ../unsigned.apk classes.dex)
$BT/zipalign -f -p 4 build/unsigned.apk build/aligned.apk
$BT/apksigner sign --ks key.jks --ks-pass pass:evsaat123 --key-pass pass:evsaat123 --out build/EvKumandasi.apk build/aligned.apk 2>&1 | grep -v Picked || true
$BT/apksigner verify build/EvKumandasi.apk && echo SIGNED-OK
