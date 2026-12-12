# Gutschein-Wallet (Android)

Ein digitales Wallet für Gutscheine: erhaltene Gutscheine sammeln, verschenkte im Blick behalten,
Fristen und Verjährung nicht verpassen. Alles bleibt auf dem eigenen Handy.

| Wallet | Detail mit QR-Code | Erfassen | Monatsübersicht |
| --- | --- | --- | --- |
| ![](docs/screenshots/wallet.png) | ![](docs/screenshots/detail-qr.png) | ![](docs/screenshots/erfassen.png) | ![](docs/screenshots/monatsuebersicht.png) |

## Funktionen

**Wallet**
- Zwei Bereiche: **Erhalten** (meine Gutscheine) und **Verschenkt** (an wen, wofür, schon eingelöst?).
- Arten: Wertgutschein, Leistung/Erlebnis, persönlicher Gutschein (z. B. „1× Kochen“ – ein Versprechen, das man selbst noch einlösen muss).
- Guthaben gesamt, Anzahl aktiv, Anzahl „≤ 30 Tage“. Suche, Sortierung (Frist, Wert, Name, neueste), Archiv für eingelöste Gutscheine.
- Teileinlösung: Restwert anpassen. Bei 0 € gilt der Gutschein als eingelöst.

**Erfassen**
- Freitextfelder: Bezeichnung, Händler/Anbieter, Kategorie, Person (von wem/für wen), Anlass, Code, PIN, Website, Notizen. Für häufige Werte gibt es Schnellauswahl-Chips.
- **Foto** von Vorder- und Rückseite mit der Handykamera oder aus der Galerie. Das Foto wird automatisch nach **QR- und Strichcodes** durchsucht (QR, EAN, Code 128, PDF417, Aztec, Data Matrix …). Ein gefundener Code wird übernommen.
- Alternativ **„Code live scannen“** (Google-Code-Scanner) oder Code manuell hinterlegen.
- **Adresse mit Vorschlägen**: Beim Tippen schlägt Google Maps Adressen und Geschäfte vor. Ohne API-Schlüssel übernimmt der Android-Geocoder (nur Adressen).

**Vorzeigen an der Kasse**
- Der Code wird groß neu erzeugt. „Groß anzeigen“ schaltet das Display auf volle Helligkeit.
- **„Originalbild anzeigen“** öffnet das Foto im Vollbild. Es ist zoombar und lässt sich zwischen Vorder- und Rückseite umschalten.
- Gutscheincode und PIN lassen sich mit einem Tipp kopieren. „Route“ öffnet Google Maps, „Website“ den Browser.

**Fristen & Verjährung**
- „Gültig bis“ (aufgedrucktes Datum) und **Verjährung** getrennt.
- Die Verjährung wird automatisch aus dem Kaufdatum berechnet: 3 Jahre ab Ende des Kaufjahres (§§ 195, 199 BGB). Beispiel: Kauf am 12.12.2026 → verjährt mit Ablauf des 31.12.2029. Manuelles Überschreiben ist möglich.
- **Erinnerungen** vor Ablauf, Vorlauf frei wählbar (Standard: 90, 30, 7 und 1 Tag vorher), außerdem am Fristtag und einmal nach Ablauf. Jede Stufe wird nur einmal gemeldet. Ändert sich eine Frist, beginnen die Erinnerungen neu.

**Monatsübersicht**
- Am 1. jedes Monats (Tag einstellbar) erscheint eine Benachrichtigung mit allen aktiven Gutscheinen, Guthaben und dringenden Fristen.
- Tippen öffnet die Übersicht in der App, gruppiert nach Dringlichkeit: abgelaufen, ≤ 30 Tage, 1–3 Monate, später, ohne Frist.

**Karte**
- Interaktive Google-Karte von Deutschland mit allen aktiven Gutscheinen, die einen Ort haben. Grün = erhalten, blau = verschenkt, orange = Frist ≤ 30 Tage.
- Tippen auf das Info-Fenster öffnet den Gutschein.
- Ohne API-Schlüssel zeigt die Karte eine Liste der Gutscheine mit Ort.

**Datensicherung**
- Einstellungen → „Sichern“ legt eine ZIP-Datei mit allen Gutscheinen und Fotos an (z. B. in Google Drive oder „Downloads“). „Wiederherstellen“ spielt sie auf einem neuen Handy wieder ein.
- Zusätzlich ist die automatische Android-Sicherung aktiv.

## Installieren (APK)

`dist/Gutschein-Wallet.apk` läuft auf Android 8.0 und neuer.

1. Die Datei auf dem Handy herunterladen, z. B. über GitHub → `gutschein-app/dist/Gutschein-Wallet.apk` → „Download“.
2. Antippen. Android fragt einmalig, ob der Browser bzw. die Dateien-App „unbekannte Apps installieren“ darf → erlauben.
3. **Installieren**. Warnt Google Play Protect, über „Weitere Details“ → „Trotzdem installieren“ fortfahren.
4. Beim ersten Start die **Benachrichtigungen erlauben**, sonst kommen keine Erinnerungen.

> Diese APK enthält noch **keinen Google-Maps-Schlüssel**. Karte und Geschäftssuche laufen deshalb im Ersatzmodus (Liste statt Karte, Adressvorschläge über Android). Alles andere funktioniert vollständig.

**Updates:** Android installiert ein Update nur, wenn es mit demselben Schlüssel signiert ist. Diese APK wurde mit einem Entwicklungsschlüssel gebaut. Bevor eine Version mit anderem Schlüssel installiert wird: Sicherung anlegen, App deinstallieren, neue Version installieren, Sicherung wiederherstellen.

## Google Maps einrichten

Für Karte und Geschäftssuche braucht die App einen eigenen API-Schlüssel von Google:

1. In der [Google Cloud Console](https://console.cloud.google.com/) ein Projekt anlegen. Ein **Rechnungskonto** (Kreditkarte) ist Pflicht, auch wenn die Nutzung im Freikontingent bleibt.
2. Unter „APIs & Dienste“ aktivieren: **Maps SDK for Android** und **Places API (New)**.
3. Einen **API-Schlüssel** erstellen und einschränken:
   - Anwendungsbeschränkung „Android-Apps“: Paketname `de.gutscheinwallet` plus SHA-1 des eigenen Signaturzertifikats (`./gradlew signingReport`).
   - API-Beschränkung: nur die beiden oben genannten APIs.
4. Den Schlüssel in `local.properties` eintragen (wird nicht eingecheckt): `MAPS_API_KEY=AIza…`
5. App neu bauen (siehe unten).

Kosten: Kartenanzeigen im Maps SDK for Android sind kostenlos. Adress-Vorschläge (Places Autocomplete) haben ein monatliches Freikontingent, das für den privaten Gebrauch in aller Regel reicht. Die aktuellen Preise stehen bei Google. Ein Budget-Alarm in der Cloud Console schützt vor Überraschungen.

## Selbst bauen

Voraussetzungen: JDK 17 oder neuer, Android SDK (Plattform 36). Mit Android Studio einfach den Ordner `gutschein-app` öffnen.

```bash
cd gutschein-app
echo "sdk.dir=/pfad/zum/android-sdk" > local.properties   # Android Studio erledigt das automatisch
echo "MAPS_API_KEY=AIza..." >> local.properties             # optional
./gradlew testDebugUnitTest      # Unit- und Screenshot-Tests
./gradlew assembleRelease        # -> app/build/outputs/apk/release/app-release.apk
```

Eigener Signaturschlüssel (empfohlen, damit Updates immer passen): `keystore/release.properties` mit `storeFile`, `storePassword`, `keyAlias` und `keyPassword` anlegen. Der Ordner `keystore/` wird nicht eingecheckt.

`./gradlew testDebugUnitTest` legt außerdem Screenshots aller Hauptbildschirme unter `app/build/screenshots/` ab (Robolectric, kein Gerät nötig).

## Aufbau

| Bereich | Inhalt |
| --- | --- |
| `data/` | `Voucher` (Room-Entity), DAO, Datenbank, Repository, Einstellungen (DataStore), Foto-Ablage, ZIP-Sicherung |
| `domain/Deadlines.kt` | Verjährungsberechnung, relevante Frist, Dringlichkeit, Logik der Erinnerungsstufen (mit Unit-Tests) |
| `reminders/` | Benachrichtigungskanäle, tägliche Prüfung per WorkManager (Fristen + Monatsübersicht) |
| `scan/` | QR-/Strichcode-Erkennung aus Fotos (ML Kit), Live-Scanner, Code-Erzeugung zum Vorzeigen (ZXing) |
| `places/` | Adressvorschläge: Google Places Autocomplete, Android-Geocoder als Ersatz |
| `ui/` | Jetpack Compose (Material 3): Wallet, Detail, Erfassen, Karte, Übersicht, Einstellungen, Foto-Viewer |

Technik: Kotlin, Jetpack Compose, Room, WorkManager, DataStore, Google Maps Compose, Places SDK, ML Kit, ZXing, Coil.

## Datenschutz

Gutscheine, Fotos und Codes liegen ausschließlich im privaten Speicher der App. Ins Internet gehen nur:
- die Adress-Suchbegriffe an Google, solange man tippt,
- das Laden der Karte,
- einmalig der Download des Code-Scanner-Moduls über die Google Play-Dienste.

Eine Cloud-Synchronisation gibt es (noch) nicht.

## Grenzen

- Benachrichtigungen kommen zur eingestellten Uhrzeit, manchmal mit einigen Minuten Verzögerung. Ein Vollbild-Pop-up über anderen Apps erlaubt Android für normale Apps nicht. Die Erinnerungen erscheinen deshalb als Benachrichtigung mit Pop-up-Vorschau („Heads-up“).
- Manche Hersteller (z. B. Xiaomi, Huawei, teils Samsung) beenden Hintergrundaufgaben aggressiv. Dann in den Android-Einstellungen die Akku-Optimierung für die App ausschalten.
- Die Hinweise zur Verjährung sind allgemeine Informationen und keine Rechtsberatung. Ein aufgedrucktes Ablaufdatum kann im Einzelfall wirksam sein.
