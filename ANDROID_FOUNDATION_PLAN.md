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
- [x] 5. Review recovery, saving/recognition races and usability end to end; build, lint,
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

### Final review and handoff — October 21

- Reviewed all foundation paths. Fixed a paste-boundary issue: subsequent typing
  could merge into a prior paste action; actions now carry explicit merge eligibility.
  Added regression coverage. Required section/book-name prompts now retain blank
  input with an error instead of silently closing. Distinct Name accessibility label
  allows reliable section editing with assistive tools.
- Stress review exposed heap exhaustion after repeated native test runs exponentially
  duplicated every prior fixture via additive import. Tests now isolate their test
  library before each check (dedicated test devices only). Also fixed an application
  save-queue risk: retain only active/newest waiting snapshots instead of queuing a
  library copy per save. Native 100-save burst and JVM failure/retry/bounds tests pass.
  Whole-library memory scaling remains an explicit limit; no claim of arbitrary size.
- Added native add-section, empty-name validation, confirmed trash, restore and book
  settings workflow checks. Read keyboard screenshots now contain nonempty sample
  paragraphs, visually inspected in both orientations; dark Write also inspected.
- Final v0.3 build and 42 JVM/Robolectric tests pass. Lint: 0 errors, 4 warnings
  (three optional test dependency notices and paragraph-number string heuristic).
  Full native suite: OK (10 tests). Separate offline recognition: OK (1 test),
  emulator connectivity confirmed Active default network: none. No physical tests.
- v0.3 versionCode 3; apksigner verifies v0.2 and v0.3 have identical certificates.
  Replacement install succeeds and reports 0.3.0. Stopped library SHA-256 identical
  before/after reinstall (f19b3bad3945fbf288cb02a5b0ed79bc99f89b66b69f6bbe220bc36213ac8ecf).
- Updated Android/README.md and ANDROID_HANDOFF.md to the actual UI, use, evidence,
  session history limitation, conservative paragraph/correction decisions and deferred
  exports. Preserved Windows app, existing storage format and transfer implementation.
- Foundation milestones are complete within their stated conservative scope. Final
  local APK packaging/checksum and automation pause are the last handoff steps.

- Packaged release/InvisibleInk-Android-v0.3.0/InvisibleInk.apk with handoff and SHA256SUMS.txt.
  APK SHA-256: 74df84848e46f4a294dac5985c02ed40cfbc55005552c337a5d7db29a2a558a9
  All scoped work complete; automation will be paused at this verified handoff.

### Direct USB follow-up — section dragging

- Replaced reorder menu commands with native hold-and-drag handles in Sections.
  Tap still opens; name long-press also drags. Drop above/below another row inserts
  before/after it; leaving/cancelling a drag does not mutate order. Scroll edges move
  the list. Screen-reader users retain custom earlier/later actions on the handles.
- Model reorder preserves trash slots, selected section, section identity and writing.
  Added multi-position/no-op/invalid-source model coverage. Updated accessibility
  reorder UI coverage. Full build, lint and 43 JVM/Robolectric checks passed.
- All 11 native emulator tests passed, including an injected hold/move/drop gesture,
  selected section + raw ink preservation and persisted order. Inspected section-drag.png.
- Installed successfully over the app on physical SM-T970 R52NB0BKGZK using ADB and
  opened it; no instrumentation or writing manipulation on that tablet. Physical
  gesture feel awaits user feedback. Archived v0.3 APK remains the overnight baseline;
  this follow-up is in the current source/build and direct USB installation.

### Direct USB follow-up — always-visible section tabs

- Sections are now scrollable tabs above the paper, with active highlighting and
  a + tab for adding. Tap switches directly after saving partial ink; hold-and-drag
  horizontally reorders in place, saves and retains selection. Edge scrolling and
  screen-reader earlier/later actions remain. ⋯ contains infrequent rename/trash/
  restore management; opening a menu is unnecessary for switching or reordering.
- Replaced the duplicate section heading with the tab strip. Renaming/manager order
  changes keep tabs synchronized without rebuilding them on every save notification.
- Build, lint and 44 JVM/Robolectric tests pass. All 11 native emulator regressions
  pass, including direct horizontal tab drag, selection/pending-ink preservation,
  persisted order, tab switching and visible keyboard geometry in both orientations.
- Strengthened native drag check to assert actual laid-out tab positions, not only
  model order. Initial layout/scroll had to settle before injecting coordinates;
  targeted rerun passed and inspected section-tabs.png shows Second, Third, First
  with First still selected. No production data was used by instrumentation.
- Installed successfully on physical tablet R52NB0BKGZK with replacement and opened
  the app. Existing app data retained. Feel/pen gesture validation awaits user feedback.

### Direct USB follow-up — quicker tabs and clean top edge

- Removed the entire top navigation toolbar and + button: only the section tabs
  remain above the paper. Restyled tabs with flat sans-serif labels and a subtle
  paper-shaped selected outline. Library, New section, Manage sections, Writing
  settings and rename are consolidated in the bottom ⋯ menu.
- Direct horizontal movement past touch slop now starts dragging without a long
  press. Ordinary taps still switch. Section switching rebinds the existing editor
  and ink surface instead of rebuilding the whole desk; partial ink saves first.
- Build/lint and 44 JVM/Robolectric checks pass, including same-surface reuse and
  absence of extra top controls. All 11 native emulator checks pass, with a 30ms
  touch-down before drag instead of the former 800ms hold, visual/saved tab order,
  pending ink preservation, switching, menu paths and keyboard orientations.
  Inspected quick-tabs.png. Emulator shut down after verification.
- Tablet update attempted, but ADB lists no physical tablet. Current verified APK
  is ready at Android/app/build/outputs/apk/debug/app-debug.apk. User asked to
  reconnect/unlock; NEXT run Update-Tablet.ps1 -Serial R52NB0BKGZK -SkipBuild.
  Do not claim this follow-up was installed until that command succeeds.

- Quick-tab update subsequently installed successfully on R52NB0BKGZK after USB
  debugging reconnected. ADB replacement install returned Success and MainActivity
  opened. This resolves the pending tablet installation recorded above.

### Direct USB follow-up — tab insertion line

- Added a slim accent insertion line on the hovered tab's left/right edge, using
  the same midpoint rule as the eventual drop. Foreground feedback changes no tab
  geometry and clears on exit, cancellation/end and drop. Removed hover dimming.
- Build/lint and 44 JVM/Robolectric tests pass. Focused native drag test passes:
  marker present while hovering, no early reorder, cleared after drop, visual/saved
  order and pending ink preserved. Inspected tab-insertion-marker.png during drag.
- Installed successfully on R52NB0BKGZK with data retained and opened the app.

### Direct USB follow-up — browser-style back / plus and single marker

- Added a fixed left ‹ control in the tab row returning to notebook selection,
  saving ink first. Added a flat + after the last section to create a named section.
  Tabs keep their direct drag/switch behavior; controls share the compact strip.
- Insertion feedback now has one explicit owner. Moving between tabs clears the
  previous foreground; late exit events only clear their own marker. Clear on drag
  start/end/drop, strip rebuild and screen navigation. Custom drag shadow drawing
  excludes foreground markers so the indicator cannot be copied into the ghost.
- Build/lint and 44 JVM/Robolectric tests pass. Full native suite OK (11 tests),
  including plus-tab creation/empty-name validation, back to notebooks/reopen, direct
  drag, exactly one marker while hovering, clean drop, preserved writing and keyboard
  layouts. Inspected browser-tab-marker.png: one insertion edge and clean ghost.
- Installed successfully on physical R52NB0BKGZK and opened; existing writing retained.

### Direct USB follow-up — mode toggle and gear

- Replaced separate Write/Read buttons with one native ToggleButton, showing the
  current mode and toggling on tap. Existing ink sealing, excerpt visibility, editor
  visibility, keyboard dismissal and saved mode state use the same applyMode path.
- Replaced bottom ⋯ with a vector gear, fixed at the right of the tab row while tabs
  scroll. Accessible label Settings and options; menu actions unchanged. Gear is a
  code-native vector with palette tint for light/dark appearance.
- Build/lint and 44 JVM/Robolectric tests pass. Updated mode UI tests to operate the
  toggle. Full native suite OK (11 tests), including checked Read state after
  recreation, keyboard layouts, settings/menu actions, tab drag and writing recovery.
  Inspected toggle-gear.png in dark mode.
- Installed successfully on R52NB0BKGZK, retained app data and opened the updated app.

### Direct USB follow-up — editing bar and real labeled switch (v0.4)

- Added a compact Read-only bar: selection-based B/I/U, Select all, Cut/Copy/plain
  Paste, bullets, numbered lists, indentation/outdent. Write stays uncluttered.
  Existing bottom undo/redo also reverses character styling and paragraph layout.
- Added durable, validated optional style runs to section snapshots/storage. They
  copy deeply, shift with typing/deletion/recognition, merge adjacent equivalent
  ranges, preserve other style bits during toggles, and participate in shared
  history. Older libraries load with no styles. Bumped versionCode to 4 / 0.4.0 to
  prevent ordinary installs of older code over formatted writing. No export work.
- Replaced the changing-label ToggleButton with an actual Switch between persistent
  Write and Read labels; active label is emphasized. Mode lifecycle behavior kept.
- 50 JVM/Robolectric tests pass with build/lint. Added six model/storage/undo tests
  for overlapping styles, inheritance, recognition offsets, old JSON compatibility,
  invalid style rejection and paragraph edits preserving pending ink destinations.
- Full native suite OK (12 tests). New workflow verifies B spans, formatting undo/
  redo, bullet insertion/undo, clipboard copy/plain paste/undo, pending anchors,
  recreation and saved style ranges. Keyboard geometry in both orientations and
  existing recognition, tabs/drag, recovery and menu checks pass. Inspected dark
  read-editing-bar.png and light editing-keyboard.png; Android's transient clipboard
  preview overlay is visible in these test captures, not an app control.
- Installed successfully on physical R52NB0BKGZK with writing retained and opened.
  This first bar does not implement fonts/colors/alignment or incoming rich clipboard
  formatting. B/I/U require a nonempty selection; text inserted at styled positions
  inherits surrounding style. Current source and USB build supersede archived v0.3.

### Direct USB follow-up — correct bottom pen controls and Pages sidebar

- User clarified the reference was for Write/pen controls, not a text-formatting
  bar. Removed that toolbar/UI; retained all existing text and optional formatting
  data/rendering to avoid stripping writing. Bottom Write bar now has Save ink,
  Undo/Redo, New paragraph, direct Idle/Fade sliders, Pen width and Ink colour.
  Read has the labeled switch + Undo/Redo; pen-only controls are hidden there.
- Added Thin/Medium/Thick and Auto/Blue/Teal/Red/Purple preferences for new strokes.
  Width and colour are immutable per-stroke metadata and persist with pressure/
  samples across saving, undo/redo, resizing and recovery. Existing strokes default
  to regular Auto. Changing preferences leaves original stroke appearance intact.
- During this work the user replaced tabs with Pages in a left sidebar. Names wrap,
  the list scrolls vertically, and a left drag handle immediately reorders pages
  with a horizontal single insertion marker. Text can scroll normally without
  triggering a reorder. Add page is fixed at bottom; Notebooks returns to selection.
  Sidebar narrows in portrait; ☰ hides/shows it and preserves that state on rotation.
  Gear stays at the top right. Internal section IDs/storage remain unchanged.
- Build, lint and 51 JVM/Robolectric tests pass. Added per-stroke appearance/new-
  and old-JSON coverage. Full native suite OK (12 tests): bottom preset selection,
  ink pressure/appearance, undo/recovery, text-format preservation, direct vertical
  page drag/switching/saving, names/add/trash/restore, actual recognition/races, and
  keyboard geometry with sidebar/editor separation and sufficient width in both
  orientations. Inspected pages-pen-controls.png and pages-portrait.png.
- Updated README/current handoff to current UI, superseding the rejected Read toolbar
  and former tabs. No export/sync work; Windows unchanged. Installed successfully on
  physical R52NB0BKGZK with app data retained and opened. Physical pen feel remains
  for user feedback; test instrumentation ran only on emulator-5580.


### October 21 — compact bottom controls and attached adjustments
- Replaced the overflowing text strip with 44dp accessible icon actions, tooltips,
  and the labeled Write/Read switch. No horizontal scrolling for essential actions.
- Clock opens Idle/Fade sliders directly above the bar; pen opens width presets
  and colour swatches in that same tray. Tap again or × to close. Read and page
  navigation close the tray. Partial ink is sealed before layout changes.
- Slider values update/save for touch and accessibility input. Existing stroke
  appearance/recovery and notebook timers remain intact; no export/sync changes.
- 52 JVM tests and lint/build verified; full isolated emulator suite OK (12 tests),
  including portrait action bounds with Pages open. Inspected compact-inline-controls.png.
  Final Save icon refined after screenshot; final build/lint rerun before deployment.
- Installed successfully on physical R52NB0BKGZK and opened with app data retained. Native instrumentation ran only on emulator-5580; physical pen feel remains for user feedback.


### October 21 — Manual settle, theme access and page gestures
- Renamed the explicit recognition action Settle ink, with an arrow-to-page icon.
  It appears only in Write with Manual settle enabled. Manual moved into Timing;
  a bottom note says Auto settle disabled. Recovery disk saving always continues.
  Returning to automatic mode schedules pending recognition again.
- Added sun/moon theme toggle next to the top-right gear; theme changes save and
  preserve the current page/ink through Activity recreation.
- Moved Notebooks back into the main header so collapsing Pages cannot hide it.
  Full-row direct dragging now reorders with a smaller movement threshold. Drag
  explicitly cancels the pending long press; a stationary hold instead opens an
  anchored two-icon Rename/Delete popup. Delete retains writing in trash and
  opens another active page (or creates a blank one if none remain).
- User further renamed the modes Freehand / Type. Kept internal mode-state keys
  compatible, styled Type as double-spaced serif with wider manuscript margins,
  and removed visible date ranges while retaining timestamp metadata.
- Removed the redundant library snapshot at drag start; drop still saves order.
  Pen preset changes now update selection in place, preserving control focus.
- Final build/lint and 52 JVM checks passed. Full native suite OK (13 tests),
  including full-row touch drag/single marker/persistence, long-press Rename/Delete,
  back with hidden sidebar, Manual visibility, theme recreation, retained ink/style,
  and double-spaced Type keyboard geometry in both orientations. Inspected current
  page-actions.png and type-manuscript.png. Test instrumentation ran only on
  emulator-5580. Installed on physical R52NB0BKGZK successfully and opened with data
  retained. Physical pen feel remains for user feedback. Windows/export unchanged.


### October 21 — quiet Freehand paragraph feedback
- Removed the Paragraph N heading from the excerpt and the new-paragraph toast.
  Inline ¶ markers remain preview-only; stored text, paragraph undo/anchors and
  screen-reader announcements retain their existing behaviour.
- Build, lint and 52 JVM checks passed. Updated native assertions for the excerpt; native instrumentation was not rerun for this presentation-only change. Installed successfully on R52NB0BKGZK and opened with app data retained.


### October 21 — sidebar-owned toggle
- Moved ☰ into the Pages header beside its title. Collapsing Pages moves the same
  control to the far-left main header so it can reopen the sidebar; Notebooks Back
  remains visible. Reopening returns the toggle to Pages. Rotation state retained.
- Build/lint and 52 JVM checks passed, including sidebar collapse/reopen and Back visibility. Native instrumentation not rerun for this layout-only move. Installed successfully on R52NB0BKGZK and opened with app data retained.


### October 21 — collapsible controls and preceding-only preview
- Added centred down-chevron to collapse controls and their open panel. Compact
  footer keeps Freehand/Type and an up-chevron; Manual settle action/warning stay
  available. Healthy status text hides, while save errors remain visible. Seals
  partial ink before resize. Collapsed state survives page switches/recreation.
- Freehand excerpt now shows only up to 100 preceding Unicode code points, with
  existing preview paragraph marks and no synthetic cursor or following text.
  Empty preceding context hides the preview; stored prose/anchors are unchanged.
- Build/lint and 52 JVM checks passed. Full isolated emulator suite OK (13 tests), including collapse across recreation, Manual action retention, expansion, ink recovery, sidebar gestures and keyboard layout. Inspected collapsed-controls.png and preceding-preview.png. Installed successfully on R52NB0BKGZK and opened with data retained; physical pen feel not claimed.


### October 21 — anchored controls, finger history, notebook shelf and calmer preview
- Chevron stays at the right of the bottom bar in expanded/collapsed states.
  Timing adds a persisted Show Freehand preview option. Preview uses a stable
  three-line area and short recognition-update fade; direct editing feedback stays
  immediate. Hiding removes that area; pending animations cancel on new context.
- Finger-only short stationary two/three-touch chords undo/redo on ink paper.
  Rejects pen-mixed/recent-pen input, large contacts, motion/history samples, holds,
  cancellation, fourth fingers and lifting/readding. Rebinding resets the finger gesture tracker.
  Stylus drawing remains pressure sensitive and finger strokes never create ink.
- Replaced library button list with responsive coloured notebook covers, spine,
  bookmark, page count and current-book indicator. Long press Rename/Delete popup.
  Delete confirms and moves whole notebook to durable recoverable trash; restore
  is available from the picker. New optional book trash metadata defaults false
  for existing files, survives copies, and selection skips trashed books.
- Build/lint and 56 JVM tests passed; full isolated native suite OK (14 tests),
  including finger undo/redo with stored stroke appearance, notebook rename/trash/
  restore/reload, preview preference recreation, collapse, page drag and keyboards.
  Inspected notebook-shelf.png and right-chevron-preview.png. Physical gesture feel
  remains for user feedback; instrumentation ran only on emulator-5580.
- Installed successfully on R52NB0BKGZK and opened with existing data retained. Windows app and export/sync features unchanged.


### October 21 — more conservative palm rejection for history gestures
- User reported occasional palm-triggered undo. Added actual stylus/eraser hover
  tracking and a 450ms contact/hover exit guard. Hiding the ink view releases stale
  proximity state while retaining the quiet period; mixed/resting contact sequences
  stay invalid until lifted and restarted.
- Tightened travel to 8dp, contact major axis to 22dp, separation to at least 16dp,
  chord assembly to 100ms, whole tap to 280ms, release spread to 90ms, and minimum
  full-chord overlap to 30ms. Android FLAG_CANCELED also rejects the entire chord.
- Build/lint and 59 JVM checks passed, including hover/cooldown, broad/clustered/
  cancelled contacts, movement, pen overlap and deliberate two/three-finger taps.
- Focused native ink/history/recreation check passed (1 test) on emulator-5580; full native suite not repeated for this change. Installed on R52NB0BKGZK successfully with writing retained. Actual Samsung/Staedtler palm rejection still requires user testing; no flawless/physical validation claim.


### October 21 — cleaner chevron and smaller notebook covers
- Replaced text chevrons with rounded-stroke vector icons in the same right-hand
  touch target. Reduced cover height from 220dp to 176dp, title size from 24sp to
  20sp, and grid target width from 280dp to 200dp. Current-book label shortened to
  CURRENT to fit compact covers; title wrapping and long-press actions retained.
- Build/lint and 59 JVM checks passed.
- Focused native notebook picker/actions/preference check passed (1 test). Inspected smaller-notebook-shelf.png; full native suite not repeated for this presentation change. Installed on R52NB0BKGZK successfully with writing retained.


### October 21 — recognition must not cut the ink fade short
- User reported abrupt handwriting disappearance. Confirmed active notebook uses
  4800ms fade; syncPending was recycling/removing recognized rasters immediately.
- Recognized raster layers now retire visually through their existing fade clock.
  Model recognition/text persistence remain independent. Manual committed ink starts
  its fade after recognition rather than using the stale pre-recognition seal time,
  and waits for durable saving. Mixed recovered rasters keep their pixels rather
  than abruptly redrawing recognized groups away. History/rebind clear layers as before.
- Build/lint and 60 JVM checks passed, including recognition during an existing fade,
  no clock restart on refresh, Manual long recognition, and delayed saving. Focused
  native pixel-contrast check passed (1 test) for gradual intermediate opacity and
  completed automatic/Manual fades. Full native suite not repeated. Tests ran only
  on emulator-5580; actual tablet fade feel remains for user verification.
- Installed successfully on R52NB0BKGZK and opened, retaining notebook data and configured timers.


### October 21 — remove preview flashing
- User confirmed ink fade fix, but disliked preview flashing on recognition.
  Removed the preview dim/fade animation and animation-context listener. Text
  updates only when changed, at full opacity, in its existing stable-height area.
  Added a regression assertion covering immediate and delayed opacity after model
  notifications. No ink-raster fade or notebook data changes.
- Build/lint and 60 JVM checks passed, including preview opacity regression. Native instrumentation not repeated for animation removal. Installed successfully on R52NB0BKGZK with writing/timer settings retained.


### October 21 — remove routine status footer
- Removed normal save/recognition/pending-group footer text from desk and library.
  Writing settings now contains live status details. A save failure alone shows a
  short warning directing to Settings; detailed error/retry remain available there.
  Settings details update with model/save notifications and detach on dismissal.
- Build/lint and 60 JVM checks passed, including hidden healthy status, visible
  failure and dismissal after recovery. Native suite not rerun for status relocation.
- Installed successfully on R52NB0BKGZK and opened with writing retained.


### October 21 — fully collapsible, movable controls palette
- Replaced partial footer collapse with complete palette hiding, including mode
  switch and Manual controls/warning, per the user's latest request. A separate
  movable restore handle remains; gear menu can Show/Hide or Dock at bottom.
- Added ControlDock page/overlay container and drag grip. Default dock at bottom;
  dragging floats the palette, bottom-edge release docks again. Collapsed handle
  is draggable. Saves normalized bottom-right anchor/dock/hidden state to local
  preferences; clamps to current page bounds during sidebar/keyboard/rotation.
  Adjustment trays remain attached above the toolbar's anchored bottom edge.
- Drag input transfers to the stable overlay surface before reparenting, so the
  palette follows the complete gesture rather than losing touch after undocking.
  Ink is sealed before movement/resize; page and stroke models remain unchanged.
- Floating width is recalculated during measurement and positions align to whole
  pixels. Native checks cover complete drag distance and every action's visible
  bounds after portrait rotation, plus restore-handle movement and bottom docking.
- Build/lint and 60 JVM checks passed. Full isolated native suite OK (16 tests),
  including floating/collapse/dock/recreation/rotation with pending ink, gesture
  history, actual recognition, gradual fading, recovery, pages and keyboard bounds.
  Inspected floating-controls.png and fully-hidden-controls.png. Instrumentation
  ran only on emulator-5580; physical feel remains for user feedback.
- Installed successfully on R52NB0BKGZK and opened with notebook data retained. Windows and export/sync features unchanged.
