#!/usr/bin/env bash
set -euo pipefail
if [[ "$1" == 36 ]]; then bash scripts/site-suite-screens.sh; fi
if [[ "$2" == work/site-full-premium-trial || "$2" == work/site-paid-premium-badge || "$2" == release/site-play-0.1.27 || "$2" == release/site-play-0.1.28 ]]; then
  gradle --no-daemon :app:connectedDebugAndroidTest -PsiteTrialUiTest=true -Pandroid.testInstrumentationRunnerArguments.class=fi.vladi.tarkastussite.FullTrialAndroidTest
fi
