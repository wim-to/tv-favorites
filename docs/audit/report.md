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
