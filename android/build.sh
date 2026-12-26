#!/bin/bash
set -e
export JAVA_TOOL_OPTIONS=
BT=/home/claude/sdk/x_build-tools_r35_linux.zip/android-15; PF=/home/claude/sdk/x_platform-34-ext7_r03.zip/android-34/android.jar
cd "$(dirname "$0")"; rm -rf out; mkdir -p out/cls out/gen out/dex
$BT/aapt2 compile --dir res -o out/res.zip
$BT/aapt2 link -I $PF --manifest AndroidManifest.xml --java out/gen -o out/a.apk out/res.zip --auto-add-overlay
javac -nowarn -source 8 -target 8 -bootclasspath $PF:$BT/core-lambda-stubs.jar -d out/cls $(find src out/gen -name '*.java') 2>&1 | grep -v "^warning\|^Note\|warnings$" || true
$BT/d8 --release --min-api 24 --lib $PF --output out/dex $(find out/cls -name '*.class')
(cd out/dex && zip -q -j ../a.apk classes.dex)
$BT/zipalign -f 4 out/a.apk out/b.apk
[ -f keys/baha.jks ] || { mkdir -p keys; head -c 24 /dev/urandom | base64 | tr -d '/+=' > keys/password.txt; keytool -genkeypair -keystore keys/baha.jks -alias baha -keyalg RSA -keysize 3072 -validity 12000 -dname "CN=Tabaq Baha" -storepass:file keys/password.txt -keypass:file keys/password.txt 2>/dev/null; }
$BT/apksigner sign --ks keys/baha.jks --ks-key-alias baha --ks-pass file:keys/password.txt --out out/baha.apk out/b.apk
$BT/apksigner verify --print-certs out/baha.apk | head -2; ls -l out/baha.apk
