#!/usr/bin/env bash
# Upgrade check, run by CI on an Android 15 test phone: does the new release build install over the
# version Don has (0.12.0), open his database and keep every row? (0.13.0 moves to database version 11.) Made-up data only.
#   1. 0.12.0, built from its release commit with the same key Don's copy has, writes made-up data with its
#      own test and stays installed.
#   2. The new release build (shrunk, same key) is installed over it and started, as Don would.
#   3. The new version's own test checks the data, without clearing it first.
set -u
PKG=com.inbakumar.finance
fail() { echo "UPGRADE_CHECK failed: $1"; adb logcat -d -b crash | tail -120; adb logcat -d | grep -E "AagaaruDb|AndroidRuntime" | tail -40; exit 1; }

echo "== 1. 0.12.0 writes made-up data"
(cd old && ./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.inbakumar.finance.app.reinstall.BackupStep1WriteTest \
  -Pandroid.testInstrumentationRunnerArguments.clearPackageData=false \
  -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true --no-daemon -q) || fail "0.12.0 could not write its data"
adb shell dumpsys package $PKG | grep -m1 versionName || fail "0.12.0 is not installed"
adb uninstall $PKG.test > /dev/null 2>&1 || true

echo "== 2. Install the new release build over it and start it"
APK=$(ls app/build/outputs/apk/releaseCheck/*.apk | head -1)
adb install -r "$APK" || fail "the release build did not install over 0.12.0"
adb shell dumpsys package $PKG | grep -m1 versionName
adb logcat -c
adb shell am start -W -n $PKG/$PKG.app.MainActivity > /tmp/aagaaru-start.txt || fail "the release build did not start"
# X10: start-up time on the test phone, recorded each release (emulator figures, for trend only).
grep -E "TotalTime|WaitTime" /tmp/aagaaru-start.txt | sed 's/^/STARTUP /' || true
# Since 0.11.0 (E14) the data opens only after the app lock. The test phone has no screen lock, so tap
# "Continue without a lock" as a person would, then wait for the database.
tap_text() {
  adb shell uiautomator dump /sdcard/aagaaru-ui.xml > /dev/null 2>&1 || return 1
  set -- $(adb shell cat /sdcard/aagaaru-ui.xml | tr '>' '\n' | grep "text=\"$1\"" | grep -o 'bounds="[^"]*"' | head -1 | grep -oE '[0-9]+')
  [ $# -eq 4 ] || return 1
  adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 ))
}
for i in $(seq 1 45); do
  adb logcat -d | grep -q "AagaaruDb: opened version" && break
  tap_text "Continue without a lock" && echo "tapped Continue without a lock"
  sleep 1
done
adb logcat -d | grep "AagaaruDb" || true
adb logcat -d | grep -q "AagaaruDb: opened version 11" || fail "the release build did not open the upgraded database"
sleep 5
test -n "$(adb shell pidof $PKG)" || fail "the release build closed"
if adb logcat -d -b crash | grep -q "$PKG"; then fail "the release build crashed"; fi
echo "UPGRADE_CHECK release build opened the database and is running"
adb shell am force-stop $PKG

echo "== 3. The new version checks the data"
./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.inbakumar.finance.app.upgrade.UpgradeCheckTest \
  -Pandroid.testInstrumentationRunnerArguments.clearPackageData=false --no-daemon || fail "data from 0.12.0 was not kept"
echo "UPGRADE_CHECK passed"
