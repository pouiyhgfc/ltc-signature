# Techniek: LTC Signature

Kotlin en Jetpack Compose. De app is Engels, code en uitleg zijn Nederlands.

## Opbouw
- `app/`: de app zelf, pakket en app-id `nl.ltc.handtekening`. Die id nooit veranderen, anders is het voor Android een andere app.
- `deel/`: kleuren, letters, knoppen, mappenkeuze, toegang, prullenbak en leesgeheugen. Dezelfde map staat ook in de andere LTC-apps (ltc-video, ltc-music, ltc-pdf, ltc-signature, ltc-books). Verbeter je hier iets algemeens, zet het dan ook daar.

## Bouwen
JDK 21 en `ANDROID_HOME` met `platforms;android-37.0` en `build-tools;36.0.0`.
- `./gradlew testDebugUnitTest` voor de tests, `./gradlew :app:assembleRelease` voor de app.
- `-Pproef` bouwt ook voor een nagebootste telefoon (x86_64).
- Nieuwe versie: `versionCode` en `versionName` in `app/build.gradle.kts` ophogen.

## Ondertekenen
De sleutel staat nooit in de repo. Alleen met deze sleutel gaat een nieuwe versie over de oude heen.
- `LTC_SLEUTEL`: het volledige pad naar het sleutelbestand (`.p12`).
- `LTC_SLEUTEL_WACHTWOORD`: het wachtwoord.
Zonder `LTC_SLEUTEL` wordt de standaardsleutel van Android gebruikt, alleen om te proberen.
Controle: `apksigner verify --print-certs app-release.apk`; de SHA-256 van het certificaat begint met `b83e300d`.

## Nieuwe versie uitbrengen
De README is de korte pagina met de download, `docs/guide.md` de uitgebreide uitleg.
De downloadknop wijst naar `LTC-Signature.apk` op de branch `download`. Die branch bevat alleen de app, zodat `main` klein blijft.
Ondertekende app bouwen, op `download` het bestand vervangen, en op `main` versie en grootte in `docs/download.svg` bijwerken.

## Om te weten
- `plaats()` rekent een plek op het scherm om naar de pdf, ook bij gedraaide bladzijden; nagekeken bij 0, 90, 180 en 270 graden met Poppler.
- Tekst en datum gaan als plaatje in de pdf: dan klopt elke letter, ook Arabisch of Chinees.
- Het resultaat wordt pas zichtbaar als het helemaal geschreven is (`IS_PENDING`); mislukt het, dan blijft er geen half bestand achter.
- Mappen: nieuw is `Download/LTC Signed`, `Download/LTC Getekend` van versie 1 blijft in de lijst staan.
