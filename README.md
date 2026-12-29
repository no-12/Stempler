# Zeiterfassung

Android-App zur Arbeitszeiterfassung mit NFC-Stempeln, Pausen, Standortvorschlag, Abwesenheiten und Überstundenkonto. Alle Daten liegen lokal auf dem Gerät.

## Bauen

Voraussetzungen: JDK 17 oder neuer und das Android SDK (Plattform 36.1).

Der Debug-Build ist mit `debug.keystore` im Projektordner signiert. Die Datei ist nicht eingecheckt. Außerhalb von AI Studio einmalig anlegen:

```sh
keytool -genkeypair -keystore debug.keystore -storepass android -keypass android \
  -alias androiddebugkey -keyalg RSA -validity 10000 -dname "CN=Android Debug"
```

Danach:

```sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

Eine App lässt sich nur aktualisieren, wenn der Schlüssel gleich bleibt. Mit einem neuen `debug.keystore` muss eine vorhandene Installation vorher deinstalliert werden, dabei gehen die Daten verloren.

## Datenbank ändern

Jede Änderung an den Entities in `data/model` braucht:

1. eine höhere `version` in `WorkDatabase.kt`
2. eine Migration in `WorkMigrations.kt`
3. die beim Bauen erzeugte Schemadatei aus `app/schemas` im Commit

Ohne Migration startet die App nach dem Update nicht. Das ist Absicht, damit keine Arbeitszeiten gelöscht werden.
