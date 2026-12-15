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
- Backup and restore use a directory containing an index and ZIP volumes of up to 64 MiB of expanded data each. The former standalone ZIP format is no longer supported. The source image size limit remains 32 MiB.
- Image decoding on initial paper display can block briefly for large images. Stylus pressure, palm rejection and photo EXIF orientation need follow-up polish.
- The complete plan's cross-version, screen-size, update and real-device acceptance remains open.

## Home and Text Interaction Update

- Creation now uses a calendar and hour/minute/second wheels. Record time is independent of creation time; same-day records sort by selected time, then creation time.
- Home filters by an inclusive date/time range and switches between list and paged book browsing. Both modes use the same filter, retained while opening and closing a journal.
- Book browsing traverses every page in the filtered records. The updated renderer uses a narrow rolled left binding and a full right page, with a deformable paper curl, paper-back shading, swipe gestures and previous/next buttons.
- Journal deletion requires confirmation; the snackbar still supports undo. Repository deletion and undo run in the ViewModel so leaving home does not cancel a write.
- Text has independent font size and left/right width handles. Width changes reflow the original text and preserve the opposite top corner under rotation; the corner handle scales text. Text changes and resizing retain undo and auto-save.
- Existing JSON/ZIP records remain readable without changing the Room schema. Missing time uses the original creation timestamp's local clock time while preserving the selected date. Missing font size derives from the old width-based rendering rule.
- Validation: 17 JVM tests, 11 MuMu Android 12 instrumentation tests, debug build and lint (0 errors, 0 warnings). Covered second-boundary filters, same-day persistence/sorting, legacy documents, text reflow/rotated anchors/gesture undo, deletion confirmation/undo, and book/list switching.
- MuMu updates use `adb install -r`. Instrumentation is invoked directly after installing the test APK, avoiding Gradle's uninstall cleanup. A local pre-update data snapshot is retained under ignored `.tools/`.

## Fullscreen Paper Editor and Curl Update

- The editor canvas now fills the available screen. The header, page navigation and tools float above it; the tool panel expands and collapses with fade/size animation and a rotating toggle.
- Text is entered directly in a positioned paper text field, retaining width, rotation and font size. Typing saves after a short debounce; finishing or tapping outside saves immediately. Undo restores the original text.
- Book pages share the editor's paper renderer. Dragging bends the page mesh and exposes its shaded back and the next page; short drags return, completed drags turn, and reverse navigation is supported.
- Updated native Compose styling uses warm paper colors, muted green accents, rounded controls and consistent typography.
- Validation: debug and test APK builds, 20 JVM tests, 14 MuMu Android 12 instrumentation tests, and Android lint passed. Device coverage includes tool collapse, inline editing/save/undo, partial curl return, forward/reverse turns, page boundaries and existing journal flows.
- Synthetic-content previews were inspected for the curl, inline text and expanded floating tools. The test input path does not verify the onscreen IME's actual appearance or keyboard-driven layout; that check and physical-device acceptance remain open.

## Notebook Shelf, Paper Samples and Fonts

- Home now has a warm cream/apricot notebook shelf with an original vector cat illustration. Users create a named notebook with one of three cover colors, select it and record inside it. List/book browsing and date filters apply to that notebook; year/month/week shortcuts are available.
- Room schema 2 adds notebooks through an additive 1-to-2 migration. Legacy records retain their content and default to the built-in “生活日记”; empty custom notebooks survive reopening.
- Detail reading uses plain horizontal paper pages with page navigation. Curl browsing remains available on home.
- The floating editor tools dismiss on a tap outside. Selecting text, pen or eraser collapses the panel so the next paper gesture can create or edit content.
- Paper samples are horizontally swipeable previews with an explicit apply button. Applying a sample preserves content and can be undone.
- New text defaults to bundled ZCOOL KuaiLe; existing text keeps its original system font. Selected text supports font changes and undo; users can import TTF/OTF files up to 16 MiB through the system document picker. Canvas rendering, inline editing, resizing and book snapshots resolve the same font.
- Backup/restore now includes notebooks, empty notebooks and imported fonts, remapping their IDs while keeping record associations. Legacy archives remain readable. The font's SIL OFL 1.1 license is included in assets and `docs/licenses/`.
- Validation: debug/test APK builds, 20 JVM tests, 22 MuMu Android 12 instrumentation tests, and lint (0 errors, 0 warnings). Added coverage for notebook separation, empty notebook persistence, database migration, plain detail paging, outside-tap dismissal, paper sample swipe/apply/undo, font change/undo, invalid font import and font/notebook backup restoration.
- Inspected synthetic-content screenshots for the notebook shelf, warm editor controls and cute Chinese font. Newer Android versions, physical devices and actual onscreen IME layout remain acceptance work.
