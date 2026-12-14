# Development Progress

Plan: `docs/superpowers/plans/2026-12-14-android-paper-journal.md`

## Decisions

- Work in the original empty project on `feat/android-journal`; do not duplicate the new repository into a worktree.
- Use command-line SDK under ignored `.tools/`, without installing Android Studio.
- Use MuMu for device testing when it is connected; no ADB devices were connected at initial check.
- Store each journal as a versioned JSON document in Room. This preserves a single transactional write for a complete paper document without separate relational element tables.
- API 26 minimum, compile/target API 35 for this development build; publication requirements remain a release check.

## Tasks

- [x] Build setup and Room persistence
- [x] Fixed paper and editable text/images
- [x] Handwriting and erasing implementation
- [x] Built-in and personal materials
- [x] Backup and restore
- [x] Debug APK compilation, 14 JVM tests, Android lint
- [x] Five instrumentation tests on MuMu Android 12, including text/ink/erase/undo/page/reader flow
- [x] APK permission audit: only AndroidX's app-private dynamic receiver permission
- [ ] Full interaction acceptance on multiple screen sizes and newer photo-picker systems
- [ ] Physical stylus and manufacturer-specific backup/transfer verification

## Review Fixes

- Completing a journal now enters reading only after the final save succeeds.
- Text uses actual layout height for selection bounds; overflow is reported and painting is clipped to the paper while retaining the original text.
- Reused personal stickers preserve source aspect ratio.
- Restore accepts only the paper/sticker identifiers rendered by this version.
- Unreferenced media is reclaimed at a later startup before editing begins; active editor/undo references are not collected.

## Development Build Limits

- This is a runnable development preview, not a release/compliance certification.
- Built-in paper and sticker appearance is implemented by versioned rendering code. Backups reference those versions; subsequent releases must keep the old renderers.
- Backup expanded size limit: 256 MiB; source image size limit: 32 MiB.
- Image decoding on initial paper display can block briefly for large images. Stylus pressure, palm rejection and photo EXIF orientation need follow-up polish.
- The complete plan's cross-version, screen-size, update and real-device acceptance remains open.
