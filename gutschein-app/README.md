# Gutschein-Wallet (Android)

Ein digitales Wallet für Gutscheine: erhaltene Gutscheine sammeln, verschenkte im Blick behalten,
Fristen und Verjährung nicht verpassen. Alles bleibt auf dem eigenen Handy.

| Wallet | Detail mit QR-Code | Erfassen | Karte |
| --- | --- | --- | --- |
| ![](docs/screenshots/wallet.png) | ![](docs/screenshots/detail-qr.png) | ![](docs/screenshots/erfassen.png) | ![](docs/screenshots/karte.png) |

| Kategorie-Filter | Zuschneiden | Infos zum Händler | Dunkel |
| --- | --- | --- | --- |
| ![](docs/screenshots/kategorie-filter.png) | ![](docs/screenshots/zuschneiden.png) | ![](docs/screenshots/haendler-infos.png) | ![](docs/screenshots/dunkel.png) |

## Funktionen

**Wallet**
- Zwei Bereiche: **Erhalten** (meine Gutscheine) und **Verschenkt** (an wen, wofür, schon eingelöst?).
- Arten: Wertgutschein, Leistung/Erlebnis, persönlicher Gutschein (z. B. „1× Kochen“ – ein Versprechen, das man selbst noch einlösen muss).
- Guthaben gesamt, Anzahl aktiv, Anzahl „≤ 30 Tage“. Suche, Sortierung (Frist, Wert, Name, neueste), Archiv für eingelöste Gutscheine.
- Teileinlösung: Restwert anpassen. Bei 0 € gilt der Gutschein als eingelöst.
- **Piktogramme je Kategorie**: Jeder Gutschein zeigt ein schlichtes Symbol seiner Kategorie (Buch für Bücher, Besteck für Restaurant, Blatt für Wellness …). Dieselbe Kategorie hat überall dasselbe Piktogramm – in der Liste, der Übersicht, auf der Karte und in den Filtern. Eigene Kategorien werden über Stichwörter zugeordnet („Buchhandlung“ → Buch, „Therme“ → Wellness), unbekannte bekommen ein Etikett. Ohne Kategorie richtet sich das Symbol nach der Art des Gutscheins.
- **Nach Kategorie filtern**: Wallet, Übersicht und Karte haben eine Filterleiste mit allen vorhandenen Kategorien samt Anzahl.

**Erfassen**
- **Händler / Geschäft ist Pflichtfeld** (außer bei persönlichen Gutscheinen) und zugleich die Suche: „Thalia Köln“ tippen, Vorschlag wählen – Name, Adresse und Kartenposition werden in einem Schritt übernommen. Keine Doppeleingabe.
- Die **Kategorie** wird beim Händlervorschlag meist automatisch erkannt (Buchhandlung → Bücher, Restaurant → Restaurant); sonst per Schnellauswahl mit Piktogrammen oder frei eintippen.
- Weitere Felder: Bezeichnung (optional, sonst wird der Händler angezeigt), Person (von wem/für wen), Anlass, Code, PIN, Notizen. Für häufige Werte gibt es Schnellauswahl-Chips.
- **Foto** von Vorder- und Rückseite mit der Handykamera oder aus der Galerie. Danach öffnet sich das **Zuschneiden**: Ecken/Kanten ziehen, Rahmen verschieben, um 90° drehen – oder „Ohne Zuschneiden“. Gespeicherte Fotos lassen sich später erneut zuschneiden.
- Das ungeschnittene Original wird in voller Auflösung nach **QR- und Strichcodes** durchsucht (QR, EAN, Code 128, PDF417, Aztec, Data Matrix …). Ein gefundener Code wird übernommen.
- Alternativ **„Code live scannen“** (Google-Code-Scanner) oder Code manuell hinterlegen.
- **Adresse** hat eine eigene Suche, falls sie vom Händlervorschlag abweicht.

**Infos zum Händler – automatisch recherchiert**
- Nach Auswahl des Händlers sucht die App anhand von **Händlername + Ort** die **Website**, Telefonnummer, Öffnungszeiten und eine Kurzbeschreibung des Unternehmens.
- Quellen: OpenStreetMap (Filialdaten), Wikidata (offizielle Website) und Wikipedia (Beschreibung). Die Quelle wird angezeigt und ist verlinkt.
- Nur leere Felder werden gefüllt – eigene Eingaben haben immer Vorrang. Wechselt der Händler, werden die automatisch ergänzten Werte wieder entfernt.
- Offline? Dann wird die Recherche nach dem Speichern im Hintergrund nachgeholt. In der Detailansicht gibt es zusätzlich „Fehlende Infos online suchen“.
- Kleine, lokale Geschäfte ohne Eintrag in OpenStreetMap/Wikipedia findet die Recherche nicht immer – dann bleibt das Feld leer.

**Vorzeigen an der Kasse**
- Der Code wird groß neu erzeugt. „Groß anzeigen“ schaltet das Display auf volle Helligkeit.
- **„Originalbild anzeigen“** öffnet das Foto im Vollbild. Es ist zoombar und lässt sich zwischen Vorder- und Rückseite umschalten.
- Gutscheincode und PIN lassen sich mit einem Tipp kopieren. „Route“ öffnet die Karten-App (z. B. Google Maps), „Website“ den Browser, die Telefonnummer die Telefon-App.

**Fristen & Verjährung**
- „Gültig bis“ (aufgedrucktes Datum) und **Verjährung** getrennt.
- Die Verjährung wird automatisch aus dem Kaufdatum berechnet: 3 Jahre ab Ende des Kaufjahres (§§ 195, 199 BGB). Beispiel: Kauf am 12.12.2026 → verjährt mit Ablauf des 31.12.2029. Manuelles Überschreiben ist möglich.
- **Erinnerungen** vor Ablauf, Vorlauf frei wählbar (Standard: 90, 30, 7 und 1 Tag vorher), außerdem am Fristtag und einmal nach Ablauf. Jede Stufe wird nur einmal gemeldet. Ändert sich eine Frist, beginnen die Erinnerungen neu.

**Monatsübersicht**
- Am 1. jedes Monats (Tag einstellbar) erscheint eine Benachrichtigung mit allen aktiven Gutscheinen, Guthaben und dringenden Fristen.
- Tippen öffnet die Übersicht in der App, gruppiert nach Dringlichkeit: abgelaufen, ≤ 30 Tage, 1–3 Monate, später, ohne Frist.

**Karte**
- Interaktive **OpenStreetMap**-Karte (kein Konto, kein API-Schlüssel nötig): mit zwei Fingern zoomen, verschieben, Doppeltipp zum Hineinzoomen, Zoom-Tasten.
- Alle aktiven Gutscheine mit Ort als Pins mit Kategorie-Piktogramm: grün = erhalten, blau = verschenkt, orange = Frist ≤ 30 Tage. Filter: Alle / Erhalten / Verschenkt und nach Kategorie.
- Tippen auf einen Pin zeigt den Gutschein unten als Karte, ein weiterer Tipp öffnet ihn.
- **Mein Standort**: blauer Punkt mit Richtung (nach Standortfreigabe), Knopf zum Hinzoomen. „Alle zeigen“ zoomt wieder auf alle Gutscheine.

**Datensicherung**
- Einstellungen → „Sichern“ legt eine ZIP-Datei mit allen Gutscheinen und Fotos an (z. B. in Google Drive oder „Downloads“). „Wiederherstellen“ spielt sie auf einem neuen Handy wieder ein.
- Zusätzlich ist die automatische Android-Sicherung aktiv.

## Installieren (APK)

`dist/Gutschein-Wallet.apk` läuft auf Android 8.0 und neuer.

1. Die Datei auf dem Handy herunterladen, z. B. über GitHub → `gutschein-app/dist/Gutschein-Wallet.apk` → „Download“.
2. Antippen. Android fragt einmalig, ob der Browser bzw. die Dateien-App „unbekannte Apps installieren“ darf → erlauben.
3. **Installieren**. Warnt Google Play Protect, über „Weitere Details“ → „Trotzdem installieren“ fortfahren.
4. Beim ersten Start die **Benachrichtigungen erlauben**, sonst kommen keine Erinnerungen.
5. Beim ersten Öffnen der Karte den **Standort erlauben** (optional), damit der eigene Standort angezeigt wird und Vorschläge in der Nähe zuerst kommen.

Karte, Händlersuche und Recherche funktionieren ohne weitere Einrichtung.

**Update von 0.1/0.2:** Einfach über die alte Version installieren – die Gutscheine bleiben erhalten (die Datenbank wird automatisch erweitert).

**Updates:** Android installiert ein Update nur, wenn es mit demselben Schlüssel signiert ist. Diese APK wurde mit einem Entwicklungsschlüssel gebaut. Bevor eine Version mit anderem Schlüssel installiert wird: Sicherung anlegen, App deinstallieren, neue Version installieren, Sicherung wiederherstellen.

## Optional: Google-Vorschläge statt OpenStreetMap

Standardmäßig kommen die Händler- und Adressvorschläge von OpenStreetMap (Dienst „Photon“) – kostenlos und ohne Schlüssel. Google kennt vor allem bei kleinen Geschäften oft mehr Einträge. Wer das möchte, hinterlegt einen eigenen Schlüssel; die Karte bleibt OpenStreetMap.

1. In der [Google Cloud Console](https://console.cloud.google.com/) ein Projekt anlegen (Rechnungskonto ist Pflicht, das monatliche Freikontingent reicht privat in aller Regel).
2. **Places API (New)** aktivieren und einen **API-Schlüssel** erstellen. Einschränken auf „Android-Apps“ (Paketname `de.gutscheinwallet` + SHA-1 aus `./gradlew signingReport`) und auf die Places API.
3. In `local.properties` eintragen (wird nicht eingecheckt): `MAPS_API_KEY=AIza…` und die App neu bauen.

## Selbst bauen

Voraussetzungen: JDK 17 oder neuer, Android SDK (Plattform 36). Mit Android Studio einfach den Ordner `gutschein-app` öffnen.

```bash
cd gutschein-app
echo "sdk.dir=/pfad/zum/android-sdk" > local.properties   # Android Studio erledigt das automatisch
echo "MAPS_API_KEY=AIza..." >> local.properties             # optional (Google-Vorschläge)
./gradlew testDebugUnitTest      # Unit- und Screenshot-Tests
./gradlew assembleRelease        # -> app/build/outputs/apk/release/app-release.apk
```

Eigener Signaturschlüssel (empfohlen, damit Updates immer passen): `keystore/release.properties` mit `storeFile`, `storePassword`, `keyAlias` und `keyPassword` anlegen. Der Ordner `keystore/` wird nicht eingecheckt.

`./gradlew testDebugUnitTest` legt außerdem Screenshots aller Hauptbildschirme unter `app/build/screenshots/` ab (Robolectric, kein Gerät nötig).

## Aufbau

| Bereich | Inhalt |
| --- | --- |
| `data/` | `Voucher` (Room-Entity), DAO, Datenbank, Repository, Einstellungen (DataStore), Foto-Ablage, ZIP-Sicherung |
| `domain/Categories.kt` | Kategorien, Stichwort-Zuordnung, Erkennung aus OpenStreetMap/Google (mit Unit-Tests); Piktogramme in `ui/components/CategoryStyle.kt` |
| `domain/Deadlines.kt` | Verjährungsberechnung, relevante Frist, Dringlichkeit, Logik der Erinnerungsstufen (mit Unit-Tests) |
| `reminders/` | Benachrichtigungskanäle, tägliche Prüfung per WorkManager (Fristen + Monatsübersicht) |
| `scan/` | QR-/Strichcode-Erkennung aus Fotos (ML Kit), Live-Scanner, Code-Erzeugung zum Vorzeigen (ZXing) |
| `places/` | Händler- und Adressvorschläge: Photon/OpenStreetMap, optional Google Places |
| `info/` | Online-Recherche (OpenStreetMap/Nominatim, Wikidata, Wikipedia), Auswertung der Antworten (mit Unit-Tests), Hintergrund-Nachholen per WorkManager |
| `ui/crop/` | Zuschneiden (Rahmen-Logik mit Unit-Tests) |
| `ui/` | Jetpack Compose (Material 3): Wallet, Detail, Erfassen, Karte (osmdroid), Übersicht, Einstellungen, Foto-Viewer |

Technik: Kotlin, Jetpack Compose, Room, WorkManager, DataStore, osmdroid (OpenStreetMap), ML Kit, ZXing, Coil; optional Places SDK.

## Datenschutz

Gutscheine, Fotos und Codes liegen ausschließlich im privaten Speicher der App. Ins Internet gehen nur:
- die Suchbegriffe für Händler/Adressen, solange man tippt (an photon.komoot.io, mit Google-Schlüssel an Google); mit Standortfreigabe zusätzlich der ungefähre Standort, damit Treffer in der Nähe zuerst kommen,
- für die Recherche **nur Händlername und Ort** (an nominatim.openstreetmap.org, wikidata.org, de.wikipedia.org) – keine Codes, Beträge oder Personen,
- das Laden der Kartenkacheln (tile.openstreetmap.org; werden im App-Cache zwischengespeichert),
- einmalig der Download des Code-Scanner-Moduls über die Google Play-Dienste.

Der eigene Standort wird nur auf dem Handy angezeigt und nirgends gespeichert.

Eine Cloud-Synchronisation gibt es (noch) nicht.

## Grenzen

- Benachrichtigungen kommen zur eingestellten Uhrzeit, manchmal mit einigen Minuten Verzögerung. Ein Vollbild-Pop-up über anderen Apps erlaubt Android für normale Apps nicht. Die Erinnerungen erscheinen deshalb als Benachrichtigung mit Pop-up-Vorschau („Heads-up“).
- Manche Hersteller (z. B. Xiaomi, Huawei, teils Samsung) beenden Hintergrundaufgaben aggressiv. Dann in den Android-Einstellungen die Akku-Optimierung für die App ausschalten.
- Die Hinweise zur Verjährung sind allgemeine Informationen und keine Rechtsberatung. Ein aufgedrucktes Ablaufdatum kann im Einzelfall wirksam sein.
- Die Online-Recherche nutzt freie Dienste mit fairen Nutzungsregeln (ein Händler wird nur einmal recherchiert). Die gefundenen Infos können veraltet sein – die Quelle ist immer angegeben.
