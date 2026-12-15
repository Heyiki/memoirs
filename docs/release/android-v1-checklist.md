# Android V1 Acceptance

Environment: Windows, Java 21.0.8, Gradle 8.11.1, Android SDK 35 / Build Tools 35.0.0, MuMu Android 12 (API 32), ADB `127.0.0.1:16384`.

## Verified During Development

- [x] Debug APK builds without Android Studio.
- [x] 14 JVM tests: serialization, archive manifest validation, geometry/ink, editor undo and failed-save recovery.
- [x] Five Android instrumentation tests: Room close/reopen, image-copy and backup round-trip, invalid archive preservation, measured text overflow, full text/ink/erase/undo/paging/reading interaction.
- [x] Android lint: no errors.
- [x] APK installs and starts in MuMu; home, dated draft creation and reading are visible.
- [x] Final APK has no internet, broad media/storage, camera, microphone, location, contacts or notification permission. AndroidX adds only the app-private signature permission `com.heyiki.memoirs.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`.

## Still Required Before Release

- [ ] Real two-page mixed-media journal, free transforms and viewport zoom/pan checked on two display sizes.
- [ ] System picker cancellation and revoked source access on both older document-picker fallback and Android 14+.
- [ ] Clear only app cache, then reopen the mixed-media journal.
- [ ] App-update test proves old material versions render identically.
- [ ] Manual file-provider backup export/import into a clean installation, including two pages and editable ink.
- [ ] Stylus, palm contact, interruptions during strokes and memory/disk pressure on a physical device.
- [ ] Release package permission and backup/transfer inspection on target OEM devices.
- [ ] Publisher, app ID, release signing, privacy policy and current mainland distribution requirements approved.

Do not interpret automated test success as completion of the remaining release checks.
