# Invisible Ink Android plan

Target: Samsung Tab S7+ and Staedtler digital pen. Branch: android.
Windows baseline: abe52c3 on main. No GitHub publishing.

## Approach

Build a native Android app in Java, with a custom pen View and standard Android
controls. Keep it in Android/ beside the working Windows app. Use Google ML Kit
digital ink recognition with a downloaded English model; recognition then runs
on device. Keep original stroke points, pressure and timestamps until recognized
text and removal of pending ink have been saved together successfully.

## Milestones

- [ ] 1. Android project and reproducible local build; workspace-local tooling if needed.
- [ ] 2. Writing page: stylus-only input, pressure, historical samples, palm cancellation,
      idle delay and group fading. No recognition or disk work during a live stroke.
- [ ] 3. Persist completed pending strokes, atomic document saves, restore after process
      death and rotation. Never discard ink on recognition failure.
- [ ] 4. Offline recognition: explicit model download, availability/status, serialized
      recognition, stable insertion destinations, preserve new strokes during requests.
- [ ] 5. Library, sections, Write/Mix/Read, editable text, manual recognition, settings.
- [ ] 6. Meaningful automated checks, debug APK, install instructions and device checklist.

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
- Android tools (Java, Gradle, adb) were not found on PATH; usual Android installation
  directories and Android/Java environment variables were absent. Investigate local
  installations before downloading workspace-local tools.
- Native Android project scaffold started. No Android build or device test yet.
- Initial InkView captures stylus pressure and historical samples and previews fading.
  This is incomplete: current redraw scans all points, faded ink can reappear on new
  input, completed ink is not persisted, and per-pointer cancellation needs handling.
  Replace this preview with retained live/fading groups and bounded rendering before
  considering milestone 2 complete. UI explicitly says handwriting is not saved.

## Documentation

- https://developer.android.com/build/releases/agp-8-7-0-release-notes
  AGP 8.7 requires Gradle 8.9 and Java 17, supports compile SDK 35.
- https://developers.google.com/ml-kit/vision/digital-ink-recognition/android
  ML Kit digital ink 19.0.0, minimum API 23; explicit model management.
