# Tarkastus Site advertising handoff

| Build | Advertising |
| --- | --- |
| Local-only builds | No Google Mobile Ads or UMP SDKs (no account backend). |
| Firebase debug/developer | Official Google fixed-size test banner only. Never distribute these to app users. |
| Firebase release (default) | Ad SDKs, UMP, advertising ID from Ads, and AdMob manifest metadata omitted. |
| Firebase release, explicitly configured | Owner's banner only, behind online Free/Premium/active-trial eligibility and UMP. |

Once the owner approves enabling production ads, use the AdMob dashboard to register the Android app for `fi.vladi.tarkastussite` in the same publisher account as its fixed-size **Banner** ad unit. Use that app's AdMob **App ID** (the value with `~`) for `siteAdMobAppId`, and the **Banner ad unit ID** (the value with `/`) for `siteBannerId`. Do not reuse Cloud/Pro's app or banner IDs. Gradle only accepts one publisher for both values and refuses Google's sample IDs. Prefix verification alone does not establish app ownership, so compare both values against the Site entry in AdMob.

The intended release bundle must explicitly set `siteFirebase=true`, `siteProductionAds=true`, and both of the above Gradle properties. Do not copy test IDs into this configuration. This switch does not enable Billing, server trial, or any Firebase deployment. Neither the existing signed developer APK workflow nor CI uses any live ad IDs.

Before serving real ads:

1. Link the Site listing to its own AdMob app and complete AdMob app readiness and identity/account requirements.
2. In **Privacy & messaging**, publish the appropriate consent message for Site (including EEA, UK and Switzerland where applicable) and exercise the UMP consent/privacy choices with a registered test device or test environment. Test online Free, offline, Premium, and active/expired trial. The ads SDK is initialized only after UMP reports that it can request ads for an eligible user.
3. Publish and verify the owner-provided AdMob seller line in **app-ads.txt** at the store listing's developer website root. Do not infer the seller ID from another app or publish a sample line.
4. Check the actual release AAB's merged manifest, Advertising ID and Contains Ads declarations, privacy policy and Data safety disclosures; do not assume they match the no-ads build.
5. For a final Device/Play install, verify the owner-approved release config, store signing certificates and gated Free/Premium behavior. Never click live ads while testing.

References: [test ads](https://developers.google.com/admob/android/test-ads), [Android UMP](https://developers.google.com/admob/android/privacy), [app-ads.txt](https://developers.google.com/admob/android/next-gen/app-ads).
