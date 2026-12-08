#!/usr/bin/env bash
# Runs on the Android emulator in CI (see .github/workflows/build.yml).
# Screenshots onboarding, every main tab, Settings and the mindful gate,
# and saves the app's crash log. Output goes to ./screens.
set -x
OUT=screens
mkdir -p $OUT
PKG=com.lockedin.morning

adb root || true
sleep 3
adb wait-for-device
adb install -r -g LockedIn.apk
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb shell settings put secure immersive_mode_confirmations confirmed
adb logcat -c

shot() { sleep "${2:-2}"; adb exec-out screencap -p > "$OUT/$1.png"; }

# Taps the first on-screen element whose text is exactly $1.
tap_text() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  local b
  b=$(adb shell cat /sdcard/ui.xml | grep -o "text=\"$1\"[^>]*bounds=\"[^\"]*\"" | head -1 \
      | grep -o 'bounds="[^"]*"' | grep -o '[0-9]\+' | tr '\n' ' ')
  local a=($b)
  if [ -z "${a[0]}" ]; then echo "not found: $1"; return 1; fi
  adb shell input tap $(( (a[0] + a[2]) / 2 )) $(( (a[1] + a[3]) / 2 ))
}

# 1. Onboarding (fresh install).
adb shell am start -n $PKG/.ui.main.MainActivity
shot 01-welcome 6
adb shell am force-stop $PKG

# 2. Skip onboarding: write finished-onboarding settings. The lesson lock is off,
#    so the test never gets stuck behind a lesson.
cat > settings.xml <<EOF
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <boolean name="onboarded" value="true" />
    <string name="name">Tester</string>
    <boolean name="lessonLock" value="false" />
    <string name="genres">study,educational,tech</string>
    <string name="gatedApps">com.android.chrome</string>
</map>
EOF
adb push settings.xml /data/local/tmp/settings.xml
APPUID=$(adb shell stat -c %u /data/data/$PKG | tr -d '\r')
adb shell mkdir -p /data/data/$PKG/shared_prefs
adb shell cp /data/local/tmp/settings.xml /data/data/$PKG/shared_prefs/settings.xml
adb shell chown -R "$APPUID:$APPUID" /data/data/$PKG/shared_prefs
adb shell chmod 771 /data/data/$PKG/shared_prefs
adb shell chmod 660 /data/data/$PKG/shared_prefs/settings.xml
adb shell restorecon -R /data/data/$PKG/shared_prefs || true

# 3. Main tabs and Settings.
adb shell am start -n $PKG/.ui.main.MainActivity
shot 02-today 6
adb shell input swipe 540 1700 540 500 400
shot 03-today-scrolled
tap_text Learn;  shot 04-learn
tap_text Review; shot 05-review
tap_text You;    shot 06-you
adb shell input tap 960 220   # gear icon, top right of the You tab
shot 07-settings
adb shell input keyevent BACK
sleep 1
adb shell input swipe 540 1700 540 500 400
shot 08-you-scrolled

# 4. Mindful gate: turn on the guard, then open a gated app.
adb shell settings put secure enabled_accessibility_services $PKG/$PKG.guard.GuardService
adb shell settings put secure accessibility_enabled 1
sleep 3
adb shell input keyevent HOME
adb shell monkey -p com.android.chrome -c android.intent.category.LAUNCHER 1
shot 09-gate-breathing 3
shot 10-gate-choice 12

# 5. Crash check.
adb logcat -d > $OUT/logcat.txt
if grep -q "FATAL EXCEPTION" $OUT/logcat.txt; then
  grep -A30 "FATAL EXCEPTION" $OUT/logcat.txt > $OUT/CRASH.txt
  echo "::error::The app crashed during the UI test. See CRASH.txt on the ui-screens branch."
fi
exit 0
