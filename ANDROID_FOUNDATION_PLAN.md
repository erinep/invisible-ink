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
- [ ] 2. Coherent navigation and creation. One section navigator for opening, naming,
  ordering, adding and trash; one book menu for infrequent actions. Remove duplicate
  feature buttons. New book asks for a name, optional first-section name, and does
  not silently open a pre-created untitled book. Preserve existing untitled books.
- [ ] 3. Tablet has Write and Read, not Mix. Keep the Write excerpt. Read is the place
  to place the cursor, select, fix typos and review. Update keyboard/rotation tests
  and inspect light/dark screenshots rather than weakening checks blindly.
- [ ] 4. Safer paragraph/correction investigation. Keep explicit paragraph insertion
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
