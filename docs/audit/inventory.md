# Inventory

## Screens
- Phone (`ui/phone/`): Home (list, paste link), Add (shared link), Edit, Settings (pair, disconnect, Nuvio address, appearance), Services, Group order. Navigation is a stack in `PhoneApp`, saved with the screen's state since 2026-12-23.
- TV (`ui/tv/`): Home (rows All + per service, long press actions: Open/Move/Edit/Delete), Pair (QR), Settings, Services, Rows (home screen rows), Row order, Nuvio (address QR).
- Activities: `MainActivity` (exported, MAIN/LEANBACK + SEND text/plain), `OpenFavoriteActivity` (exported, VIEW `tvfavorites://open`, BROWSABLE). `InitializeProgramsReceiver` exported (system action). `HomeChannelsJob` not exported, BIND_JOB_SERVICE.

## Firestore (`firebase/firestore.rules`), only `/households/{hid}/...` is matched, everything else is denied
| Path | get/read | create | update | delete |
|---|---|---|---|---|
| `households/{hid}` | member | any signed-in, keys only `joinKey`,`createdAt`, joinKey string >= 20 | never | never |
| list of `households` | never | | | |
| `members/{uid}` | member | own uid and `key == household.joinKey` | never | own uid |
| `favorites/{fid}` | member | member, title string <= 500, url string <= 2000 | same check | member |
| `settings/{doc}` | member | member, no validation | member | member |
Member = `exists(members/<auth.uid>)`. Anonymous auth only. No collection-group rules.

## Worker `nuvio-addon/src/worker.js` (GET only, CORS `*`)
| Path | Guard |
|---|---|
| `/` | none (static HTML) |
| `/<hid>~<key>/manifest.json`, `catalog/...`, `meta/...`, `stream/...` | address format `[A-Za-z0-9]{20,64}~[A-Za-z0-9]{20,64}`; then `HouseholdReader.read`: member doc key compared (`sameText`) with the address key on every request; join with key if not yet member |
- Storage: KV `IDENTITY` key `identity` = `{uid, refreshToken}` of the Worker's one anonymous Firebase user. In-isolate `reader` caches the ID token.
- Env: `FIREBASE_API_KEY` (secret), `FIREBASE_PROJECT_ID` (var), binding `IDENTITY`.
- Outbound: `identitytoolkit.googleapis.com`, `securetoken.googleapis.com`, `firestore.googleapis.com`.

## App storage
- DataStore `backed_up_settings` (theme, dynamic color, groupByService): the only backed-up file. `device_state` (household id + join key, channel ids): not backed up. `files/favorites.json` (local list), Firestore cache, OkHttp cache: not backed up. Firebase Auth anonymous user: not backed up.
## App outbound hosts
Firebase (Auth, Firestore), any page the user shares (OkHttp, redirects followed), picture hosts (Coil), the Nuvio Worker address is only displayed/copied. Permissions: INTERNET, ACCESS_NETWORK_STATE, READ/WRITE_EPG_DATA, RECEIVE_BOOT_COMPLETED (matches PRIVACY.md). `allowBackup=true` with allow-list rules.
## Env / secrets
CI: `FIREBASE_API_KEY`, keystore secrets (release), `CLOUDFLARE_*`. Worker: `FIREBASE_API_KEY`.
