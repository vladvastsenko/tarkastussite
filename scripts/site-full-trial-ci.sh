#!/usr/bin/env bash
set -euo pipefail
if [[ "$1" == 36 ]]; then bash scripts/site-suite-screens.sh; fi
if [[ "$2" == work/site-full-premium-trial ]]; then
  gradle --no-daemon :app:connectedDebugAndroidTest -PsiteTrialUiTest=true -Pandroid.testInstrumentationRunnerArguments.class=fi.vladi.tarkastussite.FullTrialAndroidTest
fi
