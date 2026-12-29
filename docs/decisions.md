# Decision log

Newest first. Add an entry for every notable choice: what was decided, why, and what was rejected.

## 2026-12-29: Another TV's code no longer drops the shared list without a word
- **A connected phone that scans another TV's code is asked first,** and can take a copy of its list
  along. After a TV was replaced or reset, the phone was often the only device left that knew the
  old list; scanning the new TV's code dropped it without a question. The rule of 2026-12-04 stays:
  lists of two households are never merged by themselves.
- **A link pattern can't become a file, a content address or this app's own link**: the first two
  crashed the app, the last one opened itself again and again.
- **Short app names only match exactly**: "Play" (GoPlay) also matched "Play Games", seen on the
  emulator.
- **Dependabot waits a week** before it proposes a new version, so a tampered one is likely found first.

## 2026-12-29: Material 3 Expressive checked on every screen
- **The remote keeps its place.** The TV home screen and Settings started from the first item after
  every Back, and deleting a card left the remote nowhere. The app now remembers the item by its
  name, because the item itself no longer exists while another page is open.
- **The streaming service in Edit is a dropdown menu field**, like the other fields of the form. It
  was a row of plain text that opened a dialog, and didn't look like something to tap.
- **Favorites on the phone are Material's own segmented list items**, and the drag handle's lifted
  row, shadow and neighbours are animated in this app: Material has no reorderable list.
- **No new library** was needed: all of it is in Material 3 1.5 and TV Material 1.1.

## 2026-12-23: Only main can be signed with the real key

- **The signing key belongs in a GitHub environment, `release`, that only `main` can use.** As a
  repository secret, any branch could be signed with it, by starting the release with `none` or by
  changing the workflow on that branch. The passwords and alias stay repository secrets: without
  the key file they are useless.
- **No approval per release,** so a release can still be made without the owner.
- **A pushed tag no longer starts a release.** A tag is not `main`, so the environment refuses it.
- **Rules on GitHub:** `main` changes only through a pull request (no approval needed) and can't be
  force-pushed or deleted; `v*` tags can't be moved or deleted.
- `none` now also works on `main` only. To try a branch, use the debug APK of its pull request.

## 2026-12-23: Third audit: what others wrote is read without trust
- **Stored favorites.** Every device with the pairing code (or the Nuvio address) can write to the
  shared list, and the rules only check a favorite's title and link. The app now reads each field
  for what it is (`FavoriteDocument`) instead of asking Firestore for a string or a number, which
  throws on anything else and took every device of the household down at each start. Not chosen:
  checking every field in `firestore.rules` alone, because the rules are deployed by hand and
  would not be live with the release. Tightening them as well stays a proposal
  (`docs/audit/report.md`).
- **The row "All" owns the key `all`.** A link whose host is literally `all` got that key as its
  service and gave the TV two rows with one key (a crash). Such an id is stored and read as `other`.
- **Pages.** Tags are found by scanning the page once instead of with patterns that could take
  minutes on a page built for it; the lookup has one time limit; nothing but http(s) is kept as a
  picture.
- **A link pattern without an app** (Settings › Streaming apps) is now tried, in any app that takes
  it. A paired device could already choose both the app and the pattern, so this gives it nothing new.
- **Actions in the workflows are pinned to a commit**, with the version as a comment; Dependabot
  keeps them current. A moved tag can then no longer run other code in the job that holds the
  signing key. Useful for the other apps too; the owner decides.
- **Left for later in this round:** deleting the shared list, a question before a scanned code
  joins and a lock file for the add-on's deploy tool were built the same day (the next two
  entries). Stricter rules were not: see `docs/audit/report.md`, P4.

## 2026-12-23: The add-on's deploy tool has a lock file
The deploy ran `npx wrangler@4.160.0`: the tool was pinned, the ninety packages it pulls in were
not, and that job holds the Cloudflare token. `nuvio-addon/package.json` now names wrangler as a
development dependency and `package-lock.json` records every package with its checksum; the
workflow installs with `npm ci --ignore-scripts` (no package may run code while installing) and
turns wrangler's usage statistics off. The add-on's own code still uses no packages. Dependabot
keeps the tool current.

## 2026-12-23: Delete all favorites, and a question before a phone's list goes to a TV
- **Settings › Delete all favorites** (phone and TV) deletes every favorite the device knows, for
  every connected device, and the order of the rows. The app chosen per service stays: it is a
  setting, not a favorite. It is how a shared list is removed from Firebase; the household's own
  record (a random key) can't be deleted by the app, the rules forbid it on purpose.
- **A phone with favorites of its own asks before it joins a TV** ("Add your favorites to this
  TV?"). A scanned code used to join at once and copy the phone's list into that household, where
  everyone with the code reads it. A phone with an empty list, or one that already shares a list
  (it brings nothing along), still connects without a question.

## 2026-12-21: Sync never guesses: an unknown list is not an empty list

From the second full audit (`docs/audit/`). Before, a list that couldn't be read could look empty;
disconnecting then left the phone with nothing, and joining could overwrite the TV's settings. Now:
- A list that isn't known is shown as "not available" with the reason, and the app keeps trying.
- Joining and disconnecting stop with a message, and change nothing, when the list isn't known.
- A device that lost its access joins again by itself with the key it has.
- Saving a link that is already in the list says so and adds nothing.
- The repository talks to the cloud through an interface (`SharedLists`), so all of this is tested
  without Firebase.
- The Nuvio add-on allows 300 requests a minute per IP address.

Rejected: letting someone disconnect while the list is unknown (the copy on the phone would be
empty), and making every save wait for the server (the app must keep working offline).

## 2026-12-21: A release checks CI once, and CI on main tests only the newest commit

Three changes merged one after another made a release give up: CI ran on `main` for each of them,
and the release waited (up to 20 minutes) on a runner for the run on its own commit. That waiting
cost Actions minutes, and so did testing commits that were replaced minutes later. Now:
- CI on `main` cancels an older run as soon as a newer commit arrives, as on pull requests, so a
  burst of merges only tests the newest commit.
- The release checks CI on its commit once. Green: it builds. Still running, or stopped because
  newer changes arrived: it stops within a minute and asks to run the release again once CI on the
  newest commit of `main` is green. Failed: it refuses, as before.

Wim's goal: no test runs twice and no runner sits waiting. Rejected: a longer wait (still billed
while waiting) and starting the release from CI's completion (a release needs its patch/minor/major
choice, which a CI run can't pass on).

## 2026-12-21: Tests and lint run once on GitHub, not at every step

A Claude session runs the tests and lint before it opens a pull request, and CI used to run them
again on that pull request, again on `main` after the merge and once more in the release workflow.
Now:
- A pull request from a Claude session (branch `claude/…`) only builds: the debug APK to try on the phone and the release build that catches R8 problems.
- Tests and lint still run on every push to `main` (the check after a merge, which also catches two
  pull requests that only break together), on Dependabot's pull requests and on anyone else's.
  Since 2026-12-23 also on every pull request from a fork: a branch named `claude/…` there is no
  proof that anyone ran the tests.
- The release workflow no longer runs them. It refuses to publish unless CI passed on that commit
  of `main`, and waits up to 20 minutes while that run is still busy.

Wim's choice, to save Actions minutes and waiting time. Rejected: dropping the check on `main` too
(nothing would then test Dependabot updates, or pull requests that only break together).

## 2026-12-15: Material 3 parts instead of hand-built ones (phone)

- Settings rows that open a page or hold a switch (without a warning line) use Material's
  `SegmentedListItem`, so they get its pressed shape and a dimmed look when disabled. Switch rows
  keep switch semantics for screen readers.
- The phone's icon-only buttons (back, settings, open, delete) show their label in a tooltip on
  long press (`ui/theme/Tooltips.kt`) and use `IconButtonDefaults.shapes()`; text buttons use
  `ButtonDefaults.shapes()`. The TV screens are unchanged.

## 2026-12-05: Material 3 Expressive, experimental APIs included

- The owner's choice, for all of the owner's Android apps: use the newest Material 3 Expressive components,
  experimental ones included. This replaces the kit's earlier rule of stable Compose Material 3 APIs
  only.
- Compose BOM 2026.09.00 → 2026.12.00 (Material3 1.4.0 → 1.5.0, the first stable release with the
  Expressive components, behind `@ExperimentalMaterial3ExpressiveApi`), and compileSdk 37 → 37.2,
  which the new Compose needs (targetSdk and minSdk stay).
- The theme is `MaterialExpressiveTheme` with `MotionScheme.expressive()`.
- Every one-of-a-few choice is the connected button group (`ui/theme/ConnectedChoice.kt`,
  `ToggleButton` with the connected shapes) instead of the segmented button.
  The unchosen buttons sit on `secondaryContainer` (owner's request, same day): Material's default
  for them, `surfaceContainer`, is the settings tiles' own tone, so on a tile they read as plain text.
- Phone app only. The TV side keeps TV Material (`androidx.tv.material3`), which has no Expressive parts.- Risk accepted: experimental APIs may change name in a later Compose update; CI catches that at the
  update.

## 2026-12-05: Subtext under settings rows shows a state, not a description

Owner's choice, after Android's settings guidelines (a row without a state or consequence needs no secondary text; explanations belong on the page it opens). Changed: "Service order" and "Home screen rows" lost their descriptions, "Streaming apps" shows "Automatic" or "N customized" (`ServiceSummary`), the Nuvio add-on rows and the TV's "Connect phone" card lost their descriptions, the phone's connect card says "Your list stays on this phone" / "Your list is shared with your TV", and the per-row "Add to home screen" line is gone (the page text says it). The rule is in `CLAUDE.md`. Rejected: showing the number of groups under "Service order" (it has no single state).

## 2026-12-04: A shared list never moves into another household

Owner's request after data bled between accounts in another app: check that it can't happen here.
The "account" here is a household (a TV's list). Found and changed: a phone that was connected
to one TV and scanned another TV's code copied the whole list of the first TV, including what
others had added, into the second. It now only switches; just a list that was on the phone
alone is still added when it connects. Also, after an error the app could show the list read
before, even when that came from another household or from the phone's own list, and
disconnecting at that moment would have saved it on the phone; what was last read is now kept
per list and the list is "loading" in between. Kept as it is: disconnecting leaves a copy on
the phone, and connecting that phone to a TV later adds the copy (the TV's screen says so).
Checked and fine: Firestore's cache and waiting changes are stored per household, the add-on
address and home screen rows are made from the current list only, nothing of a list is backed up.

## 2026-12-04: The Nuvio address is called what it is, and the add-on checks its key every time

The Nuvio add-on address holds the household id and join key, the same as the TV's pairing code,
so it gives full access to the list and can't be replaced (a household's key never changes).
The note under the address said only "can see your list". It now says the address lets someone
see and change the list and never changes. Owner's choice: wording only, no way to replace the
key. The add-on's Worker has one Firebase identity that stays a member of every household it
joined, so after the first request the household id alone was enough to read a list. It now
compares the key in the address with the key in its own member document on every request.

## 2026-12-04: Fixes from a review of the whole app

A review for security problems and bugs led to these changes. The list stays "not loaded yet"
until the app knows whether this device shares a list (before, a paired device briefly showed its
empty local list, which could remove the TV's home screen rows and ignored a service's picked
app when a tile was opened with the app closed). When the list can't be read, the last list that
was read stays on screen and the home screen rows are left alone. The phone's screen now handles
rotation and dark mode itself (`configChanges` on `MainActivity`), so a shared link or a half
filled-in form survives turning the phone. Rejected for now: saving the whole navigation stack
(more code for the same result; a restart by the system while the app is in the background
still returns to the list). Back while moving a card or a row is a `BackHandler`, because newer
Android no longer sends Back as a key. A favorite's link is only opened when it is a web address
(`DeepLinks.isWebLink`). Left for the owner to decide: the Nuvio address works as a permanent
key to the shared list, and the add-on's Worker does not check that key once it is a member.

## 2026-12-04: The look: grouped tiles, two-column TV pages, the focus as the only accent

The owner prefers the look of his Assistant app (rounded groups of tiles on a slightly lighter
tone, bold titles, one illustrated card) and asked for it here, adapted to a TV. Settings and
lists are now tiles in rounded groups on both the TV and the phone. TV pages below the home screen
put the title and the explanation in a left column and the tiles on the right, inside the overscan
margin; with text larger than 1.3× they fall back to one scrolling column
(`ScreenLayout.twoColumns`, unit tested). On the TV the remote's focus is the only thing filled
with the primary colour, so it is always clear where you are from the couch. The TV home screen
keeps its rows of 16:9 cards; the focused card now has a ring, and a line under it says that
holding OK opens its options, which nothing on the screen said before. The connection with the
phone is the one illustrated card on both devices. Details in `docs/design.md`. No new
dependency: TV Material's `ListItem`, `Card`, `Button` and `Surface` with their own shape, colour
and scale settings (`ui/tv/TvKit.kt`), and Material 3's `ListItem` on the phone
(`ui/theme/SettingsKit.kt`). Rejected: one tile style with a glow on focus (weak from a distance
on a dark TV); a card around every row (the grouped tiles already give the structure); a moving
border for a card being reordered (it now also is the focus ring, so the arrows over the picture
say it instead).

## 2026-12-04: No shared DESIGN.md; this app's decisions stay in this app

`DESIGN.md` was a copy of design rules shared with the sibling apps, and choices made while
working on one app ended up as rules for all of them without the owner noticing. It is removed.
This app's own design choices are in `docs/design.md`; everything else follows Material 3 (the
`material-design-3-ui` skill). `CLAUDE.md` gained "Decisions stay in this repository": a choice
made for this app is never copied into the template or another app, or written down as a rule
for all apps, unless the owner asks for exactly that. The shared wording table moved into
`CLAUDE.md`. Rejected: keeping a shared design file (it turned one app's choices into rules for
every app).

## 2026-12-03: Emulator tests on an Android TV emulator, started by hand

The same check the Android template and Planner got (`.github/workflows/emulator.yml`,
`docs/testing.md`, "Emulator tests"): the debug APK on an Android 14 TV emulator (`android-tv`,
1080p), driven the way a remote does it with `adb` D-pad key events, and read with `uiautomator`
(`scripts/emulator_ui.py`, tested in `scripts/tests/`, with a `focused` command for "which item has
the focus", since a TV app has no taps). Every step keeps a screenshot; the results are pushed to
the branch `emulator-results/<branch>` so they can be read on GitHub without downloading anything.
The owner chose to run it only by hand (Actions → Run workflow, or a session starts it), not on
every pull request: a run takes 10 to 15 minutes and most changes don't need a device, so it is
not a required status check. The emulator build has no Firebase key (sync is off), so no flow
touches the network or the real Firestore project; the list is filled by writing the app's own
`favorites.json` before starting it (the same file the app uses until a phone is connected), not
by a demo mode in the app. No new dependency. Rejected: instrumented or Compose UI tests (they
need AndroidX Test and the TV test libraries, and are harder for the owner to read than a page of
screenshots), Firebase Test Lab (an account, a service key and costs), and running it on every
pull request (slower pull requests for changes that don't need it).

## 2026-11-22: Icons: same padding in every app, white background, white details; colour scheme follows the icon

_Replaced on 2026-12-04: the shared DESIGN.md was removed; see that entry. Kept for history, not as a rule._

All apps now share one icon style (see `DESIGN.md`, "Icons"). For TV Favorites: the launcher
foreground and the themed layer sit in a group (scale 0.834 around 54,56, moved up 2) so the heart's
furthest point is 26.3 units from the middle of the canvas; the adaptive-icon background is plain
white instead of the pink plate; the play button is white instead of the plate's pink. The TV banner
is the same icon at twice the size on plain white (the plate is gone, the heart keeps its
proportion). The TV home row logo stays the bare heart, drawn with new bounds because the heart is
now smaller in the foreground. The colour scheme already followed the icon (seed `#E83A7A`, the
gradient's middle stop), so it is unchanged. Rejected: keeping the pink plate (the owner wants no
coloured backgrounds).

## 2026-11-22: The TV home row logo has no plate

The owner wants the plate only where the system shows the icon as a tile (the launcher and the
TV banner). The logo next to the app's row on the TV home screen is now the bare heart (the
launcher foreground, drawn so the heart fills the logo) instead of the launcher icon on its plate.

## 2026-11-22: The icon sits on a soft pink plate, with a pink play button

The owner wanted the app icons out of their white frame, across all of their apps. Launchers cut the
adaptive icon's background into their own shape, so it stays, now as a soft pink plate (`#FDEBF2` to
`#F6D5E6`, `drawable/ic_launcher_background.xml`). The heart keeps its gradient; its play button is
no longer white but the plate's colour, with slightly rounded corners, drawn as a solid shape so the
icon looks the same without a plate (a future Windows or web icon). The themed icon still cuts the
play button out. The TV banner follows: the same heart on the plate, replacing the white heart on the
full gradient. Rejected (in the owner's icon mockups): a sideways heart whose point is the play
button, a see-through play button (it turns black on dark backgrounds without a plate), a white plate
and a deep pink plate.

## 2026-11-01: Claude Code sessions don't build the APK before pushing

Sessions ran `./gradlew testDebugUnitTest lintDebug assembleDebug` before every push, and CI then
runs the same and more. The APK built in the session was never used: the owner installs the one
from CI. Sessions now run only the unit tests and lint, which catch nearly every problem and
compile the app's code and resources. CI still builds the debug and release APKs, so a packaging
problem still turns the pull request red. Rejected: no local checks at all (every test or lint
failure would then cost a CI round trip).

## 2026-10-17: Design review across the apps: one way to reorder, readable widths, shared wording

_Replaced on 2026-12-04: the shared DESIGN.md was removed; see that entry. Kept for history, not as a rule._

A Material 3 review of every app built from this template found the same things done in different ways. Lists in the user's own order used four controls (drag handles, a long press, chevrons and arrows), even within one app; navigation bars mixed filled and outlined icons differently; most lists stretched across tablets although `DESIGN.md` asked for about 640dp; English said "Log out" next to "Sign in" and "Dismiss" where other apps said "Close"; and one app removed a workspace (with its presets) without asking. New shared rules in `DESIGN.md`: "Reordering" (a drag handle at the end of the row, `Reorder.kt`; a long press only for grids of cards), filled selected and outlined unselected navigation icons, `Modifier.readableWidth()` (`Layout.kt`), and wording for Close, Done, Sign out, Reorder and Move up / Move down. The two new kit files are copied into every app (Snoozer, without lists, takes only `Layout.kt`). The template now ships the same six languages as the apps. Rejected: up and down arrows for short lists (easier to build, but a second way to do the same thing) and a long press on list rows (hidden: nothing on screen says the row can move).

## 2026-10-17: Help text only where the screen doesn't speak for itself

_Replaced on 2026-12-04: the shared DESIGN.md was removed; see that entry. Kept for history, not as a rule._

The owner found the apps over-explanatory. A scan of every hint, summary and help paragraph removed text that restated a label, described standard controls (drag handles, tapping a row) or explained the app's design, and shortened the rest to what the screen can't show: consequences, where data goes, unfamiliar terms. `DESIGN.md` ("Wording") now says so, and the Dynamic color supporting text is one shared phrase without the app's colour name. Rejected: removing all help text (consequences and privacy notes are information, not decoration) and tooltips or info buttons instead (hidden text people rarely open, and more to translate).

## 2026-10-16: One empty state for every app, setup as a full-screen state

_Replaced on 2026-12-04: the shared DESIGN.md was removed; see that entry. Kept for history, not as a rule._

A second Material 3 audit found empty screens drawn three different ways: an icon in a tinted circle with a title (Tracker for Simkl), a title and text whose icon didn't show (RSS Reader), and a grey icon with one line of text (Noter for Notion). Apps that can't work until something is set up showed it differently too: Time Tracker for Notion put a small banner above a disabled timer, Noter filled the screen, Snoozer did both. Material 3 asks an empty state to say what it means and offer the next useful step, so the shared kit gained `ui/theme/EmptyState.kt` and `DESIGN.md` a section "Empty and setup states": one centred layout for empty, no-result, failed and setup-needed screens, with setup-needed replacing the screen's content. The same audit added two smaller rules: button labels name the action in as few words as possible ("Gezien", not "Markeren als gezien"), and rows that scroll sideways keep one height. Rejected: illustrations per screen (more to draw and translate for each app, and Material 3 warns against decoration that hides the next step) and keeping the banner for setup (easy to miss, and it leaves a screen full of controls that do nothing).

## 2026-10-16: Settings are one list; top-level navigation is a docked bar

_Replaced on 2026-12-04: the shared DESIGN.md was removed; see that entry. Kept for history, not as a rule._

An audit of the apps against Material 3 found two structural problems. Settings were a stack of collapsed cards, so even a single switch took two taps to find and every section was boxed in a card, which Material 3 lists as an anti-pattern. Settings are now one list grouped by section headers, with `ListItem` rows (switches apply at once) and only setup instructions folded away (`SettingsKit.kt`: `SettingsSection`, `SwitchSetting`, `SettingItem`, `ExpandableSetting`, `SettingsBlock`). Some apps put their top-level sections in a floating pill bar; Material 3 Expressive reserves floating toolbars for actions on the current screen, and keeps the navigation bar docked for destinations, so the shared rules now require the docked `NavigationBar`. `DESIGN.md` gained a "Navigation and structure" section. Rejected: a settings home page that links to sub-pages (more taps for apps with a handful of settings) and keeping the collapsible cards with everything expanded (still a card per section).

## 2026-10-15: Android's backup copies settings only, from an allow list

Users expect their settings back after a reset or on a new phone, and Android does that for free with its own backup (Google account) and phone-to-phone transfer. The template now lists exactly one file, the DataStore `backed_up_settings`, in `data_extraction_rules.xml`; everything else stays on the phone. An allow list means a file added later (a sign-in token, device state) is never backed up by accident, and `BackupRulesTest` fails if the rules drift. Rules for what goes where are in `docs/architecture.md`, "Backup". Rejected: backing up everything with exclusions (one forgotten exclusion leaks a token into the backup), switching backup off (users lose their settings) and our own backup to Google Drive (needs network access, sign-in and more code for what Android already does).

## 2026-10-15: Phone testing doesn't block merging

The owner can't review code and can't always test a pull request on the device right away, so pull requests waited for a manual test that adds little over CI. Green CI (unit tests, lint, builds) is now enough to merge; the owner tests afterwards with the steps from the pull request and always before a release, and problems are fixed in a new pull request. Merging to `main` does not reach users: releases stay manual. Rejected: keeping the phone test as a merge gate (pull requests pile up and go stale).

## 2026-10-15: Code is "all rights reserved" by default

Without a `LICENSE` file the legal default is already all rights reserved, but that isn't visible and is easy to misread for a public repository. The template now ships an explicit all-rights-reserved `LICENSE`, so every app starts strict and the owner opts in to sharing. Switching to a permissive licence (MIT or Apache-2.0) is a one-file swap, described in the README. Rejected: a commented-out alternative inside `LICENSE` (GitHub and licence scanners read the whole file, so it would be misdetected) and starting with MIT (opening up later is easy, taking it back for code already shared is not).

## 2026-10-14: Shared design rules have their master copy in the template

_Replaced on 2026-12-04: the shared DESIGN.md was removed; see that entry. Kept for history, not as a rule._

`DESIGN.md` was kept identical in the three sibling apps by hand, with no single place to start a change, and the copies had drifted (Snoozer was missing the Loading section; the Tracker for Simkl icon row was out of date in two apps). The android-app template (`wimvdon/android-app`) now holds the master copy; each app keeps a full copy so Claude sessions can read the rules without opening another repository, and only its "This app" section is its own. Rejected: keeping the file only in the template (sessions in an app would have to fetch it every time) and a shared library for the design kit (a new dependency and more setup than three small apps need). The design kit files (`ui/theme/`) stay in the apps.

## 2026-10-13: Template baseline

- **Language/UI:** Kotlin + Jetpack Compose + Material 3, single `app` module. This is Google's
  recommended, mainstream stack with the most documentation and examples.
- **Tool versions (latest stable on this date):** Gradle 9.8.1, Android Gradle Plugin 9.4.1
  (uses its built-in Kotlin support, so no separate `kotlin-android` plugin), Kotlin 2.4.21
  (Compose compiler plugin), Compose BOM 2026.09.00. Dependabot keeps these current.
- **minSdk 31 (Android 12).** The owner installs apps on their own, recent phone, so older
  Android versions aren't worth the extra code and testing. Android 12 brings Material You dynamic
  colour (no fallback code path), the modern splash screen and per-app language settings. It still
  covers the large majority of active devices. Lower it only if someone with an older phone needs
  the app.
- **compileSdk / targetSdk 37 (Android 17)**, the latest stable API level. The minor SDK release
  37.2 exists but isn't needed by anything yet.
- **Java 17 bytecode, JDK 21 to build.** JDK 21 is what Claude Code cloud sessions provide, so local
  checks match CI exactly.
- **Version numbers:** release `X.Y.Z` → `versionCode = X*10000 + Y*100 + Z`, passed in by the release
  workflow. All other builds use `git describe --tags --long` (e.g. `1.2.0-3-gabc1234`), falling back to
  `0.0.0-dev`, so a dev build can never be mistaken for a release. Version logic lives in
  `scripts/release_version.py` (unit tested) and `app/build.gradle.kts`.
- **Debug builds use `applicationIdSuffix = ".debug"`** so a pull request's APK installs next to the
  released app instead of conflicting with it.
- **Releases are GitHub Releases with a signed APK**, published by `gh release create` (preinstalled
  on runners) instead of a third-party action, which means one fewer dependency with write access.
  The R8 mapping file is attached to each release.
- **Signing secrets** are base64 and decoded by a tolerant, tested script (`scripts/decode_keystore.py`)
  that never prints the secret. The key password is checked with a small Java program
  (`scripts/VerifySigningKey.java`), because `keytool` ignores the key password of PKCS12 keystores and
  the build would otherwise fail later with an unclear error.
- **Caching:** `gradle/actions/setup-gradle` with `cache-provider: basic` (MIT licensed). The default
  "enhanced" provider is closed source under separate terms of use.
- **CI artifacts:** the debug APK is uploaded unzipped (`archive: false`) so it can be installed on a
  phone straight from the download.
- **Languages:** English (default), Dutch, French, German, Spanish and Italian, the languages every app built from this template ships. `generateLocaleConfig`
  makes the app appear under Android's per-app language settings.
- **Persistence:** DataStore when needed (version in the catalog, not added as a dependency yet). No
  network, analytics or crash-reporting libraries.
- **No instrumented/UI tests** yet: they need an emulator in CI (slow, flaky). Logic is kept in plain
  Kotlin and unit tested instead. Manual device checks are listed in `docs/testing.md`.
- **No lint baseline:** the template has zero lint issues.
- **Play Store upload** is prepared but commented out in `release.yml` until a Play Console app and
  service account exist.

## 2026-11-10: TV Favorites from the template

- **minSdk 26 (Android 8.0)** instead of 31: many Android TVs still run Android 9 to 11. Dynamic
  color stays an option on Android 12+. `backup_rules.xml` covers backup on Android 8-11.
- **One APK for phone and TV** (`leanback` and `touchscreen` not required), screens chosen at
  run time. Keeps one module, one release and one Firebase setup.
- **Sync with Firebase (Auth anonymous + Cloud Firestore)**, owner's choice: a TV shows a QR code,
  phones join with it. No server code to run; Firestore's offline copy keeps the app usable without
  network. Project `tv-favorites`, region `europe-west1`. Configured in code (`FirebaseOptions`)
  instead of the `google-services` plugin and `google-services.json`, so no API key is committed;
  the key is the `FIREBASE_API_KEY` secret. Rules in `firebase/firestore.rules`.
- **New libraries** (approved by the owner): TV Material (`androidx.tv:tv-material`), Firebase BoM
  (auth, firestore), OkHttp and kotlinx.serialization (page and API reads, local file), Coil
  (posters), ZXing core (QR code on the TV), Google code scanner (`play-services-code-scanner`: no
  camera permission needed), lifecycle-runtime-compose, DataStore.
- **Details from the shared page first** (Open Graph tags; a link-preview user agent as second
  try), then **TMDB** with the user's own token for posters and air dates, **TVmaze** (no key) for
  the exact air time. Only an exact title match fills in TMDB data, so a wrong poster is never added.
- **The TV works on its own**, owner's choice: the TMDB token is shared through the household, and
  the TV refreshes air dates and home screen rows itself (JobScheduler, about hourly).
- **Opening on the TV** tries several links and then the app's start screen; the TV app is found
  by package or by name, so renamed packages keep working. Per-service overrides for the rest.
- **Home screen rows** with the platform `TvContract` API (no `tvprovider` library). Only "All" is
  shown by itself; per-service rows need the user's approval, which Android asks per row.
- **Icons as vector drawables** (no `material-icons-extended`, to avoid a large dependency).

## 2026-11-10: Cookie and privacy walls

Shared links of some sites (first seen with VTM GO, DPG Media's privacy gate) land on a consent
wall for apps without a consent cookie. Handled for every site alike, not per service: recognise
the wall, ask as a link-preview bot first, follow the wall's own return link, and keep the page's
declared link. The app never accepts consent on the user's behalf.

## 2026-11-10: The service's own pictures first

The owner saw a wrong TMDB poster on a VRT MAX show whose page has its own pictures. Pictures now
come from the shared page first and TMDB only fills in when the page has none; TMDB matching for
regional services prefers that country's and language's title.

## 2026-11-10: Landscape pictures only, TVmaze instead of TMDB, own group order

Owner's choice. Streaming pages almost only offer landscape preview pictures, so the app uses
those everywhere (phone thumbnails, TV cards, home screen tiles) and no longer has posters. TMDB is
removed: no token to set up, no wrong posters; air dates come from TVmaze alone (search by title,
regional match, no key). Cost: shows TVmaze doesn't know, and movies, get no air date. The
service order is the user's own and shared, so the phone's groups and the TV's rows follow it.

## 2026-11-10: Home screen rows like Nuvio, VTM GO's own link scheme

The owner saw no rows on the TV's home screen, while Nuvio's "Continue watching" row does show.
The rows are now written the way Nuvio writes its row: the TV provider permissions
(`READ_EPG_DATA`, `WRITE_EPG_DATA`; owner's request, listed in PRIVACY.md), off the main thread,
row by row, found again by the id they were written with, tiles read without a selection and
updated in place. Still the platform `TvContract` API, no `tvprovider` library. VTM GO opens a show
through `vtmgo://` (what its pages declare for apps, November 2026), as its https links only
opened the app's start screen; the https link stays as the fallback.

## 2026-11-11: A Nuvio add-on, next to the app's own TV screens

Owner's request: the favorites also as rows in Nuvio. Nothing like it existed (Stremio/Nuvio
catalog add-ons list Trakt or library items and play video files; none opens official apps on a
show). Built as the add-on protocol Nuvio speaks (Stremio's), on a Cloudflare Worker like the
owner's other services, in plain JavaScript without packages (tested with `node --test`). It reads
the list as a household member (joining with the key in its address), so `firestore.rules` stay
as they are and no server key can read every household. Each favorite opens through TV
Favorites' own `tvfavorites://open` link (made `BROWSABLE`), as Nuvio opens one link only and
TV Favorites knows each service's app and fallbacks. Deployed from GitHub Actions; the
Cloudflare MCP server can't deploy Workers.


## 2026-11-11: The Nuvio add-on's KV namespace is created by the deploy

The first deploy failed because `wrangler.toml` named a KV namespace id that doesn't exist in the
owner's Cloudflare account. The id is left out now, so `wrangler deploy` creates the namespace
itself (Wrangler's automatic provisioning) and reuses the one bound to the Worker afterwards.
The owner doesn't have to create anything in Cloudflare. It only holds the add-on's anonymous
Firebase identity: if it were ever lost, the add-on signs in anew.

## 2026-11-11: Nuvio add-on: content type "favorites", and no auto-play

Nuvio adds a catalog's type to its row name, so type `movie` made every row read "TV Favorites -
Movie". The add-on now uses its own type `favorites`, with the catalogs named "All" and after each
service ("Netflix - Favorites"). Nuvio and Stremio pass unknown types through (Nuvio's
`ContentType.UNKNOWN` keeps the add-on's string), and the Worker ignores the type in its routes, so
installs that still ask for `movie` keep working.

Auto-play can't pick our streams: Nuvio's `StreamAutoPlaySelector.isPlayable()` rejects every
stream that has only an `externalUrl`, however many streams there are. A playable `url` instead
would go to Nuvio's own player, which can't open TV Favorites. So this needs a change in Nuvio
(a feature request with a working implementation, nuviomedia/nuviotv issue 4425, was closed
unreviewed because it had no labels).

## 2026-11-11: Home screen rows keep updating after a restart

The TV's hourly background refresh was lost when the TV restarted, so the home screen rows stayed
as they were until TV Favorites was opened again. The job is now persisted, which needs the
`RECEIVE_BOOT_COMPLETED` permission (owner's request, listed in PRIVACY.md). Chosen over a boot
receiver of our own: Android keeps the job itself and no code runs at startup. Jobs from older
versions are replaced the first time the new version runs.

## 2026-11-15: No more air dates, TVmaze removed

The owner asked to remove the "Last aired" date everywhere (phone list, edit screen, TV cards,
home screen tiles, Nuvio add-on), and with it everything that existed only for it: the TVmaze
lookups, the daily refresh, the stored fields (`tvMazeId`, `lastAired`, `lastEpisode`,
`checkedAt`) and the services' countries and languages used to match shows. The app no longer
contacts TVmaze. A side effect: a show whose page has no description no longer gets TVmaze's
summary instead. Old favorites keep the fields in the local file and in Firestore until they are
next saved; the app and the add-on ignore them, so no migration is needed.

## 2026-12-04: Pairing again after a half-done join, and length limits in the forms

Three proposals from the audit of this date (`docs/audit/report.md`), approved by the owner.

- **TVF-01.** A phone whose join stopped halfway is a member without knowing it, and the rules
  refuse writing a member record twice. Chosen: the app treats that refusal as "joined" when it
  finds its own member record on the server, and goes on with the rest of the join
  (`Membership.join`). Not chosen: allowing the record to be rewritten in `firestore.rules`,
  because the rules are deployed by hand and the fix would not be live with the release.
- **TVF-02.** The Add and Edit forms and the TV's edit dialog refuse a title over 500 or a link
  over 2,000 characters, the numbers the rules already had. A favorite that is too long is left
  out when a local list is copied into a shared one, instead of stopping the whole copy; it is
  not kept anywhere, since the local list is emptied after the copy. Such a favorite could only
  exist in a list made before this version.
- **TVF-06, not built.** App Check: the app is installed from the APK on GitHub, not from Google
  Play (the Play upload in `release.yml` is commented out). App Check's provider for Android,
  Play Integrity, only vouches for an app that Play knows and installed; the debug provider is
  for development, and a provider of our own could not tell the real app from a copy. It also
  protects nothing until enforcement is switched on in the Firebase console. Size limits on the
  settings documents: the rules are deployed by hand and the repository has no way to test them
  (that needs the Firebase emulator, a new development dependency). The limits alone would not
  close the hole either: without App Check anyone with the key can still make any number of
  households and favorites. An untested rules change that someone has to deploy by hand was
  judged a bigger risk than what it would remove. What would make both possible: publishing
  through Google Play, and a tested, automatic deploy of the rules (finding TVF-15). Until then a
  budget alert in the Firebase console is the cheap safeguard.

## 2026-12-06: The Nuvio add-on moves to tvfavorites.wim.to
The add-on ran on a separate Cloudflare account (`tv-favorites-nuvio.wim-8af.workers.dev`). The
owner wanted it in the same account as the other servers (the one with the `wim.to` zone).
Cloudflare can't move a Worker between accounts, so it is deployed again there, at its own address
`https://tvfavorites.wim.to` (a custom domain, `workers.dev` and preview addresses off, as for the
other servers). Its own address means a later move between accounts no longer changes it.
The new deploy gets a new KV namespace and so a new anonymous Firebase identity; it joins each
household again with the key in the address, as before. The address in Nuvio changes: an add-on
added with the old address keeps working only while the old Worker runs, so add the new address
(Settings › Nuvio add-on) and remove the old one before the old Worker is deleted.
