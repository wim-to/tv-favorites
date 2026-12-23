# Audit scope (TV Favorites), 2026-12-04

## In scope
- Source in `app/` (Android TV + phone, Kotlin), `firebase/firestore.rules`, `nuvio-addon/` (Worker source, tests), `scripts/`, `.github/workflows/`, `docs/`, `PRIVACY.md`.
- Local runs: `cd nuvio-addon && node --test`, `python3 -m unittest discover -s scripts/tests`, a throwaway script in `/tmp/tvaudit` calling the Worker's `fetch`/`route` with a fake KV (no network).
- Rules were reviewed logically against every path (no emulator available).

## Out of scope (not contacted, not tested)
- Firebase / Firestore / Identity Toolkit project `tv-favorites` (project number 283263363436; Android app ids `1:283263363436:android:2e6198b5a4933b6e266b49` release, `...:f102f059eaf45295266b49` debug) and its deployed rules (could not be compared with the repo copy).
- Production Worker `https://tv-favorites-nuvio.wim-8af.workers.dev` (moved to `https://tvfavorites.wim.to` on 2026-12-06) (Cloudflare account, KV namespace `IDENTITY`).
- `identitytoolkit.googleapis.com`, `securetoken.googleapis.com`, `firestore.googleapis.com` (called by the Worker), Cloudflare API, GitHub Actions secrets `FIREBASE_API_KEY`, `CLOUDFLARE_API_TOKEN`, `CLOUDFLARE_ACCOUNT_ID`, signing keystore secrets (release.yml).
- Third-party pages the app reads when a link is shared (any streaming site), picture hosts, Nuvio / Stremio clients, Play Store / Play Services code scanner.
- Gradle builds, emulator and screenshot runs (CI is the baseline).

## Third round, 2026-12-23
Same scope. Run locally this time: `./gradlew testDebugUnitTest lintDebug`, the add-on and script tests, gitleaks over the whole history, zizmor on the workflows, Semgrep with its rules from GitHub (the registry is blocked here). Not run: OSV-Scanner (no lock files, its service is blocked), an emulator or a device (the owner's choice), anything against production.
