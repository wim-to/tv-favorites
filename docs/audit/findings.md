# Findings, TV Favorites (2026-12-04)

This is the first round as it was found. What was fixed since, and the findings of 2026-12-21 and 2026-12-23, are in `report.md`.

No Critical or High findings. No path was found where one household can read or write another's list.

| id | area | title | sev | status | where |
|---|---|---|---|---|---|
| TVF-01 | Functional | Joining a TV can fail for good after a half-done join (`set` on an existing member doc is refused) | Medium | CONFIRMED (mechanism), trigger SUSPECTED | LibraryRepository.kt:192-210, CloudLibraryStore.kt:121-130, firestore.rules:27, SettingsScreen.kt:75-91 |
| TVF-02 | Functional | App has no length limits, rules reject title > 500 / url > 2000; one bad favorite blocks a whole batch | Medium | CONFIRMED | firestore.rules:35-37, CloudLibraryStore.kt:87-93, EditScreen.kt, TvDialogs.kt:130 |
| TVF-03 | Functional | Home screen refresh job deletes the approved rows when the list can't be read | Medium | CONFIRMED (code path) | HomeChannelsJob.kt:19-27 vs TvApp.kt:49, LibraryRepository.kt:84-87 |
| TVF-04 | Functional | Join/leave/create await server acknowledgement: hang offline with no feedback | Medium | SUSPECTED | LibraryRepository.kt:174-225, CloudLibraryStore.kt:113-139 |
| TVF-05 | TV focus | Moving a card out of the visible part of a row drops the remote's focus | Medium | SUSPECTED | TvHomeScreen.kt:205-209 |
| TVF-06 | Security | Anyone with the public API key can create unlimited households/documents (no App Check, no size checks on settings) | Medium | CONFIRMED (rules), impact SUSPECTED | firestore.rules:18-23,44-46 |
| TVF-07 | Functional | Joining carries the phone's settings over the TV's when the TV's list isn't read within 15 s | Low | SUSPECTED | LibraryRepository.kt:199-205 |
| TVF-08 | Worker | Malformed `%` in the path throws an unhandled URIError (before the key check) | Low | CONFIRMED (run in /tmp/tvaudit/t.mjs) | worker.js:61,64; addon.js:157 |
| TVF-09 | Worker | Identity race / token mismatch gives a false 403 for up to an hour; any refresh failure deletes the identity | Low | SUSPECTED | firebase.js:102-137 |
| TVF-10 | Worker | No rate limit: random well-formed addresses cost KV reads + Firebase calls each | Low | CONFIRMED (by reading) | firebase.js:44-60 |
| TVF-11 | Functional | No re-sign-in: if the anonymous Firebase user is lost, the list fails forever and re-pairing the same TV is a no-op | Low | SUSPECTED | CloudLibraryStore.kt:134-136, LibraryRepository.kt:196 |
| TVF-12 | Functional | `ensureHousehold` creates a new orphan household every 30 s while copying the local list keeps failing | Low | CONFIRMED (code path) | TvApp.kt:41, LibraryRepository.kt:174-183 |
| TVF-13 | Security | `tvfavorites://open` is exported and BROWSABLE: a web page can make the TV open any http(s) link | Low | CONFIRMED | AndroidManifest.xml (OpenFavoriteActivity), OpenFavoriteActivity.kt:21-37 |
| TVF-14 | Functional | Sharing the same link twice, or double-tapping Save, adds duplicates (only joining dedupes) | Low | CONFIRMED | LibraryRepository.kt:127-140, EditScreen.kt (Save button) |
| TVF-15 | Architecture | Firestore rules are deployed by hand and have no tests; production can't be compared with the repo | Low | SUSPECTED | .github/workflows (no deploy), docs/testing.md |
| TVF-16 | Functional | Pairing errors show the raw Firebase text, untranslated ("PERMISSION_DENIED: ...") | Low | CONFIRMED | SettingsScreen.kt:85-90, strings `pair_failed` |

## TVF-01 Joining can become impossible after a half-done join
`CloudLibraryStore.join` writes `members/<uid>` with `set()`. The rules allow only `create` there (`update: false`), so a second `set()` on the same document is refused. `LibraryRepository.join` writes the member document first and only then reads the TV's list, adds the phone's favorites and calls `settings.setHousehold`. If anything stops in between (the user leaves Settings: the scan runs in `rememberCoroutineScope`, so it is cancelled; the app is killed; a carry-over write is rejected, see TVF-02), the phone is a member without knowing it. Scanning the same QR again then fails with PERMISSION_DENIED for good. The app has no way out (leave needs a stored household); only clearing app data (new anonymous user) helps.
Fix: make joining idempotent (read `members/<uid>` first, or catch PERMISSION_DENIED and check membership), run the join in the app scope (not the screen's scope), and set the household before the carry-over writes.

## TVF-02 Limits in the rules, none in the app
Rules reject favorites with title > 500 or url > 2000 characters. Add/Edit forms, the TV edit dialog and pasted links have no limit. Effects: the write fails silently apart from a "sync problem" snackbar (phone) or nothing (TV); the item shows for a moment from Firestore's local cache and then disappears. `add()` uses 400-item batches, so one bad favorite makes the whole carry-over in `join` / `ensureHousehold` fail (which also triggers TVF-01 and TVF-12).
Fix: trim title (500) and url (2000) in `Draft`/edit forms and in `Joining.carryOver`; skip invalid items.

## TVF-03 The hourly job removes home screen rows when the list errors
`HomeChannelsJob` syncs whatever `library.library` last emitted. On a read error the repository emits `lastRead ?: Library()` (LibraryRepository.kt:84-87), which is an empty list in a fresh process. `TvApp` and `InitializeProgramsReceiver` check `library.problem` before syncing (the code comment says why: it would remove rows the user approved); the job does not. `HomeChannels.write` deletes every channel not in the plan, and per-service rows each need the user's approval again.
Fix: skip the sync in the job when `app.library.problem.value != null`.

## TVF-04 Waiting for the server while offline
`join`, `leave`, `ensureHousehold` await Firestore write tasks. A Firestore write task completes when the server acknowledges it, not when it is queued locally (could not check the installed library: no Gradle cache here). Offline: scanning a QR leaves `busy = true` forever (the card is disabled until the app restarts); "Disconnect" does nothing and shows nothing (`leave()` awaits the member delete before `setHousehold(null)`; its own docs say writes are not awaited by the screens). `join`'s switch case (`previous != null`) also awaits leaving the old household after the switch.
Fix: time-box these writes (`withTimeoutOrNull`) and show a message; clear local state first, delete the member doc best-effort.

## TVF-05 Move mode and focus
In move mode the focus is re-requested on the moved card (`runCatching { requester(..).requestFocus() }`). Cards are in a `LazyRow`; a card moved one step past the last visible one is not composed, its `FocusRequester` is not attached, the exception is swallowed and the focus is lost. The remote then no longer reaches the card; only Back (BackHandler) ends the mode. Nothing scrolls the row (no `bringIntoView`/`scrollToItem`). Not run on a device.
Fix: scroll the row to the new index (`LazyListState.animateScrollToItem`) before requesting focus.

## TVF-06 Resource abuse of the open Firestore
The API key is in every APK and anonymous sign-up is open. Any holder can create unlimited `households/<any id>` documents (only `joinKey` size >= 20 is checked), then unlimited favorites (description and imageUrl unchecked) and `settings/<any doc>` documents of any size (limit 1 MiB each). It cannot touch other households, but it can exhaust the free quota and so stop the app for everyone. Fix: Firebase App Check (Play Integrity), field size limits, cap `settings` doc names (`services`, `groups`), budget alert.

## TVF-07 Offline-ish join overwrites the TV's settings
If `target.library.first()` doesn't answer within 15 s, `theirs` is empty. `Joining.carryOver` then thinks the TV has no service settings and no group order and writes the phone's over them, and skips duplicate detection. Fix: abort the carry-over when the TV's list could not be read.

## TVF-08 Worker: unhandled URIError
`GET /<valid address>/meta/favorites/%zz.json` makes `decodeURIComponent` throw in `route()` (called outside the try block, before any key check) and again in `addon.js find()` (decoded twice). The request ends as a Worker exception (error 1101) instead of 404. Reproduced with `worker.fetch` and a fake KV. Fix: wrap in try/catch, answer 404; decode once.

## TVF-09 Worker identity handling
The identity lives in KV (eventually consistent) while each isolate caches an ID token. If two isolates create an identity at once, or KV returns an older value, `idToken()` can be for user A while `identity().uid` is user B; the member read/join for B then fails with 403 and the user sees "no longer gives access" until the cached token expires (about an hour). Also any non-OK answer of the token refresh (429/5xx included) deletes the stored identity, so the Worker silently becomes a new user (it re-joins with the key, so only churn). Fix: keep uid with the token, and delete the identity only on 400/401.

## TVF-10 Worker has no rate limit
Each request with a well-formed random address does 1-3 KV reads, a Firestore GET and a join POST (both refused). A script can burn the free Workers/KV quota and take the add-on down for real users. Fix: Cloudflare rate-limiting rule on the route, or check the key shape cheaply first (already) and cache negative answers briefly.

## TVF-11 Lost anonymous user
Sign-in happens only in `create`/`join`/`leave`. If `FirebaseAuth.currentUser` becomes null (user deleted in the console, auth data cleared without app data), every listener fails with PERMISSION_DENIED, the list looks empty, and scanning the same TV's code returns early because `previous == household`. The TV has no disconnect. Fix: sign in on start, and re-join when the member doc is missing.

## TVF-12 Orphan households
`TvApp` retries `ensureHousehold()` every 30 s; each try makes a new random household (`create` succeeds) and then `copyLocalInto` can throw (TVF-02) before `setHousehold`. Each loop leaves one orphan household and one member doc. Normally the TV's local list is empty, so this needs a rejected local item.

## TVF-13 Exported open link
`OpenFavoriteActivity` is exported with BROWSABLE for Nuvio. A web page or app can open `tvfavorites://open?url=https://...&service=...` and the TV opens that link in the service's app or any browser (`Launcher.open` checks only the http/https scheme). It cannot read data. The `service` value is shown unchecked in a toast. Accepted for Nuvio; noted so the owner knows.

## TVF-14 Duplicates
`LibraryRepository.add` gives every save a new random id and never looks at existing links; two shares of one show or two quick taps on Save add two favorites. Joining does dedupe (`Ordering.withoutDuplicates`), so the apps are inconsistent.

## TVF-15 Rules not deployed or tested by CI
`firebase/firestore.rules` is deployed by hand (docs only say "Firebase CLI"); no workflow deploys it and nothing tests it (no emulator rules tests). The security of the whole sync rests on this file matching production. Could not check production.

## TVF-16 Raw error text
`pair_failed` appends `exception.message`, so a wrong or expired QR shows "Couldn't connect: PERMISSION_DENIED: Missing or insufficient permissions." in English in every language. Fix: map to a translated "This code is no longer valid".

## Verified sound
- Firestore rules, every path: `/households/{hid}` get needs membership in that same `hid`; list denied; no collection-group, no other paths. Member create needs `uid == auth.uid` and the key equal to the household's `joinKey`; no update; delete only own doc. Favorites/settings/members read and write require membership of the same `hid` (no cross-household read or write, no IDOR on `fid`). A household can't be taken over: create on an existing id is an update (denied) and ids are 24 random chars (about 143 bits), keys 32 chars (`Pairing.kt`, SecureRandom).
- Worker join-key check: `HouseholdReader.read` compares the key in the address with the key stored in the Worker's member document on every request (constant-time `sameText`), joins with the address key if not yet a member (rules verify), and refuses before reading favorites (test "a wrong key gives no access once the add-on is a member"). Reads only; no writes except its own member doc and KV identity; error bodies carry no key or token; logs only `console.error(e)` of generic errors.
- #28 (household switch): `library` returns to `null` on every store change and `lastRead` is per store; local list is cleared only after `setHousehold`; a phone leaving another TV brings nothing along; `Joining.carryOver` is tested. Switching keeps `previous` until the new join succeeded. The holes found are TVF-01, 04, 07.
- Android: only `MainActivity`, `OpenFavoriteActivity` and the system receiver are exported; the job service needs BIND_JOB_SERVICE; no WebView, no FileProvider, no PendingIntent; cleartext http blocked by default; backup is an allow-list of the DataStore settings only (`BackupRulesTest`), join key and household stay out of backups; `Launcher.open` refuses non-web links from the shared list.
- Translations: all five languages have every key; no hard-coded user-visible text found.
- No secrets in the tree or recent history; the API key is injected from CI and is a public client key by design.
- Sync format parity: worker `sorted`/`groups` match `Ordering` (position, addedAt, id; user order first); `posterUrl` fallback is the same in both.
- Owner's decision (disconnecting leaves a copy on the phone) was not reported. The never-changing, unrevocable Nuvio address is documented in PRIVACY.md.

## Could not check
Deployed Firestore rules and project settings (App Check, auth auto-cleanup, quotas), the Firestore Android SDK's offline write behaviour (no Gradle cache), the TV focus behaviour on a device or emulator, the production Worker, Nuvio's handling of `externalUrl`.
