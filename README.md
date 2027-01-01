# Skyly

Sfondo animato per Android che segue le stagioni, il sole e il meteo reale del luogo che scegli.

**[Scarica l'ultima versione](https://github.com/gipasipoca-source/skyly/releases/latest)** · Android 8 o successivo · gratis, senza pubblicità

[Dona con PayPal](https://www.paypal.me/SimonePola92) · [Ko-fi](https://ko-fi.com/simonepola)

![Valle, Mare, Città e Lago nelle diverse stagioni e con meteo diverso](img/stagioni.jpg)

## Cosa fa

- Undici sfondi: Valle, Mare, Città, Lago, Spazio, Colline, Giappone, Villaggio, Deserto, Cascata e Draghi
- Alba, tramonto, notte e luna seguono l'ora e il luogo
- Alberi, prati e neve cambiano con la stagione
- Pioggia, neve, nebbia, nuvole e temporali seguono il meteo reale
- Pioggia, neve e temporali compaiono solo se li conferma la stazione aeroportuale più vicina, quando ce n'è una entro 60 km
- Il meteo si aggiorna in tempo reale oppure ogni 15 minuti, 30 minuti, 1 ora o 3 ore, a scelta
- Nella scheda Prova puoi vedere ogni stagione e ogni tempo senza cambiare lo sfondo
- Avvisa quando esce una nuova versione, la scarica e la installa
- Animazione a 30, 60 o 120 fotogrammi al secondo, a scelta, anche con il risparmio energetico se lo attivi
- Temi Automatico, Chiaro, Scuro, Amoled e Dinamico (Dinamico richiede Android 12)

![Spazio di giorno e di notte, Colline, Giappone e Villaggio](img/sfondi.jpg)

![Deserto di giorno e di notte, Cascata d'estate e con la neve](img/deserto-cascata.jpg)

![Draghi in primavera, d'estate, di notte e con la neve](img/draghi.jpg)

![La Terra di notte con le luci delle città, e con un temporale](img/spazio.jpg)

## Installazione

1. Sul telefono apri [l'ultima versione](https://github.com/gipasipoca-source/skyly/releases/latest) e scarica `Skyly-….apk`.
2. Apri il file. Android può chiederti di permettere l'installazione dal browser o dal gestore file.
3. Apri Skyly, scegli uno sfondo e impostalo.

Dalla 1.5.0 Skyly si aggiorna da sola: quando esce una nuova versione te lo dice, e tu tocchi **Scarica e installa**. La prima volta Android chiede di autorizzare Skyly a installare app. Dalle versioni precedenti, installa quella nuova sopra quella che hai.

## Privacy

Il luogo resta sul telefono. A Open-Meteo, che fornisce il meteo, arrivano solo le coordinate, arrotondate a circa dieci chilometri, e il nome della città quando la cerchi. Ad aviationweather.gov, che dice se piove davvero alla stazione vicina, arriva solo la zona. A GitHub l'app chiede circa ogni ora qual è l'ultima versione, senza inviare dati tuoi; il controllo si può spegnere in Dettagli. La posizione è facoltativa: puoi scegliere la città a mano.

## Fonti

- Meteo: [Open-Meteo](https://open-meteo.com/) (CC BY 4.0)
- Osservazioni delle stazioni aeroportuali (METAR): [aviationweather.gov](https://aviationweather.gov/), National Weather Service degli Stati Uniti
- Luci delle città: NASA Earth Observatory, Black Marble 2016
- Terre emerse: Natural Earth

## Compilare

Servono JDK 17 o successivo e un Android SDK con `platforms;android-36` e `build-tools;36.0.0`. Gradle non serve.

```
ANDROID_SDK=/percorso/sdk ./build.sh   # crea out/Skyly.apk
ANDROID_SDK=/percorso/sdk ./test.sh    # la prima volta serve Maven
```

**Pubblicare una versione:** si mette in `release/` l'APK già firmato con il testo `note.md`. Quando arriva su `main`, GitHub controlla firma e versione e crea la Release. La chiave di firma non è nel repository né su GitHub.

Senza `KEYSTORE` e `KEYSTORE_PASS` l'app viene firmata con una chiave di prova: funziona, ma non può aggiornare quella ufficiale.

## Licenza

Il codice è distribuito con licenza [GNU GPL-3.0](LICENSE).

## Sostieni il progetto

Skyly è gratis. Se ti piace e vuoi sostenerne lo sviluppo, puoi fare una piccola donazione con [PayPal](https://www.paypal.me/SimonePola92) o [Ko-fi](https://ko-fi.com/simonepola). Grazie!

---

**In English:** Skyly is a free live wallpaper for Android 8 or later that follows the seasons, the sun and the real weather. The app is in Italian and open source under GPL-3.0. Download the APK from the [latest release](https://github.com/gipasipoca-source/skyly/releases/latest).
