# Gutschein-Wallet (Android)

Ein digitales Wallet für Gutscheine: erhaltene Gutscheine sammeln, verschenkte im Blick behalten,
Fristen und Verjährung nicht verpassen. Alles bleibt auf dem eigenen Handy.

| Wallet | Detail mit QR-Code | Erfassen | Karte |
| --- | --- | --- | --- |
| ![](docs/screenshots/wallet.png) | ![](docs/screenshots/detail-qr.png) | ![](docs/screenshots/erfassen.png) | ![](docs/screenshots/karte.png) |

| Kategorie-Filter | Zuschneiden | Infos zum Händler | Dunkel |
| --- | --- | --- | --- |
| ![](docs/screenshots/kategorie-filter.png) | ![](docs/screenshots/zuschneiden.png) | ![](docs/screenshots/haendler-infos.png) | ![](docs/screenshots/dunkel.png) |

**Neu in 0.4**

| Einrichtung | Texterkennung | Doppelt? | Personen |
| --- | --- | --- | --- |
| ![](docs/screenshots/einrichtung.png) | ![](docs/screenshots/texterkennung.png) | ![](docs/screenshots/duplikat.png) | ![](docs/screenshots/personen.png) |

| Pins gebündelt | Piktogramm wählen | App-Sperre | Sicherheit & Nähe |
| --- | --- | --- | --- |
| ![](docs/screenshots/karte-buendel.png) | ![](docs/screenshots/piktogramm.png) | ![](docs/screenshots/app-sperre.png) | ![](docs/screenshots/einstellungen-sicherheit.png) |

## Funktionen

**Einrichtung beim ersten Start**
- Beim ersten Öffnen führt die App durch alles, was Erinnerungen dauerhaft zuverlässig macht – mit grünem Haken für Erledigtes:
  - **Benachrichtigungen erlauben**.
  - **„App-Aktivitäten pausieren, wenn sie nicht verwendet wird“ ausschalten** (Android 12+; unter Android 11 „Berechtigungen entfernen, wenn App nicht verwendet wird“, unter Android 6–10 die entsprechende Play-Protect-Option). Sonst entzieht Android einer App, die einige Monate nicht geöffnet wurde, die Berechtigungen – und Erinnerungen bleiben aus. Gerade eine Gutschein-App öffnet man oft monatelang nicht.
  - **Akku-Optimierung ausnehmen** (empfohlen), damit die tägliche Prüfung nicht verschoben wird.
  - Optional: Standort, Erinnerung „in der Nähe“, App-Sperre.
- Jeder Punkt öffnet direkt die passende Android-Einstellung. Die Einrichtung ist später unter Einstellungen → „Einrichtung & Berechtigungen prüfen“ erreichbar. Fehlt etwas Wichtiges, erscheint in der Wallet ein Hinweis.

**Wallet**
- Zwei Bereiche: **Erhalten** (meine Gutscheine) und **Verschenkt** (an wen, wofür, schon eingelöst?).
- Arten: Wertgutschein, Leistung/Erlebnis, persönlicher Gutschein (z. B. „1× Kochen“ – ein Versprechen, das man selbst noch einlösen muss).
- Guthaben gesamt, Anzahl aktiv, Anzahl „≤ 30 Tage“. Suche, Sortierung (Frist, Wert, Name, neueste), Archiv für eingelöste Gutscheine.
- Teileinlösung: Restwert anpassen. Bei 0 € gilt der Gutschein als eingelöst.
- **Piktogramme je Kategorie**: Jeder Gutschein zeigt ein schlichtes Symbol seiner Kategorie (Buch für Bücher, Besteck für Restaurant, Blatt für Wellness …). Dieselbe Kategorie hat überall dasselbe Piktogramm – in der Liste, der Übersicht, auf der Karte und in den Filtern. Eigene Kategorien werden über Stichwörter zugeordnet („Buchhandlung“ → Buch, „Therme“ → Wellness), unbekannte bekommen ein Etikett. Ohne Kategorie richtet sich das Symbol nach der Art des Gutscheins.
- **Piktogramm wählbar**: Im Formular auf das Piktogramm neben der Kategorie tippen (oder Einstellungen → „Kategorien & Piktogramme“) und aus 39 Symbolen wählen. Die Wahl gilt für alle Gutscheine dieser Kategorie; „Automatisch“ stellt das erkannte Symbol wieder her.
- **Nach Kategorie filtern**: Wallet, Übersicht und Karte haben eine Filterleiste mit allen vorhandenen Kategorien samt Anzahl.

**Erfassen**
- **Händler / Geschäft ist Pflichtfeld** (außer bei persönlichen Gutscheinen) und zugleich die Suche: „Thalia Köln“ tippen, Vorschlag wählen – Name, Adresse und Kartenposition werden in einem Schritt übernommen. Keine Doppeleingabe.
- Die **Kategorie** wird beim Händlervorschlag meist automatisch erkannt (Buchhandlung → Bücher, Restaurant → Restaurant); sonst per Schnellauswahl mit Piktogrammen oder frei eintippen.
- Weitere Felder: Bezeichnung (optional, sonst wird der Händler angezeigt), Person (von wem/für wen), Anlass, Code, PIN, Notizen. Für häufige Werte gibt es Schnellauswahl-Chips.
- **Foto** von Vorder- und Rückseite mit der Handykamera oder aus der Galerie. Danach öffnet sich das **Zuschneiden**: Ecken/Kanten ziehen, Rahmen verschieben, um 90° drehen – oder „Ohne Zuschneiden“. Gespeicherte Fotos lassen sich später erneut zuschneiden.
- Das ungeschnittene Original wird in voller Auflösung nach **QR- und Strichcodes** durchsucht (QR, EAN, Code 128, PDF417, Aztec, Data Matrix …). Ein gefundener Code wird übernommen.
- **Texterkennung**: Gleichzeitig wird der Text auf dem Foto erkannt – auf dem Gerät, ohne Upload (ML Kit). Die App liest daraus **Wert, Gutscheincode, PIN, „gültig bis“ (auch „06/2028“ oder „März 2027“ → Monatsende), Kauf-/Ausstellungsdatum, Website** und schlägt einen Händlernamen vor. Ein Dialog zeigt alles zum Abhaken; vorausgewählt sind nur Felder, die noch leer sind.
- Alternativ **„Code live scannen“** (Google-Code-Scanner) oder Code manuell hinterlegen.
- **„Teilen“ an die App**: In WhatsApp, der Galerie, einer E-Mail oder einem Online-Shop auf „Teilen“ → „Gutschein-Wallet“. Bilder öffnen direkt das Zuschneiden mit Code- und Texterkennung, bei **PDFs** wird die erste Seite als Bild übernommen, **Text** (z. B. ein Online-Gutschein aus einer E-Mail) wird ausgewertet und auf Wunsch in die Notizen gelegt.
- **Doppelte erkennen**: Gleicher QR-/Strichcode, gleiche Gutscheinnummer (Leerzeichen, Bindestriche und Groß-/Kleinschreibung egal) oder – ohne Code – gleicher Händler, Wert und Ablaufdatum. Die App warnt schon beim Erfassen und beim Speichern („Vorhandenen öffnen“ / „Trotzdem speichern“).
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

**Überblick pro Person**
- Übersicht → „Personen“: alle, von denen du Gutscheine bekommen oder denen du welche geschenkt hast – mit offenem Guthaben, offenen Geschenken und Anlässen.
- Die Personenseite zeigt beide Richtungen samt Historie (auch eingelöste) und einen Hinweis „Schon verschenkt: Kino, Bücher …“ für die nächste Geschenkidee. Erreichbar auch über den Namen in der Gutschein-Detailansicht.

**Erinnerung „in der Nähe“** (optional, Einstellungen)
- Kommst du an einem Geschäft vorbei, für das du einen aktiven Gutschein hast, erscheint ein Hinweis mit Wert und Frist – höchstens einmal pro Woche und Gutschein. Umkreis 100 m bis 1 km.
- Technisch über Geofences der Google Play-Dienste: Android prüft energiesparend selbst und weckt die App nur am Geschäft. Die App fragt den Standort nicht ständig ab und speichert ihn nicht.
- Braucht den Standortzugriff „Immer zulassen“ (die App erklärt das vor der Abfrage). Überwacht werden bis zu 100 Orte, dringende Fristen zuerst. Nach einem Neustart werden die Orte automatisch wieder angelegt.

**App-Sperre** (optional, Einstellungen → Sicherheit)
- Entsperren mit **Fingerabdruck, Gesicht oder der Displaysperre** (PIN/Muster/Passwort) des Geräts. Erneut sperren sofort oder nach 1, 5 oder 15 Minuten im Hintergrund. Kamera und Galerie aus der App heraus lösen keine Sperre aus.
- Bei aktiver Sperre zeigt die App-Übersicht von Android keine Vorschau des Inhalts (Android 13+).
- **Passkeys?** Passkeys dienen der Anmeldung bei Online-Diensten mit Konto und Server. Die Gutschein-Wallet hat beides nicht – die Daten liegen nur auf dem Gerät. Sie nutzt deshalb dieselbe Geräte-Entsperrung, mit der auf dem Handy auch Passkeys freigegeben werden; ein Passkey selbst brächte hier keinen zusätzlichen Schutz.

**Monatsübersicht**
- Am 1. jedes Monats (Tag einstellbar) erscheint eine Benachrichtigung mit allen aktiven Gutscheinen, Guthaben und dringenden Fristen.
- Tippen öffnet die Übersicht in der App, gruppiert nach Dringlichkeit: abgelaufen, ≤ 30 Tage, 1–3 Monate, später, ohne Frist.

**Karte**
- Interaktive **OpenStreetMap**-Karte (kein Konto, kein API-Schlüssel nötig): mit zwei Fingern zoomen, verschieben, Doppeltipp zum Hineinzoomen, Zoom-Tasten.
- Alle aktiven Gutscheine mit Ort als Pins mit Kategorie-Piktogramm: grün = erhalten, blau = verschenkt, orange = Frist ≤ 30 Tage. Filter: Alle / Erhalten / Verschenkt und nach Kategorie.
- Tippen auf einen Pin zeigt den Gutschein unten als Karte, ein weiterer Tipp öffnet ihn.
- **Pins bündeln**: Liegen Pins dicht beieinander, zeigt die Karte einen Kreis mit der Anzahl (orange, wenn darunter eine Frist ≤ 30 Tage ist). Tippen zoomt hinein; liegen alle am selben Ort (z. B. Einkaufszentrum), erscheint unten die Liste der Gutscheine. Beim Zoomen werden die Bündel neu berechnet.
- **Mein Standort**: blauer Punkt mit Richtung (nach Standortfreigabe), Knopf zum Hinzoomen. „Alle zeigen“ zoomt wieder auf alle Gutscheine.

**Datensicherung**
- Einstellungen → „Sichern“ legt eine ZIP-Datei mit allen Gutscheinen und Fotos an (z. B. in Google Drive oder „Downloads“). „Wiederherstellen“ spielt sie auf einem neuen Handy wieder ein.
- Zusätzlich ist die automatische Android-Sicherung aktiv.

## Installieren (APK)

`dist/Gutschein-Wallet.apk` läuft auf Android 8.0 und neuer. Ab Version 0.4 ist sie mit dem **eigenen Release-Schlüssel** der Gutschein-Wallet signiert (Zertifikat SHA-256 `2C:9D:6A:E4:57:08:DB:1D:DF:2C:11:D2:03:50:F7:F5:B6:F3:92:43:E7:A0:AB:47:B1:70:8B:1E:A5:59:3A:BC`).

1. Die Datei auf dem Handy herunterladen, z. B. über GitHub → `gutschein-app/dist/Gutschein-Wallet.apk` → „Download“.
2. Antippen. Android fragt einmalig, ob der Browser bzw. die Dateien-App „unbekannte Apps installieren“ darf → erlauben.
3. **Installieren**. Warnt Google Play Protect, über „Weitere Details“ → „Trotzdem installieren“ fortfahren.
4. Beim ersten Start führt die **Einrichtung** durch Benachrichtigungen, „App nicht pausieren“ und Akku-Optimierung – bitte alles grün machen, sonst können Erinnerungen ausbleiben.
5. Optional den **Standort** erlauben (Karte, Vorschläge in der Nähe, Erinnerung „in der Nähe“).

Karte, Händlersuche und Recherche funktionieren ohne weitere Einrichtung.

**Einmaliger Umstieg von 0.1–0.3 auf 0.4:** Die alten Versionen waren mit einem Entwicklungsschlüssel signiert, 0.4 mit dem eigenen Schlüssel. Android lässt ein Update nur mit demselben Schlüssel zu, deshalb einmalig:
1. In der alten Version Einstellungen → **Sichern** (ZIP z. B. in „Downloads“ oder Google Drive).
2. Alte App **deinstallieren**.
3. Version 0.4 **installieren**.
4. Einstellungen → **Wiederherstellen** und die ZIP wählen.

Ab dann gehen alle Updates wieder direkt über die installierte Version – Gutscheine und Einstellungen bleiben erhalten.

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

Eigener Signaturschlüssel: `keystore/release.properties` mit `storeFile`, `storePassword`, `keyAlias` und `keyPassword` anlegen. Der Ordner `keystore/` wird nicht eingecheckt. Ohne diese Datei wird mit dem Debug-Schlüssel signiert – eine solche APK lässt sich **nicht** über die installierte Version aktualisieren.

## Signierter Build über GitHub Actions

Damit jede neue Version mit demselben Schlüssel signiert wird – egal wo gebaut wird –, baut der Workflow `.github/workflows/gutschein-wallet.yml` bei jedem Push die App, führt alle Tests aus und signiert die APK. Der Schlüssel liegt **nur in den Repository-Secrets**, nie im (öffentlichen) Repository.

Einmalig einrichten: GitHub → Repository → **Settings → Secrets and variables → Actions → New repository secret**, vier Secrets anlegen:

| Secret | Inhalt |
| --- | --- |
| `KEYSTORE_BASE64` | Inhalt der Datei `KEYSTORE_BASE64.txt` (der Keystore, base64-kodiert) |
| `KEYSTORE_PASSWORD` | Keystore-Passwort |
| `KEY_ALIAS` | `gutscheinwallet` |
| `KEY_PASSWORD` | Schlüssel-Passwort |

Danach: GitHub → **Actions** → „Gutschein-Wallet APK“ → letzter Lauf → unter *Artifacts* die APK herunterladen. Über „Run workflow“ mit Haken „GitHub-Release mit der APK erstellen“ entsteht zusätzlich ein Release mit fester Download-Seite. Der Workflow bricht ab, falls die APK versehentlich nur mit dem Debug-Schlüssel signiert wäre. Fehlen die Secrets, laufen nur die Tests.

**Den Keystore und die Passwörter sicher aufbewahren** (z. B. Passwort-Manager). Geht der Schlüssel verloren, lässt sich die installierte App nicht mehr aktualisieren – dann bliebe nur wieder der Weg über Sichern/Deinstallieren/Wiederherstellen.

`./gradlew testDebugUnitTest` legt außerdem Screenshots aller Hauptbildschirme unter `app/build/screenshots/` ab (Robolectric, kein Gerät nötig).

## Aufbau

| Bereich | Inhalt |
| --- | --- |
| `data/` | `Voucher` (Room-Entity), DAO, Datenbank, Repository, Einstellungen (DataStore), Foto-Ablage, ZIP-Sicherung |
| `domain/Categories.kt` | Kategorien, Stichwort-Zuordnung, Erkennung aus OpenStreetMap/Google (mit Unit-Tests); Piktogramme in `ui/components/CategoryStyle.kt` |
| `domain/Deadlines.kt` | Verjährungsberechnung, relevante Frist, Dringlichkeit, Logik der Erinnerungsstufen (mit Unit-Tests) |
| `domain/VoucherText.kt` | Auswertung erkannter/geteilter Texte: Betrag, Daten, Code, PIN, Website (mit Unit-Tests) |
| `domain/Duplicates.kt`, `domain/Persons.kt` | Duplikaterkennung und Personen-Überblick (mit Unit-Tests) |
| `nearby/` | Erinnerung „in der Nähe“: Geofences, Empfänger, Neustart-Wiederherstellung |
| `security/`, `ui/lock/` | App-Sperre (BiometricPrompt mit Geräte-PIN als Ausweichweg), Sperrbildschirm |
| `share/` | Empfang von „Teilen“: Bilder, PDF (erste Seite), Text |
| `ui/setup/` | Einrichtung beim ersten Start, Prüfung von Benachrichtigungen, App-Pausierung und Akku-Optimierung |
| `ui/map/Clustering.kt` | Bündeln der Kartenpins (Web-Mercator-Pixel, mit Unit-Tests) |
| `ui/person/` | Personenliste und Personenseite |
| `reminders/` | Benachrichtigungskanäle, tägliche Prüfung per WorkManager (Fristen + Monatsübersicht) |
| `scan/` | QR-/Strichcode- und Texterkennung aus Fotos (ML Kit, auf dem Gerät), Live-Scanner, Code-Erzeugung zum Vorzeigen (ZXing) |
| `places/` | Händler- und Adressvorschläge: Photon/OpenStreetMap, optional Google Places |
| `info/` | Online-Recherche (OpenStreetMap/Nominatim, Wikidata, Wikipedia), Auswertung der Antworten (mit Unit-Tests), Hintergrund-Nachholen per WorkManager |
| `ui/crop/` | Zuschneiden (Rahmen-Logik mit Unit-Tests) |
| `ui/` | Jetpack Compose (Material 3): Wallet, Detail, Erfassen, Karte (osmdroid), Übersicht, Einstellungen, Foto-Viewer |

Technik: Kotlin, Jetpack Compose, Room, WorkManager, DataStore, osmdroid (OpenStreetMap), ML Kit (Barcode + Text), Play-Dienste Standort (Geofences), AndroidX Biometric, ZXing, Coil; optional Places SDK.

## Datenschutz

Gutscheine, Fotos und Codes liegen ausschließlich im privaten Speicher der App. Ins Internet gehen nur:
- die Suchbegriffe für Händler/Adressen, solange man tippt (an photon.komoot.io, mit Google-Schlüssel an Google); mit Standortfreigabe zusätzlich der ungefähre Standort, damit Treffer in der Nähe zuerst kommen,
- für die Recherche **nur Händlername und Ort** (an nominatim.openstreetmap.org, wikidata.org, de.wikipedia.org) – keine Codes, Beträge oder Personen,
- das Laden der Kartenkacheln (tile.openstreetmap.org; werden im App-Cache zwischengespeichert),
- einmalig der Download der Module für Code-Scanner und Texterkennung über die Google Play-Dienste.

Die **Texterkennung** läuft vollständig auf dem Gerät – Fotos verlassen das Handy dabei nicht. Der eigene Standort wird nur auf dem Handy angezeigt und nirgends gespeichert; für die Erinnerung „in der Nähe“ prüft Android selbst, ob man einen hinterlegten Ort betritt. Die App-Sperre nutzt die Entsperrung des Geräts – Fingerabdruck- oder Gesichtsdaten sieht die App nie.

Eine Cloud-Synchronisation gibt es (noch) nicht.

## Grenzen

- Benachrichtigungen kommen zur eingestellten Uhrzeit, manchmal mit einigen Minuten Verzögerung. Ein Vollbild-Pop-up über anderen Apps erlaubt Android für normale Apps nicht. Die Erinnerungen erscheinen deshalb als Benachrichtigung mit Pop-up-Vorschau („Heads-up“).
- Manche Hersteller (z. B. Xiaomi, Huawei, teils Samsung) beenden Hintergrundaufgaben aggressiv. Die Einrichtung nimmt die App von der Android-Akku-Optimierung aus; herstellereigene Energiesparlisten („Nie in Standby“) muss man ggf. zusätzlich selbst setzen.
- Texterkennung und Händlervorschlag aus dem Text sind Vorschläge: Ungewöhnliche Layouts, Schreibschrift oder spiegelnde Fotos werden nicht immer richtig gelesen – deshalb wird nichts ohne Bestätigung übernommen.
- Die Erinnerung „in der Nähe“ braucht die Google Play-Dienste und den Standort „Immer zulassen“; Android meldet das Betreten eines Orts mit einigen Minuten Verzögerung.
- Selbst gewählte Piktogramme sind (noch) nicht Teil der ZIP-Sicherung – nach dem Wiederherstellen ggf. neu wählen.
- Die Hinweise zur Verjährung sind allgemeine Informationen und keine Rechtsberatung. Ein aufgedrucktes Ablaufdatum kann im Einzelfall wirksam sein.
- Die Online-Recherche nutzt freie Dienste mit fairen Nutzungsregeln (ein Händler wird nur einmal recherchiert). Die gefundenen Infos können veraltet sein – die Quelle ist immer angegeben.
