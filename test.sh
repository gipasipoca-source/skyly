#!/bin/bash
# Controlli con Robolectric, senza telefono. Prima serve ./build.sh; la prima volta Maven scarica le librerie in libs/.
# Schermate dell'interfaccia: UI=tema:scheda:sfondo,... (per esempio UI=dark:0:4), risultato in shots/
set -e; cd "$(dirname "$0")"; J=${ANDROID_SDK:-${ANDROID_HOME:-$HOME/sdk}}/platforms/android-36/android.jar
if [ ! -d libs ]; then
  mvn -q dependency:copy-dependencies -DoutputDirectory=libs
  for a in libs/*.aar; do [ -f "$a" ] || continue; unzip -qo -p "$a" classes.jar > "${a%.aar}.jar"; rm "$a"; done
fi
L=$(printf '%s:' "$PWD"/libs/*.jar)$J; rm -rf tc; mkdir -p tc/com/android/tools shots
printf "android_merged_manifest=$PWD/AndroidManifest.xml\nandroid_resource_apk=$PWD/out/a.apk\nandroid_custom_package=it.stagioni.wallpaper\n" > tc/com/android/tools/test_config.properties
javac -nowarn -d tc -cp "$L" src/it/stagioni/wallpaper/*.java out/gen/it/stagioni/wallpaper/R.java test/*.java
[ "$1" = compila ] || java -Dui="$UI" -Xmx2g -cp "tc:$L" org.junit.runner.JUnitCore it.stagioni.wallpaper.Checks
