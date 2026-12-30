#!/bin/bash
# Compila Skyly.apk senza Gradle. Serve un Android SDK con platforms;android-36 e build-tools;36.0.0 (variabile ANDROID_SDK) e un JDK 17+.
# Firma: KEYSTORE e KEYSTORE_PASS. Senza, si crea una chiave di prova in locale: l'app funziona, ma non aggiorna quella ufficiale.
set -e; cd "$(dirname "$0")"; S=${ANDROID_SDK:-${ANDROID_HOME:-$HOME/sdk}}; BT=$S/build-tools/36.0.0; J=$S/platforms/android-36/android.jar
if [ -z "$KEYSTORE" ]; then KEYSTORE=$PWD/prova.keystore; export KEYSTORE_PASS=diprova; [ -f "$KEYSTORE" ] || keytool -genkeypair -keystore "$KEYSTORE" -storepass "$KEYSTORE_PASS" -alias prova -keyalg RSA -keysize 2048 -validity 10000 -dname CN=Prova; fi
: "${KEYSTORE_PASS:?manca la password della chiave}"; export KEYSTORE_PASS
rm -rf out; mkdir -p out/c out/d out/gen
"$BT/aapt2" compile --dir res -o out/res.zip
"$BT/aapt2" link -o out/a.apk -I "$J" --java out/gen --manifest AndroidManifest.xml out/res.zip
javac -nowarn -source 11 -target 11 -d out/c -cp "$J" src/it/stagioni/wallpaper/*.java out/gen/it/stagioni/wallpaper/R.java
"$BT/d8" --release --min-api 26 --lib "$J" --output out/d $(find out/c -name '*.class')
(cd out/d && zip -q ../a.apk classes.dex)
"$BT/zipalign" -f 4 out/a.apk out/b.apk
"$BT/apksigner" sign --ks "$KEYSTORE" --ks-pass env:KEYSTORE_PASS --out out/Skyly.apk out/b.apk
rm -f out/b.apk; "$BT/apksigner" verify --print-certs out/Skyly.apk | grep SHA-256 | head -1; ls -l out/Skyly.apk
