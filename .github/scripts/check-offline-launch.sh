#!/usr/bin/env bash
set -euo pipefail

apk=$1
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
adb install "$apk"

package=com.stepwise.app.local
for launch in first restart; do
  adb shell am force-stop "$package"
  adb shell am start -W -n "$package/com.stepwise.app.MainActivity"
  for attempt in {1..10}; do
    adb shell uiautomator dump /sdcard/stepwise-window.xml > /dev/null || continue
    adb pull /sdcard/stepwise-window.xml "$RUNNER_TEMP/stepwise-window.xml" > /dev/null
    if grep -Fq 'Nothing on today' "$RUNNER_TEMP/stepwise-window.xml"; then
      echo "Stepwise Today loaded offline on $launch launch"
      break
    fi
    if [[ "$attempt" == 10 ]]; then
      adb logcat -d -b crash
      exit 1
    fi
  done
  grep -Fq 'Nothing on today' "$RUNNER_TEMP/stepwise-window.xml"
  rm "$RUNNER_TEMP/stepwise-window.xml"
done
