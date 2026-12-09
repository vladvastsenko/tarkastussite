#!/usr/bin/env bash
set -euo pipefail
mkdir -p suite-screens
extract() {
  local scenario="$1"
  for screen in home-calendar calendar-editor settings shared-pdf-picker; do
    local name="suite-$scenario-$screen.png"
    adb exec-out cat "/data/local/tmp/site-$name" > "suite-screens/$name"
    test "$(od -An -N 8 -tx1 "suite-screens/$name" | tr -d ' \n')" = 89504e470d0a1a0a
  done
}
extract phone
reset() {
  adb shell wm size reset || true
  adb shell wm density reset || true
  adb shell settings put system font_scale 1.0 || true
  adb shell wm user-rotation free || true
}
trap reset EXIT
suite_test() {
  gradle --no-daemon :app:connectedDebugAndroidTest \
    -Pandroid.testInstrumentationRunnerArguments.class=fi.vladi.tarkastussite.SiteSuiteDesignAndroidTest \
    -Pandroid.testInstrumentationRunnerArguments.suiteCapture="$1" \
    -Pandroid.testInstrumentationRunnerArguments.suiteLanguage="$2"
}
adb shell wm size 640x1120
adb shell wm density 320
adb shell settings put system font_scale 1.5
suite_test narrow de
extract narrow
reset
adb shell wm size 900x1440
adb shell wm density 160
adb shell wm user-rotation lock 1
suite_test landscape fi
extract landscape
