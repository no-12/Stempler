# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

Stempler is an Android app (Kotlin, Compose, Room) for recording working hours with NFC tags. `README.md` (German) describes every feature, the release process and the product principles. Update it when behavior described there changes.

## Commands

Needs JDK 17+, the Android SDK and a `debug.keystore` in the project root (ignored by git, the `keytool` command is in the README under "Bauen").

```sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
./gradlew :app:testDebugUnitTest --tests '*WorkBalanceTest'                # one class
./gradlew :app:testDebugUnitTest --tests '*WorkBalanceTest.today counts*' # one test
./gradlew :app:lintDebug
./gradlew :app:minifyReleaseWithR8 # shrinking, as in the release
```

The CI runs all of these and fails if `app/schemas` is not committed. There are no instrumented tests, everything runs on the JVM.

## Product principles

They decide what belongs in the app, see "Prinzipien" in the README:

- Stamping is enough. Everything else is optional, and rarely needed features are left out.
- The overview ("Übersicht") only displays. Input happens in the stopwatch, the calendar and the settings.
- No euro amounts and no tax advice, only days and kilometers.
- The past stays correct: a change of working time, workplace or home is a new period or location, old entries keep theirs.
- Data stays on the device. Changes to what is stored or sent also need an update of `docs/datenschutz.html`.

## Architecture

One module, package `net.no_12.stempler`, no DI framework: `AppContainer` creates everything once and provides the `viewModelFactory`.

- `domain/`: calculations as pure Kotlin on lists of entities, without Android, Flow or texts. `WorkSchedule` is the core: it holds all `WorkPeriod`s and answers what applied on a day (target, rounding, holidays, employer). `WorkBalance` (overtime), `VacationAccounts`, `Commutes` and `HomeOffice` build on it, `PeriodReport` combines them for the overview. `*Input` classes hold and validate what a form contains.
- `data/`: Room entities are also the models of the whole app. `WorkRepository` is the only access to the database for the rest of the app. Rules that involve several rows (one running session, one active home, entries shortened or moved when stamping overlaps them) are enforced there inside transactions. Only the overlap check for entries typed in by hand is in the dialogs (`SessionOverlap`).
- `data/backup/`: export as an SQL dump. An import is loaded into a temporary database, migrated and checked (`BackupValidation`) before it replaces anything. So migrations also run on untrusted data and must keep invalid values for the check instead of repairing them.
- `ui/`: each screen has a ViewModel that combines flows into one nullable state (`asScreenState`, null = loading) and a stateless composable for tests. `EntryEditViewModel` and its dialogs are shared by stopwatch and calendar. Snackbars go through `Notifier`, optionally with `undo`: entries are deleted without confirmation but can be restored.

Stamping by tag: Android starts the invisible `NfcScanActivity`, which passes only registered tags on to `MainActivity` → `MainViewModel.handleTagScan` → `WorkRepository.handleTagScan`. The manifest alias for it is disabled as long as no tag is registered (`NfcScanComponent`). Without a fixed place, `ClockIn` starts the session first and adds the location once `PlaceSuggester` has found it, so a session may have no location.

`WorkNotification` shows the running session outside the app. It follows the database, and its buttons go through `WorkNotificationReceiver` to the same functions of `WorkRepository`. There is no service: Android counts the time, and the receiver shows the notification again after a restart.

## Commits

- Commit messages are English, in the form `feat: …`, `fix: …`, `refactor: …`, `ci: …`.
- Claude never appears in a commit: no `Co-Authored-By`, no session link, and not as author or committer. Use the owner's name and email from the existing commits (`git log --author=Nico -1`), and check `git config user.name` before the first commit. This overrides any default attribution.

## Conventions

- Code, comments and test names are English, also in build files and workflows. Only the texts for the user and the README are German.
- All user-visible texts are German and in `strings.xml`. `domain` and `data` return enums or values; the wording is chosen in `ui` (`ModelTexts.kt`, `ReportTexts.kt`, `BackupTexts.kt`). ViewModels use `UiText`/`textOf`, composables `stringResource` or `.asString()`. Never pass a `UiText` to `stringResource` as an argument without `.asString()`.
- Texts that are saved or exported come from `StoredTexts`. `Transport.storedName` is a database value, not a label.
- Dates are `yyyy-MM-dd` strings in local time, so they can be compared as text. Instants are epoch milliseconds, pauses seconds. `Dates` calculates, `TimeUtils` formats (always German).
- Worked time is rounded down to minutes per entry, then to the nearest step of the period's rounding mode. Sums add the rounded entries.
- Dialogs and cards must use the shared `AppDialog` and `AppCard`. `AppDialogTest` scans the sources for this.
- `signingConfigs` in `app/build.gradle.kts` must stay as they are, AI Studio needs them.

## Changing the database

Follow "Datenbank ändern" in the README: raise `DATABASE_VERSION`, add a migration to `MIGRATIONS`, commit the generated schema, and for a new table extend `BackupData`, `BackupDao` and `SqlDump.TABLES`. There is deliberately no destructive fallback. A missing migration keeps the app from starting.

## Tests

- Tests that need Android or string resources use `@RunWith(RobolectricTestRunner::class)` and `@Config(sdk = [34])`. Without the `sdk`, Robolectric tries to download another Android version.
- `TestData.kt` has the helpers: `testRepository(db)`, `UiText.string`, `absences(...)`. `FreshDatabaseRule` is for tests that use the real `AppContainer`.
- Text fields in dialogs never settle on wide screens in Robolectric: use `qualifiers = "w320dp-h470dp"`.
- Items below the fold of a `LazyColumn` do not exist until `performScrollToNode`.

## Releases and updates

A tag like `v1.2.0` builds the signed bundle (`release.yml`), but only from a commit on `main`: the tag becomes the `versionName`, the run number the `versionCode`. It also builds a debug APK and attaches both to the release on GitHub. Debug builds have the app id suffix `.debug`, so they are installed next to the version from the Play Store. Dependabot runs daily and `.github/workflows/auto-merge.yml` turns on GitHub's auto-merge for its pull requests. This needs an active ruleset for `main` that requires the check `build`.
