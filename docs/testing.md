# Testing

## Automatic (CI, on every pull request and push to `main`)

**Pull requests from a Claude session** (branch `claude/…`) skip the tests and lint and only
build, because the session ran them before opening the pull request (`CLAUDE.md`). They run on
every push to `main`, on Dependabot's and on other pull requests, and always on a pull request
from a fork, whatever its branch is called. The release workflow doesn't run
them again: it checks that CI passed on the commit it releases.

| Check | Command | Catches |
|---|---|---|
| Release script tests | `python3 -m unittest discover -s scripts/tests` | Version maths, keystore-secret decoding |
| Nuvio add-on tests | `cd nuvio-addon && node --test` | The add-on's answers, routes, joining and reading the list (fake Firebase) |
| Unit tests | `./gradlew testDebugUnitTest` | Logic bugs in plain-Kotlin classes (`app/src/test/`) |
| Lint | `./gradlew lintDebug` | Android API misuse, missing translations, accessibility, hard-coded text, … (errors fail the build) |
| Debug build | `./gradlew assembleDebug` | Compile errors; produces the APK to test on the phone |
| Release build | `./gradlew assembleRelease` | Problems caused by R8 minification / resource shrinking |
| Emulator tests (by hand only) | `scripts/emulator-flows.sh` (own workflow, see below) | The real TV app on an Android TV emulator, driven with the remote's keys: first screen, Settings and its pages, rows, where the remote is after Back and after deleting a card, the order of the rows, Dutch, largest text, no crash |

Reports (test results, lint HTML) are attached to every CI run as the `reports` artifact, also
when the run fails.

Run all of it locally before pushing:
```sh
./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease
python3 -m unittest discover -s scripts/tests
```

### Writing unit tests
- Every logic change gets a test. Put logic in plain Kotlin classes (no Android types) and test
  them with JUnit in `app/src/test/kotlin/`, mirroring the package.
- What is covered: shared text and link cleaning (`SharedTextTest`), page tags and title cleaning
  (`PageMetadataTest`; also pages built to keep the parser busy, character sets, long descriptions), deleting all favorites (`LibraryRepositoryTest`), when a phone asks before joining (`JoiningTest`), favorites stored with fields of the wrong kind (`FavoriteDocumentTest`), the phone's open pages coming back after a restart of the screen (`RouteTest`), building a new favorite and landscape pictures (`DraftBuilderTest`), service detection, finding the TV
  app and the order of links tried (`DeepLinksTest`), reordering, grouping and the group order (`OrderingTest`),
  pairing codes (`PairingTest`), joining again after a join that stopped halfway (`MembershipTest`), what a phone brings along (`JoiningTest`), the longest title and link (`FavoriteLimitsTest`), cookie and privacy walls (`ConsentGateTest`), home screen rows, finding them again, the background refresh schedule (`RefreshScheduleTest`) and updating tiles in place (`ChannelPlanTest`), short and long presses of OK (`LongPressTest`), where Back and Done lead on the TV (`TvNavigationTest`), the Nuvio add-on address and its copy of the service names (`NuvioAddonTest`), the local list file and
  stored channel ids (`LocalLibraryStoreTest`), backup rules (`BackupRulesTest`).
- Pairing, switching TVs, disconnecting, reading errors and saving are tested with a fake cloud
  (`LibraryRepositoryTest`): nothing gets lost, mixed between lists or shown as empty.
- Not covered by unit tests (needs a device): Firestore itself (`FirebaseSharedLists`, `CloudLibraryStore`), the QR scanner, starting other apps,
  the TV home screen. The emulator tests below cover part of the TV screens; check the rest by hand (below).
- Test names describe behaviour in words: `` fun `tap stops at the maximum`() ``.
- No instrumented/UI tests (AndroidX Test, Compose UI tests). What needs a device goes in the
  emulator tests below.

## Emulator tests

Unit tests run on the JVM; some bugs only show on the TV (which item has the focus, what the
remote's keys do on a screen). For those, `.github/workflows/emulator.yml` ("Emulator tests")
starts an Android 14 **TV** emulator (1080p). It runs **only when started**: Actions → Emulator
tests → Run workflow on a branch, or a Claude Code session starts it when a change needs a device
(see `CLAUDE.md`). A run takes 10 to 15 minutes. It builds and installs the debug APK and runs
`scripts/emulator-flows.sh`, which presses the remote's D-pad keys with `adb` and checks what is on
screen and which item has the focus with `uiautomator` (`scripts/emulator_ui.py`, tested in
`scripts/tests/`). It checks:

- the first screen of a TV with nothing saved ("No favorites yet") and its Settings button;
- Settings with the remote: the page, "Streaming apps" (every service, "App not found on this TV"
  on an emulator, and the dialog that opens on a service), "Home screen rows", Back to the home screen;
- Dutch as the app's language (empty screen and Settings);
- a list with three favorites in two services: the rows "All", "VRT MAX" and "VTM GO", and the
  remote moving down from Settings to a card in the last row; each row shows its number of
  favorites and the card with the focus says "Hold OK for options";
- a card's options with a long press of OK, the edit dialog, and Move: the remote stays on the card
  when it moves past the edge of the screen;
- the order of the rows: pick a row up with OK, move it down, put it down; the new order is stored;
- the largest font size: the remote still reaches Settings and its pages;
- no crash or freeze in the log, and the app still runs at the end.

Every step keeps a screenshot (and what uiautomator saw), and the Settings flow a video. Results:
the job summary, the `emulator-results` artifact, and the branch `emulator-results/<branch>`
(README.md with every check, `shots/`, `video/`, `logcat.txt`), which can be read on GitHub without
downloading anything. These branches are overwritten on every run; delete old ones whenever you like.

How it works and what it needs:

- The build has **no Firebase key**, so sync is off: Settings says "Sync with a TV isn't available in
  this build" and has no "Connect phone". Nothing touches the network or the real Firestore project.
- The list is filled by writing the app's own `files/favorites.json` (with `adb` and `run-as` on the
  debug build) before the app starts; that is the file the app uses until a phone is connected.
- A TV app has no taps: `focus_on LABEL` presses a D-pad key until the item with that text has the
  focus, `check_open` then presses OK on it, `check_text` looks at what appeared.

**Not covered** (needs something the emulator doesn't have, or the remote can't do through `adb`):
deleting a favorite, opening a favorite in a streaming app (none installed), connecting a phone and the QR
codes (need the Firebase key and the network), the Nuvio add-on screen (needs a connected TV), the
TV home screen rows (the emulator's launcher), and the phone screens (this is a TV emulator).
Those stay in the manual checklist. Possible later step: a debug-only fake for the connection, so
the QR screens can be checked too.

To run them yourself, start an Android TV emulator (Android Studio → Device Manager → TV, API 34),
then from the repository root:

```sh
./gradlew assembleDebug
bash scripts/emulator-flows.sh
```

The emulator on GitHub's runners is slow and sometimes stalls. When a check fails, look at its
screenshot first: a screen that was still loading is a timing problem in the script (give
`check_text` more seconds), not a bug in the app.

## Manual (on the phone)

What automation can't check: how it looks and feels on a real device. For each pull request (before or after it is merged: merging only waits for green CI),
install the debug APK (see README, "Testing a pull request") and follow the steps in the pull request
description. In addition, check every now and then (always before a release). The emulator
tests' screenshots already show the TV screens, Dutch and the largest text on an emulator; these
checks are about a real TV and phone:

- [ ] The app starts, and the changed screen looks right.
- [ ] **Dark mode**: switch the phone's dark theme on/off. Text stays readable.
- [ ] **Rotation** (if auto-rotate is on): the screen still works and keeps its state (e.g. a half-edited favorite).
- [ ] **Share** a show from VRT MAX, VTM GO, GoPlay and Netflix: title, picture and service are right.
- [ ] **TV**: pair with the phone, open a favorite of each service, move one with ◀ ▶, check the
      home screen row "All" and add a service row. Restart the TV, add a favorite on the phone
      without opening the TV app: within about an hour it appears in the "All" row.
- [ ] **Language**: Settings → System → Languages → App languages → this app → Nederlands.
      All text is translated.
- [ ] **Large text**: Settings → Display → Font size at maximum. Nothing is cut off.
- [ ] **Back** gesture/button behaves as expected.
- [ ] After a release: install the release APK over the previous release. It updates without
      losing data.
- [ ] **Backup** (once the app stores settings): change a setting, Settings → search "Backup" →
      Back up now, uninstall, install the same APK again. The setting is back.

## Reading a crash from a release build
Release builds are minified, so stack traces show short names like `a.b.c`. Download
`<app>-<version>-mapping.txt` from the matching GitHub Release and decode the trace with R8's
`retrace` (Android SDK `cmdline-tools/latest/bin/retrace`):
```sh
retrace <app>-<version>-mapping.txt stacktrace.txt
```
Or ask Claude Code to do it: give it the stack trace and the version.
