# Baseline
- CI on `main` green (checked by the lead).
- `cd nuvio-addon && node --test` (Node v22.23.5): 14 tests, 14 pass, 0 fail. No `npm ci` needed (no dependencies, no lockfile, so no `npm audit` possible).
- `python3 -m unittest discover -s scripts/tests`: 41 tests OK.
- Gradle (unit tests, lint) not run (per brief).
- String key diff: `values/strings.xml` vs nl, de, fr, es, it: identical key sets except `footer`, which is `translatable="false"`. No hard-coded user text found in `ui/` (Toasts and snackbars use resources).
- Secrets: `git log -S'AIza'` and a grep over the last 50 commits found no API key, keystore or password values (only the workflow's `storePassword=$ENV` lines).
