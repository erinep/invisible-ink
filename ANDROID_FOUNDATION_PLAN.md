# Android foundation review — October 20–21, 2026

This is the current work plan. It supersedes the completed prototype's overnight
stop instructions in ANDROID_PLAN.md. User requests another overnight fix-up of
their real writing experience, not export features. Work on android; preserve
Windows and all existing writing. No publishing or GitHub.

## What the user's entry says

Protect strong recognition, low-friction writing and the small Write excerpt.
Menus and feature buttons have accumulated without a coherent structure. Book
creation needs a deliberate name and a clear arrival point. Undo must support
correcting text and rejecting a recognized passage, not merely removing a stroke.
Mix adds complexity without value on this tablet. Paragraphs are a deeper workflow
problem, especially with messy writing and insertion in the middle of existing prose.
Striking through a word currently adds unwanted letters. Spell assistance should
suggest rather than rewrite. Export/Drive sync are explicitly deferred.

## Prioritized milestones

- [x] 1. Shared section undo/redo for typing, paragraphs, strokes, erasing and recognition.
  Keep history through Activity recreation and section changes in the app session.
  Undo of recognition restores raw ink and its destinations. Do not immediately
  recognize restored ink again. Prevent an in-flight result from undoing the user's undo.
  Coalesce ordinary adjacent typing; separate paste, paragraph and recognition actions.
  Test mixed editing, destination shifts, recognition races and bounded history.
  State honestly that session history resets if the process is restarted unless
  durable history is implemented and verified later in this pass.
- [x] 2. Coherent navigation and creation. One section navigator for opening, naming,
  ordering, adding and trash; one book menu for infrequent actions. Remove duplicate
  feature buttons. New book asks for a name, optional first-section name, and does
  not silently open a pre-created untitled book. Preserve existing untitled books.
- [x] 3. Tablet has Write and Read, not Mix. Keep the Write excerpt. Read is the place
  to place the cursor, select, fix typos and review. Update keyboard/rotation tests
  and inspect light/dark screenshots rather than weakening checks blindly.
- [x] 4. Safer paragraph/correction investigation. Keep explicit paragraph insertion
  reliable and undoable. Explore layout cues only where ambiguity is low; do not
  silently infer paragraphs from idle time or rewrite existing prose. If inference
  cannot be made trustworthy, deliver a clear design note rather than a destructive
  heuristic. Investigate deliberate strike-through with conservative opt-in or
  confirmation and undo; never silently remove uncertain ink. No intrusive autocorrect.
- [ ] 5. Review recovery, saving/recognition races and usability end to end; build, lint,
  meaningful tests and native Android emulator tests. Inspect both orientations,
  keyboard, light/dark, naming and section navigation. Package the upgraded APK,
  document implemented fixes versus investigations and physical-test limitations.

## Boundaries and schedule

Hide export/import clutter in the main experience, but preserve the existing
transfer implementation and data. No new export, cloud or Google Drive work.
Do not delete or rewrite the user's supplied entry. Do not introduce silent
spell correction. Do not promise a flawless app or physical Samsung validation.

The existing hourly chat automation is reactivated through 08:00 Toronto time on
October 21, 2026. Work autonomously, commit meaningful verified checkpoints and
notify only for a completed handoff, a material blocker or required input. Do not
stop merely because another prototype builds. Pause the automation at the cutoff
or when these foundation milestones and a candid handoff are ready.

## Current progress

- Reviewed the entry and current version 0.2 code. Clean android branch, base 616991e.
- Automation reactivated with this scope and new cutoff. No export/sync work scheduled.
- Starting with undo/redo and its asynchronous recognition safety, before rearranging UI.

## Tooling

Build: ./Build-Android.ps1 -Verify. SDK/JDK/Gradle are in ignored .android-tools.
See ANDROID_PLAN.md emulator notes; emulator-5580 is shut down at start of this pass.
Current tests include 33 JVM/Robolectric checks and six API 33 emulator checks;
they describe version 0.2 and will need intentional updates when Mix/navigation change.

### First verified checkpoint

- Added the platform-independent SectionHistory foundation, not yet wired into UI.
- Snapshots retain raw ink pressure, insertion anchors, date ranges and caret;
  renaming/trash remain outside document undo. Typing coalesces only at the same
  caret within 750 ms. New edits clear redo; history has 60-action/text bounds.
- Four new tests cover typing/paragraph/paste boundaries, recognition restoration,
  generation changes for stale-result guards, redo invalidation, limits and cursor moves.
- Build-Android.ps1 -Verify passed: APK build, 37 JVM/Robolectric tests and lint.
  No new emulator or physical checks yet. No changed application behavior delivered yet.
- NEXT: integrate history into InkApplication and MainActivity for all mutations.
  Capture history generation before async recognition; reject stale generation after
  undo/redo. Pause automatic recognition after history restore until explicit Save ink
  or new handwriting. Reload InkView layers for restored ink; syncPending only removes
  layers. Keep Application-owned per-section histories across recreation. Add integration
  and native tests before marking milestone 1 complete. Then proceed through 2–5.

### 00:45 Toronto checkpoint — October 21

- Integrated shared Undo / Redo controls for typing, paragraph insertion, pen strokes,
  eraser removal and recognition. Per-section history lives in InkApplication across
  Activity recreation and switching sections; it is session-only, not durable history.
- Undo/redo changes a generation token. Async recognition checks its captured token
  before applying, so an outstanding result cannot overwrite restored content.
- History restores pause automatic recognition until new handwriting or explicit
  Save ink. InkView now rebuilds restored layers, including after recreation, rather
  than immediately fading the restored handwriting. Existing text/date metadata and
  raw pressure/anchors are restored together, without reverting section names/trash.
- Added Activity integration coverage: typed text, recreation/redo, paragraph undo,
  recognition undo restoring raw ink and redo restoring text. Build-Android.ps1 -Verify
  passed after final changes (38 JVM/Robolectric tests, build and lint).
- No native emulator checks or physical checks this run. Milestone 1 remains unchecked
  pending native undo/redo + recognition-race checks. Next: those native checks,
  then coherent navigation/creation and Write/Read simplification (milestones 2–3).
  Preserve existing transfer code/tests while hiding transfer UI; no export feature work.

### 01:49 Toronto checkpoint — October 21

- Completed native recovery validation for milestone 1. New API 33 test uses the
  actual ML Kit engine, starts recognition and undoes the captured ink before its
  callback can run, verifies the stale result is discarded, then redoes/re-recognizes.
  It exercises Undo/Redo controls, recreation with restored ink, recognition pause,
  and saved text reload. Existing pressure, partial-stroke recovery, actual recognition,
  dark excerpt/paragraph, transfer preservation and keyboard/rotation checks also pass.
- Build-Android.ps1 -Verify: build, 38 JVM/Robolectric tests and lint pass. Native
  instrumentation reports OK (7 tests), not inferred from its exit code alone.
  Inspected foundation-dark-write.png from the native run: excerpt, ink, Undo/Redo
  and paragraph control visible. It also confirms the crowded navigation still needs
  milestone 2; no claim of completed UI simplification. No physical Samsung testing.
- Added ANDROID_CORRECTION_DESIGN.md: explains why idle/spacing paragraph inference
  and geometry-only strike-through deletion are unsafe with the current model.
  Keeps explicit, undoable paragraph insertion and user-selected Read correction;
  proposes confirmed suggestions only after real samples/alignment work. No silent
  restructuring, stroke deletion, custom spellchecker or export work introduced.
- NEXT: milestone 2 coherent section navigator + named book/first-section creation,
  empty first-run library without deleting existing untitled books. Then remove Mix
  and update actual keyboard visibility tests for Read (preserve geometry assertions).
  Update existing dialog tests for the deliberately changed navigation, not to conceal
  failures. Run native UI creation/undo tests and screenshots before final packaging.

### 03:00 Toronto checkpoint — October 21

- Completed navigation/creation milestone 2. Desk navigation is now Library, a
  bounded-width book menu and Sections. Section navigation opens directly in one
  navigator; each row has an options menu for rename, reorder and confirmed trash.
  Selected section is highlighted. Add and restore are in the same navigator.
  Last active section cannot be trashed, avoiding another surprise untitled page.
- Book menu contains rename and writing settings. Removed duplicate section buttons,
  bottom Settings button and export/import entry points. Transfer implementation,
  additive recovery tests and data remain intact. Screenshot review caught stale
  transfer status in the writing footer; that unused status clutter is now hidden too.
- New book requires its name and offers a first-section name (defaults explicitly
  to First section). Empty name shows an error, cancellation creates nothing. First
  launch now starts with an empty library; existing untitled books are untouched.
- Robolectric coverage updated to exercise actual new rename/reorder paths and
  named creation, blank validation, cancellation and empty initial store. Existing
  picker cancellation test invokes the preserved hidden helper and asserts no UI
  entry point. Native test creates a named book through real Android dialogs,
  validates cancellation/blank input, opens navigator and verifies saved names.
- Verified build, lint and 39 JVM/Robolectric tests. Native suite: OK (8 tests),
  including previous pressure/recovery/recognition/race/keyboard rotation coverage.
  Fixed a test-isolation issue: native undo test now uses a unique book name when
  an emulator already contains earlier runs' test books. Dialog test waits for real
  accessibility windows and handles platform button capitalization.
- Inspected sections-navigator.png and navigation-dark-write.png. Desk is visibly
  simpler, section selected state and dialog actions are visible; Write excerpt
  and ink retained. Final footer-only status cleanup was rebuilt/unit/lint verified
  after those screenshots/native run. No physical tablet/pen claims.
- NEXT: milestone 3 remove Mix, migrate saved Mix state to Write, use Read for full
  editing. Update native keyboard tests to verify editor/controls globally visible
  in both orientations; replace ink-in-Mix assertions with hidden ink in Read and
  add Write visibility checks after closing keyboard. Capture light/dark screenshots.
  Then final review, v0.3 packaging and handoff; do not stop just because it builds.

### 03:55 Toronto checkpoint — October 21

- Completed milestone 3: tablet UI now has Write and Read. Removed Mix rendering
  and its button. Legacy saved Mix/unknown mode state opens Write without altering
  document text or cursor. Write excerpt remains unchanged; Read shows full prose.
- Updated native keyboard tests to validate Read's actual visible editor rectangle,
  control visibility, editor/control separation and keyboard clearance in landscape
  and portrait. Ink must be hidden in Read. Switching back to Write after the IME
  closes must expose a substantial visible ink area with the text editor hidden.
  This replaces obsolete Mix split-pane checks with checks for the intended workflow.
- Added legacy-state migration coverage. Build, lint and 40 JVM/Robolectric tests
  pass. Full native suite reports OK (8 tests), including real recognition, undo race,
  recreation, persistence, pressure, named dialogs and both keyboard orientations.
- Inspected read-landscape-keyboard.png and read-portrait-keyboard.png (light mode):
  editor and controls are above the keyboard in both. Inspected write-read-dark.png:
  preview, ink, paragraph action and the reduced Write/Read toolbar are visible.
- Milestone 4 investigation is complete as the conservative design-note option in
  ANDROID_CORRECTION_DESIGN.md. Explicit paragraphs are undoable and native-tested.
  Automatic paragraphs and strike-through deletion are intentionally not enabled;
  lack of reliable word/stroke alignment leaves a real correction limitation. No
  custom spellchecker/autocorrect or export/sync feature was introduced.
- NEXT: milestone 5 final review. Review history coalescing and keyboard/native undo
  behavior with nonempty sample text, section add/trash/restore and settings access;
  fix any findings. Update outdated Android README/handoff (they still describe v0.2,
  Mix and transfer menus). Set v0.3 version, build/verify upgraded APK, check installed
  version/signature compatibility and preserved library, package release with checksum,
  record remaining limitations honestly. Pause automation only at a verified final
  handoff or 08:00 Toronto cutoff. No physical Samsung/Staedtler tests performed.
