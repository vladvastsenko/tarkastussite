# Tarkastus Site Play release candidate

This branch is based on the exact application source of signed private QA APK 0.1.25/code 26: [2dd9e8c](https://github.com/vladvastsenko/tarkastussite/commit/2dd9e8c097020b6a3f436fc1db596951eb5d2df8). The candidate is version 0.1.26/code 27, package `fi.vladi.tarkastussite`, min SDK 26, target 36. Confirm code 27 is unused in Play Console before upload. No R8 change was introduced: the audited build type retains its Gradle default (minification off).

## Build mode

The checked-in workflow uses the release variant, not the developer variant. A normal push checks the bundle and its manifest/native segments with checkout and ads **off**, does not sign it, and does not upload an AAB artifact. It is not a distributable variant. A push whose head message contains `[site-play-sign]` uses the real production configuration, fails if required variables or valid signing are unavailable, and stores the signed artifact in GitHub only. There is no Play API upload or publishing step.

Before a signing push, authorize your Site upload key and confirm these Actions repository variables against your own consoles:

| Variable | Verified value required |
| --- | --- |
| SITE_PLAY_LICENSE_KEY | App-specific public Google Play RSA licence key for Site (not an upload key) |
| SITE_ADMOB_APP_ID | Site's real Android app identifier in AdMob, not a Google sample |
| SITE_ADMOB_BANNER_ID | Site's own real fixed-size banner ad unit, under the same publisher |
| SITE_PLAY_UPLOAD_CERT_SHA256 | Public SHA-256 fingerprint of the Site upload certificate you intend to use with Play; 64 hex digits, no colons |

The workflow reads the existing authorized SITE_KEYSTORE_B64, SITE_KEYSTORE_PASSWORD, SITE_KEY_ALIAS and SITE_KEY_PASSWORD secret names. It validates the keystore certificate against SITE_PLAY_UPLOAD_CERT_SHA256 and every signed ZIP entry thereafter. Do not send key or password material in chat or commit it. The historic sideload key is not automatically your Play upload certificate, and Play's app-signing certificate for installed APKs is a separate choice. Decide explicitly whether retaining Android upgrade compatibility with existing private APKs is required before initial Play App Signing setup. Never uninstall a device copy containing work merely to install a new certificate.

## Console/device checks before release

- Business category; complete Store listing, content rating, professional/adult audience, Data safety, Contains ads, Advertising ID and permissions disclosures for the actual enabled AdMob/UMP and offline OCR SDK behavior. Public policy: https://vladi.fi/tarkastus-site/privacy/. App data stays local unless a person explicitly exports/shares or chooses a Drive folder. No app account is created; a Google Play or Drive account belongs to the respective provider.
- Create/verify `tarkastus_site_premium` and monthly plan `monthly` in Play. Test purchase/acknowledgment, pending, restore, refund/hold and offline grace on a Play-distributed internal build with authorized testers. The on-device guest trial is not a Play subscription offer.
- Keep AdMob's consent message, listing association and seller entry correct for this app. Verify Free online ads (registered test device); Premium without ads, and the privacy-options button. Never click live ads.
- Install an internal Play build on Android devices, verify splits/load on 16 KiB devices, usability/notifications/per-worker shift finish, camera and on-device OCR, local PDF and actual Drive read/write; no production promotion without approval.
- The standalone Drive preview in the tested source has a 64 MiB cap; it is not changed by this packaging branch. Existing personal backups are standard ZIP files (not encrypted); restore supports legacy password copies. Keep copies in a private location. Do not advertise unlimited PDF size or encrypted new ZIPs.
- Relevant official docs: [bundletool](https://developer.android.com/tools/bundletool), [16 KiB page sizes](https://developer.android.com/guide/practices/page-sizes), [Play App Signing](https://developer.android.com/studio/publish/app-signing), [Play Billing](https://developer.android.com/google/play/billing), [AdMob disclosure](https://developers.google.com/admob/android/privacy/play-data-disclosure).
