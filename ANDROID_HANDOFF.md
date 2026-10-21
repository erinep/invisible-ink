# Invisible Ink Android — archived version 0.3 handoff

Current direct-USB build is v0.4.0 with browser-style tabs, a labeled Write/Read
switch, top-right gear and durable Read editing toolbar. See Android/README.md and
the latest ANDROID_FOUNDATION_PLAN.md entries. The APK described below is the
archived overnight baseline and predates these live tablet updates.

The installable update is **release / InvisibleInk-Android-v0.3.0 / InvisibleInk.apk**.
This is the October 20–21 foundation fix-up. Source and commits are local on android;
the Windows app is unchanged. No GitHub, publishing, export or cloud-sync work.

## Install on your Tab S7+

Copy the APK to the tablet and open it in Samsung My Files. Install it over your
existing Invisible Ink app. **Do not uninstall first:** the library is private app
data. The package identity and signing certificate match v0.2. English recognition
still needs its one-time model download, accessible through the book-title menu's
Writing settings; afterward it runs offline.

## What changed

- One Sections navigator replaces separate navigation/rename/reorder buttons. Tap a
  section to open it; its options menu renames, reorders or moves it to recoverable
  trash. Add and restore live there too. The last active section stays protected.
- New book requires a name and offers a first-section name. A fresh install begins
  at the library. Existing books and their writing, including untitled books, remain.
- Tablet modes are Write and Read. Write keeps the small excerpt and pen surface;
  Read provides the full text for reviewing, selecting an insertion point and fixing
  words. Mix is removed. The book-title menu contains settings and book renaming.
- Shared Undo/Redo covers text, paragraphs, strokes, erasing and recognition. Undoing
  recognition recovers its original ink. Restored ink waits for new handwriting or
  Save ink instead of immediately recognizing itself again. In-flight results cannot
  overwrite undo. Paste and paragraph changes remain separate from typing groups.
- Save scheduling now retains the active write and newest waiting snapshot, avoiding
  an unlimited queue of whole-library copies during rapid pen input. Save failures
  remain visible and retryable. Paragraph insertion stays explicit and undoable.
- Export/import menu clutter is hidden. Existing transfer/data-preservation code is
  retained; Google Drive and other export/sync work remain deferred.

Dark mode, pressure-sensitive pen input, offline recognition and the Write excerpt
are preserved. Your submitted entry has not been rewritten or modified.

## What was verified

The v0.3 APK builds. All **42 JVM/Robolectric tests** pass; Android lint reports
**0 errors, 4 warnings** (three optional test-dependency updates and one paragraph-
number string heuristic). All **10 native API 33 emulator tests** pass. A separate
native recognition test also passes with **no active default network**, after model
download. Emulator screenshots of dark Write, section navigation and light Read
with actual paragraphs/keyboard in both orientations were inspected.

Native checks cover real ML Kit startup/recognition, a recognition-versus-undo race,
raw ink restoration/redo/recreation, pressure and partial strokes, a 100-save burst,
named book validation/cancellation, adding/trashing/restoring a section, settings
access, saved names/text/ink, transfer data safety and visible keyboard geometry.
JVM tests include failed-save retry, bounded pending snapshots and paste boundaries.

APK signatures match v0.2. Installing the final APK with replacement succeeds;
Android reports version 0.3.0/code 3. A stopped emulator library's SHA-256 remained
identical across reinstall. This verifies installation preservation, not physical
Samsung hardware behavior. No Tab S7+ or Staedtler physical tests were performed.

## Limits and next hands-on checks

Undo history lasts for the app session, surviving rotation and section switching;
it resets after process restart. It is bounded to 60 actions per section with a text
memory budget. Abrupt process loss during an active pen stroke can lose points not
yet saved. Eraser taps remove the last pending stroke, not a spatial ink region.

Automatic paragraph inference and strike-through deletion are not enabled. The
current model cannot reliably map a crossed-out word to its source strokes after
recognition. Use Undo for a recent mistake or select/correct text in Read. A design
review is in ANDROID_CORRECTION_DESIGN.md. No custom spelling/autocorrect was added.
The library still loads/saves as one in-memory document; very large library scaling
is not established. This is an improved local test build, not a claim of flawlessness
or Windows feature parity. Margin dates and more paper/font controls remain future work.

On the tablet, try natural cursive with your palm resting on the screen; check pen
feel/latency, your eraser if fitted, rapid/zero-delay fading, undo/redo, offline phrases,
rotation/reopening and Samsung keyboard sizing in both orientations. These checks
need the real tablet and handwriting.
