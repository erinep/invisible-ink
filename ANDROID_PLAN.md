# Invisible Ink Android plan

**Current task:** the October 20–21 foundation review is tracked in
[ANDROID_FOUNDATION_PLAN.md](ANDROID_FOUNDATION_PLAN.md). Its scope and overnight
cutoff supersede the historical prototype stop instructions below.

Target: Samsung Tab S7+ and Staedtler digital pen. Branch: android.
Windows baseline: abe52c3 on main. No GitHub publishing.

## Approach

Build a native Android app in Java, with a custom pen View and standard Android
controls. Keep it in Android/ beside the working Windows app. Use Google ML Kit
digital ink recognition with a downloaded English model; recognition then runs
on device. Keep original stroke points, pressure and timestamps until recognized
text and removal of pending ink have been saved together successfully.

## Milestones

- [x] 1. Android project and reproducible local build; workspace-local tooling if needed.
- [x] 2. Prototype writing page: stylus-only input, pressure, historical samples, palm cancellation,
      idle delay and group fading. No recognition or disk work during a live stroke.
- [x] 3. Persist completed pending strokes, atomic document saves, restore after process
      death and rotation. Never discard ink on recognition failure.
- [x] 4. Offline recognition: explicit model download, availability/status, serialized
      recognition, stable insertion destinations, preserve new strokes during requests.
- [x] 5. Prototype library, sections, Write/Mix/Read, editable text, manual recognition, settings.
- [x] 6. Meaningful automated checks, debug APK, install instructions and device checklist.

## Acceptance checks

Build, lint and tests must actually run before claiming success. Test cancellation,
recognition failure, typing during recognition, changing sections while recognition
runs, lifecycle restoration, and saving before fading. Check both orientations and
tablet sizing. Physical pressure, pen latency, palm behaviour, Staedtler eraser and
handwriting accuracy require the user's tablet; label these unverified.

## Overnight scope

Work autonomously on reversible changes and local commits. Hourly continuation is
scheduled in this chat until 08:00 America/Toronto on October 20, 2026. Stop earlier
if a verified installable prototype is ready. Keep progress here for later runs.
Do not push, publish, overwrite Windows documents, or claim feature parity early.

## Progress

- Initial Windows source and tests committed; clean android branch created.
- Java 17, Gradle 8.9, SDK 35, platform tools, emulator and an API 33 Google APIs
  tablet image are installed under ignored .android-tools/. Gradle wrapper (with
  checksum) and Build-Android.ps1 are included for reproducible builds.
- Native library/books/sections, trash and restore, Write/Mix/Read, editable prose,
  paragraph insertion, timing settings, Manual mode, last-stroke undo and text share
  export are implemented. This is prototype feature coverage, not Windows parity.
- Ink rendering now uses incremental bounded rasters during a live stroke. Completed
  groups fade independently; new input does not resurrect previously faded ink.
  Original points, pressure and epoch timestamps remain in pending groups. Recovery
  and Manual mode re-render pending ink. Finger input and canceled pointers are ignored.
- Background snapshots commit all library state as one flushed atomic replacement.
  Asynchronous recognition batches same-destination groups, retains failures, rejects
  changed input, moves anchors with typing, and never removes later handwriting.
- Build-Android.ps1 -Verify passed: APK build, all 26 JVM/Robolectric checks and
  Android lint (0 errors; 3 notices about newer optional Android test-library versions).
- Five actual Android API 33 emulator tests passed: real SDK startup, editable UI and
  Activity recreation, partial live-stroke recovery, atomic disk reload, model download,
  native recognition of synthetic printed ink, full backup/import and rejection of
  an invalid import, and final visible pane/control bounds with the keyboard open
  in portrait and landscape. A separate native recognition test
  passed with Android reporting "Active default network: none". This is actual Android
  testing, not physical Samsung testing.
- Inspected .test-output/android/mix-landscape.png, captured from the actual emulator.
  Also inspected mix-landscape-keyboard.png and mix-portrait-keyboard.png. A native
  visible-bounds check caught clipping that measured-height-only checks missed;
  Workspace now measures both panes in one pass and the final views are unclipped.
  The toolbar uses warm colors and highlights the selected mode. Write hides the keyboard.
- Full library backup and additive backup import use Android's document picker.
  Plain UTF-8 text imports become new books. Original books and current selection
  are preserved, imported book/section IDs are renewed, and malformed backups are
  rejected before any library mutation. Transfer work survives Activity recreation.
- Automatic visual fades and automatic recognition now wait for durable save success.
  A save failure keeps current waiting ink visible and exposes a retry action.
- A desktop-JVM-only ML Kit VerifyError prevents directly initializing the optimized
  recognition SDK in Robolectric. UI simulations use TestApp; native integration is
  checked by DeviceSmokeTest on the emulator. Do not add a redundant MlKit.initialize
  call: the manifest provider already initializes it and a second call fails.

## Prototype handoff

The planned installable prototype milestone is complete. See ANDROID_HANDOFF.md
and release/InvisibleInk-Android-v0.1.0/InvisibleInk.apk. Stop the overnight
automation under its early-completion condition. This does not claim Windows feature
parity or successful physical Samsung/Staedtler testing.

## Optional follow-up work toward Windows feature parity

1. Add margin date annotations and shared undo/redo.
   Current dates are a section summary and
   Undo ink only removes unrecognized strokes.
2. Review extreme rapid input. At most six group
   rasters are retained; an oldest visual fade may end early at extreme input rates,
   with its original points still preserved. Recovery groups use one combined raster.
3. Add paper/font settings, a movable Mix divider, and optional migration of Windows
   metadata and unfinished Windows ink. Current Windows import is plain text.
4. Physical pen/accuracy checks are explicitly outstanding regardless of emulator
   test results. Publish nothing without a separate user request.

## Version 0.2 follow-up — October 20

Completed the user's requested dark mode, Write-mode excerpt (clarified from Read),
section rename/reorder and paragraph-button redesign. Device-wide dark appearance
is stored in preferences. Sections retain their permanent IDs and all data when
moved; trash is skipped. The bottom-right + Paragraph button provides a numbered
confirmation, accessibility announcement and tactile feedback. The excerpt shows
current paragraph and ¶ boundaries without adding preview symbols to prose.

Paragraph insertion seals the current ink group and keeps earlier pending groups
before the break; later input captures the caret after it. Recognition in flight
remains attached correctly. Keyboard Enter uses this rule too, and recognized line
wrapping is normalized to spaces. The compact keyboard layout temporarily hides
the duplicate heading/date summary to preserve a usable pen pane and the fixed button.

Verification: 33 unit/Robolectric checks, Android lint with no errors, successful
APK build and six passing API 33 native emulator tests. Upgrading over the first
draft preserved library data. Inspected the dark-write.png emulator capture and
checked both keyboard orientations. Package: release/InvisibleInk-Android-v0.2.0/.
No automation was restarted and no remote publishing was performed.

## Emulator notes

The local headless emulator currently runs as emulator-5580. Its AVD is
.android-tools/tablet-avd; AVD registration is in .android-tools/avd-home.
Set ANDROID_HOME and ANDROID_SDK_ROOT to .android-tools/sdk, ANDROID_AVD_HOME to
.android-tools/avd-home, and ANDROID_USER_HOME to .android-tools/android-user when
starting it. Use -avd invisible-ink-tablet -no-window -no-audio -no-snapshot
-gpu swiftshader -memory 2048 -cores 2 -port 5580. Wait for sys.boot_completed=1
before installing. SDK/image paths in config.ini are absolute to handle spaces.
Current logs: .android-tools/verification.log, instrumentation-build.log,
device-tests.log, offline-recognition-test.log, emulator.log. These logs and all
tools are ignored by Git. Emulator is shut down after this checkpoint; restart it
using the above settings for the next runtime check.

## Documentation

- https://developer.android.com/build/releases/agp-8-7-0-release-notes
  AGP 8.7 requires Gradle 8.9 and Java 17, supports compile SDK 35.
- https://developers.google.com/ml-kit/vision/digital-ink-recognition/android
  ML Kit digital ink 19.0.0, minimum API 23; explicit model management.
