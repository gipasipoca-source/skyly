#!/bin/bash
# Controlla l'APK in release/ e pubblica la Release. Lo usa .github/workflows/release.yml.
# L'APK arriva già firmato: qui non ci sono chiavi né password. Con PROVA=1 controlla soltanto.
set -euo pipefail; shopt -s nullglob
FIRMA=49862ff6d078d3551f31190d1da21768fda5515c948b314a80865bed52aebaf7
no() { echo "::error::$*"; exit 1; }
SDK=${ANDROID_SDK:-${ANDROID_HOME:-}}; BT=$(ls -d "$SDK"/build-tools/* | sort -V | tail -1)

a=(release/*.apk); [ ${#a[@]} -eq 1 ] || no "In release/ serve un solo APK, ce ne sono ${#a[@]}"
apk=${a[0]}
info=$("$BT/aapt2" dump badging "$apk" | sed -n 1p)
campo() { sed -n "s/.* $1='\([^']*\)'.*/\1/p" <<<"$info"; }
pkg=$(sed -n "s/^package: name='\([^']*\)'.*/\1/p" <<<"$info"); ver=$(campo versionName); code=$(campo versionCode)
[ "$pkg" = it.stagioni.wallpaper ] || no "Pacchetto sbagliato: $pkg"
[[ $ver =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] || no "Versione non valida: $ver"
[ "$(basename "$apk")" = "Skyly-$ver.apk" ] || no "Il file deve chiamarsi Skyly-$ver.apk"
grep -q "android:versionCode=\"$code\" android:versionName=\"$ver\"" AndroidManifest.xml || no "APK $ver ($code) e codice hanno versioni diverse"
certs=$("$BT/apksigner" verify --print-certs "$apk" | sed -n 's/^.*certificate SHA-256 digest: //p')
[ "$certs" = "$FIRMA" ] || no "L'APK non ha la firma ufficiale"
grep -q '^## Novità' release/note.md || no "In release/note.md manca ## Novità"
grep -q "Skyly-$ver.apk" release/note.md || no "release/note.md parla di un'altra versione"
echo "APK a posto: Skyly $ver ($code), firma ufficiale"
[ -z "${PROVA:-}" ] || exit 0

if gh release view "v$ver" >/dev/null 2>&1; then echo "La release v$ver c'è già: niente da fare"; exit 0; fi
last=$(gh release list --exclude-drafts --exclude-pre-releases --limit 1 --json tagName --jq '.[0].tagName // "v0"')
[ "$(printf '%s\n' "${last#v}" "$ver" | sort -V | tail -1)" = "$ver" ] || no "$ver non è più recente di $last"
# GitHub a volte risponde con un errore temporaneo: si riprova, senza mai pubblicare due volte.
for i in 1 2 3 4; do
  gh release create "v$ver" "$apk" --target "$GITHUB_SHA" --title "Skyly $ver" --notes-file release/note.md --latest && break
  if gh release view "v$ver" --json isDraft,assets --jq 'select(.isDraft | not) | .assets[].name' 2>/dev/null | grep -qx "Skyly-$ver.apk"; then break; fi
  [ $i -lt 4 ] || no "GitHub non ha accettato la release v$ver"
  sleep $((i * 15))
done
echo "Pubblicata v$ver"
