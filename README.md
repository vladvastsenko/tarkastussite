# Tarkastus Site

Native Android construction site management, part of Tarkastus Suite. Local-first, no account required. Android 8+, target API 36, Kotlin and Room.

## Initial milestone
- Local client, project and site diary records with persistent UUIDs and timestamps.
- Create and edit screens, independent interface/document language preferences, 25 UI languages.
- Standalone TEP validation module (no live Drive transport or user-facing import/export yet).
- No ads, billing, Firebase, network permissions, release signing or automatic backup.

## Development
JDK 17, Android SDK 36, Gradle 8.11.1. Run `gradle :tep-core:test :app:testDebugUnitTest :app:compileDebugKotlin`. No release APK/AAB is produced. Gradle wrapper will be added after tooling verification. Room schema must be retained for later migrations; do not use destructive migrations.

See docs/architecture.md for boundaries and next steps.
