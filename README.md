# Tarkastus Site

Native Android construction site management, part of Tarkastus Suite. Local-first, no account required. Android 8+ (API 26), target API 36, Kotlin and Room.

## Implemented development scope
- Clients, projects, construction diary and photos; working hours and XLSX/PDF.
- Tasks and Gantt, estimates and offers, change orders, finance and receipt OCR.
- TR/MVR safety rounds, procurement and deliveries, acceptance, warranty, handover ZIP documentation.
- Camera/gallery and non-destructive photo markup; adaptive project dashboard and 25 interface/document languages.
- Private local ZIP backup and restore into empty matching-schema database.
- Manual TEP client/project exchange with linear revision history, conflict rejection, optional SAF shared folder, and verified project PDF publication/download.

These features are under test, not a production release. Physical-device Drive interoperability, conflict merge and full-resolution originals remain outstanding. Logical backup restore supports schema 17–21 into an empty current database. New local and private Drive backups are standard ZIP files without passwords. Older encrypted `.tsbackup` copies can still be restored using their original password. The default local-only build contains no Auth SDK or network permissions. Firebase-enabled builds include optional account, Play Billing and AdMob/UMP client code. Real checkout is disabled unless explicitly enabled with -PsiteFirebase=true -PsitePremiumCheckout=true.

**Google Drive (Premium):** In Settings → Google Drive, choose a writable folder once. Use **Send project**, **Get project** or **Shared PDFs**. Site reads an existing workspace ID from the selected folder and keeps technical settings under **Advanced**. This sends project and client details or selected PDFs on request; it does not merge or automatically back up the entire app database. Older links may need to be selected once more. If Android does not expose a writable Google Drive folder, local ZIP exports are still available. Keep a full personal backup in your own private folder, not a shared project folder.

**PDF photo quality:** In Settings, choose Standard PDF (the default) or High quality. Standard targets at least 300 dpi at the actual printed photo size when the stored source allows it. High keeps the previous raster; marked photos keep it in both modes. The choice does not modify source photos, page layout, plans or signatures. The preview shows the size of the generated file.

**Open a regular PDF from Drive:** Settings → Google Drive → **Open a PDF from Google Drive** opens the Android file picker, including any visible Drive account or local provider. No Site account, workspace marker or project is required for this individual read-only selection. In a connected Premium workspace, **Shared PDFs → PDFs in the connected folder** also lets you open PDFs and subfolders from the selected tree. Opened PDFs (max. 64 MiB) use a temporary private preview; they are not published, imported into the project or added to backups. The existing project document path separately verifies and downloads published Site documents; its 16 MiB TEP protocol limit is unchanged.


## Development
JDK 17, Android SDK 36, Gradle 8.11.1.

- Compile and JVM tests: `gradle :tep-core:test :app:testDebugUnitTest :app:compileDebugKotlin :app:compileDebugAndroidTestKotlin`
- Android tests on a running emulator/device: `gradle :app:connectedDebugAndroidTest`
- CI instrumentation uses API 26 and 36 emulators; debug application and test APKs are generated internally for emulator execution only. No distributable APK/AAB is uploaded by these workflows.
- Do not use destructive migrations; preserve schema exports. See docs/architecture.md and docs/test-plan.md.

Manual ARM64 test APK workflow is documented in docs/signing.md. Requires a persistent repository signing key and expected certificate fingerprint; no fallback generated key.

Firebase-enabled APK requires SITE_GOOGLE_SERVICES_JSON in repository Actions secrets. Optional Google sign-in, sign-out and Firebase account deletion in Settings. Local construction records are not sent to Firebase and remain available in guest mode. Production Premium uses a short-lived, account-bound permission from server verification; the client never grants a paid entitlement based on a purchase callback. Backend deployment and real Play purchase/restore are unverified, so checkout is not ready for release. AdMob defaults to test identifiers; production identifiers, consent, live sign-in/delete, Play account-deletion website and privacy disclosure remain release gates.

Developer-only signed test variant: workflow input developer_test=true selects `assembleDeveloper` with the same package and persistent signing key. Verified Google tester can switch Free/Premium; test Free disables new shared-folder operations, not local records, exports, backups or existing downloaded PDFs. Normal release does not enable this override or impose these test gates. Not a paid subscription; never distribute developer APK as production.

Onboarding: language/Continue once, no skip checkbox; subsequent activity cold launches reuse sitewelcome with a 2.5-second localized time-of-day greeting. Legacy installs with a recorded Continue migrate automatically. Personal first/last name in Settings read-only until Edit and Save, local preferences only (not synced or exported in the existing logical backup). Greeting uses only first-name field. Site management group (clients, projects, diary, time, tasks) remains on Home with original native icon tiles, followed by the other operational groups. Settings opens directly from the top-right gear, with no duplicated module menu or module sidebar on Settings.

Form clarity: explicit high-contrast Add worker, Add supplier and Add work shift actions, editable directory rows with native pencil icon, bold form labels, shared pencil drawable on all text/numeric inputs (transparent when disabled), editable record cards and explicit edit buttons. Selection-only and read-only content does not gain a pencil. All 25 locales.

Settings: interface language joins the explicit Edit/Save personal-details panel; no default document language setting. Each generated PDF (including diary, time, estimate/offer, change, finance, safety, procurement, handover and warranty), time XLSX, and PDF bundle ZIP asks for a language on each export, initially selecting the UI language; cancel generates nothing. Existing files are unchanged. Account email is not displayed; sign-out and red confirmed account deletion are at the bottom of Settings. The legacy document-language backup field remains schema-compatible but is no longer a persistent preference.
