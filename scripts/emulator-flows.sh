#!/bin/bash
# The emulator tests (docs/testing.md, "Emulator tests"): installs the debug APK on a running
# emulator and walks through the app the way a person does, keeping a screenshot of every step and
# a video. Run from the repository root with one emulator attached:
#
#   bash scripts/emulator-flows.sh [path/to/app-debug.apk] [out-dir]
#
# Results land in out-dir (default emulator-out): results.tsv, README.md, shots/*.png and *.xml
# (the screen as uiautomator sees it), video/*.mp4 and logcat.txt. Exits 1 when a check failed or
# the app crashed.
#
# TV Favorites is an Android TV app, so it is driven the way a remote does it: D-pad keys, and a
# check of which item has the focus. The helpers at the top work for every app. The part under
# "App flows" is this app's own: add a flow for every fix a person can see.

set -u
APK=${1:-$(ls app/build/outputs/apk/debug/*.apk | head -1)}
OUT=${2:-emulator-out}
# The debug build's package: appId in app/build.gradle.kts plus ".debug".
PKG="$(sed -n 's/^val appId = "\(.*\)"$/\1/p' app/build.gradle.kts).debug"
UI="python3 scripts/emulator_ui.py"

mkdir -p "$OUT/shots" "$OUT/video"
: > "$OUT/results.tsv"
FLOW=start

log() { echo "[$(date +%H:%M:%S)] $*"; }

# result STATUS STEP DETAIL [SCREENSHOT]
result() {
  printf '%s\t%s\t%s\t%s\t%s\n' "$1" "$FLOW" "$2" "$3" "${4:-}" >> "$OUT/results.tsv"
  log "$1 [$FLOW] $2: $3"
}

dump() {
  adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
  adb pull /sdcard/ui.xml "$OUT/ui.xml" > /dev/null 2>&1
}

# shot NAME: the screen and what uiautomator sees, as shots/NAME.png and shots/NAME.xml.
shot() {
  adb exec-out screencap -p > "$OUT/shots/$1.png"
  dump
  cp "$OUT/ui.xml" "$OUT/shots/$1.xml"
}

# tap LABEL [--contains]: taps the item with this text or description; false when it isn't there.
tap() {
  dump
  local at
  at=$($UI find "$OUT/ui.xml" "$@") || return 1
  adb shell input tap $at
  sleep 1.5
}

# check_tap STEP LABEL [--contains]
check_tap() {
  local step=$1; shift
  if tap "$@"; then
    shot "$FLOW-$step"
    result OK "$step" "tapped $1" "$FLOW-$step.png"
  else
    shot "$FLOW-$step-missing"
    result FAIL "$step" "not on screen: $1" "$FLOW-$step-missing.png"
  fi
}

# check_text STEP TEXT [SECONDS]: the text is on screen, within SECONDS (default 5); says how long it took.
check_text() {
  local start=$SECONDS limit=${3:-5}
  while :; do
    dump
    if $UI find "$OUT/ui.xml" "$2" --contains > /dev/null; then
      shot "$FLOW-$1"
      result OK "$1" "shows $2 after $((SECONDS - start)) s" "$FLOW-$1.png"
      return
    fi
    [ $((SECONDS - start)) -ge "$limit" ] && break
    sleep 0.5
  done
  shot "$FLOW-$1"
  result FAIL "$1" "doesn't show $2 within $limit s" "$FLOW-$1.png"
}

# pref FILE KEY: a string the app keeps in files/datastore/FILE (a Preferences DataStore).
pref() {
  adb exec-out run-as "$PKG" cat "files/datastore/$1" > "$OUT/prefs.pb" 2> /dev/null
  $UI pref "$OUT/prefs.pb" "$2"
}

back() { adb shell input keyevent KEYCODE_BACK; sleep 1.2; }

# start_app: (re)starts the app from scratch, as tapping its icon after it was closed.
start_app() {
  adb shell am force-stop "$PKG"
  adb shell am start -W -n "$ACT" > /dev/null
  sleep 3
}

# rotate 0|1: portrait (0) or landscape (1).
rotate() {
  adb shell settings put system accelerometer_rotation 0
  adb shell settings put system user_rotation "$1"
  sleep 3
}

rec_start() {
  adb shell screenrecord --bit-rate 6000000 --time-limit 170 "/sdcard/$1.mp4" &
  REC_PID=$!
  sleep 1
}

rec_stop() {
  adb shell pkill -INT screenrecord
  wait "$REC_PID" 2> /dev/null
  sleep 2
  adb pull "/sdcard/$1.mp4" "$OUT/video/" > /dev/null 2>&1
}

# ------------------------------------------------------------------ the remote (Android TV)
# key KEYCODE...: presses keys on the remote, one after the other.
key() {
  local k
  for k in "$@"; do
    adb shell input keyevent "$k"
    sleep 0.8
  done
}

# focus_on LABEL [KEY] [MAX]: presses KEY (default: down) until the item showing LABEL has the
# focus, at most MAX times; false when it never gets it. Nothing has the focus right after a
# screen opens: the first press selects the first item.
focus_on() {
  local label=$1 pressed=${2:-KEYCODE_DPAD_DOWN} max=${3:-12} i=0
  while :; do
    dump
    $UI focused "$OUT/ui.xml" "$label" --contains && return 0
    [ "$i" -ge "$max" ] && return 1
    key "$pressed"
    i=$((i + 1))
  done
}

# check_open STEP LABEL [KEY]: moves to the item showing LABEL and presses OK on it.
check_open() {
  local step=$1 label=$2 pressed=${3:-KEYCODE_DPAD_DOWN}
  if focus_on "$label" "$pressed"; then
    key KEYCODE_DPAD_CENTER
    sleep 1
    shot "$FLOW-$step"
    result OK "$step" "selected $label" "$FLOW-$step.png"
  else
    shot "$FLOW-$step-missing"
    result FAIL "$step" "$label never got the focus" "$FLOW-$step-missing.png"
  fi
}

# check_focus STEP LABEL: the item showing LABEL has the focus, without pressing a key.
check_focus() {
  if focus_on "$2" KEYCODE_UNKNOWN 3; then
    shot "$FLOW-$1"
    result OK "$1" "the remote is on $2" "$FLOW-$1.png"
  else
    shot "$FLOW-$1"
    result FAIL "$1" "the remote is not on $2" "$FLOW-$1.png"
  fi
}

# check_file STEP FILE REGEX DESCRIPTION: the app's own file files/FILE contains REGEX.
check_file() {
  adb exec-out run-as "$PKG" cat "files/$2" > "$OUT/file.tmp" 2> /dev/null
  if grep -Eq "$3" "$OUT/file.tmp"; then
    result OK "$1" "$4"
  else
    result FAIL "$1" "not stored: $4"
  fi
}

# seed_favorites: three favorites in the app's own list file, as if added from a phone
# (the list is a plain JSON file until a phone is connected). The app is closed first.
seed_favorites() {
  adb shell am force-stop "$PKG"
  cat > "$OUT/favorites.json" << 'JSON'
{"favorites":[
{"id":"seed1","title":"Test Show One","url":"https://www.vrt.be/vrtmax/a-z/test-show-one/","serviceId":"vrtmax","position":0,"addedAt":1},
{"id":"seed2","title":"Test Show Two","url":"https://www.vtmgo.be/vtmgo/test-show-two","serviceId":"vtmgo","position":1,"addedAt":2},
{"id":"seed3","title":"Test Show Three","url":"https://www.vrt.be/vrtmax/a-z/test-show-three/","serviceId":"vrtmax","position":2,"addedAt":3}
]}
JSON
  store_favorites
}

# store_favorites: puts $OUT/favorites.json in the app as its list. The app must be closed.
store_favorites() {
  adb push "$OUT/favorites.json" /data/local/tmp/favorites.json > /dev/null
  adb shell chmod 644 /data/local/tmp/favorites.json
  adb shell run-as "$PKG" cp /data/local/tmp/favorites.json files/favorites.json
  adb shell rm /data/local/tmp/favorites.json
}

log "Installing $APK ($PKG)"
adb shell settings put global hide_error_dialogs 1
adb shell settings put global anr_show_background 0
adb shell settings put system screen_off_timeout 1800000
adb shell svc power stayon true
# A fixed clock in the status bar, so screenshots only differ where the app does.
adb shell settings put global sysui_demo_allowed 1
adb shell am broadcast -a com.android.systemui.demo -e command enter > /dev/null
adb shell am broadcast -a com.android.systemui.demo -e command clock -e hhmm 0930 > /dev/null
adb install -r -g "$APK" || { result FAIL install "adb install failed"; exit 1; }
ACT=$(adb shell cmd package resolve-activity --brief -c android.intent.category.LEANBACK_LAUNCHER "$PKG" | tail -1 | tr -d '\r')
adb logcat -c

# ================================================================== App flows
# This app's own checks. The build has no Firebase key (sync is off), so the TV shows its list
# only: no "Connect phone" button, and Settings says sync isn't available in this build. Nothing
# here needs an account or the network.

# ------------------------------------------------------------------ first start, nothing saved yet
FLOW=start
start_app
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS > /dev/null
check_text opens "No favorites yet" 30
check_text explains "share shows" 5
check_text settings-button "Settings" 5

# ------------------------------------------------------------------ Settings and its pages, with the remote
FLOW=settings
rec_start settings
check_open open "Settings"
check_text page "Streaming apps" 10
check_text no-sync "available in this build" 5
check_text rows-entry "Home screen rows" 5
# Streaming apps: every service with the TV app found for it (none on the emulator).
check_open services "Streaming apps"
check_text services-list "App not found on this TV" 10
check_open override "VRT MAX"
check_text override-dialog "Automatic" 10
back
check_text dialog-closed "App not found on this TV" 5
back
check_text back-to-settings "Home screen rows" 5
# Home screen rows: the rows only appear once the list has favorites.
check_open rows "Home screen rows"
check_text rows-page "Android asks once for each row" 10
back
back
check_text back-to-home "No favorites yet" 5
rec_stop settings

# ------------------------------------------------------------------ Dutch
# The app's own language setting (Settings > System > Languages > App languages).
FLOW=dutch
adb shell cmd locale set-app-locales "$PKG" --locales nl-NL
start_app
check_text opens "Nog geen favorieten" 20
check_text explains "deel daarna series" 5
check_open settings "Instellingen"
check_text page "Streamingapps" 10
adb shell cmd locale set-app-locales "$PKG" --locales ""

# ------------------------------------------------------------------ moving a card past the edge of the screen
# The card's options, then Move: the remote stays on the card when it moves out of the visible part of the row.
FLOW=move-card
adb shell am force-stop "$PKG"
python3 -c 'import json; print(json.dumps({"favorites": [{"id": f"card{i}", "title": f"Card {i}", "url": f"https://www.vrt.be/vrtmax/a-z/card-{i}/", "serviceId": "vrtmax", "position": i, "addedAt": i} for i in range(1, 9)]}))' > "$OUT/favorites.json"
store_favorites
start_app
check_text opens "Card 1" 20
if focus_on "Card" KEYCODE_DPAD_DOWN 4 && focus_on "Card 1" KEYCODE_DPAD_LEFT 8; then
  adb shell input keyevent --longpress KEYCODE_DPAD_CENTER
  sleep 1.5
fi
check_text options "Delete" 5
check_open edit "Edit"
check_text edit-dialog "Description" 5
# The first Back closes the keyboard, the next one the dialog.
for _ in 1 2 3; do
  back
  dump
  $UI find "$OUT/ui.xml" "Edit favorite" > /dev/null || break
done
focus_on "Card 1" KEYCODE_DPAD_LEFT 8
adb shell input keyevent --longpress KEYCODE_DPAD_CENTER
sleep 1.5
check_open pick-up "Move"
key KEYCODE_DPAD_RIGHT KEYCODE_DPAD_RIGHT KEYCODE_DPAD_RIGHT KEYCODE_DPAD_RIGHT KEYCODE_DPAD_RIGHT KEYCODE_DPAD_RIGHT
sleep 1
shot "$FLOW-far"
# The title field of the edit dialog also says Card 1.
if $UI focused "$OUT/ui.xml" "Card 1" && ! $UI find "$OUT/ui.xml" "Edit favorite" > /dev/null; then
  result OK far "the remote is still on Card 1 after six steps to the right" "$FLOW-far.png"
else
  result FAIL far "the remote lost Card 1 while moving it" "$FLOW-far.png"
fi
# One more step and OK: still the same card, now last, and put down.
key KEYCODE_DPAD_RIGHT KEYCODE_DPAD_CENTER
check_text put-down "Hold OK for options" 5
check_file stored favorites.json '"id":"card1"[^}]*"position":7' "Card 1 is the last of the eight favorites"

# ------------------------------------------------------------------ a list with favorites: rows and cards
FLOW=rows
seed_favorites
start_app
check_text first-card "Test Show One" 20
check_text service-row "VRT MAX" 5
# Down with the remote: from Settings to the "All" row, to the VRT MAX row, to the VTM GO row.
if focus_on "Test Show Two" KEYCODE_DPAD_DOWN 8; then
  shot "$FLOW-navigate"
  result OK navigate "the remote reaches Test Show Two" "$FLOW-navigate.png"
else
  shot "$FLOW-navigate-missing"
  result FAIL navigate "the remote never reached Test Show Two" "$FLOW-navigate-missing.png"
fi
check_text vtm-row "VTM GO" 5
# Each row says how many favorites it has, and the card with the focus says how to get its options.
check_text row-count "1 favorite" 5
check_text card-hint "Hold OK for options" 5

# ------------------------------------------------------------------ the remote stays where it was
# After another page or a deleted card, the remote is back on the same item or on its neighbor.
FLOW=focus-kept
start_app
check_text opens "Test Show One" 20
check_focus first-card "Test Show One"
check_open settings "Settings" KEYCODE_DPAD_UP
check_open services "Streaming apps"
check_text services-page "App not found on this TV" 10
back
check_focus back-in-settings "Streaming apps"
back
check_focus back-on-home "Settings"
# From Settings to the first card and one to the right; deleting it leaves the remote on the card that takes its place.
key KEYCODE_DPAD_DOWN
focus_on "Test Show One" KEYCODE_DPAD_LEFT 4
focus_on "Test Show Two" KEYCODE_DPAD_RIGHT 4
adb shell input keyevent --longpress KEYCODE_DPAD_CENTER
sleep 1.5
check_open delete "Delete"
check_open confirm "Delete" KEYCODE_DPAD_RIGHT
check_focus after-delete "Test Show Three"
seed_favorites

# ------------------------------------------------------------------ the order of the rows
FLOW=row-order
start_app
check_text opens "Test Show One" 20
# Settings sits above the rows of favorites, so move up to it.
check_open settings "Settings" KEYCODE_DPAD_UP
check_open row-order "Row order"
check_text page "Select a row, move it with" 10
check_text counts "2 favorites" 5
check_text count-one "1 favorite" 5
# OK picks the row up, down moves it below the next one, OK puts it down.
key KEYCODE_DPAD_CENTER
check_text picked-up "OK when done" 5
key KEYCODE_DPAD_DOWN
sleep 1.5
check_file stored favorites.json '"groupOrder":\["vtmgo","vrtmax"\]' "the new row order (VTM GO before VRT MAX) is saved"
key KEYCODE_DPAD_CENTER

# ------------------------------------------------------------------ largest text
# With the biggest font size the remote still reaches Settings and its pages.
FLOW=large-text
adb shell settings put system font_scale 2.0
start_app
check_text opens "Test Show One" 20
# Settings sits above the rows of favorites, so move up to it.
check_open settings "Settings" KEYCODE_DPAD_UP
check_text page "Streaming apps" 10
adb shell settings put system font_scale 1.0

# ================================================================== End of the app flows

# ------------------------------------------------------------------ crashes
FLOW=health
adb logcat -d > "$OUT/logcat.txt"
if grep -E "FATAL EXCEPTION|ANR in $PKG" "$OUT/logcat.txt" > "$OUT/crashes.txt"; then
  result FAIL crashes "the app crashed or froze: see crashes.txt"
else
  result OK crashes "no crash or freeze in logcat"
fi
if adb shell pidof "$PKG" > /dev/null; then
  result OK running "the app still runs"
else
  result FAIL running "the app is gone"
fi

$UI report "$OUT/results.tsv" > "$OUT/README.md"
rm -f "$OUT/ui.xml" "$OUT/prefs.pb" "$OUT/file.tmp" "$OUT/favorites.json"
if grep -q "^FAIL" "$OUT/results.tsv"; then
  log "Some checks failed"
  exit 1
fi
log "All checks passed"
