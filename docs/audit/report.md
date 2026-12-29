# Sixth round, 2026-12-29

A full audit of the result of the fifth round, by three new reviewers. **Nothing Critical or High: the
second round in a row.** One Medium, twelve Low.

| Id | Finding | Severity | Evidence | Status |
| --- | --- | --- | --- | --- |
| R6-01 | A change made while the phone took its shared list along to another TV stayed behind | Medium | CONFIRMED (failing test) | **FIXED**, tested |
| R6-02 | "Look up again" changed a good title when only a sign-in or landing page answered | Low | CONFIRMED (failing test) | **FIXED**, tested |
| R6-03 | "Look up again" replaced what was typed while it ran | Low | CONFIRMED by trace | **FIXED**, tested |
| R6-04 | A card deleted elsewhere while the TV moved it: the next Back did nothing | Low | CONFIRMED by trace | **FIXED** |
| R6-05 | After another device deletes a card far along a row, the remote may start on no card until an arrow is pressed | Low | SUSPECTED | **OPEN**: needs a TV |
| R6-06 | No answer from the TV's home screen was read as "no rows" | Low | SUSPECTED | **FIXED** |
| R6-07 | A page's site name had no limit, so a hostile page kept the lookup busy for seconds | Low | CONFIRMED (measured) | **FIXED**, tested |
| R6-08 | A shared link or subject of any length went into the saved screen state | Low | SUSPECTED | **FIXED**, tested |
| R6-09 | Dialog texts lost their end at large text | Low | CONFIRMED (render) | **FIXED**: they scroll |
| R6-10 | At very large text the title of the TV's "Streaming apps" page can't be scrolled back to | Low | CONFIRMED (render) | **OPEN**: the explanation stays readable |
| R6-11 | Volume keys that reach the app did nothing while a card was moved | Low | CONFIRMED by trace | **FIXED** |
| R6-12 | A navigation bar at the side could cover the edge of rows on a small phone | Low | SUSPECTED | **FIXED** |
| R6-13 | `docs/architecture.md` still said a phone that switches TVs brings nothing along | Low | CONFIRMED | **FIXED** |

# Fifth round, 2026-12-29

Three new reviewers, on the code with the fourth round's fixes in it. **No Critical or High
finding.** Most of what they found was in the new question before leaving a shared list.

| Id | Title | Severity | Evidence | Status |
| --- | --- | --- | --- | --- |
| R5-01 | "Take list along" let go of the old TV before the new one had accepted the phone; a refused code or no connection left it with neither | Medium | CONFIRMED (failing test) | **FIXED**, tested |
| R5-02 | The drag handle's "Move up / Move down" were not offered to a screen reader | Medium | CONFIRMED in the accessibility tree, not tried with TalkBack | **FIXED**: the handle is a stop of its own |
| R5-03 | Reconnecting to a TV put back an old copy of a favorite that was changed there since | Low | CONFIRMED | **FIXED**, tested |
| R5-04 | "Look up again" without a connection changed the title and reported nothing | Low | CONFIRMED | **FIXED** |
| R5-05 | A page's title and own link had no limit in the saved form | Low | CONFIRMED by trace | **FIXED**, tested |
| R5-06 | The add-on's limit counted favorites, not their size | Low | CONFIRMED | **FIXED**, tested: 8 MB |
| R5-07 | The new question didn't say the list can be lost, and its three buttons wrapped in an odd order | Low | CONFIRMED | **FIXED** |
| R5-08 | A connected phone had no visible way to connect to another TV, and its card said "connected" without access | Low | CONFIRMED | **FIXED**: its own row, and the card says what is wrong |
| R5-09 | Very large text: the TV's empty screen lost its button, "System" broke in two, the Edit title was cut off | Low (3) | CONFIRMED (render) | **FIXED** |
| R5-10 | The theme choice was announced as checkboxes; PRIVACY.md missed a permission a Google library adds | Low (2) | CONFIRMED | **FIXED** |
| R5-11 | Leaving Settings while the phone connects hides whether it worked | Low | CONFIRMED by trace | **OPEN** |

# Fourth round, 2026-12-29

After a check of every screen against Material 3 Expressive (`docs/decisions.md`), three new
reviewers read the code: bugs and data, security, and screens. The emulator run of the same day
found the last two.

| Severity | Found | Fixed | Proposal | Open |
| --- | --- | --- | --- | --- |
| Critical | 0 | | | |
| High | 1 | 1 | | 0 |
| Medium | 4 | 4 | | 0 |
| Low | 18 | 17 | 1 | 0 |

| Id | Title | Severity | Evidence | Status |
| --- | --- | --- | --- | --- |
| R4-01 | A connected phone that scanned another TV's code left its shared list without a question; when the old TV was reset or replaced, no device could reach that list anymore | High | CONFIRMED (an existing test showed the end state) | **FIXED**, tested: the phone asks, and can take a copy along |
| R4-02 | TV, Row order: a row moved past the edge of the screen went out of sight | Medium | CONFIRMED (render) | **FIXED** |
| R4-03 | TV, Nuvio and code pages: with larger text the start of the instructions was out of reach | Medium | CONFIRMED (render) | **FIXED**: the page opens at the top and ▲ ▼ scroll it |
| R4-04 | TV home: at the start the remote was on Settings instead of the first card | Medium | CONFIRMED (emulator) | **FIXED** |
| R4-05 | TV home: after deleting a card the remote was on the first card, not on the one next to it | Medium | CONFIRMED (emulator) | **FIXED** |
| R4-06 | A link pattern could crash the TV app (`file:`) or make it open itself again and again | Low (only a member of the household can store one) | CONFIRMED by trace | **FIXED**, tested |
| R4-07 | A favorite dragged while another device changed the list: the wrong one moved | Low | CONFIRMED by trace | **FIXED**: the drag is dropped |
| R4-08 | Saving an edit on the phone put back what another device had changed meanwhile | Low | CONFIRMED by trace | **FIXED**, tested |
| R4-09 | Save on a form restored before the list was read did nothing | Low | CONFIRMED by trace | **FIXED** |
| R4-10 | "Delete all" without a connection could later clear a newer row order | Low | CONFIRMED by trace | **FIXED** |
| R4-11 | A page that names its site's start page as its own link got that saved | Low | SUSPECTED (no real site known) | **FIXED**, tested |
| R4-12 | "Play" matched "Play Games" as GoPlay's app | Low | CONFIRMED (emulator) | **FIXED**, tested |
| R4-13 | PRIVACY.md didn't mention Google's code scanner | Low | CONFIRMED | **FIXED** in the text |
| R4-14 | The add-on read a list of any length into memory | Low | CONFIRMED | **FIXED**, tested: it stops at 3,000 favorites |
| R4-15 | New versions of dependencies were proposed the day they came out | Low | CONFIRMED (zizmor) | **FIXED**: a week later |
| R4-16 | The add-on's Cloudflare token is a repository secret, so a workflow on any branch can use it (the signing key can't) | Low (needs write access) | CONFIRMED | **PROPOSAL** P5 |
| R4-17 | TV: focused buttons were cut off at the bottom of dialogs; the hint under a card was cut off with larger text; a button's word broke in French at the largest size | Low (3) | CONFIRMED (render) | **FIXED** |
| R4-18 | Phone: Service order didn't scroll while dragging; the top bar kept its colour after such a scroll; two page titles weren't semibold; two dialogs couldn't scroll above the keyboard | Low (4) | CONFIRMED, the last one SUSPECTED | **FIXED** |

**P5.** Move `CLOUDFLARE_API_TOKEN` to a GitHub environment that only `main` can use, as was done
for the signing key, and name it in `nuvio-addon.yml`. The owner has to make the environment.

R3-36 of the third round is fixed by this one as well.

# Third round, 2026-12-23

A full audit by three reviewers who read the code before any earlier finding: bugs, security,
and screens, architecture and speed. Nothing they found repeats an earlier finding.

**No Critical or High finding, and again no way for one household to read or change another's
list.** The weak spots were in what the app trusts: what a paired device stores, what a web page
answers, and what Android gives back after it restarts a screen.

| Severity | Found | Fixed | Proposal | Open |
| --- | --- | --- | --- | --- |
| Critical | 0 | | | |
| High | 0 | | | |
| Medium | 13 | 11 | 2 | 0 |
| Low | 27 | 14 | 4 | 9 |

| Id | Title | Severity | Evidence | Status |
| --- | --- | --- | --- | --- |
| R3-01 | A stored favorite with a field of the wrong kind (a text where a number belongs) crashed every phone and TV of the household at each start; any device with the code could store one | Medium | CONFIRMED (`CloudLibraryStore.toFavorite` used `getString`/`getLong`, which throw) | **FIXED**, tested |
| R3-02 | A site that sends visitors to its sign-in or start page had that address saved as the favorite's link | Medium | CONFIRMED, test failed before | **FIXED**, tested |
| R3-03 | A link whose host is `all` gave the TV two rows with the same key: the home screen crashed | Medium | CONFIRMED by trace | **FIXED**, tested |
| R3-04 | Text shared as styled text was refused as "no link" | Medium | CONFIRMED (`getStringExtra` on a `CharSequence`) | **FIXED** |
| R3-05 | The Add screen waited up to 140 seconds on a slow site, and minutes on a page built to keep the parser busy (2.3 s for 80 KB, growing with the square of the size) | Medium | CONFIRMED, measured | **FIXED**, tested: nine hostile pages of 1.5 MB together take under 4 s |
| R3-06 | A page's very long description or picture link went into the saved state and the stored favorite: a crash in the background or a refused save | Medium | CONFIRMED by trace | **FIXED**, tested |
| R3-07 | A failed code scan (scanner still downloading, no camera) showed nothing: "Connect to TV" looked dead | Medium | CONFIRMED | **FIXED** |
| R3-08 | The phone forgot the open page and what was typed when Android restarted the screen (new text size or language, app closed in the background) | Medium | CONFIRMED | **FIXED**, tested (`RouteTest`); typed text in the TV's dialogs is still lost that way |
| R3-09 | The keyboard could cover the Link and Picture fields on Add and Edit | Medium | SUSPECTED (needs a phone) | **FIXED** by the standard order of the two modifiers; not seen on a phone |
| R3-10 | On the TV, with larger text or a longer language, the left column of the Nuvio and code pages ran off the screen, "Done" included | Medium | CONFIRMED by arithmetic | **FIXED**: the column scrolls to the focused button; not seen on a TV |
| R3-11 | TV cards with a picture had no name for a screen reader | Medium | CONFIRMED | **FIXED** |
| R3-12 | Opening a favorite on the TV asked Android for every installed app and its name on the main thread | Medium | CONFIRMED | **FIXED**; a second press during the lookup is ignored |
| R3-13 | Workflows ran actions by a tag that can be moved, in the jobs that hold the signing key and the Cloudflare token | Medium | CONFIRMED (zizmor) | **FIXED** for the actions (pinned to commits); the add-on's deploy tool: proposal P3 |
| R3-14 | "Removing your data" in PRIVACY.md said disconnecting and uninstalling remove the data; the shared list stays in Firebase | Medium | CONFIRMED | **FIXED** in the text; a way to delete it in the app: proposal P1 |
| R3-15 | PRIVACY.md said the list goes to Firebase once paired (the TV stores it from its first start) and that a page is read once (up to four requests) | Low | CONFIRMED | **FIXED** in the text |
| R3-16 | A link pattern set without an app was never used | Low | CONFIRMED, test failed before | **FIXED**, tested |
| R3-17 | The page title lost its real part when that contained the service's name inside a word ("Carte blanche" on ARTE) | Low | CONFIRMED | **FIXED**, tested |
| R3-18 | A link written as `HTTPS://` was accepted and then called invalid | Low | CONFIRMED, test failed before | **FIXED**, tested |
| R3-19 | Pages not in UTF-8 gave garbled accents | Low | CONFIRMED | **FIXED**, tested |
| R3-20 | "Look up again" undid what was typed while it ran, and reported a failure when the screen was just closed | Low | CONFIRMED | **FIXED** |
| R3-21 | Another app could crash the tile-opening screen with `tvfavorites:x` | Low | CONFIRMED | **FIXED** |
| R3-22 | Editing a title on the TV put back the link and picture as they were when the dialog opened | Low | CONFIRMED | **FIXED**, tested |
| R3-23 | Home screen rows stayed old after a reading problem cleared | Low | CONFIRMED | **FIXED** |
| R3-24 | A double tap opened a page twice | Low | CONFIRMED | **FIXED** |
| R3-25 | A picture link from a page or another device could point at a file on the device | Low | CONFIRMED (shown only, never sent anywhere) | **FIXED**, tested |
| R3-26 | Add-on: when two requests raced its first join, one with a wrong key could be let through | Low | SUSPECTED (needs the household id and a narrow moment) | **FIXED**, tested with a fake Firebase |
| R3-27 | The Nuvio address (it gives access to the list) was copied without marking it sensitive | Low | CONFIRMED | **FIXED** |
| R3-28 | Service choices in the Add form were 32 dp tall; Save and "Look up again" did not wrap; the TV's actions dialog had no limit on a long title; the service row was announced as "not selected" | Low | CONFIRMED | **FIXED** |
| R3-29 | docs/design.md said nothing else is filled with the primary colour; the badge on a moving card is | Low | CONFIRMED | **FIXED** in the text |
| R3-30 | A scanned code joins at once and copies the phone's own list into that household | Low | CONFIRMED | **FIXED** afterwards: the phone asks first (P2) |
| R3-31 | The rules check only a favorite's title and link, and nothing in the settings documents | Low (the crash it allowed is R3-01) | CONFIRMED | **WON'T FIX** for now, see P4 |
| R3-32 | Words such as "consent" or "/privacy" anywhere in an address mark a real show page as a cookie wall ("/films/le-consentement") | Low | CONFIRMED | **OPEN** |
| R3-33 | The title hint from shared text breaks on an apostrophe ("J'ai trouvé …"); filler words such as "Watch" are cut from real titles ("Watch What Happens Live") | Low | CONFIRMED | **OPEN**: only used when the page gives no title |
| R3-34 | A shared link loses its part after `#` (Plex's web links) | Low | CONFIRMED | **OPEN** |
| R3-35 | A favorite saved in the instant pairing finishes can be lost | Low | SUSPECTED (milliseconds) | **OPEN** |
| R3-36 | TV: after Back from a settings page, or after deleting a card, the remote isn't put back where it was | Low | part CONFIRMED, part SUSPECTED | **OPEN**: needs a TV to get right |
| R3-37 | TV: "App not found" and "No rows yet" show for a moment while loading; the app-choice dialog lists every app before Save | Low | CONFIRMED | **OPEN** |
| R3-38 | Phone: the list isn't lazy and reordering can't scroll; slow only with hundreds of favorites | Low | CONFIRMED | **OPEN**: a rebuild of the list, not a fix |
| R3-39 | The list file and Firebase start on the main thread; the hourly job always runs its full 20 seconds; holding left or right while moving a card writes at every step | Low | CONFIRMED | **OPEN** |
| R3-40 | "Done" on the TV's code pages, where the wording table says "Close" for a page that only shows something | Low | a reading of the table | **OPEN**: the owner's call |

## Proposals

- P1 and P2 were built right after this round (Settings › Delete all favorites; a question before
  a phone's own favorites go to a TV), see `docs/decisions.md`.
- **P1, delete the shared list from the app.** Disconnecting removes only the device; the list
  stays in Firebase for good, and the rules never let a household be deleted. A "Delete shared
  list" action would remove the favorites, the settings and the device's own record. It changes
  what users see, so it is the owner's decision.
- **P2, confirm before a scanned code joins.** "Share your N favorites with this TV?" stops a
  code made by someone else from collecting a phone's list.
- **P3, a lock file for the add-on's deploy tool.** The deploy runs `npx wrangler@4.160.0`: the
  tool is pinned, what it pulls in is not, and that job holds the Cloudflare token. A committed
  `package-lock.json` with `npm ci` closes it; it adds a development dependency to the repository.
  Also: the emulator workflow needs write access only for its last step, and the signing secrets
  could live in a GitHub environment limited to `main`.
- **P4, stricter rules: looked at again and not recommended now.** Earlier versions of the app
  stored more fields in a favorite (TMDB and TVmaze ids, last episode) and descriptions without a
  limit. Rules that allow only today's fields or sizes would refuse every later change to such a
  favorite, a reorder included, on phones and TVs that are already installed. Rules that only check
  the kind of each field are safe but add little, now that the app reads every field without
  trusting it (R3-01) and a member can delete the list anyway. Worth doing together with rules
  tests in the repository (TVF-15), not as a hand-made deploy without them.
- P3 (lock file for the deploy tool) was built right after this round, see `docs/decisions.md`.
- TVF-06 (App Check) and TVF-15 (rules tests and deploy) are unchanged. New to weigh with them:
  the add-on's one identity is a member of every household that uses Nuvio, so its stored sign-in
  is a key to all of those lists. A read-only key per household would be the real answer; it needs
  a rules change.

## Verified sound

- Rules: an outsider can't read, list, join or take over a household; a member record can't be
  rewritten; the household document never changes. Pairing ids and keys come from `SecureRandom`
  (about 143 and 190 bits) and are checked against a strict pattern when scanned.
- Add-on: GET only; every data route needs a well-formed `<id>~<key>`; the key is compared in
  constant time on every request; it never fetches an address a caller gives; errors say nothing;
  300 requests a minute per address.
- Android: `OpenFavoriteActivity` opens only http(s) and never parses an intent from text; the
  share target reads text only; no cleartext, no cookie jar, no WebView; backups hold appearance
  settings only; nothing sensitive is logged.
- Sync: pairing, switching and leaving are serialised and survive the screen closing; a cached
  empty list is not shown as the list; local writes are atomic; home screen rows are never synced
  from an unknown list.
- Texts: all 118 strings exist in six languages with the same placeholders; the shared wording
  table and the subtext rules hold.
- Secrets: none in 39 commits (gitleaks). Release signing passes secrets by environment, writes
  the keystore with mode 0600 and removes it; no workflow runs untrusted code with secrets.

## Tools

gitleaks: clean. zizmor: 31 notes before, the 16 about unpinned actions are fixed; the rest are
P3. Semgrep (rules from GitHub, the registry is blocked): 32 leads, all either the pinned actions,
the two exported activities (sound) or test scripts. OSV-Scanner: not run (no lock files, its
service is blocked here). The changes were reviewed twice by other reviewers; eight points in the
fixes themselves were corrected (among them a pattern that was still slow on one long tag).

## Not checked

- Nothing was run on a phone, a TV or an emulator in this round (the owner's choice). The screen
  changes (R3-09, R3-10 and the wrapping buttons) compile and follow the standard way, but were
  not seen.
- Production: the deployed rules, the Firebase key's restrictions (it should be limited to the
  sign-in and Firestore services), that only anonymous sign-in is on, that the old add-on at
  `tv-favorites-nuvio.wim-8af.workers.dev` and its Firebase user are gone, that Cloudflare keeps
  no request logs for the add-on (addresses hold the key), and that `main` and the `v*` tags are
  protected on GitHub.

## Gates

| Gate | Before | After |
| --- | --- | --- |
| Unit tests | 110 pass | 131 pass |
| Lint | 0 errors, 11 notices | 0 errors, 11 notices |
| Nuvio add-on tests | 18 pass | 19 pass |
| Script tests | 41 pass | 41 pass |

# Second round, 2026-12-21

Areas: security, bugs, gaps in functionality, architecture, performance, and sync, data corruption
and leaks between lists or between the phone's own list and a shared one.

**No leak was found.** With the rules from this repository in a local Firestore emulator, two
households could not read, list, change or take over each other's data; a wrong key doesn't join;
after leaving, a device is locked out. What was found are ways to lose data or get stuck when the
connection fails at the wrong moment.

| Id | Title | Severity | Status |
| --- | --- | --- | --- |
| TVF-04 | Connecting and disconnecting hung without a connection | Medium | **FIXED**, tested |
| TVF-05 | Moving a card past the edge of a row lost the remote | Medium | **FIXED**, checked on a TV emulator: 47 of 47 checks pass, among them a card moved from first to last with the remote still on it |
| TVF-06 | Anyone with the app's key can create households | Medium | **PROPOSAL**, see below |
| TVF-07 | Joining could overwrite the TV's settings | Low | **FIXED**, tested |
| TVF-09 | Nuvio add-on: mixed-up identity, identity thrown away on a busy server | Low | **FIXED**, tested |
| TVF-10 | Nuvio add-on: no rate limit | Low | **FIXED**, 300 a minute per IP address |
| TVF-11 | A device that lost its access never got back in | Low | **FIXED**, tested |
| TVF-12 | A new household for every failed try | Low | **FIXED**, tested |
| TVF-13 | A web page can make the TV open a web link | Low | **WON'T FIX**: Nuvio needs it, and it reads nothing |
| TVF-14 | Duplicates by sharing twice or tapping Save twice | Low | **FIXED**, tested |
| TVF-15 | Rules are deployed by hand and untested in this repository | Low | **PROPOSAL**: tests need a new dependency |
| TVF-16 | Untranslated Firebase errors | Low | **FIXED** |
| TV-1 | Long dialog ran past the safe edge of the TV | Low | **FIXED** |
| S-01 | Disconnecting while the list couldn't be read left an empty list on the phone | High | **FIXED**, tested |
| S-02 | After one reading error the list stopped updating until the app restarted | Medium | **FIXED**, tested |
| S-03 | A list that never loaded was shown as "No favorites yet" | Medium | **FIXED**, tested |
| S-04 | Editing on one device undid a move, or brought back a deleted favorite, from another | Medium | **FIXED**, not tested (Firestore itself) |
| S-05 | A damaged list file was replaced by an empty one | Medium | **FIXED**, tested |
| S-06 | Edits made while the phone connects got lost | Low | **FIXED**, tested |
| S-07 | A refused change was not reported, or as a lasting sync problem | Low | **FIXED** |
| S-08 | One deleted favorite made a whole reorder fail | Low | **FIXED**; the rules' answer was checked in the emulator, the app's code was not |
| S-09 | A page with an invalid character code couldn't be read | Low | **FIXED**, tested |
| S-10 | After switching TVs, Firestore's own copy of the old list stays in the app's private storage | Low | **OPEN**: never shown, not in backups |

## Not checked

- The deployed rules, the Firebase settings and the live add-on (production is out of scope).
- The phone screens were read in the code, not seen. Pairing between a real phone and TV wasn't run.
- Known holes in dependencies: OSV-Scanner can't read this project without lock files.
- Startup and scrolling speed were not measured.

## Gates

| Gate | Before | After |
| --- | --- | --- |
| Unit tests | 88 pass | 110 pass |
| Lint | 0 errors, 11 notices | 0 errors, 10 notices |
| Nuvio add-on tests | 15 pass | 18 pass |
| Script tests | 41 pass | 41 pass |
| Secrets in the git history (gitleaks) | none in 38 commits | |

The proposal for TVF-06 is unchanged (see "Proposals"): App Check needs an install from Google Play
and a switch in the Firebase console.

# First round, 2026-12-04

Full audit of TV Favorites, 2026-12-04. Areas: functional bugs, visual bugs, architecture, account and data security.

# Counts

| Severity | Found | Fixed | Open or proposal |
| --- | --- | --- | --- |
| Critical | 0 | 0 | 0 |
| High | 0 | 0 | 0 |
| Medium | 6 | 3 | 3 |
| Low | 10 | 1 | 9 |

# Findings

Details of each finding (what happens, how it is reached, evidence) are in `docs/audit/findings.md`.

| Id | Title | Severity | Evidence | Status | Note |
| --- | --- | --- | --- | --- | --- |
| TVF-01 | Joining a TV can fail for good after a half-done join (`set` on an existing member doc is refused) | Medium | CONFIRMED (mechanism), trigger SUSPECTED | **FIXED** | in the app, tests added |
| TVF-02 | App has no length limits, rules reject title > 500 / url > 2000; one bad favorite blocks a whole batch | Medium | CONFIRMED | **FIXED** | tests added |
| TVF-03 | Home screen refresh job deletes the approved rows when the list can't be read | Medium | CONFIRMED (code path) | **FIXED** | test added |
| TVF-04 | Join/leave/create await server acknowledgement: hang offline with no feedback | Medium | SUSPECTED | **OPEN** | Suspected: needs a device offline |
| TVF-05 | Moving a card out of the visible part of a row drops the remote's focus | Medium | SUSPECTED | **OPEN** | Suspected: needs a TV |
| TVF-06 | Anyone with the public API key can create unlimited households/documents (no App Check, no size checks on settings) | Medium | CONFIRMED (rules), impact SUSPECTED | **PROPOSAL** | see proposals |
| TVF-07 | Joining carries the phone's settings over the TV's when the TV's list isn't read within 15 s | Low | SUSPECTED | **OPEN** | Low: not fixed in this audit |
| TVF-08 | Malformed `%` in the path throws an unhandled URIError (before the key check) | Low | CONFIRMED (run in /tmp/tvaudit/t.mjs) | **FIXED** | tests added |
| TVF-09 | Identity race / token mismatch gives a false 403 for up to an hour; any refresh failure deletes the identity | Low | SUSPECTED | **OPEN** | Low: not fixed in this audit |
| TVF-10 | No rate limit: random well-formed addresses cost KV reads + Firebase calls each | Low | CONFIRMED (by reading) | **OPEN** | Low: not fixed in this audit |
| TVF-11 | No re-sign-in: if the anonymous Firebase user is lost, the list fails forever and re-pairing the same TV is a no-op | Low | SUSPECTED | **OPEN** | Low: not fixed in this audit |
| TVF-12 | `ensureHousehold` creates a new orphan household every 30 s while copying the local list keeps failing | Low | CONFIRMED (code path) | **OPEN** | Low: not fixed in this audit |
| TVF-13 | `tvfavorites://open` is exported and BROWSABLE: a web page can make the TV open any http(s) link | Low | CONFIRMED | **OPEN** | Low: not fixed in this audit |
| TVF-14 | Sharing the same link twice, or double-tapping Save, adds duplicates (only joining dedupes) | Low | CONFIRMED | **OPEN** | Low: not fixed in this audit |
| TVF-15 | Firestore rules are deployed by hand and have no tests; production can't be compared with the repo | Low | SUSPECTED | **OPEN** | Low: not fixed in this audit |
| TVF-16 | Pairing errors show the raw Firebase text, untranslated ("PERMISSION_DENIED: ...") | Low | CONFIRMED | **OPEN** | Low: not fixed in this audit |

# Proposals

TVF-01 and TVF-02 were approved and built on 2026-12-04 (`docs/decisions.md`).

- **TVF-06, anyone with the app's key can fill the database with empty households.** Proposed: turn on Firebase App Check and add size limits to the settings documents. Approved, but not built, because neither can be done from the code alone. App Check can only vouch for an app installed from Google Play, and this app is installed from the APK on GitHub; it also has to be switched on in the Firebase console. The size limits are a change to `firestore.rules`, which are deployed by hand and can't be tested in this repository, and on their own they would not stop someone from filling the database with households and favorites. What is needed first: publishing through Google Play (then App Check works), and tested rules that deploy automatically (TVF-15). Until then: a budget alert in the Firebase console.

# Visual pass

36 emulator screenshots on `main` (Android TV). Focus is visible on every screen, contrast passes. No Medium finding.

| id | what | severity | status |
| --- | --- | --- | --- |
| TV-1 | The app-override dialog runs the full height of the screen, past the 27 dp overscan margin. | Low | OPEN |

Not judged: the phone part (no screenshots), the connect-phone dialog, real thumbnails.

# Verified sound

- Firestore rules, every path: `/households/{hid}` get needs membership in that same `hid`; list denied; no collection-group, no other paths. Member create needs `uid == auth.uid` and the key equal to the household's `joinKey`; no update; delete only own doc. Favorites/settings/members read and write require membership of the same `hid` (no cross-household read or write, no IDOR on `fid`). A household can't be taken over: create on an existing id is an update (denied) and ids are 24 random chars (about 143 bits), keys 32 chars (`Pairing.kt`, SecureRandom).
- Worker join-key check: `HouseholdReader.read` compares the key in the address with the key stored in the Worker's member document on every request (constant-time `sameText`), joins with the address key if not yet a member (rules verify), and refuses before reading favorites (test "a wrong key gives no access once the add-on is a member"). Reads only; no writes except its own member doc and KV identity; error bodies carry no key or token; logs only `console.error(e)` of generic errors.
- #28 (household switch): `library` returns to `null` on every store change and `lastRead` is per store; local list is cleared only after `setHousehold`; a phone leaving another TV brings nothing along; `Joining.carryOver` is tested. Switching keeps `previous` until the new join succeeded. The holes found are TVF-01, 04, 07.
- Android: only `MainActivity`, `OpenFavoriteActivity` and the system receiver are exported; the job service needs BIND_JOB_SERVICE; no WebView, no FileProvider, no PendingIntent; cleartext http blocked by default; backup is an allow-list of the DataStore settings only (`BackupRulesTest`), join key and household stay out of backups; `Launcher.open` refuses non-web links from the shared list.
- Translations: all five languages have every key; no hard-coded user-visible text found.
- No secrets in the tree or recent history; the API key is injected from CI and is a public client key by design.
- Sync format parity: worker `sorted`/`groups` match `Ordering` (position, addedAt, id; user order first); `posterUrl` fallback is the same in both.
- Owner's decision (disconnecting leaves a copy on the phone) was not reported. The never-changing, unrevocable Nuvio address is documented in PRIVACY.md.

# Residual risks

The deployed Firestore rules could not be compared with the repository (they are deployed by hand and have no tests). Nothing was run on a TV.

# Gates, baseline and final

| Gate | Baseline | Final |
| --- | --- | --- |
| Nuvio add-on `node --test` | 14 pass | 15 pass |
| Script tests | 41 pass | 41 pass (untouched) |
| Android tests and lint | green on main (CI) | CI on this pull request |
