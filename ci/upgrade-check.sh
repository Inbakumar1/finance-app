#!/usr/bin/env bash
# Upgrade check, run by CI on an Android 15 test phone: does the new release build install over the
# version Don has (0.7.0), open his database, upgrade it and keep every row? Made-up data only.
#   1. 0.7.0, built from its release commit with the same key Don's copy has, writes made-up data with its
#      own test and stays installed.
#   2. The new release build (shrunk, same key) is installed over it and started, as Don would.
#   3. The new version's own test checks the data, without clearing it first.
set -u
PKG=com.inbakumar.finance
fail() { echo "UPGRADE_CHECK failed: $1"; adb logcat -d -b crash | tail -120; adb logcat -d | grep -E "AagaaruDb|AndroidRuntime" | tail -40; exit 1; }

echo "== 1. 0.7.0 writes made-up data"
(cd old && ./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.inbakumar.finance.app.reinstall.BackupStep1WriteTest \
  -Pandroid.testInstrumentationRunnerArguments.clearPackageData=false \
  -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true --no-daemon -q) || fail "0.7.0 could not write its data"
adb shell dumpsys package $PKG | grep -m1 versionName || fail "0.7.0 is not installed"
adb uninstall $PKG.test > /dev/null 2>&1 || true

echo "== 2. Install the new release build over it and start it"
APK=$(ls app/build/outputs/apk/releaseCheck/*.apk | head -1)
adb install -r "$APK" || fail "the release build did not install over 0.7.0"
adb shell dumpsys package $PKG | grep -m1 versionName
adb logcat -c
adb shell am start -W -n $PKG/$PKG.app.MainActivity || fail "the release build did not start"
for i in $(seq 1 30); do
  adb logcat -d | grep -q "AagaaruDb: opened version" && break
  sleep 1
done
adb logcat -d | grep "AagaaruDb" || true
adb logcat -d | grep -q "AagaaruDb: upgraded 9 to 10" || fail "the release build did not upgrade the database"
adb logcat -d | grep -q "AagaaruDb: opened version 10" || fail "the release build did not open the upgraded database"
sleep 5
test -n "$(adb shell pidof $PKG)" || fail "the release build closed"
if adb logcat -d -b crash | grep -q "$PKG"; then fail "the release build crashed"; fi
echo "UPGRADE_CHECK release build upgraded the database and is running"
adb shell am force-stop $PKG

echo "== 3. The new version checks the data"
./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.inbakumar.finance.app.upgrade.UpgradeCheckTest \
  -Pandroid.testInstrumentationRunnerArguments.clearPackageData=false --no-daemon || fail "data from 0.7.0 was not kept"
echo "UPGRADE_CHECK passed"
