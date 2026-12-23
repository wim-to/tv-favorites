# Baseline
- CI on `main` green (checked by the lead).
- `cd nuvio-addon && node --test` (Node v22.23.5): 14 tests, 14 pass, 0 fail. No `npm ci` needed (no dependencies, no lockfile, so no `npm audit` possible).
- `python3 -m unittest discover -s scripts/tests`: 41 tests OK.
- Gradle (unit tests, lint) not run (per brief).
- String key diff: `values/strings.xml` vs nl, de, fr, es, it: identical key sets except `footer`, which is `translatable="false"`. No hard-coded user text found in `ui/` (Toasts and snackbars use resources).
- Secrets: `git log -S'AIza'` and a grep over the last 50 commits found no API key, keystore or password values (only the workflow's `storePassword=$ENV` lines).

# Baseline, third round (2026-12-23, `main` at da7ba69)
- `./gradlew testDebugUnitTest lintDebug`: 110 tests pass; lint 0 errors, 11 notices (9 "newer version available", 1 Gradle plugin version, 1 vector size).
- `cd nuvio-addon && node --test`: 18 pass. `python3 -m unittest discover -s scripts/tests`: 41 pass.
- gitleaks over 39 commits: nothing. zizmor: 31 notes, 16 of them actions not pinned to a commit.
