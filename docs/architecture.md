# Site architecture — milestone 0.1

Cloud and Pro are outside this repository. Local data is authoritative and Room is private to Site. Never share the database file. The tep-core module is an independent JVM layer for the TEP 1.0 contract and does not depend on Android.

Client, project and diary entries use immutable UUID identities and UTC creation/modification timestamps. Project references a client; diary references a project. No cascading deletions. The initial local model has no remote revision history yet; introduce a transactional exchange ledger before adding import/export. Never infer identity from a name/address.

TEP manifest format: protocol, formatVersion, minReaderVersion, packageId, workspaceId, sourceApp, sourceAppVersion, createdAt, requiredFeatures and entries (path, bytes, mimeType, sha256). Entity envelope: schemaVersion, entityType, entityId, workspaceId, projectId when applicable, sourceApp, sourceAppVersion, authorDeviceId, createdAt, modifiedAt, revision, revisionId, parents, status, payload. Keep unknown fields on re-export. Unsupported major versions or required features must fail closed.

Future implementation order: schema migration/ledger; deterministic fixture tests with Cloud/Pro; bounded ZIP validation and atomic import; local ZIP backup/export and PDF; then user-selected SAF workspace, permission and conflict tests. No broad Drive scope; direct Drive API only after explicit approval and two-account tests. Separate private backups from shared workspace. Foreign document types read-only unless explicitly supported. No remote deletion or last-writer-wins. Revision IDs, not revision number, distinguish branches.

The current language roster follows Pro main at 9c50354 (includes Icelandic). Dutch is a separately staged change, not silently substituted. National profiles, document rendering, user-facing workspace, receipt recognition, schedules and other modules are future work. Document language preference currently stores a setting only.

## Diary v2
Diary stores weather, optional worker count (zero distinct from unknown), responsible person, work performed, deliveries, interruptions, safety and free notes. Room migration 1→2 adds columns without replacing IDs or old records. No photographs, PDF, TEP import/export, or national certification yet. Date is a local calendar date, not UTC instant. The UI filters by project and keeps the editor open on write failure.

## Diary v3 — local photos and PDF
Saved diary entries can attach up to 100 compressed JPEG images (350 KB maximum each) through the Android document picker. UUID and foreign key are retained. The v2→v3 migration adds a separate photo table, with a restricted foreign key. Photos are normalized derivatives, not original evidence files. Capture, comments, original-resolution preservation and TEP export remain future work. PDF uses the document language, local A4 rendering, page navigation and a system create-document picker. SHA-256 readback verifies the chosen destination when supported; external providers are not transactional. No network permissions.

## Work time v4
Worker and WorkShift use stable UUIDs and retain project/worker foreign keys. Migration 3→4 adds tables only. Time tracking uses local civil dates and minutes since midnight, with an explicit next-day flag; durations are nominal wall-clock minutes, not elapsed time over daylight saving transitions. Breaks are deducted in integer minutes. Overlap detection covers overnight intervals across projects, with transactional validation on save. Date filters attribute a shift to its starting date. This is a manual time log, not payroll or a certified statutory register; holidays, overtime rates, timer and document export remain future work.

## Work-time exports
The current filtered shift selection is snapshotted for PDF and XLSX, independently of UI language. XLSX uses inline strings rather than formulas for user text and numeric Excel durations formatted [h]:mm; the total is computed from integer minutes. PDFs are generated locally and previewed. Both formats use the system create-document picker and SHA-256 readback verification. No payroll rules or DST correction. XLSX uses a minimal OOXML package, pending external Excel/LibreOffice testing.

## Task planning v5
Local task records link project and optional worker UUID, title, planned start/end, stable status keys and notes. Migration 4→5 adds a table and indexes without changing old data. Overdue is derived from the local calendar and not stored. This is basic task scheduling, not a full Finnish task plan, dependency graph or Gantt editor. Risks, materials, resources, actual dates, completion percentages and exchange/export follow later.

## Task planning v6
Add free-text resources/equipment, materials, risks/safety and quality requirements; percentage progress and optional actual dates. Migration 5→6 adds fields without replacing tasks; existing done tasks receive 100%. Dependencies use a separate relational table with same-project checks and cycle rejection in the save transaction. Finish-to-start is a strict day-level rule: a successor starts after its predecessor's planned end; conflicts are visible but do not automatically move dates. The read-only Gantt chart shows inclusive date spans and progress. No critical path, working-day calendars, drag editing or automatic rescheduling yet. Actual dates and progress are user-maintained. No legal compliance claims.

## Estimates and offers v7
Estimate and line entities use stable IDs and project/estimate foreign keys. Migration 6→7 adds tables only. Amounts are canonical decimal strings; calculate with BigDecimal, round line net and VAT HALF_UP per currency, sum rounded lines. Markup means percentage of direct cost, not margin; estimated profit excludes unentered overhead. VAT is required explicitly on each line, including 0; no automatic statutory tax treatment, exchange rates, invoice or payroll logic. Currency cannot change after lines exist. Offers are generated PDF snapshots from the current estimate; separate offer version/status registry, supplier identity, customer unit sales prices, XLSX and discounts are future work. Offer PDF intentionally excludes cost, markup and profit; user-entered terms/descriptions are customer-visible. Documents use the document language, A4 preview and verified document-picker save.
