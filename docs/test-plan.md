# Tarkastus Site — first test release gates

## Automated gates
1. Compile CI and JVM tests (including TEP limits, calculation/localization, 10,000-row XLSX).
2. Android instrumentation on API 26 (minimum) and API 36 (target), with both results inspected separately. API 26/36 do not establish coverage of every intermediate version or Android 17.
3. Inspect real test XML and logs; no release or installable artifact publication until user requests it.
4. Database: v1→v19 migration, persisted records, foreign key refusal, backup transfer to a fresh database, nonempty restore refusal, TEP repeated import, clean update and conflict rollback.
5. PDF: long diary and photos, 50-photo document, page count and first/last page rendering. Add tests for corrupted archive rollback and startup smoke as needed.

## Manual acceptance on physical devices
Use synthetic project/client data only; preserve existing user data and do not clear a production installation.
- First launch, welcome, 25 UI languages; independent document language; rotate and unfold device, large text, navigation and project filter.
- Create/edit records in every module. Test overnight and overlapping shifts, partial delivery, signed change orders, costs/VAT/currencies, TR/MVR empty counts and findings, acceptance/warranty closure.
- Camera and gallery across all attachment targets; cancel, permission denial, portrait/landscape, markup undo/redo, pinch, draft recovery, locked acceptance evidence.
- Generate each report type; verify page breaks, actual photo content, marks, all data, PDF preview, cancel/save through SAF. Check large reports and XLSX in external viewers.
- Export backup to private location; restore on empty separate installation; compare records and photos. Corrupt copy should fail without writes. Backup is unencrypted and same schema only.
- Workspace: select dedicated folder, explicit upload and download, interrupted writes, revoked grant, wrong workspace ID, conflicts, offline viewing. Google Drive provider availability and cross-app interoperability must be tested separately; do not assume working sync from SAF alone.
- Measure elapsed generation time and memory for 50/100 photos on physical phone, low-memory device and foldable. Record hardware, Android version, report content, result, and exceptions.
- No claims of statutory compliance or production readiness based solely on CI.

## Known release gaps
No stable release signing/build pipeline, no wrapper checked in, no device tests yet. Same-day closure history ambiguity in finalized acceptance decisions requires a snapshot fix. Cross-schema backup compatibility and persistent conflict inbox/merge are future work. No automatic Drive sync, direct API authorization, monetization, or server. Check Google Play policies before publication.

First instrumentation attempt 47518040953 failed at KVM setup on both APIs before tests. Software-emulation fallback added; it may still be unsupported or time out. Do not mark Android tests passed based on runner setup. Manual signed ARM64 test workflow requires repository signing configuration and explicit dispatch after CI review.


## Calendar in private logical backups
- Verify a local and private SAF ZIP round trip with events, notes, reminder lead times and delivered flags. The optional checksummed calendar.json entry is bounded; older archives without it leave the current calendar unchanged.
- Verify a conflicting event UUID rejects restore before inserting database records; an identical event is deduplicated and a delivered reminder is not reset. Existing unrelated events remain intact.
- Verify reminder scheduling after restore and reboot on API 26 and 36. Calendar preferences and Room are separate stores; a settings write/scheduling failure after database restore must be surfaced, not reported as full success.
- Archives containing calendar.json require the updated reader. No schema migration or subscription changes.

## Personal profile backup
- Verify optional checksummed profile.json in local and personal SAF backups, including first/last name, position, header/footer, logo, signature, placement and PDF visibility flags. Older backups without it leave the current profile intact.
- Reject unknown preference keys, invalid types, oversized/invalid PNG data and conflicting existing values before importing Room records. Never archive authentication data, account IDs, device identifiers or SAF URIs.
- Profile is merged into existing preferences without overwriting conflicting explicit settings; check restored PDF appearance. Preferences and Room are separate stores; report partial settings failure.
- Current ZIPs are not encrypted; keep them private, especially when they include signatures. Password-based backup encryption remains a release gate. New optional archive entries require an updated reader.

## Private backup encryption foundation (not yet connected to export/restore UI)
- Envelope v1: AES-256-GCM in 1 MiB records, PBKDF2-HMAC-SHA256 with 600,000 iterations, random salt and nonce prefix per archive. Header and record index are authenticated; reject wrong passwords, modification, truncation and trailing bytes.
- JVM round-trip and corruption tests. Before integration, run physical/device API 26 and 36 tests, including non-ASCII passwords and large archives. No existing destination may be overwritten.
- Integrate password prompts in all 25 languages, legacy ZIP detection, private app cache cleanup after interrupted operations and encrypted provider metadata/size limits before enabling this in release. The current backup UI still writes unencrypted ZIPs. Never store passwords or write plaintext to the shared workspace.

## Local encrypted backup UI
- New local backup exports require a confirmed password of at least 12 characters and use .tsbackup (application/octet-stream). Passwords are not stored in preferences or saved instance state. Legacy ZIP restore is detected by content and remains available.
- Wrong password/corrupt encrypted data must fail before Room restore; check cancellation of both password and document dialogs, retry via reselecting file, and no plaintext export. Android tests cover non-ASCII passwords and multi-record encryption on API 26 and 36. Check all 25 actual Site locales.
- Plaintext staging is app-private and removed after normal completion/failure. Crash cleanup and encrypted personal Drive integration remain outstanding; existing private Drive backups still use unencrypted ZIP.

## Encrypted personal Drive backup
- New private SAF uploads require the same confirmed password as local backups. Version 2 descriptors refer to .tsbackup ciphertext; version 1 ZIP descriptors remain readable. Only verified encrypted content is newly published; the project workspace remains unchanged.
- Verify both descriptor versions, missing payload, version/path mismatch, digest mismatch, wrong password, cancellation and revoked entitlement. New backups must never upload plaintext, including on failure. Existing unencrypted remote ZIPs are not automatically deleted or converted.
- Exercise actual Google Drive SAF folder access on two devices with Premium; emulator tests alone cannot prove provider support. Restore still requires an empty matching-schema database. Crash cleanup and previous-schema restore are outstanding.

## Interrupted private backup cleanup
- Startup cleanup runs once in Application.onCreate in both local and Firebase-enabled variants. It removes only generated backup staging directories, verification/import temporary files, legacy private ZIP staging files and incomplete PDF restore temporary files. It does not follow symlinks.
- Preserve final content-addressed PDFs, database files, user exports and pending encrypted export files. Verify idempotence, exact name matching, symlinks and crash/restart. Rotate during a backup: cleanup must not run again in the same process.
- Cleanup is best effort; a deletion failure is logged without paths or user data. It is not guaranteed secure physical erasure on flash storage. Existing completed archives on external storage or Drive are never removed.

## Legacy logical ZIP restore (schema 17 and 18)
- The first backup writer is commit 55e7a4c (schema 17); 5646598 adds handover photos (18); 37592f3 adds photo markup (19). Both migrations add tables only, leaving previous entity definitions unchanged. Read exact historical table sequence and exact full column name/type sets, regardless of physical ordering. New tables remain empty. No destructive migration or archive SQL.
- Schema 19 still requires its exact Room identity. For 17/18 historical schema JSON/hash was not retained, so validate hash syntax and the full historical structure instead of inventing identity hashes. Unknown schema versions are rejected. Only restore to an empty current database.
- Android tests independently reproduce historical writer structure, verify 17/18 restoration and re-export to current version, and reject incomplete/future archives. Missing legacy currency defaults to EUR; missing calendar/profile leaves existing preferences unchanged. Actual archived files from old builds remain a manual acceptance check.

## Premium audit and release blockers
- Purchase remains Play-first; a verified server-issued registration permit is required before creating an email or Google account. No client-side paid entitlement. New refreshes invalidate cached purchase/permit/offer, disable checkout while querying, and reject async responses after account state/generation changes. Refresh on resume and every two foreground minutes; 5-minute account-bound lease is constrained by wall and monotonic clocks.
- JVM lease tests cover expiry, clock rollback, UID change, verification and logout. Test actual pending purchase, purchase cancellation, renewal, grace period, suspension, refund, account deletion and recovery with Play license testers. Do not mark the release billing-ready from compile checks alone.
- The Site repo contains callable clients for preparePremiumRegistration, completePremiumEmailRegistration, completePremiumGoogleRegistration, signInExistingGoogle and verifyPremium, but no server implementation/deployment proof. Real checkout remains disabled by default (sitePremiumCheckout flag). Confirm backend validates Play tokens, ownership, acknowledgements, idempotency, purchase recovery across devices and deletion; verify Firebase project, Play product and base plan in console. Existing session binding may block guest purchase recovery on a different device before registration; server-side recovery needs explicit verification. Production AdMob IDs/UMP must also be verified. No paid services enabled by this change.

## Checkout/consent concurrency audit
- Coalesce purchase/refresh callbacks arriving during another refresh or account operation; wait for both offer and purchase results before publishing refreshed state. Re-query Play, never grant entitlement from callbacks. CI compiles and runs unit tests with checkout enabled separately (no live purchase or release artifact).
- Request UMP only for ad-eligible users; retry failed consent requests on a later eligible attach after 60 seconds. Do not start a consent form from a delayed response for an ineligible user. Test EEA consent, rejection, offline start, Premium switch and purchase callbacks during refresh on device.
- Release blockers: Site repository does not contain/deploy payment verification callables. Console status and production AdMob IDs are not independently verified. Do not deploy checkout until server purchase verification/acknowledgment, registration recovery and account deletion are demonstrated. No paid services enabled.

## Stage 2: smart diary linked records (first increment)
- Open linked records from a saved diary card or from the editor using its selected project and date. Show current source records read-only: unique workers, registered net work time, actual task starts/ends, actual accepted/rejected deliveries, safety rounds, findings and corrections. Planned tasks/purchases are not reported as completed. Overnight work uses the start-date convention of existing time reports.
- No new duplicate rows or automatic diary text replacement, no financial postings, no Premium gate, no schema change. Existing PDF contents remain unchanged; an explicit reviewed snapshot/export option is a later increment. Source edits are reflected after refreshing the app snapshot. 25 locales.
- JVM tests cover exact project/date filtering, deduplication, corrections from older rounds, planned vs actual and overnight attribution; device UI check still required.

## Stage 2: selected linked diary PDF sections
- Before individual or period PDF export, choose linked time, actual tasks, deliveries and safety categories. All start unchecked; worker names/shift details require a separate opt-in (disabled unless time selected). Existing manual content always remains. Review preview before saving; do not disclose confidential records unnecessarily.
- Format headings in selected document language, freeze source lists for both rendering passes, print linked sections only once per project/date even with multiple diary entries. No empty sections; no new records or source edits. Existing photo layout/profile/page numbering retained. Tests verify selection, name privacy, multi-page linked text and same-day deduplication.

## Stage 2: unified calendar projection
- Combine manual timed events and derived date-only source deadlines in the existing one-month Home calendar. Only today's events are displayed above the grid. Day counts combine both sources. A derived event opens the relevant project module or parent record; manual events retain editing, deletion and configurable notifications.
- Derived deadlines have no fabricated time, no duplicated storage and no independent reminders yet. Open task dates, outstanding ordered deliveries, open safety/handover/warranty deadlines and warranty dates are recomputed from source records. Completed/canceled entries disappear where appropriate. Calendar covers all projects and labels show project identity.
- JVM tests cover deduplication, completed/canceled/fully delivered records, valid dates and cross-project source identity. Physical UI and automatic source-linked reminder scheduling are later checks.

## Personal profile phone and email
- Local optional contact phone/email, editable independently from authentication account. Each has its own PDF visibility switch, disabled by default; common PdfProfile renders only opted-in nonempty values, in the chosen document language. Settings support all 25 locales. Contact data and visibility are included in private encrypted backup profile; older backups lacking these keys remain readable. Test opt-in, validation, backup round-trip, header layout with logo and long addresses. No changes to authentication email or external documents.

## Stage 2: reminders for linked calendar deadlines
- Each deadline opens a reminder dialog with explicit opt-in, user-chosen reference time and lead minutes; module navigation remains available. Default suggestion 09:00 / 1440 minutes is not enabled automatically. Manual calendar events remain unchanged. Linked subscriptions are excluded from manual calendar lists/counts so there is no duplicate event.
- Optional linkKey in calendar backup JSON, deterministic UUID and validation. Reconcile against current Room records after snapshot refresh and on alarm/boot; moved dates reset delivered flag, completed/deleted source removes its reminder. Local-only, no network or new permission. Existing older readers may not understand linkKey; use current Site to restore new linked-reminder archives. Android inexact alarms may be delayed; check physical device notification permission, reboot, reschedule and cancellation. JVM tests cover stable ID, changed date, delivered state, source removal and preserved manual event.

## Stage 2: expanded project dashboard
- Existing Home project selector scopes daily registered unique workers, net shift time, diary record count, actual deliveries and Monday-to-today net work time. Overnight shifts retain start-date accounting. Existing overdue/open cards remain. Show completed task count / total (not a weighted physical completion estimate), active and blocked tasks, urgent open safety findings, and next seven days of linked deadlines excluding today (already shown above calendar). No new financial accounting or duplicated records. Navigation retains project scope. All 25 locales; test cross-project filtering and week boundaries.

## Stage 2: local shift timer
- One active device-local draft with selected worker/project. Persist start/pause/resume/finish, recover after activity/process recreation and reboot. Use elapsedRealtime within known boot and wall time across boots; clock rollback fails safely. Stopped timer proposes editable existing tabular shift; confirmation required, same stable ID prevents duplicate save after crash. Existing transactional overlap checks remain. No periodic service or new permissions; display ticks only on visible time screen. All 25 locales.
- Existing table stores whole wall-clock minutes and one day/overnight; over-24h, sub-minute, DST-mismatched or invalid drafts require manual entry. Breaks rounded down to whole minutes; review before save. Active timer state is device-local and not part of portable backups; confirmed shifts are included normally. Test pause/resume, overnight, reboot, time rollback, overlap, restart and canceled review on device.

## Stage 2: checklists, schema 20
- Create/edit reusable templates (1–100 items, one per line), create a project/date-specific checklist with an independent item snapshot, check/uncheck items and save notes. Template edits do not rewrite previous results. PDF preview/export uses common personal profile and selected document language. 25 locales, no Premium gate. No template deletion or per-item photo attachment in this increment.
- Additive Room 19→20 migration adds only two tables. Logical backups include both and restore schemas 17–20; prior 19 archives may include calendar/profile. Historical identity hashes for 17–19 are not retained, so exact source table sequence/column sets are validated instead; current schema requires exact identity. Validate checklist rows on restore. Tests cover legacy archive restoration, fresh migration, template independence and backup round-trip.

## Stage 2: material stock (schema 21)
- Stock module and shortcut from purchases. Accepted delivery quantities are derived receipts; rejected quantities are excluded, never create duplicate receipt rows or financial entries. Manual opening/other receipts and usage are immutable movements. Match material by project + normalized description + unit; no unit conversion or cross-project merging. Current balance through today, history with source types, and date-aware transactional refusal of negative daily balances. Same-day movements are aggregated because existing records have no intraday time. No future manual movement. No automatic financial entries. 25 locales.
- Additive migration 20→21 and logical restore 17–21; validate stock movement history during restore. New test covers migration and backup, rejected deliveries, duplicate IDs, separate projects/units, backdated overdraw. Device UI and real archive acceptance still required. First increment does not include barcode catalog, automatic stock replenishment, movement corrections or transfers.

## Stage 2 integrated acceptance
- Checklist completion summaries and manual material receipts/usage become optional linked diary PDF sections. Accepted deliveries stay in the delivery section, never repeated as stock receipts. Incomplete checklist count joins project dashboard. All are projections; no duplicate rows or financial entries.
- End-to-end instrumented Room test: actual ordered delivery (accepted and rejected), manual consumption, shift, checklist, diary and dashboard, then backup/restore and repeat assertions. Unit tests and migration suite must pass on final commit before signed APK. Device acceptance still includes real archive restore, permission/reboot behavior, foldable layout, PDF preview/export and real Drive/Premium. No signed APK automatically dispatched.
