# Stempler

Android-App zur Arbeitszeiterfassung mit NFC-Stempeln, Abwesenheiten und Überstundenkonto. Nebenbei zählt sie Arbeitswege und Homeoffice-Tage für die Steuererklärung.

## Prinzipien

- **Einfaches Hilfsmittel:** Stempeln genügt, die Auswertung entsteht daraus. Zusätzliche Angaben sind optional und nur für Ausnahmen da. Was selten gebraucht wird, kommt nicht in die App.
- **Hilfe für die Steuererklärung, kein Steuerprogramm:** Die App liefert Tage und Kilometer zum Übertragen. Sie deckt nicht alle Aspekte einer korrekten Steuererklärung ab, prüft nichts rechtlich und ersetzt keine Steuerberatung (siehe [Grenzen](#grenzen-bei-der-steuererklärung)).
- **Keine Euro-Beträge:** Die App kennt weder Beträge noch Pauschalsätze. Das Rechnen übernimmt die Steuersoftware.
- **Übersicht nur zur Anzeige:** Eingegeben wird in Stempeluhr, Kalender und Einstellungen.
- **Vergangenes bleibt richtig:** Ändern sich Arbeitszeit, Arbeitsort oder Zuhause, legt man einen neuen Zeitraum oder Ort an. Ältere Einträge behalten ihre Werte.
- **Daten bleiben auf dem Gerät:** Es gibt kein Konto und keinen eigenen Server. Nur beim Festlegen eines Standorts lädt die App Karten von OpenStreetMap und nutzt den Adressdienst des Geräts. Ein Cloud-Backup von Android enthält die Daten nur, wenn es Ende-zu-Ende-verschlüsselt ist.

## Funktionen

**Stempeluhr**
- Ein- und Ausstempeln und Pausen per Knopf oder NFC. Beim Einstempeln bestimmt die App den Standort und trägt den nächsten Arbeitsort im Umkreis von 500 m ein. Die Ungenauigkeit der Ortung kommt dazu; ist sie größer als 500 m, etwa ohne Freigabe des genauen Standorts, bleibt der Ort unbekannt. Ein selbst gewählter Ort oder der feste Ort eines NFC-Chips gilt immer.
- Als Transportmittel gilt der Standard aus den Einstellungen. Weicht es ab, ändert man es im Eintrag.
- Arbeitsort unbekannt: Ist kein Ort in der Nähe oder der Standort nach 10 Sekunden nicht genau genug bestimmbar, bleibt der Ort offen. War beim Tippen auf „Einstempeln“ schon ein Ort erkannt, gilt dieser, falls die neue Ortung scheitert. Das steht überall als Warnung, bis man ihn nachträgt. Die Warnung auf der Stempeluhr führt zum ältesten betroffenen Tag im Kalender. In den Einstellungen unter „Arbeitsorte“ lässt sie sich abschalten. Orte ohne Koordinaten werden nicht erkannt.
- Unter der Stempeluhr steht, wie viel heute noch bis zum Soll fehlt und wann es ohne weitere Pause erreicht ist.
- Jeder Arbeitsort kann einen eigenen NFC-Chip haben, dazu gibt es einen Chip ohne festen Ort. Unbekannte Chips werden ignoriert.
- Nach „Feierabend“ und nach dem Löschen lässt sich das in der Meldung unten rückgängig machen. Der Eintrag läuft dann weiter, als wäre nichts gewesen.
- Auf Wunsch zeigt eine Benachrichtigung die laufende Arbeit mit Zeit, „Pause“ und „Feierabend“, ab Android 16 auch als Live-Update in der Statusleiste. Nach „Feierabend“ lässt sich das dort zwei Minuten lang rückgängig machen. Man schaltet sie in den Einstellungen ein. Ab Android 14 lässt sie sich wegwischen und kommt beim nächsten Stempeln oder Öffnen der App wieder.
- Bis zum ersten Eintrag zeigt die Stempeluhr, mit welcher Arbeitszeit die App rechnet. Ein Tipp genügt zum Anpassen.
- Ausstempeln vergessen: Läuft ein Eintrag länger als 16 Stunden, beginnt der nächste Scan einen neuen Eintrag. Der alte endet, auch beim Tippen auf „Feierabend“, mit Beginn der offenen Pause oder nach der Sollzeit und bleibt markiert, bis man das geschätzte Ende bestätigt oder korrigiert.
- Pausen werden auf die Sekunde genau erfasst und vollständig abgezogen. Erst die Arbeitszeit des Eintrags wird auf volle Minuten abgerundet.

**Kalender** (Monate blättern per Pfeil oder Wischen, Tippen auf den Monat springt zu jedem Jahr und Monat)
- Kalender und Liste mit Arbeitszeiten, Urlaub, Krankheit, Sonderurlaub und Feiertagen.
- Einträge legt man über den ausgewählten Tag an. Ein leeres Enddatum bedeutet: gleich Startdatum. Bei Urlaub steht im Dialog, wie viele Tage er kostet und wie viele danach bleiben. Einträge dürfen sich zeitlich nicht überschneiden. Stempelt man während einer schon eingetragenen Zeit ein, endet dieser Eintrag dort. Beginnt ein Eintrag erst nach dem Einstempeln, zählt er ab dem Ausstempeln. Bleibt davon nichts übrig, steht er mit null Stunden im Kalender. Die Meldung beim Ausstempeln nennt das, „Rückgängig“ stellt ihn wieder her.
- Antippen öffnet einen Eintrag zum Bearbeiten oder Löschen, auch bei Abwesenheiten. Bei Arbeitszeiten lässt sich auch das Datum ändern, das Ende wandert dann mit. Langes Drücken wählt mehrere aus, um sie zusammen zu löschen. Gelöscht wird ohne Rückfrage, dafür mit „Rückgängig“ in der Meldung.
- Transportmittel je Eintrag: Auto (eigenes oder Dienstwagen), Fahrrad, Mitfahrt, Motorrad, öffentliche Verkehrsmittel oder zu Fuß.
- „Weg weicht ab“ für Tage ohne normalen Hin- und Rückweg: nur Hinweg, nur Rückweg oder kein Weg ab Zuhause.

**Übersicht** (Woche, Monat, Jahr und Gesamt, blättern per Pfeil oder Wischen, Tippen auf den Titel springt zu jedem Jahr und Monat, „Heute“ führt zurück)
- Arbeitszeit, Überstunden, Urlaub und Krankheit, in der Woche auch jeder einzelne Tag. Tippen auf „Überstunden“ oder „Urlaub“ zeigt die Rechnung, beim Urlaub für das ganze Jahr mit Übertrag, Verfall und Korrekturen.
- „Gesamt“ fasst alle Zeiträume bei einem Arbeitgeber zusammen, mit dem Resturlaub am Ende und den Tagen je Arbeitsort.
- Karte „Arbeitsorte & Steuererklärung“: Tage und Anteil je Arbeitsort mit den Angaben für die Steuer, siehe unten.
- Bericht zum Teilen als Text.

**Einstellungen** (Seiten „Arbeitszeit & Urlaub“, „Arbeitsorte & Arbeitsweg“ und „Datensicherung“)
- Arbeitszeit in Zeiträumen mit „gültig ab“: Soll, Arbeitstage, Rundung, Bundesland, Jahresurlaub, Verfall von Resturlaub und erste Tätigkeitsstätte. Seltenes wie Name, Ende, Arbeitgeberwechsel, Auszahlung und Urlaubskorrektur steht unter „Weitere Angaben“.
- Ein Zeitraum endet mit dem nächsten oder an einem festen Tag. Danach gibt es kein Soll und keinen Urlaub.
- Ein Zeitraum kann einen Namen haben und als „Neuer Arbeitgeber“ markiert sein. Dann beginnt der Resturlaub an diesem Tag bei null.
- Ausgezahlte Überstunden trägt man beim Zeitraum ein. Sie werden nur in der Übersicht unter „Gesamt“ abgezogen, Woche, Monat und Jahr zeigen die geleisteten Überstunden.
- Der Urlaubsanspruch je Jahr wird monatsweise berechnet, mit automatischem Übertrag. Zu viel genommener Urlaub wird im Folgejahr abgezogen, aber nicht beim nächsten Arbeitgeber. Zusatztage trägt man beim Zeitraum für einzelne Jahre ein.
- Urlaub und Sonderurlaub gibt es auch für halbe Tage, Krankheit nur für ganze.
- Krankheit und Sonderurlaub im Urlaub verbrauchen keinen Urlaub. Dafür trägt man sie zusätzlich zum Urlaub ein.
- Arbeitsorte mit Standort, NFC-Chip und Straßenstrecke ab Zuhause, auf Wunsch mit Adresse. Wer den Standort über die Adresssuche festlegt, bekommt sie eingetragen. Erkannt wird ein Ort nur an seinen Koordinaten. Es gibt genau ein aktives Zuhause, frühere Orte bleiben archiviert. Ein Ort mit Einträgen lässt sich nur archivieren, einer ohne wird gelöscht.
- Datensicherung: Export aller Daten als SQL-Datei, die jeder Texteditor und jedes SQLite-Programm lesen kann (z. B. `sqlite3 stempler.db < stempler-2026-12-30.sql`). Der Import prüft die Datei und ersetzt nach einer Rückfrage alles.
- Tägliche Sicherung in einen Ordner auf dem Handy. Die letzten unterschiedlichen Stände bleiben erhalten (einstellbar, anfangs 7), andere Dateien im Ordner rührt die App nicht an.
- Export und tägliche Sicherung lassen sich mit einem Passwort verschlüsseln, siehe [Verschlüsselte Sicherungen](#verschlüsselte-sicherungen).
- Darstellung hell, dunkel oder wie das System.

## Verschlüsselte Sicherungen

Dateien mit der Endung `.sql.enc` öffnet der Import der App oder, auch ohne die App, OpenSSL (ab 1.1.1):

```
openssl enc -d -aes-256-cbc -pbkdf2 -iter 600000 -md sha256 -in stempler.sql.enc -out stempler.sql
```

Ohne das Passwort ist der Inhalt verloren. Das Format schützt vor Mitlesen, erkennt aber nicht sicher, ob jemand die Datei verändert hat. Für die tägliche Sicherung merkt sich die App das Passwort, geschützt durch den Schlüsselspeicher von Android. Ordner und Passwort gehören zum Gerät: Auf einem neuen Handy richtet man die tägliche Sicherung neu ein.

## Für die Steuererklärung

Einmal einrichten:

1. In den Einstellungen unter „Arbeitszeit“ die erste Tätigkeitsstätte festlegen, falls es eine gibt.
2. Bei jedem Arbeitsort die kürzeste Straßenstrecke eintragen, einfache Fahrt.

Danach zeigt die Übersicht je Monat und Jahr:

| Angabe | So wird gezählt |
|---|---|
| Erste Tätigkeitsstätte | Tage mit Hin- und Rückweg, aufgeteilt nach Transportmittel. Einfache Strecke in vollen Kilometern. Tage mit nur einer Richtung stehen getrennt. |
| Homeoffice | Für die Pauschale zählen Tage, an denen mehr als die Hälfte der Arbeitszeit zu Hause lag und die erste Tätigkeitsstätte nicht besucht wurde. |
| Auswärtige Arbeitsorte | Tage und einfache Strecke, aufgeteilt nach Transportmittel. |

Tage mit unbekanntem Arbeitsort stehen in einer eigenen Zeile. Sie zählen weder als Arbeitsweg noch als Homeoffice, bis der Ort nachgetragen ist.

Rechts neben jedem Ort stehen alle Arbeitstage dort. Weicht die Zahl für die Steuer davon ab, steht sie darunter.

Mehrere Einträge am selben Tag und Ort zählen als ein Tag. Für das Transportmittel gilt der erste Eintrag des Tages, bei dem eins angegeben ist.

### Grenzen bei der Steuererklärung

Nicht abgebildet sind unter anderem:

- Euro-Beträge, Pauschalsätze und Höchstbeträge
- ob ein Ort steuerlich die erste Tätigkeitsstätte ist, das legt man selbst fest
- Reisekosten: tatsächlich gefahrene Kilometer, Verpflegung, Übernachtung
- mehrere Transportmittel auf einem Weg und Ticketkosten
- Zuschüsse des Arbeitgebers, z. B. Jobticket
- Homeoffice ohne anderen Arbeitsplatz: Dann können auch Tage mit Fahrt zur ersten Tätigkeitsstätte zählen.
- Arbeitszimmer, Arbeitsmittel, Fortbildung und doppelte Haushaltsführung

Die Regeln können sich ändern. Vor dem Übertragen bitte die Zahlen und die aktuelle Rechtslage prüfen.

## Bauen

Voraussetzungen: JDK 17 oder neuer und das Android SDK (Plattform 37.2).

Der Debug-Build ist mit `debug.keystore` im Projektordner signiert. Die Datei ist nicht eingecheckt. Er heißt auf dem Handy „Stempler Debug“ und hat die App-ID `net.no_12.stempler.debug`. So lässt er sich neben der Version aus dem Play Store installieren, mit eigenen Daten. Für die tägliche Sicherung wählt man am besten je App einen eigenen Ordner, weil die Dateien gleich heißen. Sind in beiden Apps NFC-Chips registriert, fragt Android beim Scannen, welche App gemeint ist.

Außerhalb von AI Studio den Schlüssel einmalig anlegen:

```sh
keytool -genkeypair -keystore debug.keystore -storepass android -keypass android \
  -alias androiddebugkey -keyalg RSA -validity 10000 -dname "CN=Android Debug"
```

Danach:

```sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
```

Der Release-Build ist verkleinert (R8). Er braucht einen eigenen Schlüssel, siehe [Veröffentlichen](#veröffentlichen).

Bei jedem Push baut GitHub Actions die App, führt Tests und Lint aus und verkleinert den Code wie im Release. Dabei wird auch geprüft, ob die Schemadateien der Datenbank eingecheckt sind und `gradle-wrapper.jar` das Original von Gradle ist.

Auf allen Branches außer `main` hängt die Debug-Version danach 14 Tage lang als APK am Lauf „CI“. So lässt sich ein Pull Request vor dem Mergen auf dem Handy ausprobieren. Dafür braucht es das Secret `DEBUG_KEYSTORE_BASE64`, siehe [Veröffentlichen](#veröffentlichen). Ohne das Secret und bei Dependabot gibt es keine APK. Jede Debug-Version aus GitHub Actions lässt sich über eine ältere installieren.

Dependabot sucht jeden Tag nach neuen Versionen der Bibliotheken, des Build-Systems und der Actions und legt dafür Pull Requests an, sobald eine Version 7 Tage alt ist. Für sie schaltet `auto-merge.yml` das Auto-Merge von GitHub ein: Ist die CI grün, werden sie gemergt, auch größere Versionssprünge. Ist sie rot, bleiben sie offen. Dafür muss in den Einstellungen des Repos „Allow auto-merge“ an sein und ein aktives Ruleset für `main` den Check `build` verlangen. Nach so einem Merge läuft die CI auf `main` nicht noch einmal, dafür jeden Montag. In die App auf dem Handy kommt ein Update erst mit dem nächsten Release. Auch Gradle selbst aktualisiert Dependabot mit. Verlangt ein Update ein neueres Android SDK, bleibt der Pull Request rot, bis man `compileSdk` in `app/build.gradle.kts` von Hand erhöht.

Eine App lässt sich nur aktualisieren, wenn der Schlüssel gleich bleibt. Mit einem neuen `debug.keystore` muss eine vorhandene Installation vorher deinstalliert werden, dabei gehen die Daten verloren.

## Veröffentlichen

Den Upload-Schlüssel einmalig erzeugen. Datei und Passwort außerhalb des Projekts sichern, nie einchecken. Beide Passwörter müssen gleich sein:

```sh
keytool -genkeypair -keystore my-upload-key.jks -storetype PKCS12 -alias upload \
  -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=Stempler"
base64 -w0 my-upload-key.jks   # macOS: base64 -i my-upload-key.jks
```

In GitHub unter „Settings → Environments“ die Umgebung `release` anlegen, mit diesen „Environment secrets“. Beschränkt man die Umgebung auf bestimmte Branches und Tags, muss die Tag-Regel `v*` dabei sein:

| Secret | Inhalt |
|---|---|
| `UPLOAD_KEYSTORE_BASE64` | Ausgabe von `base64` |
| `UPLOAD_KEYSTORE_PASSWORD` | Passwort des Schlüssels |

Dazu unter „Settings → Secrets and variables → Actions“ als „Repository secret“, weil es auch die CI braucht:

| Secret | Inhalt |
|---|---|
| `DEBUG_KEYSTORE_BASE64` | Ausgabe von `base64` für `debug.keystore`, siehe [Bauen](#bauen) |

Ein Release beginnt mit einem Tag auf `main`, im Terminal oder auf GitHub unter „Releases → Draft a new release“:

```sh
git switch main && git pull
git tag v1.2.0
git push origin v1.2.0
```

GitHub Actions baut daraus nach allen Tests ein signiertes App-Bundle (`.aab`). Es hängt danach am Release auf GitHub und wird in der Play Console hochgeladen. Gibt es zum Tag noch kein Release, legt der Workflow es an.

Daneben hängt eine Debug-Version als APK, zum Ausprobieren direkt auf dem Handy. Sie heißt dort „Stempler Debug“.

Der sichtbare `versionName` kommt aus dem Tag, hier `1.2.0`. Der `versionCode` ist die Nummer des Laufs und steigt so von selbst. „Re-run“ behält die Nummer. Wurde sie schon hochgeladen, braucht es einen neuen Tag. Lokale Builds haben immer Version `1.0` und Code 1.

Die Datenschutzerklärung liegt in `docs/datenschutz.html`. Google Play braucht sie unter einer öffentlichen Adresse. Ändert sich, welche Daten die App speichert oder überträgt, muss auch sie angepasst werden.

Die Version aus dem Play Store und die Debug-Version sind zwei getrennte Apps. Daten nimmt man per Export und Import mit.

## Texte

Alle Texte für den Nutzer stehen in `app/src/main/res/values/strings.xml`. Berechnungen und Datenbank liefern nur Werte, die Texte dazu wählt `ui` (`UiText`, `ModelTexts.kt`, `ReportTexts.kt`, `BackupTexts.kt`).

Für eine weitere Sprache reicht eine übersetzte `strings.xml`. Zahlen und Daten formatiert `TimeUtils` bisher immer deutsch.

## Datenbank ändern

Jede Änderung an den Entities in `data/model` braucht:

1. eine höhere `version` in `WorkDatabase.kt`
2. eine Migration in `WorkMigrations.kt`, eingetragen in `MIGRATIONS`. Sie gilt auch für den Import alter Sicherungen.
3. die beim Bauen erzeugte Schemadatei aus `app/schemas` im Commit
4. bei einer neuen Tabelle auch `BackupData`, `BackupDao` und `SqlDump.TABLES`, sonst fehlt sie in der Datensicherung

Gezählt wird ab Version 1. Die Zwischenstände 2 bis 7 gab es nur in Testversionen, ihre Migrationen sind zu einer von 1 auf 8 zusammengefasst. Datenbanken und Sicherungen mit diesen Ständen lassen sich nicht mehr öffnen.

Vorabversionen aus der Entwicklung (Datenbankversion 2 bis 18) haben eine andere App-ID. Stempler ist für Android deshalb kein Update, sondern eine neue App: Sie wird daneben installiert und startet leer. Die alten Daten lassen sich nicht übernehmen. Fehlt nach einer Änderung die Migration, startet die App nach dem Update nicht. Das ist Absicht, damit keine Arbeitszeiten gelöscht werden.
