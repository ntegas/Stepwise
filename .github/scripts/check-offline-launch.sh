#!/usr/bin/env bash
set -euo pipefail

label_point() {
  python3 - "$1" "$2" "${3:-any}" <<'PY'
import re
import sys
from xml.etree import ElementTree

root = ElementTree.parse(sys.argv[1])
nodes = root.iter("node")
if sys.argv[3] == "choice":
    # A single-option control (e.g. one status chip in a row of several) is never the only
    # clickable thing whose sole descendant text equals the target - a whole row that also
    # happens to show just that text (e.g. a not-yet-labelled sibling row) can match too.
    # The chip itself is always the smallest such control, so break ties by area rather than
    # by document order.
    candidates = [
        control for control in root.iter("node")
        if control.get("package") == "com.stepwise.app.local"
        and control.get("clickable") == "true"
        and [n.get("text") for n in control.iter("node") if n.get("text")] == [sys.argv[2]]
    ]
    if not candidates:
        sys.exit(1)

    def area(control):
        left, top, right, bottom = map(int, re.findall(r"\d+", control.get("bounds", "")))
        return max(0, right - left) * max(0, bottom - top)

    best = min(candidates, key=area)
    left, top, right, bottom = map(int, re.findall(r"\d+", best.get("bounds", "")))
    if right > left and bottom > top:
        print((left + right) // 2, (top + bottom) // 2)
        sys.exit(0)
    sys.exit(1)
if sys.argv[3] in ("agenda", "agenda-control"):
    # A partially scrolled title can report bounds under the fixed week controls.
    # Tap only the visible intersection of its clickable row and the agenda.
    # When all rows fit, Android exposes no scrollable node. Use the app window in that case.
    app_nodes = [n for n in root.iter("node") if n.get("package") == "com.stepwise.app.local"]
    viewports = [n for n in app_nodes if n.get("scrollable") == "true"]
    for agenda in viewports or app_nodes[:1]:
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", agenda.get("bounds", "")))
        for row in agenda.iter("node"):
            if row.get("clickable") != "true":
                continue
            matches = (
                sys.argv[2] in (row.get("text"), row.get("content-desc"))
                and row.get("enabled") == "true"
                if sys.argv[3] == "agenda-control"
                else any(n.get("text") == sys.argv[2] for n in row.iter("node"))
            )
            if not matches:
                continue
            left, top, right, bottom = map(int, re.findall(r"\d+", row.get("bounds", "")))
            left, top = max(x1, left), max(y1, top)
            right, bottom = min(x2, right), min(y2, bottom)
            if right > left and bottom > top:
                print((left + right) // 2, (top + bottom) // 2)
                sys.exit(0)
    sys.exit(1)
if sys.argv[3] == "last":
    # A routine still shows its own past, never-marked occurrence alongside the one being acted
    # on (Plan keeps any day with scheduled children, not only today's) - both carry the exact
    # same title. The one being acted on is always the latest in document order, since Plan lists
    # days chronologically.
    match = None
    for node in nodes:
        if node.get("package") != "com.stepwise.app.local":
            continue
        if sys.argv[2] not in (node.get("text"), node.get("content-desc")):
            continue
        left, top, right, bottom = map(int, re.findall(r"\d+", node.get("bounds", "")))
        if right > left and bottom > top:
            match = (left, top, right, bottom)
    if match is None:
        sys.exit(1)
    left, top, right, bottom = match
    print((left + right) // 2, (top + bottom) // 2)
    sys.exit(0)
if sys.argv[3] == "marked":
    # A routine's own recurrence can also project a later, still-untouched occurrence into the
    # same visible Plan week as the one just marked - "last" alone can no longer tell the two
    # apart, since both carry the exact same title and the later one is now the untouched one.
    # Only the day actually marked carries an explicit Done/Partial outcome pill alongside its
    # title row; an untouched day's pill (or one with no children at all) reads "Not done".
    parents = {child: parent for parent in root.iter() for child in parent}
    match = None
    for node in nodes:
        if node.get("package") != "com.stepwise.app.local":
            continue
        if sys.argv[2] not in (node.get("text"), node.get("content-desc")):
            continue
        container = parents.get(parents.get(node))
        if container is None or not any(c.get("text") in ("Done", "Partial") for c in container):
            continue
        left, top, right, bottom = map(int, re.findall(r"\d+", node.get("bounds", "")))
        if right > left and bottom > top:
            match = (left, top, right, bottom)
    if match is None:
        sys.exit(1)
    left, top, right, bottom = match
    print((left + right) // 2, (top + bottom) // 2)
    sys.exit(0)
if sys.argv[3] == "prefix":
    # A Plan calendar day's own accessible name is its date, with a routine-summary sentence
    # appended whenever any routine is scheduled that day (calendarDayDescription, PlanRoutineMark.kt)
    # - a day picker lookup by date alone must therefore match the start of that name, not all of it,
    # since the script has no way to predict which fixture routines land on an arbitrary target date.
    for node in nodes:
        if node.get("package") != "com.stepwise.app.local":
            continue
        if not (node.get("text") or "").startswith(sys.argv[2]) and not (node.get("content-desc") or "").startswith(sys.argv[2]):
            continue
        left, top, right, bottom = map(int, re.findall(r"\d+", node.get("bounds", "")))
        if right > left and bottom > top:
            print((left + right) // 2, (top + bottom) // 2)
            sys.exit(0)
    sys.exit(1)
for node in nodes:
    if node.get("package") != "com.stepwise.app.local":
        continue
    if sys.argv[2] not in (node.get("text"), node.get("content-desc")):
        continue
    left, top, right, bottom = map(int, re.findall(r"\d+", node.get("bounds", "")))
    if right > left and bottom > top:
        print((left + right) // 2, (top + bottom) // 2)
        break
else:
    sys.exit(1)
PY
}

# Exercise the exact row lookup before paying the emulator start-up cost.
check_agenda_lookup() {
  local fixture="$RUNNER_TEMP/plan-lookup.xml"
  cat > "$fixture" <<'XML'
<hierarchy><node package="com.stepwise.app.local" bounds="[0,0][1080,1920]">
  <node clickable="true" bounds="[48,1500][960,1572]"><node text="Collect paint"/></node>
</node></hierarchy>
XML
  [[ "$(label_point "$fixture" 'Collect paint' agenda)" == '504 1536' ]]
  cat > "$fixture" <<'XML'
<hierarchy><node package="com.stepwise.app.local" scrollable="true" bounds="[24,324][576,764]">
  <node clickable="true" bounds="[48,290][400,350]"><node text="Buy milk"/></node>
</node></hierarchy>
XML
  [[ "$(label_point "$fixture" 'Buy milk' agenda)" == '224 337' ]]
  cat > "$fixture" <<'XML'
<hierarchy><node package="com.stepwise.app.local" bounds="[0,0][320,640]">
  <node package="com.stepwise.app.local" scrollable="true" bounds="[0,330][320,500]">
    <node clickable="true" enabled="true" content-desc="Mark done" bounds="[24,480][72,528]"/>
  </node>
</node></hierarchy>
XML
  [[ "$(label_point "$fixture" 'Mark done' agenda-control)" == '48 490' ]]
  cat > "$fixture" <<'XML'
<hierarchy><node package="com.stepwise.app.local" bounds="[0,0][600,980]">
  <node clickable="true" bounds="[48,100][376,172]">
    <node package="com.stepwise.app.local" text="Offline routine &#9662;" bounds="[48,118][226,152]"/>
  </node>
  <node clickable="true" bounds="[48,600][376,672]">
    <node package="com.stepwise.app.local" text="Offline routine &#9662;" bounds="[48,618][226,652]"/>
  </node>
</node></hierarchy>
XML
  # Plan can list the same routine title twice (its own unmarked past occurrence plus the one
  # being acted on). "any" must still find the first match - everything else in this script
  # relies on that - and "last" must pick the later one in document order.
  [[ "$(label_point "$fixture" 'Offline routine ▾')" == '137 135' ]]
  [[ "$(label_point "$fixture" 'Offline routine ▾' last)" == '137 635' ]]
  cat > "$fixture" <<'XML'
<hierarchy><node package="com.stepwise.app.local" bounds="[0,0][600,980]">
  <node bounds="[24,100][576,300]">
    <node clickable="true" bounds="[48,110][376,182]">
      <node package="com.stepwise.app.local" text="Offline routine &#9662;" bounds="[48,128][226,162]"/>
    </node>
    <node package="com.stepwise.app.local" text="Not done" bounds="[378,120][456,143]"/>
  </node>
  <node bounds="[24,400][576,600]">
    <node clickable="true" bounds="[48,410][376,482]">
      <node package="com.stepwise.app.local" text="Offline routine &#9662;" bounds="[48,428][226,462]"/>
    </node>
    <node package="com.stepwise.app.local" text="Partial" bounds="[378,420][456,443]"/>
  </node>
  <node bounds="[24,700][576,900]">
    <node clickable="true" bounds="[48,710][376,782]">
      <node package="com.stepwise.app.local" text="Offline routine &#9662;" bounds="[48,728][226,762]"/>
    </node>
    <node package="com.stepwise.app.local" text="Not done" bounds="[378,720][456,743]"/>
  </node>
</node></hierarchy>
XML
  # A routine's recurrence can also project a later, still-untouched occurrence into the same
  # visible week as a past unmarked one and the one just marked (three occurrences, same title).
  # "last" would now pick the untouched future one; "marked" must pick the one with an explicit
  # Done/Partial pill instead, wherever it sits in document order.
  [[ "$(label_point "$fixture" 'Offline routine ▾' last)" == '137 745' ]]
  [[ "$(label_point "$fixture" 'Offline routine ▾' marked)" == '137 445' ]]
  cat > "$fixture" <<'XML'
<hierarchy><node package="com.stepwise.app.local" bounds="[0,0][600,980]">
  <node package="com.stepwise.app.local" clickable="true" bounds="[24,100][296,172]" content-desc="Tuesday, January 12, 2027. 1 routine missed"/>
</node></hierarchy>
XML
  # A Plan calendar day's accessible name gets a routine-summary sentence appended whenever any
  # routine is scheduled that day (calendarDayDescription) - "prefix" must still find the day by
  # its date alone, matching only the start of that longer name.
  [[ "$(label_point "$fixture" 'Tuesday, January 12, 2027' prefix)" == '160 136' ]]
}

check_agenda_lookup

apk=$1
baseline_apk=${2:-}
tools="$ANDROID_HOME/cmdline-tools/latest/bin"
image='system-images;android-35;google_apis;x86_64'
export PATH="$ANDROID_HOME/platform-tools:$PATH"
export ANDROID_AVD_HOME="$RUNNER_TEMP/stepwise-avds"
mkdir -p "$ANDROID_AVD_HOME"

"$tools/sdkmanager" "emulator" "$image"
printf 'no\n' | "$tools/avdmanager" create avd --name stepwise-smoke --package "$image" \
  --path "$ANDROID_AVD_HOME/stepwise-smoke.avd"
"$ANDROID_HOME/emulator/emulator" -list-avds | grep -Fx stepwise-smoke
sudo chown "$(id -u)" /dev/kvm
"$ANDROID_HOME/emulator/emulator" -avd stepwise-smoke -no-window -no-audio -no-snapshot -no-boot-anim \
  -gpu swiftshader > "$RUNNER_TEMP/stepwise-emulator.log" 2>&1 &
emulator_pid=$!
trap 'kill "$emulator_pid" 2>/dev/null || true' EXIT

if ! timeout 180 bash -c '
  adb wait-for-device
  until [[ "$(adb shell getprop sys.boot_completed | tr -d "\r")" == 1 ]]; do sleep 2; done
'; then
  tail -80 "$RUNNER_TEMP/stepwise-emulator.log"
  exit 1
fi

adb shell wm dismiss-keyguard
adb shell cmd connectivity airplane-mode enable
adb shell svc wifi disable
test "$(adb shell settings get global airplane_mode_on | tr -d '\r')" = 1
# A global Settings key, not a per-app one: it survives every `pm clear` below, so the owner's
# own Local Defaults seeding (which only this disposable AVD ever sets this to skip) never
# refills Today behind this script's back and breaks its many empty-agenda assertions.
adb shell settings put global stepwise_ci_skip_local_seed 1
adb install "${baseline_apk:-$apk}"

package=com.stepwise.app.local
window="$RUNNER_TEMP/stepwise-window.xml"

launch_app() {
  adb shell am force-stop "$package"
  adb shell am start -W -n "$package/com.stepwise.app.MainActivity"
}

wait_for_label() {
  local label=$1 scroll=${2:-false} point previous=''
  # Only source lines and elapsed seconds are persisted. Labels may contain user data.
  printf '%ss lines %s\n' "$SECONDS" "${BASH_LINENO[*]}" >> "$RUNNER_TEMP/stepwise-checkpoints.txt"
  for attempt in {1..10}; do
    if ! adb shell rm -f /sdcard/stepwise-window.xml ||
       ! adb shell uiautomator dump /sdcard/stepwise-window.xml > /dev/null ||
       ! adb pull /sdcard/stepwise-window.xml "$window" > /dev/null; then
      # Never accept a coordinate observed before a transport interruption.
      previous=''
      echo "Snapshot unavailable on attempt $attempt at ${SECONDS}s" >&2
      if ! timeout 15 adb wait-for-device >&2; then
        echo 'Android transport did not recover' >&2
        tail -40 "$RUNNER_TEMP/stepwise-emulator.log" >&2
        return 1
      fi
      sleep 1
      continue
    fi
    if point=$(label_point "$window" "$label" "${3:-any}"); then
      # A visible label can still be moving while a sheet or navigation transition settles.
      if [[ "$point" == "$previous" ]]; then
        printf '%s\n' "$point"
        return
      fi
      previous=$point
    else
      previous=''
      case "$scroll" in
        true) scroll_visible_content ;;
        up) scroll_visible_content up ;;
      esac
      # A settle delay between identical failed snapshots - cheap, and harmless even where it
      # isn't the actual cause (see the correction below for this wait specifically).
      sleep 1
    fi
  done
  echo "Timed out waiting for: $label" >&2
  capture_screen Android-failure || true
  cat "$window" >&2 || true
  # Crash buffer alone doesn't show a silently caught exception (e.g. a repository Flow's own
  # .catch) - the main buffer can, without this needing a second blind guess at the next recurrence.
  timeout 10 adb logcat -d -b crash -b main >&2 || true
  return 1
}

capture_screen() {
  # Only the disposable API 35 fixture, never a developer's connected device.
  local folder="$RUNNER_TEMP/stepwise-screens" name=$1
  mkdir -p "$folder"
  adb exec-out screencap -p > "$folder/$name.png"
  test -s "$folder/$name.png"
}

tap_label() {
  local point x y
  point=$(wait_for_label "$1" "${2:-false}" "${3:-any}")
  if [[ -n "${4:-}" ]]; then capture_screen "$4"; fi
  read -r x y <<< "$point"
  adb shell input tap "$x" "$y"
}

assert_label_absent() {
  python3 - "$window" "$1" <<'PY'
import sys
from xml.etree import ElementTree

for node in ElementTree.parse(sys.argv[1]).iter("node"):
    if node.get("package") != "com.stepwise.app.local":
        continue
    if sys.argv[2] in (node.get("text"), node.get("content-desc")):
        raise SystemExit(f"Unexpected label: {sys.argv[2]}")
PY
}

# Separate injected key events so the focused editor can settle between characters.
enter_iso_date() {
  local value=$1 index
  [[ "$value" =~ ^[0-9]{4}-[0-9]{2}-[0-9]{2}$ ]] || return 1
  adb shell input keyevent KEYCODE_MOVE_END
  for ((index=0; index<${#value}; index++)); do
    adb shell input text "${value:index:1}"
  done
}

set_fixture_date() {
  local day=$1 fixture_time
  fixture_time=$(date -u -d "$day 12:00:00 UTC" +%m%d%H%M%Y.00)
  adb shell date -u "$fixture_time"
  test "$(adb shell date +%F | tr -d '\r')" = "$day"
  test "$(adb shell settings get global airplane_mode_on | tr -d '\r')" = 1
}

scroll_visible_content() {
  local direction=${1:-down} bounds x bottom top
  # Use the scrollable bounds from the current accessibility snapshot.
  bounds=$(python3 - "$window" <<'PY'
import re
import sys
from xml.etree import ElementTree

for node in ElementTree.parse(sys.argv[1]).iter("node"):
    if node.get("package") != "com.stepwise.app.local" or node.get("scrollable") != "true":
        continue
    left, top, right, bottom = map(int, re.findall(r"\d+", node.get("bounds", "")))
    inset = (bottom - top) // 8
    print((left + right) // 2, bottom - inset, top + inset)
    break
PY
  )
  [[ -n "$bounds" ]] || return 0
  read -r x bottom top <<< "$bounds"
  if [[ "$direction" == up ]]; then
    adb shell input swipe "$x" "$top" "$x" "$bottom" 350
  else
    adb shell input swipe "$x" "$bottom" "$x" "$top" 350
  fi
}

assert_checkbox() {
  local label=$1 checked=$2
  wait_for_label "$label" > /dev/null
  python3 - "$window" "$label" "$checked" <<'PY'
import sys
from xml.etree import ElementTree

root = ElementTree.parse(sys.argv[1])
parents = {child: parent for parent in root.iter() for child in parent}
for node in root.iter("node"):
    if node.get("package") != "com.stepwise.app.local" or node.get("content-desc") != sys.argv[2]:
        continue
    control = node
    if node.get("checkable") != "true":
        # Compose may expose the full-row label as a child of the clickable checkbox row.
        control = parents[node]
        if control.get("package") != node.get("package") or control.get("bounds") != node.get("bounds"):
            continue
    if control.get("checkable") == "true" and control.get("checked") == sys.argv[3]:
        break
else:
    raise SystemExit(f"Expected {sys.argv[2]} checked={sys.argv[3]}")
PY
}

open_distance_habit() {
  tap_label Goals
  tap_label Habits
  tap_label 'Distance test' true any Habits
}

verify_in_place_update() {
  adb shell wm size 1080x1920
  echo 'Preparing data in the previously verified version'
  launch_app
  # A cold launch can expose the Add node before the activity owns input focus.
  timeout 30 bash -c '
    until adb shell dumpsys window | grep -E "mCurrentFocus=.*com[.]stepwise[.]app[.]local" > /dev/null
    do sleep 1
    done
  '
  tap_label Add
  tap_label Action
  tap_label 'Action name'
  adb shell input text 'Upgrade%sdone'
  adb shell input keyevent KEYCODE_BACK
  tap_label 'Date (YYYY-MM-DD)'
  enter_iso_date "$(adb shell date +%F | tr -d '\r')"
  adb shell input keyevent KEYCODE_BACK
  tap_label Save true
  wait_for_label 'Upgrade done' > /dev/null
  tap_label 'Mark done'
  wait_for_label 'Progress: 1/1' > /dev/null

  tap_label Add
  tap_label Action
  tap_label 'Action name'
  adb shell input text 'Upgrade%schecklist'
  adb shell input keyevent KEYCODE_BACK
  tap_label 'Add step'
  tap_label 'Step 1'
  adb shell input text Milk
  adb shell input keyevent KEYCODE_BACK
  tap_label 'Add step'
  tap_label 'Step 2'
  adb shell input text Bread
  adb shell input keyevent KEYCODE_BACK
  tap_label Save true
  tap_label 'Upgrade checklist'
  tap_label 'Check Milk'
  wait_for_label 'Partially complete' > /dev/null
  assert_checkbox 'Check Milk' true
  assert_checkbox 'Check Bread' false

  launch_app
  tap_label Goals
  tap_label Habits
  tap_label 'New habit'
  tap_label 'Habit name'
  adb shell input text 'Distance%stest'
  adb shell input keyevent KEYCODE_BACK
  tap_label 'Target per period'
  adb shell input text 10
  adb shell input keyevent KEYCODE_BACK
  tap_label 'distance_km (km)'
  tap_label Save true
  tap_label 'Distance test'
  wait_for_label 'Target: 10.0 km per period' > /dev/null
  launch_app
  tap_label Settings
  tap_label Imperial true
  tap_label Back
  open_distance_habit
  wait_for_label 'Target: 10.0 km per period' > /dev/null

  echo 'Replacing the APK on the same emulator with its saved data'
  adb shell am force-stop "$package"
  adb install -r "$apk"
  launch_app
  tap_label 'Inbox · 1'
  wait_for_label 'Upgrade checklist' > /dev/null
  launch_app
  wait_for_label 'Upgrade done' > /dev/null
  wait_for_label 'Progress: 1/1' > /dev/null
  tap_label Tasks
  tap_label Inbox
  tap_label 'Upgrade checklist'
  wait_for_label 'Partially complete' > /dev/null
  assert_checkbox 'Check Milk' true
  assert_checkbox 'Check Bread' false
  launch_app
  open_distance_habit
  wait_for_label 'Target: 6.21 mi per period' > /dev/null

  launch_app
  tap_label Settings
  tap_label Metric true
  tap_label Back
  open_distance_habit
  wait_for_label 'Target: 10 km per period' > /dev/null
  launch_app
  open_distance_habit
  wait_for_label 'Target: 10 km per period' > /dev/null
  echo 'Stepwise retained actions, exact checklist marks, a habit target and display preference across APK replacement'
  adb shell pm clear "$package" | grep -Fx Success
  adb shell wm size reset
}

adb shell wm density 240
adb shell settings put secure show_ime_with_hard_keyboard 1
if [[ -n "$baseline_apk" ]]; then
  verify_in_place_update
fi

# A disposable local calendar. The app only receives calendar permission for this scenario.
adb root
adb wait-for-device
adb shell wm size 1080x1920
calendar_today=$(adb shell date +%F | tr -d '\r')
delete_date=()
for digit in {1..10}; do delete_date+=(KEYCODE_DEL); done
test "$(adb shell id -u | tr -d '\r')" = 0
calendar_uri='content://com.android.calendar/calendars'
events_uri='content://com.android.calendar/events'
calendar_insert=("content insert --user 0 --uri '$calendar_uri?caller_is_syncadapter=true&account_name=stepwise-smoke&account_type=LOCAL'"
  "--bind account_name:s:stepwise-smoke --bind account_type:s:LOCAL --bind name:s:stepwise-smoke"
  "--bind 'calendar_displayName:s:StepWise smoke' --bind calendar_color:i:-16776961"
  "--bind calendar_access_level:i:700 --bind ownerAccount:s:stepwise-smoke --bind visible:i:1"
  "--bind sync_events:i:1 --bind calendar_timezone:s:UTC")
adb shell "${calendar_insert[*]}"
calendar_row=$(adb shell "content query --user 0 --uri '$calendar_uri' --projection _id:calendar_displayName --where \"account_name='stepwise-smoke' AND account_type='LOCAL'\"" | tr -d '\r')
calendar_id=$(sed -nE 's/^Row: 0 _id=([0-9]+), calendar_displayName=StepWise smoke$/\1/p' <<< "$calendar_row")
if [[ -z "$calendar_id" ]]; then
  printf 'Disposable calendar was not created: %s\n' "$calendar_row" >&2
  exit 1
fi
echo 'Prepared the disposable Android calendar'

open_phone_calendar() {
  launch_app
  tap_label Settings
  tap_label 'Phone calendar' true
}

calendar_event_rows() {
  local rows
  rows=$(adb shell "content query --user 0 --uri '$events_uri' --projection _id:dtstart:dtend:allDay --where \"calendar_id=$calendar_id AND title='Calendar check' AND deleted=0\"" 2>&1 | tr -d '\r') || return 1
  if [[ "$rows" != 'No result found.' ]] && ! grep -Eq '^Row: [0-9]+ ' <<< "$rows"; then
    printf '%s\n' "$rows" >&2
    return 1
  fi
  printf '%s\n' "$rows"
}

calendar_start() {
  printf '%s000\n' "$(date -u -d "$1" +%s)"
}

assert_calendar_date() {
  local rows end
  rows=$(calendar_event_rows)
  end=$(date -u -d "$1 +1 day" +%F)
  grep -Ex "Row: 0 _id=[0-9]+, dtstart=$(calendar_start "$1"), dtend=$(calendar_start "$end"), allDay=1" <<< "$rows"
  test "$(grep -c '^Row:' <<< "$rows")" = 1
}

move_calendar_event() {
  local end
  end=$(date -u -d "$1 +1 day" +%F)
  adb shell "content update --user 0 --uri '$events_uri/$event_id' --bind dtstart:l:$(calendar_start "$1") --bind dtend:l:$(calendar_start "$end")"
  assert_calendar_date "$1"
}

replace_calendar_task_date() {
  tap_label "$1" true
  adb shell input keyevent KEYCODE_MOVE_END
  adb shell input keyevent "${delete_date[@]}"
  if [[ -n "$2" ]]; then enter_iso_date "$2"; fi
  adb shell input keyevent KEYCODE_BACK
  if [[ -n "$2" ]]; then wait_for_label "$2" true > /dev/null; fi
  tap_label Save true
}

sentinel_end=$(date -u -d "$calendar_today +1 day" +%F)
sentinel_values=("content insert --user 0 --uri '$events_uri'"
  "--bind calendar_id:l:$calendar_id --bind 'title:s:Unlinked sentinel'"
  "--bind dtstart:l:$(calendar_start "$calendar_today") --bind dtend:l:$(calendar_start "$sentinel_end")"
  "--bind eventTimezone:s:UTC --bind allDay:i:1")
adb shell "${sentinel_values[*]}"
sentinel_query="content query --user 0 --uri '$events_uri' --projection _id:dtstart:dtend --where \"calendar_id=$calendar_id AND title='Unlinked sentinel' AND deleted=0\""
sentinel_before=$(adb shell "$sentinel_query" | tr -d '\r')
grep -Eq '^Row: 0 _id=[0-9]+, dtstart=[0-9]+, dtend=[0-9]+$' <<< "$sentinel_before"

open_phone_calendar
wait_for_label 'Allow calendar access' > /dev/null
test "$(calendar_event_rows)" = 'No result found.'
adb shell pm grant --user 0 "$package" android.permission.READ_CALENDAR
adb shell pm grant --user 0 "$package" android.permission.WRITE_CALENDAR

launch_app
tap_label Add
tap_label Action
tap_label 'Action name'
adb shell input text 'Calendar%scheck'
adb shell input keyevent KEYCODE_BACK
tap_label 'Add step'
tap_label 'Step 1'
adb shell input text First
adb shell input keyevent KEYCODE_BACK
tap_label 'Add step'
tap_label 'Step 2'
adb shell input text Second
adb shell input keyevent KEYCODE_BACK
tap_label 'Date (YYYY-MM-DD)' true
enter_iso_date "$calendar_today"
adb shell input keyevent KEYCODE_BACK
tap_label Save true
tap_label 'Calendar check' true
tap_label 'Check First'
wait_for_label 'Partially complete' > /dev/null

open_phone_calendar
tap_label 'Add Calendar check to calendar' true
tap_label 'StepWise smoke · stepwise-smoke'
tap_label 'Link action'
wait_for_label 'Linked to calendar' true > /dev/null
assert_calendar_date "$calendar_today"
echo 'Selected action created one all-day event'
event_id=$(sed -nE 's/^Row: 0 _id=([0-9]+),.*/\1/p' <<< "$(calendar_event_rows)")
test -n "$event_id"
open_phone_calendar
wait_for_label 'Linked to calendar' true > /dev/null
assert_calendar_date "$calendar_today"

phone_day=$(date -u -d "$calendar_today +1 day" +%F)
local_day=$(date -u -d "$calendar_today +2 days" +%F)
conflict_day=$(date -u -d "$calendar_today +3 days" +%F)
move_calendar_event "$phone_day"
open_phone_calendar
tap_label 'Calendar check' true
wait_for_label "$phone_day" true > /dev/null
assert_checkbox 'Check First' true
assert_checkbox 'Check Second' false
replace_calendar_task_date "$phone_day" "$local_day"
wait_for_label 'Linked to calendar' true > /dev/null
assert_calendar_date "$local_day"

tap_label 'Calendar check' true
adb shell input keyevent KEYCODE_HOME
move_calendar_event "$conflict_day"
adb shell am start -W -n "$package/com.stepwise.app.MainActivity"
wait_for_label "$local_day" true > /dev/null
replace_calendar_task_date "$local_day" "$calendar_today"
wait_for_label 'Choose which date to keep' true > /dev/null
assert_calendar_date "$conflict_day"
conflict_label=$(LC_ALL=C date -u -d "$conflict_day" '+%-d %B %Y')
tap_label "Keep calendar date · $conflict_label" true
wait_for_label 'Linked to calendar' true > /dev/null
adb shell "content delete --user 0 --uri '$events_uri/$event_id'"
test "$(calendar_event_rows)" = 'No result found.'
tap_label 'Sync calendar' up
wait_for_label 'Add Calendar check to calendar' true > /dev/null
tap_label 'Calendar check' true
wait_for_label "$conflict_day" true > /dev/null
assert_checkbox 'Check First' true
tap_label Back
tap_label 'Add Calendar check to calendar' true
tap_label 'Link action'
wait_for_label 'Linked to calendar' true > /dev/null
assert_calendar_date "$conflict_day"
tap_label 'Calendar check' true
replace_calendar_task_date "$conflict_day" ''
wait_for_label 'Phone calendar' > /dev/null
test "$(calendar_event_rows)" = 'No result found.'
echo 'Stepwise synchronized selected calendar dates without duplicates, resolved a conflict, preserved a check, and handled both deletions'

launch_app
tap_label Add
tap_label Action
tap_label 'Action name'
adb shell input text 'Timed%scalendar%scheck'
adb shell input keyevent KEYCODE_BACK
tap_label 'Date (YYYY-MM-DD)' true
enter_iso_date "$calendar_today"
adb shell input keyevent KEYCODE_BACK
tap_label 'Time (HH:MM)' true
adb shell input text '09:00'
adb shell input keyevent KEYCODE_BACK
tap_label Save true
open_phone_calendar
tap_label 'Add Timed calendar check to calendar' true
tap_label 'Duration in minutes'
adb shell input text 25
adb shell input keyevent KEYCODE_BACK
tap_label 'Link action'
wait_for_label 'Linked to calendar' true > /dev/null
timed_row=$(adb shell "content query --user 0 --uri '$events_uri' --projection dtstart:dtend:allDay --where \"calendar_id=$calendar_id AND title='Timed calendar check' AND deleted=0\"" | tr -d '\r')
timed_times=$(sed -nE 's/^Row: 0 dtstart=([0-9]+), dtend=([0-9]+), allDay=0$/\1 \2/p' <<< "$timed_row")
test -n "$timed_times"
read -r timed_start timed_end <<< "$timed_times"
test "$((timed_end - timed_start))" = 1500000
adb shell pm revoke --user 0 "$package" android.permission.READ_CALENDAR
open_phone_calendar
wait_for_label 'Allow calendar access' > /dev/null
echo 'Stepwise asked for missing duration and paused calendar access after permission revocation'
test "$(adb shell "$sentinel_query" | tr -d '\r')" = "$sentinel_before"

# Isolate generic completion labels from the calendar and routine scenarios.
adb shell pm clear "$package" | grep -Fx Success
adb shell settings put global auto_time 0
set_fixture_date 2026-12-30
launch_app
tap_label 'Weekly review'
wait_for_label 'No results recorded this week yet.' > /dev/null
tap_label Back
tap_label Add
tap_label Action
tap_label 'Action name'
adb shell input text 'Return%sbooks'
adb shell input keyevent KEYCODE_BACK
tap_label 'Date (YYYY-MM-DD)'
enter_iso_date 2026-12-29
adb shell input keyevent KEYCODE_BACK
tap_label Save true
wait_for_label 'Overdue' > /dev/null
capture_screen Today-overdue
wait_for_label 'Scheduled for 29 December 2026' true > /dev/null
tap_label Reschedule true
tap_label Cancel
tap_label Reschedule true
# Today is preselected. Nothing moves until Save.
tap_label Save
wait_for_label 'Focus: Return books' > /dev/null
launch_app
wait_for_label 'Focus: Return books' > /dev/null
assert_label_absent Overdue
set_fixture_date 2026-12-31
launch_app
wait_for_label 'Scheduled for 30 December 2026' true > /dev/null
tap_label 'Mark done' true
wait_for_label "Nothing on today's agenda yet — anything you schedule will show up here." > /dev/null
launch_app
wait_for_label "Nothing on today's agenda yet — anything you schedule will show up here." > /dev/null
assert_label_absent 'Return books'
echo 'Stepwise cancelled then confirmed an overdue move and retained completion after restart'
adb shell wm size 600x980
launch_app
tap_label 'Weekly review'
wait_for_label '28 December 2026 – 3 January 2027' > /dev/null
wait_for_label Execution true > /dev/null
tap_label 'Plan next week' true
wait_for_label '4 January 2027 – 10 January 2027' true > /dev/null
tap_label Progress
tap_label 'Weekly review'
wait_for_label 'Your week' > /dev/null
wait_for_label 'Automatically prepared from your plan and records' > /dev/null
capture_screen WeeklyReview
echo 'Stepwise opened the same week from Today and Progress and planned the following week across New Year'
adb shell wm size 585x1266
launch_app
tap_label Tasks
tap_label Inbox
tap_label 'New action title'
adb shell input text 'Library%svisit'
adb shell input keyevent KEYCODE_BACK
tap_label Capture
wait_for_label 'Library visit' > /dev/null
capture_screen Inbox
tap_label Schedule true
wait_for_label 'Edit action' > /dev/null
launch_app
tap_label Tasks
tap_label Calendar
tap_label Search
tap_label 'Search by name'
adb shell input text Library
adb shell input keyevent KEYCODE_BACK
wait_for_label 'Library visit' > /dev/null
capture_screen Search
tap_label Goals
wait_for_label 'No results.' > /dev/null
assert_label_absent 'Library visit'
tap_label Actions
tap_label 'Library visit'
wait_for_label 'Edit action' > /dev/null
echo 'Stepwise captured an undated action and reopened it through filtered Search after restart'
# Exercise the new handoff separately from the existing typed editor scenario.
launch_app
tap_label Add
tap_label 'Action, e.g. Boxing tomorrow at 19:00'
adb shell input text 'Draft%stomorrow%sat%s19:00'
adb shell input keyevent KEYCODE_BACK
wait_for_label 'Draft tomorrow at 19:00' > /dev/null
capture_screen QuickAdd-phone
tap_label 'Review action'
wait_for_label 'Draft tomorrow at 19:00' > /dev/null
wait_for_label 'Apply suggestion' true > /dev/null
echo 'Quick entry opened the unsaved draft for explicit confirmation'
adb shell wm size 1080x1920
launch_app
tap_label Add
tap_label Action
tap_label 'Action name'
adb shell input text 'Boxing%stomorrow%sat%s19:00'
adb shell input keyevent KEYCODE_BACK
wait_for_label 'Boxing tomorrow at 19:00' > /dev/null
capture_screen Action-preview
tap_label 'Apply suggestion'
phrase_today=$(adb shell date +%F | tr -d '\r')
phrase_day=$(date -u -d "$phrase_today +1 day" +%F)
wait_for_label 'Boxing' > /dev/null
wait_for_label "$phrase_day" true > /dev/null
wait_for_label '19:00' true > /dev/null
tap_label Save true
wait_for_label Today > /dev/null
launch_app
tap_label Tasks
tap_label Calendar
tap_label Search
tap_label 'Search by name'
adb shell input text Boxin
adb shell input keyevent KEYCODE_BACK
tap_label 'Boxing'
wait_for_label 'Edit action' > /dev/null
wait_for_label "$phrase_day" true > /dev/null
wait_for_label '19:00' true > /dev/null
echo 'Stepwise confirmed a phrase and kept the exact action name, date and time after restart'
set_fixture_date "$calendar_today"
adb shell pm clear "$package" | grep -Fx Success
adb shell wm size reset

launch_app
wait_for_label "Nothing on today's agenda yet — anything you schedule will show up here." > /dev/null
tap_label Add
wait_for_label Action > /dev/null
wait_for_label Goal > /dev/null
assert_label_absent Activity
assert_label_absent Habit
assert_label_absent Project
assert_label_absent Routine
assert_label_absent More
capture_screen QuickAdd
tap_label Action
tap_label 'Action name'
adb shell input text 'Offline%stest%stask'
adb shell input keyevent KEYCODE_BACK
tap_label 'Date (YYYY-MM-DD)'
today=$(adb shell date +%F | tr -d '\r')
enter_iso_date "$today"
adb shell input keyevent KEYCODE_BACK
wait_for_label "$today" > /dev/null
wait_for_label 'Offline test task' > /dev/null
scroll_visible_content
scroll_visible_content
tap_label Save

wait_for_label 'Focus: Offline test task' > /dev/null
capture_screen Today
wait_for_label Progress > /dev/null
wait_for_label 'Offline test task' true > /dev/null
tap_label 'Mark done' true agenda-control
wait_for_label Done true > /dev/null
# The progress count now lives in the pinned header, including after scrolling to the action.


wait_for_label 'Progress: 1/1' true > /dev/null
tap_label Completed true agenda-control
wait_for_label 'Partially complete' true > /dev/null
launch_app
wait_for_label 'Partially complete' true > /dev/null
tap_label 'Partially complete' true agenda-control
tap_label 'Mark done' true agenda-control
wait_for_label 'Progress: 1/1' true > /dev/null
echo 'Stepwise created and completed a task offline, then restored it after restart'

tap_label Goals
tap_label Programmes true
tap_label 'New programme'
wait_for_label 'Create an activity in Goals → Activities first.' > /dev/null
tap_label Back
tap_label Back
tap_label 'Activity Library' true
tap_label 'New activity'
tap_label 'Action name'
adb shell input text 'Offline%sroutine%sactivity'
adb shell input keyevent KEYCODE_BACK
tap_label Save

open_progress_activity() {
  launch_app
  tap_label Goals
  tap_label 'Activity Library' true
  tap_label 'Offline measured activity' true
}

assert_goal_progress() {
  launch_app
  tap_label Progress
  if [[ "$1" == '40% complete' ]]; then
    wait_for_label Execution true > /dev/null
    capture_screen Progress
  fi
  wait_for_label 'Offline numeric goal' true > /dev/null
  wait_for_label "$1" true > /dev/null
}

adb shell wm size 1080x1920
launch_app
tap_label Add
tap_label Goal
tap_label 'Goal name'
adb shell input text 'Offline%snumeric%sgoal'
adb shell input keyevent KEYCODE_BACK
tap_label 'With a number'
goal_deadline=$(date -u -d "$today +30 days" +%F)
tap_label 'Deadline (optional)'
enter_iso_date "$goal_deadline"
adb shell input keyevent KEYCODE_BACK
wait_for_label "$goal_deadline" > /dev/null
capture_screen GoalForm
tap_label 'More Options' true
tap_label 'Numeric target' up
adb shell input text 10
adb shell input keyevent KEYCODE_BACK
tap_label 'Unit (e.g. hours)' true
adb shell input text min
adb shell input keyevent KEYCODE_BACK
tap_label Save true
assert_goal_progress 'No progress data yet'

launch_app
tap_label Goals
tap_label 'Activity Library' true
tap_label 'New activity'
tap_label 'Action name'
adb shell input text 'Offline%smeasured%sactivity'
adb shell input keyevent KEYCODE_BACK
tap_label Save true
tap_label 'Offline measured activity' true
tap_label 'Link to a Goal' true any Activity
tap_label 'Offline numeric goal'
tap_label 'duration_minutes (min)'
tap_label Link
wait_for_label Unlink true > /dev/null
tap_label 'Log a session' up
tap_label 'duration_minutes (min)'
adb shell input text 4
adb shell input keyevent KEYCODE_BACK
tap_label Save
reading_date=$(LC_ALL=C date -u -d "$today" '+%-d %B %Y')
wait_for_label "Edit session on $reading_date" true > /dev/null
assert_goal_progress '40% complete'
tap_label 'Offline numeric goal' up
wait_for_label '4 / 10 min' true > /dev/null
capture_screen GoalDetail
wait_for_label 'Pace and forecast' true > /dev/null
wait_for_label 'A forecast needs positive progress and at least one day since the goal was created.' true > /dev/null
tap_label Edit
wait_for_label "$goal_deadline" > /dev/null
echo 'Stepwise showed measured goal progress, withheld a same-day forecast and preserved the deadline in Edit'
tap_label Back
wait_for_label 'Sessions by week' true > /dev/null
wait_for_label 'Offline measured activity' true > /dev/null
tap_label 'Session history' true
tap_label 'Edit session' true any History
wait_for_label '4.0' > /dev/null
echo 'Stepwise opened the linked source history and the recorded session from its goal'

open_progress_activity
tap_label "Edit session on $reading_date" true
tap_label '4.0'
adb shell input keyevent KEYCODE_MOVE_END KEYCODE_DEL KEYCODE_DEL KEYCODE_DEL
adb shell input text 7
adb shell input keyevent KEYCODE_BACK
tap_label Save
wait_for_label "Edit session on $reading_date" true > /dev/null
assert_goal_progress '70% complete'
tap_label 'My history'
wait_for_label 'Time recorded by activity and year' > /dev/null
wait_for_label '7m' true > /dev/null
wait_for_label 'Offline measured activity' true > /dev/null
echo 'Stepwise personal history reflects edited activity duration'
tap_label 'Add skill' up
tap_label 'Skill name'
adb shell input text 'Reading'
adb shell input keyevent KEYCODE_BACK
tap_label Save
wait_for_label 'Practice time · 0m' > /dev/null
tap_label 'Offline measured activity' true
wait_for_label 'Practice time · 7m' up > /dev/null
tap_label 'Offline numeric goal' true
tap_label Done true
launch_app
tap_label Progress
tap_label 'My history'
tap_label Reading false any PersonalHistory
wait_for_label 'Practice time · 7m' > /dev/null
capture_screen Skill
tap_label 'Offline measured activity' true
tap_label Done true
tap_label Reading
wait_for_label 'Practice time · 7m' > /dev/null
echo 'Stepwise persisted skill sources and counted the same activity once through its goal'

open_progress_activity
tap_label "Delete session on $reading_date" true
wait_for_label 'Delete this session?' > /dev/null
tap_label Delete
wait_for_label 'No sessions logged yet.' true > /dev/null
assert_goal_progress 'No progress data yet'
echo 'Stepwise recalculated a linked goal after recording, editing, and deleting an offline session'
adb shell wm size reset

launch_app
tap_label Add
tap_label Action
tap_label 'Action name'
adb shell input text 'Offline%sroutine'
adb shell input keyevent KEYCODE_BACK
tap_label 'Create a routine' true
wait_for_label 'Offline routine' > /dev/null
assert_label_absent 'Add Offline routine activity'
tap_label 'Find an existing exercise' true
wait_for_label 'Search exercises' true > /dev/null
assert_label_absent 'Add Offline routine activity'
tap_label 'Search exercises' true
adb shell input text 'Offline%sroutine%sactivity'
adb shell input keyevent KEYCODE_BACK
tap_label 'Add Offline routine activity' true
tap_label 'Every other day' true
tap_label Save true
wait_for_label 'Offline test task' true > /dev/null

# The first scheduled occurrence must exist on creation day, including after restart.
launch_app
tap_label 'Offline routine ▾' true
wait_for_label 'Offline routine activity' true > /dev/null
assert_label_absent 'Time for Offline routine activity'
capture_screen Routine-first-day
# Browse the next scheduled day without moving the device clock or permitting a future mark.
browsed_tomorrow=$(LC_ALL=C date -u -d "$today +1 day" '+%A, %-d %B')
browsed_due_day=$(LC_ALL=C date -u -d "$today +2 days" '+%A, %-d %B')
tap_label 'Next day'
wait_for_label "$browsed_tomorrow" > /dev/null
tap_label 'Next day'
wait_for_label "$browsed_due_day" > /dev/null
tap_label 'Offline routine ▾' true
wait_for_label 'Offline routine activity' true > /dev/null
assert_label_absent 'Offline routine activity · Done'
capture_screen Routine-browsed-day
tap_label 'Jump to today'
wait_for_label 'Offline test task' true > /dev/null
# An every-other-day routine has a gap tomorrow. Complete the next actual occurrence.
adb root
adb wait-for-device
adb shell settings put global auto_time 0
tomorrow=$(date -u -d "$today +1 day" +%F)
set_fixture_date "$tomorrow"
launch_app
tap_label 'Offline routine ▾' true
wait_for_label 'Options for Offline routine' true > /dev/null
assert_label_absent 'Offline routine activity'
second_due=$(date -u -d "$today +2 days" +%F)
set_fixture_date "$second_due"

# Keep the collapsed routine's outcome visible below the Plan controls on a compact phone.
adb shell wm size 600x980
launch_app
tap_label 'Offline routine ▾' true
wait_for_label 'Offline routine activity' true > /dev/null
tap_label 'Offline routine activity · Done' true
tap_label 'Offline routine activity · Partial' true

tap_label Tasks
tap_label Calendar
# The collapsed Plan group exposes only its persisted outcome.
wait_for_label Partial true > /dev/null
# Plan also still lists the routine's own creation-day occurrence (never marked, so it is not
# today and carries no mark control) alongside the one being acted on here - both show the exact
# same title, and depending on how the fixture dates land in the displayed week, the next due day
# after this one (also untouched) can show up too. "last" in document order is no longer reliable
# with three same-titled occurrences possibly in view - match by the explicit Done/Partial pill
# this occurrence's own mark already set instead, scrolling up since it is never the latest.
tap_label 'Offline routine ▾' up marked
wait_for_label 'Offline routine activity' true > /dev/null
tap_label 'Offline routine activity · Not done' true
tap_label 'Offline routine activity · Done' true
tap_label 'Offline routine ▴' up
wait_for_label Done up > /dev/null
launch_app
wait_for_label 'Offline routine ▾' true > /dev/null
wait_for_label Done true > /dev/null
echo 'Stepwise created an offline routine and shared its saved mark between Today and Plan after restart'

old_due=$(date -u -d "$second_due +2 days" +%F)
new_due=$(date -u -d "$second_due +3 days" +%F)
old_label=$(LC_ALL=C date -u -d "$old_due" '+%-d %B %Y')
new_label=$(LC_ALL=C date -u -d "$new_due" '+%-d %B %Y')
tap_label 'Offline routine ▾' true
tap_label 'Options for Offline routine' true
tap_label 'Move remaining days by one day' true
wait_for_label "The next action moves from $old_label to $new_label. The remaining days move together. Past marks stay in place." > /dev/null
tap_label Move
tap_label 'Offline routine ▴' up
wait_for_label Done true > /dev/null

set_fixture_date "$old_due"
launch_app
tap_label 'Offline routine ▾' true
wait_for_label 'Options for Offline routine' true > /dev/null
assert_label_absent 'Offline routine activity'

set_fixture_date "$new_due"
launch_app
tap_label 'Offline routine ▾' true
wait_for_label 'Offline routine activity' true > /dev/null
echo 'Stepwise confirmed the offline routine shift, preserved the prior mark, and showed the action only on its new date'

tap_label 'Options for Offline routine' true
tap_label History true
wait_for_label Week > /dev/null
tap_label "$new_label · Offline routine" true
wait_for_label 'Offline routine activity · Pending' true > /dev/null
tap_label Month up
month_start="${new_due:0:7}-01"
month_first=$(LC_ALL=C date -u -d "$month_start" '+%-d %B %Y')
month_last=$(LC_ALL=C date -u -d "$month_start +1 month -1 day" '+%-d %B %Y')
wait_for_label "$month_first – $month_last" > /dev/null
recorded=0
if [[ "${second_due:0:7}" == "${new_due:0:7}" ]]; then recorded=1; fi
wait_for_label "Recorded executions · $recorded" > /dev/null
echo 'Stepwise opened offline routine history and showed scheduled pending work separately from recorded executions'

launch_app
tap_label Add
tap_label Action
tap_label 'Action name'
adb shell input text 'Buy%smilk'
adb shell input keyevent KEYCODE_BACK
tap_label 'Add step'
tap_label 'Step 1'
adb shell input text 'Milk'
adb shell input keyevent KEYCODE_BACK
tap_label 'Add step'
tap_label 'Step 2'
adb shell input text 'Bread'
adb shell input keyevent KEYCODE_BACK
tap_label 'Pick a date' true
tap_label Cancel
tap_label 'Pick a time' true
tap_label Cancel
tap_label 'More options' true
tap_label High true
tap_label Save true
wait_for_label Inbox > /dev/null
wait_for_label 'Buy milk' > /dev/null
wait_for_label 'Not done' > /dev/null

launch_app
tap_label Tasks
tap_label Inbox
tap_label 'Buy milk'
wait_for_label Milk > /dev/null
wait_for_label Bread > /dev/null
tap_label 'Check Milk'
wait_for_label 'Partially complete' > /dev/null
tap_label Back
wait_for_label 'Partially complete' > /dev/null

tap_label 'Buy milk'
tap_label 'Date (YYYY-MM-DD)' true
enter_iso_date "$new_due"
adb shell input keyevent KEYCODE_BACK
wait_for_label "$new_due" > /dev/null
tap_label Save true
wait_for_label Inbox > /dev/null
assert_label_absent 'Buy milk'

launch_app
wait_for_label 'Buy milk' true > /dev/null
wait_for_label 'Partially complete' true > /dev/null
tap_label Tasks
tap_label Calendar
wait_for_label 'Buy milk' true > /dev/null
wait_for_label 'Partially complete' true > /dev/null

tap_label 'Buy milk' up agenda
wait_for_label 'Edit action' > /dev/null
tap_label "$new_due" true
adb shell input keyevent KEYCODE_MOVE_END
delete_date=()
for digit in {1..10}; do delete_date+=(KEYCODE_DEL); done
adb shell input keyevent "${delete_date[@]}"
adb shell input keyevent KEYCODE_BACK
wait_for_label 'Date (YYYY-MM-DD)' true > /dev/null
assert_label_absent "$new_due"
tap_label Save true
tap_label Inbox
wait_for_label 'Partially complete' > /dev/null
tap_label 'Buy milk'
tap_label 'Check Bread'
wait_for_label 'Action completed' > /dev/null

launch_app
tap_label Tasks
tap_label Inbox
wait_for_label Done > /dev/null
tap_label 'Buy milk'
wait_for_label 'Action completed' > /dev/null
echo 'Stepwise showed checklist status in Inbox, Today, and Plan and kept checks while scheduling and unscheduling'

days_to_monday=$((8 - $(date -u -d "$new_due" +%u)))
weekly_monday=$(date -u -d "$new_due +$days_to_monday days" +%F)
weekly_thursday=$(date -u -d "$weekly_monday +3 days" +%F)
set_fixture_date "$weekly_monday"
launch_app
tap_label Add
tap_label Action
tap_label 'Action name'
adb shell input text 'Weekly%sgym'
adb shell input keyevent KEYCODE_BACK
tap_label Repeat true
tap_label Mon
tap_label Wed
tap_label Save true
wait_for_label 'Weekly gym' true > /dev/null
wait_for_label 'Not done' true > /dev/null
tap_label 'Mark done' true
wait_for_label Done true > /dev/null

tap_label 'Weekly gym' true
tap_label Wed
tap_label Thu
tap_label Save true
wait_for_label Done true > /dev/null
set_fixture_date "$weekly_thursday"
launch_app
wait_for_label 'Weekly gym' true > /dev/null
wait_for_label 'Not done' true > /dev/null
tap_label Tasks
tap_label Calendar
wait_for_label Done true > /dev/null
echo 'Stepwise changed weekly action days and preserved the original Monday completion'

launch_app
tap_label Goals
wait_for_label 'Life areas' > /dev/null
capture_screen Goals
tap_label 'Life areas'
tap_label 'Add life area'
tap_label Name
adb shell input text Health
adb shell input keyevent KEYCODE_BACK
tap_label Save true
tap_label Health
tap_label 'New goal'
tap_label 'Goal name'
adb shell input text 'Boxing%sgoal'
adb shell input keyevent KEYCODE_BACK
tap_label Save true
wait_for_label 'Boxing goal' true > /dev/null
tap_label 'Add action' true
tap_label 'Action name'
adb shell input text 'Practise%sjab'
adb shell input keyevent KEYCODE_BACK
tap_label Save true
wait_for_label 'Practise jab' true > /dev/null

launch_app
tap_label Goals
tap_label 'Life areas'
tap_label Health
wait_for_label 'Boxing goal' true > /dev/null
capture_screen LifeArea
tap_label 'Practise jab' true
wait_for_label 'Edit action' > /dev/null
echo 'Stepwise opened a life area from Goals and kept its goal and linked action after restart'

adb shell wm size 1080x1920
launch_app
tap_label Progress
tap_label 'Life Areas' true
tap_label Health true
wait_for_label 'Boxing goal' true > /dev/null
wait_for_label 'Practise jab' true > /dev/null
tap_label Today
wait_for_label 'Weekly gym' true > /dev/null
echo 'Stepwise opened linked actions from Life Areas and returned to Today using its tab'
launch_app
tap_label Add
tap_label Action
tap_label 'Action name'
adb shell input text 'Steps%sby%sday'
adb shell input keyevent KEYCODE_BACK
tap_label 'Create a routine' true
wait_for_label 'Steps by day' > /dev/null
tap_label 'Create a step' true
tap_label 'Step name'
adb shell input text 'Monday%sstep'
adb shell input keyevent KEYCODE_BACK
tap_label 'Add step'
wait_for_label 'Monday step' > /dev/null
tap_label 'Pick weekdays' true
tap_label 'Monday step, Mon' true
tap_label 'Create a step' true
tap_label 'Step name'
adb shell input text 'Tuesday%sstep'
adb shell input keyevent KEYCODE_BACK
tap_label 'Add step'
wait_for_label 'Tuesday step' > /dev/null
tap_label 'Pick weekdays' true
tap_label 'Tuesday step, Tue' true
tap_label Save true
launch_app
# Diagnostic for a reproducible (2/2) "Timed out waiting for: Steps by day" failure on
# next_monday below, which domain/data-layer unit tests (added in
# CompositionRepositoryTest's "two weekday-only placements both resolve on their own later
# weekday") show should not happen from CompositionRepositoryImpl/GetCompositionDayUseCase
# alone - dump what Plan shows for this composition right after creation, before jumping
# forward, so a future run's log can tell "never saved/visible at all" apart from "visible on
# creation day but something later breaks its later-weekday visibility."
tap_label Tasks
tap_label Calendar
sleep 1
adb shell uiautomator dump /sdcard/stepwise-window.xml > /dev/null
adb pull /sdcard/stepwise-window.xml "$window.steps-by-day-created" > /dev/null
echo 'Diagnostic: Plan right after creating Steps by day, before jumping to next_monday' >&2
cat "$window.steps-by-day-created" >&2
tap_label Today
launch_app
# No same-day check here, unlike the other creation flows above: both steps are weekday-only
# (Monday/Tuesday) and today (`weekly_thursday`) is neither, so `CompositionPlacement.startsToday`
# (data/repository/CompositionRepositoryImpl.kt) - which requires an actual occurrence today, not
# just `startsOn == today` - correctly defers this revision's `effectiveOn` to tomorrow. Neither
# Today nor Plan has any placeholder for a routine whose revision isn't effective yet (confirmed:
# a prior run's dump, taken right after Save and before any relaunch, already showed the composition
# had saved and navigated back correctly - just with nothing to show, on either screen, until its
# first real occurrence). That is current, intentional behavior (`9f32a52`, an owner-escalated fix
# for a different single-step case), not a bug this script should paper over - PROJECT_STATE.md
# flags the multi-weekday-step edge case it leaves open, for an owner decision, separately from
# this test. Go straight to the day each step is actually due.
next_monday=$(date -u -d "$weekly_thursday +4 days" +%F)
next_tuesday=$(date -u -d "$next_monday +1 day" +%F)
set_fixture_date "$next_monday"
launch_app
tap_label 'Steps by day ▾' true
wait_for_label 'Monday step' > /dev/null
assert_label_absent 'Tuesday step'
set_fixture_date "$next_tuesday"
launch_app
tap_label 'Steps by day ▾' true
wait_for_label 'Tuesday step' > /dev/null
assert_label_absent 'Monday step'
echo 'Stepwise kept Quick Add to Action and Goal and saved step-specific weekdays from the Action form'

open_timer_activity() {
  tap_label Goals
  tap_label 'Activity Library' true
  tap_label 'Offline timer activity' true
}

launch_app
tap_label Goals
tap_label 'Activity Library' true
tap_label 'New activity'
tap_label 'Action name'
adb shell input text 'Offline%stimer%sactivity'
adb shell input keyevent KEYCODE_BACK
tap_label Save true
tap_label 'Offline timer activity' true any Activities
tap_label 'Start Timer' true
tap_label Pause true
wait_for_label Resume true > /dev/null
capture_screen Timer
tap_label 'Minimize timer' up
tap_label 'Open timer' true
wait_for_label Resume true > /dev/null

launch_app
open_timer_activity
wait_for_label Resume true > /dev/null
tap_label Save
tap_label 'Save anyway'
wait_for_label 'Start Timer' up > /dev/null
launch_app
open_timer_activity
wait_for_label 'Start Timer' true > /dev/null
wait_for_label Done true > /dev/null
assert_label_absent 'No sessions logged yet.'
echo 'Stepwise restored a paused timer and a completed timer session across Android restarts'

launch_app
tap_label Goals
tap_label Programmes true
tap_label 'New programme'
tap_label 'Programme name'
adb shell input text 'Offline%sprogramme'
adb shell input keyevent KEYCODE_BACK
tap_label 'Add Offline routine activity' true
tap_label Scheduled true
programme_day=$(date -u -d "$next_tuesday +1 day" +%F)
programme_day_label=$(LC_ALL=C date -u -d "$programme_day" '+%-d %B %Y')
wait_for_label "Starts $programme_day_label" true > /dev/null
tap_label 'Add Offline timer activity' true
tap_label Save true
wait_for_label 'Offline programme' > /dev/null

set_fixture_date "$programme_day"
launch_app
tap_label Goals
tap_label Programmes true
tap_label 'Offline programme'
wait_for_label 'Offline routine activity' > /dev/null
wait_for_label "Starts $programme_day_label" true > /dev/null
wait_for_label 'Offline timer activity' true > /dev/null
tap_label Back
tap_label History
wait_for_label 'Planned actions · Done 0 · Partial 0 · Not done 0 · Pending 1' > /dev/null
wait_for_label 'Recorded executions · 0' > /dev/null
tap_label "$programme_day_label · Offline programme" true
wait_for_label 'Offline routine activity · Pending' true > /dev/null
assert_label_absent 'Offline timer activity · Pending'
assert_label_absent 'Offline timer activity · Pending · On demand'
echo 'Stepwise restored an offline programme and distinguished its dated action from optional work in History'

launch_app
open_timer_activity
tap_label Archive true
wait_for_label Unarchive true > /dev/null
launch_app
tap_label Settings
tap_label Archive true
wait_for_label 'Offline timer activity' true > /dev/null
capture_screen Archive
launch_app
tap_label Goals
tap_label Programmes true
tap_label 'Offline programme'
wait_for_label 'Programme editor' > /dev/null
tap_label 'Offline programme'
adb shell input keyevent KEYCODE_MOVE_END
adb shell input text '%sedited'
adb shell input keyevent KEYCODE_BACK
tap_label Save true
wait_for_label 'New programme' > /dev/null
wait_for_label 'Offline programme edited' > /dev/null

launch_app
tap_label Goals
tap_label Programmes true
tap_label 'Offline programme edited'
wait_for_label "Starts $programme_day_label" true > /dev/null
wait_for_label 'Offline timer activity' true > /dev/null
tap_label Back
tap_label 'New programme'
wait_for_label 'Add Offline routine activity' true > /dev/null
assert_label_absent 'Add Offline timer activity'
echo 'Stepwise edited a programme with an archived activity and kept it out of new programme choices'

open_home_list() {
  launch_app
  tap_label Tasks
  tap_label 'Home repairs'
}

launch_app
tap_label Tasks
tap_label 'New list'
tap_label Name
adb shell input text 'Home%srepairs'
adb shell input keyevent KEYCODE_BACK
tap_label Save
wait_for_label 'Home repairs' > /dev/null
tap_label 'Add action'
tap_label Name
adb shell input text 'Buy%sdoor%shandle'
adb shell input keyevent KEYCODE_BACK
tap_label Save
wait_for_label 'No date · Not done' > /dev/null

open_home_list
tap_label 'Buy door handle'
tap_label 'Date (YYYY-MM-DD)'
enter_iso_date "$programme_day"
adb shell input keyevent KEYCODE_BACK
tap_label 'Add step' true
tap_label 'Step 1'
adb shell input text Bolts
adb shell input keyevent KEYCODE_BACK
tap_label Save true
wait_for_label "$programme_day_label · Not done" > /dev/null

launch_app
tap_label 'Buy door handle' true
tap_label 'Check Bolts'
wait_for_label 'Action completed' > /dev/null
open_home_list
wait_for_label "$programme_day_label · Done" > /dev/null
wait_for_label 'Completed: 1/1' > /dev/null
echo 'Stepwise kept a listed task and shared its date and completion with Today across restarts'

tap_label 'List options'
tap_label 'New group'
tap_label 'Group name'
adb shell input text House
adb shell input keyevent KEYCODE_BACK
tap_label Save
tap_label 'List options'
tap_label 'Pin list'
# TaskListsContent only renders the "Pinned" group title when no list is open
# (content.selected == null, TaskListsScreen.kt) - the open "Home repairs" list itself never
# shows it, however long this waits. Back out to the Lists overview first.
tap_label Back
# togglePin() persists on a launched coroutine, not on the click itself - wait for the Pinned
# section to actually appear (proof the write already happened) before force-stopping the app
# to verify it survives restart, or the kill can race the write and drop it.
wait_for_label Pinned > /dev/null
launch_app
tap_label Tasks
wait_for_label Pinned > /dev/null
tap_label 'Find lists and tasks'
tap_label 'Search by name'
adb shell input text 'Buy%sdoor'
wait_for_label 'Buy door handle' > /dev/null
wait_for_label 'Home repairs' > /dev/null
echo 'Stepwise retained a pinned list and found its action with the parent list shown'

# The project library and My lists share project data and have different destinations.
launch_app
tap_label Goals
tap_label Projects
wait_for_label 'New project' > /dev/null
wait_for_label 'Home repairs' true > /dev/null
capture_screen Projects
open_home_list

add_list_task() {
  tap_label 'Add action' true
  tap_label Name
  adb shell input text "$1"
  adb shell input keyevent KEYCODE_BACK
  tap_label Save
}

add_list_task 'Collect%spaint'
add_list_task 'Call%splumber'
add_list_task 'Compare%sprices'
tap_label 'Collect paint' true
tap_label 'Add step' true
tap_label 'Step 1'
adb shell input text Primer
adb shell input keyevent KEYCODE_BACK
tap_label 'Add step' true
tap_label 'Step 2'
adb shell input text Brush
adb shell input keyevent KEYCODE_BACK
tap_label Save true
tap_label 'Collect paint' true
tap_label 'Check Primer'
wait_for_label 'Partially complete' > /dev/null
tap_label Back

tap_label 'Select actions'
wait_for_label 'Collect paint' > /dev/null
assert_label_absent 'Buy door handle'
tap_label 'Collect paint'
tap_label 'Call plumber'
wait_for_label 'Selected: 2/3' > /dev/null
tap_label 'Schedule for today'
# NAVIGATION_FIX_PROMPTS.md Block 5 part A: scheduling no longer auto-navigates to Today - the
# still-undated 'Compare prices' staying visible here proves we're still on this list, not on
# Today's agenda, so the user's own tap on the toast's action is what actually opens Today.
wait_for_label 'Compare prices' > /dev/null
tap_label 'Open Today'
wait_for_label 'Call plumber' true > /dev/null
wait_for_label 'Collect paint' true > /dev/null
assert_label_absent 'Compare prices'
tap_label 'Collect paint' true
assert_checkbox 'Check Primer' true
assert_checkbox 'Check Brush' false
open_home_list
wait_for_label 'Completed: 1/4' > /dev/null
capture_screen List-detail
wait_for_label "$programme_day_label · Partially complete" > /dev/null
wait_for_label 'Compare prices' > /dev/null
wait_for_label 'No date · Not done' > /dev/null
echo 'Stepwise scheduled selected list tasks for Today and kept checklist marks and the unselected task'

# Choose another date in the same displayed month using its date-picker accessibility label.
if [[ "${programme_day:8:2}" == 01 ]]; then
  other_plan_day=$(date -u -d "$programme_day +1 day" +%F)
else
  other_plan_day=$(date -u -d "$programme_day -1 day" +%F)
fi
other_picker_label=$(LC_ALL=C date -u -d "$other_plan_day" '+%A, %B %-d, %Y')
other_plan_label=$(LC_ALL=C date -u -d "$other_plan_day" '+%-d %B %Y')
add_list_task 'Collect%sreceipt'
tap_label 'Collect receipt' true
tap_label 'Date (YYYY-MM-DD)'
enter_iso_date "$other_plan_day"
adb shell input keyevent KEYCODE_BACK
tap_label Save true
wait_for_label "$other_plan_label · Not done" true > /dev/null
launch_app
tap_label Tasks
tap_label Calendar
wait_for_label 'Next week' > /dev/null
tap_label Month
wait_for_label Week > /dev/null
assert_label_absent 'Next week'
wait_for_label "Today, $programme_day_label" true > /dev/null
capture_screen Plan
wait_for_label 'Buy door handle' true > /dev/null
wait_for_label 'Collect paint' true > /dev/null
wait_for_label 'Call plumber' true > /dev/null
assert_label_absent 'Compare prices'
tap_label 'Collect paint' up agenda
wait_for_label 'Edit action' > /dev/null
assert_checkbox 'Check Primer' true
assert_checkbox 'Check Brush' false
tap_label Back
wait_for_label Week > /dev/null

tap_label "$other_picker_label" up prefix
wait_for_label "$other_plan_label" true > /dev/null
wait_for_label 'Collect receipt' true > /dev/null
assert_label_absent 'Buy door handle'
assert_label_absent 'Collect paint'
assert_label_absent 'Call plumber'
tap_label Day
wait_for_label 'Next day' > /dev/null
wait_for_label 'Collect receipt' true > /dev/null
assert_label_absent 'Collect paint'
tap_label Year
wait_for_label "Planned actions · ${other_plan_day:0:4}" > /dev/null
tap_label "$(LC_ALL=C date -u -d "$other_plan_day" '+%B')" true
wait_for_label 'Next month' > /dev/null
tap_label "$other_picker_label" true prefix
wait_for_label 'Collect receipt' true > /dev/null
echo 'Stepwise opened the same scheduled action through Day and the annual month chart'
tap_label Week up
wait_for_label Month > /dev/null
wait_for_label 'Next week' > /dev/null
echo 'Stepwise showed scheduled list tasks on their selected Plan day and opened the existing editor from Month'

# Use two future fixture dates so this action does not affect the preceding scenarios.
saved_fixture_day=$(adb shell date +%F | tr -d '\r')
daily_checklist_first=$(date -u -d "$saved_fixture_day +1 day" +%F)
daily_checklist_next=$(date -u -d "$daily_checklist_first +1 day" +%F)
set_fixture_date "$daily_checklist_first"
launch_app
tap_label Add
tap_label Action
tap_label 'Action name'
adb shell input text 'Daily%schecklist'
adb shell input keyevent KEYCODE_BACK
tap_label 'Add step' true
tap_label 'Step 1'
adb shell input text Prepare
adb shell input keyevent KEYCODE_BACK
tap_label 'Add step' true
tap_label 'Step 2'
adb shell input text Review
adb shell input keyevent KEYCODE_BACK
tap_label Repeat true
tap_label 'Every day' true
tap_label Save true

tap_label 'Show steps for Daily checklist' true
tap_label 'Mark step Prepare' true
assert_checkbox 'Mark step Prepare' true
tap_label Tasks
tap_label Calendar
tap_label Day up
first_checklist_label=$(LC_ALL=C date -u -d "$daily_checklist_first" '+%-d %B %Y')
wait_for_label "Today, $first_checklist_label" true > /dev/null
tap_label 'Show steps for Daily checklist' true
wait_for_label 'Mark step Prepare' true > /dev/null
assert_checkbox 'Mark step Prepare' true
tap_label 'Mark step Review' true
assert_checkbox 'Mark step Review' true
capture_screen Inline-checklist

set_fixture_date "$daily_checklist_next"
launch_app
tap_label 'Daily checklist' true
wait_for_label 'Edit action' > /dev/null
assert_checkbox 'Check Prepare' false
assert_checkbox 'Check Review' false
tap_label 'Check Prepare' true
wait_for_label 'Partially complete' true > /dev/null
launch_app
tap_label 'Daily checklist' true
wait_for_label 'Edit action' > /dev/null
assert_checkbox 'Check Prepare' true
assert_checkbox 'Check Review' false

set_fixture_date "$daily_checklist_first"
launch_app
tap_label 'Daily checklist' true
wait_for_label 'Edit action' > /dev/null
wait_for_label 'Action completed' true > /dev/null
assert_checkbox 'Check Prepare' true
assert_checkbox 'Check Review' true

# Edit the existing checklist without replacing it. The next already marked day stays intact.
split_day=$(date -u -d "$daily_checklist_next +1 day" +%F)
split_weekday=$(LC_ALL=C date -u -d "$split_day" +%a)
tap_label 'Different days for each step' true
tap_label "Prepare, $split_weekday" true
tap_label Save true
set_fixture_date "$daily_checklist_next"
launch_app
tap_label 'Daily checklist' true
assert_checkbox 'Check Prepare' true
assert_checkbox 'Check Review' false
set_fixture_date "$split_day"
launch_app
tap_label 'Daily checklist' true
assert_checkbox 'Check Review' false
assert_label_absent 'Check Prepare'
capture_screen Existing-action-weekdays
set_fixture_date "$saved_fixture_day"
echo 'Stepwise completed a daily checklist and preserved separate marks for each day across restarts'

# Match the handoff's 390 x 844 dp viewport at the fixture's 240 dpi.
adb shell wm size 585x1266
launch_app
tap_label Settings
wait_for_label 'My life' true > /dev/null
capture_screen Settings
tap_label 'Life Areas' true
wait_for_label 'My Vision' > /dev/null
capture_screen LifePlan
tap_label 'No vision yet — tap to add one.' true
wait_for_label 'What does success look like?' > /dev/null
capture_screen Vision
echo 'Stepwise opened the whole-life vision editor through Settings and Life Plan'
adb shell wm size 1080x1920

launch_app
tap_label Settings
tap_label 'Русский' true
wait_for_label 'Настройки' > /dev/null
launch_app
wait_for_label 'Сегодня' > /dev/null
capture_screen Today-ru
echo 'Stepwise opened the saved undated task in Inbox and retained the Russian interface after restart'
tap_label 'Дела'
tap_label 'Календарь'
tap_label 'Месяц'
ru_months=(январь февраль март апрель май июнь июль август сентябрь октябрь ноябрь декабрь)
month_index=$((10#${saved_fixture_day:5:2} - 1))
wait_for_label "${ru_months[$month_index]} ${saved_fixture_day:0:4}" > /dev/null
echo 'Stepwise displayed the active Russian month and year in Plan'
capture_screen Plan-ru
adb shell wm size 585x1266
launch_app
wait_for_label 'Сегодня' > /dev/null
capture_screen Today-phone-ru
wait_for_label 'Прогресс' > /dev/null
tap_label 'Дела'
tap_label 'Календарь'
tap_label 'Месяц'
wait_for_label "${ru_months[$month_index]} ${saved_fixture_day:0:4}" > /dev/null
capture_screen Plan-phone-ru
tap_label 'Неделя'
wait_for_label 'Следующая неделя' > /dev/null
capture_screen Plan-week-ru
tap_label 'Цели'
wait_for_label 'Сферы жизни' > /dev/null
capture_screen Goals-phone-ru
tap_label 'Прогресс'
wait_for_label 'Неделя' > /dev/null
capture_screen Progress-phone-ru

# The local build deliberately bypasses authentication. Inspect the separate
# staging package in airplane mode, without signing in or touching local data.
staging=(app/build/outputs/apk/staging/debug/*.apk)
test -f "${staging[0]}"
adb install "${staging[0]}" | grep -Fx Success
adb shell am start -W -n com.stepwise.app/com.stepwise.app.MainActivity
for attempt in {1..10}; do
  if adb shell uiautomator dump /sdcard/stepwise-auth.xml > /dev/null &&
     adb pull /sdcard/stepwise-auth.xml "$window" > /dev/null &&
     grep -q 'package="com.stepwise.app"' "$window" &&
     grep -q 'text="Sign In"' "$window"; then
    capture_screen Auth
    break
  fi
  sleep 1
done
test -s "$RUNNER_TEMP/stepwise-screens/Auth.png"
