# Invisible Ink for Android

Native tablet app targeting Samsung Tab S7+ with a Staedtler digital pen.
Windows remains separate and unchanged. Local work is on the android branch.

## Build and install

Use Java 17, Android SDK platform 35 and build tools. The Gradle 8.9 wrapper verifies
its distribution checksum. The project has an ignored workspace-local SDK/JDK.
Run `./Build-Android.ps1 -Verify` from the project root in PowerShell. It builds the
APK, runs JVM/Robolectric tests and Android lint. The APK is at
`Android/app/build/outputs/apk/debug/app-debug.apk`.

The archived v0.3 handoff copy (before the live USB toolbar updates) is `release/InvisibleInk-Android-v0.3.0/InvisibleInk.apk`.
Copy it to the tablet and open it in My Files. Install over the existing app to keep
its private library. Do not uninstall first. App identity and local debug signing key
are unchanged; this is a local test build, not a Play Store release.

## Writing and navigation

For direct USB testing, unlock the tablet and accept its USB debugging prompt.
Run `./Update-Tablet.ps1` from the project root to build, replace the installed app
with its data retained, and open it. With multiple devices, use `-Serial` to choose
the physical tablet. `-Verify` adds desktop tests/lint; `-SkipBuild` installs the
already-built APK. The helper never uninstalls or clears data. Native instrumentation
tests reset their test library and must not be run on a tablet containing real writing.

Create a named book from the library. Its optional first-page name defaults to
First page. Existing books, including untitled ones, are preserved.

Freehand provides the pen surface and a short excerpt of preceding text with inline paragraph marks. The preview has no cursor marker or following text; its fixed-height space keeps recognition updates from shifting the writing surface. Preview paragraph marks are not part of stored text.
A real switch between Freehand and Type labels changes modes. Type shows full editable prose: select a location or fix words there, then return
to Freehand to continue at that cursor. The Android Mix mode has been removed.

Pages appear in a left sidebar instead of tabs. Names wrap rather than squeeze
into narrow tabs. Tap a page to switch without rebuilding the writing surface.
Touch and drag anywhere on a page row to reorder; edge dragging scrolls the list. Long press opens a small Rename/Delete icon menu. Delete moves writing to recoverable trash. A single
horizontal insertion line shows the destination. Screen readers retain earlier/
later actions. + Add page stays at the bottom; ‹ Notebooks stays in the main header and returns to selection even with the sidebar hidden.
The ☰ button sits inside the Pages header and hides the sidebar. When collapsed, it moves to the far left of the main header to reopen Pages; Back stays available. Its state survives rotation. The sidebar
narrows in portrait. Storage still uses section IDs internally, preserving all writing.
The top-right gear includes Manage pages, recoverable trash/restore, model download,
other settings. A fresh blank page is created if the final active page is deleted. The sun/moon beside the gear switches day/night themes.

Fingers do not draw. Completed pen strokes save in the background. Settle ink explicitly
recognizes pending handwriting. Timing contains Manual settle and idle/fade
controls; the settle arrow appears only in Manual mode, with an Auto settle disabled note. Recovery saving remains automatic. Writing settings contains the English model download. Download once online; recognition then
runs on the tablet. Without the model, original ink remains available for later use.
Automatic recognition waits for a sufficient pen pause and successful saving.

+ Paragraph inserts an explicit, undoable break, shown by an inline ¶ in the excerpt, without a paragraph heading or popup.
Earlier pending ink stays before the break; subsequent ink follows it. Keyboard
Enter uses the same rule. Recognition line wrapping does not invent paragraphs.

Undo and Redo cover text edits, paragraphs, strokes, erasing and recognition. Undo
recognition restores original ink, pressure and insertion anchors. Restored history
pauses automatic recognition until new handwriting or an explicit Settle ink action.
An outstanding recognition result cannot overwrite an undo. History survives section
switching and Activity recreation during this app session. It resets after process
restart and is bounded to 60 actions per section with a text memory budget. Paste
and paragraph actions stay separate from ordinary coalesced typing.

A pen eraser tap removes the last unrecognized stroke; this is undoable, not spatial
erasing. Automatic strike-through deletion and paragraph inference are not enabled:
uncertain gestures must not discard writing. See ANDROID_CORRECTION_DESIGN.md.
No custom spellchecker, automatic rewriting or cloud service has been added.

## Bottom Write controls (current USB build)

The requested writing bar controls the pen, not word-processor formatting. It sits
at the bottom in Freehand mode: Settle ink (Manual only), Undo/Redo, + Paragraph, Idle/Fade timing,
Pen width and Ink colour. The clock opens an attached panel with Idle/Fade sliders and current
seconds. Pen offers Thin/Medium/Thick and Auto/Blue/Teal/Red/Purple swatches.
Icon actions stay visible without horizontal scrolling. Read keeps the labeled mode
switch and Undo/Redo, without pen-only controls or the former formatting toolbar.

Width/colour preferences are remembered on this device and apply to new strokes.
Each stroke retains its width, colour, pressure and points for undo and recovery;
changing preferences does not recolour existing ink. Auto follows the paper theme.
Older stroke data defaults to regular width and Auto. Recognition still uses raw
points rather than visual appearance. Existing character-format ranges from the
previous build continue to display and save; removing their toolbar does not strip
formatting or rewrite text. Current version remains 0.4.0 / code 4.

## Recovery and boundaries

The app's private versioned library JSON includes text, dates, settings, trash and
pending ink points/pressure/times. Saving flushes a new snapshot and atomically
replaces the committed file. Recognized text and removal of captured ink commit
together. Failed/empty recognition preserves ink. Corrupt libraries are reported
and preserved instead of silently reset. Date ranges remain metadata; Read shows
a section date summary rather than margin annotations.

Ordinary app pause/rotation preserves a partial stroke. Abrupt process loss during
a live stroke can lose samples not yet saved. Fading uses bounded raster layers;
an oldest visual fade can end early under extreme input, while raw ink is retained.

Export/import menus are hidden while the core writing structure is being refined.
Existing transfer implementation and recovery tests remain in the source. There is
no new export, Google Drive, sync or publishing work in this pass.

## Verification and remaining physical checks

See ANDROID_FOUNDATION_PLAN.md for exact checkpoints and ANDROID_HANDOFF.md for
current handoff evidence. JVM UI tests use a recognition test double; actual ML Kit
startup/recognition is verified separately on an API 33 Android emulator with native
instrumentation. DeviceSmokeTest creates test content and is for test devices only.
Its model needs internet on first download. It covers naming, sections/trash/restore,
settings, pressure, partial-stroke recovery, actual recognition, undo races, saving,
recreation, hidden transfer data safety and visible keyboard layouts in both orientations.

Emulator tests cannot establish Samsung/Staedtler pressure feel, palm behavior,
latency or accuracy on natural handwriting. On the Tab S7+, try natural cursive,
palm resting on paper, quick lettering, long strokes, zero/three-second idle delays,
Manual mode, offline recognition after download, pending ink while typing elsewhere,
rotation/reopening, undo/redo, and the pen's eraser if fitted. Check Samsung keyboard
sizing in both orientations. Windows ink/metadata migration, margin dates and more
paper/font options remain outside this foundation pass.

The bottom bar now uses accessible icon buttons (long press for labels). The clock opens Idle/Fade sliders directly above the bar; the pen opens width presets and colour swatches in the same attached panel. Tap the icon again or × to close. Essential actions stay visible without horizontal scrolling, including in portrait with Pages open.

Type mode uses double-spaced serif text and manuscript margins, without visible timestamps. Stored writing timestamps are retained. Freehand keeps the excerpt and pen surface.

Use the right-hand chevron to hide the entire bar and close its adjustment panel. A small movable up-chevron restores it. Collapse state survives page changes and rotation; save errors remain visible.

The notebook picker is a shelf of coloured covers with bookmarks, page counts and a current-notebook marker. Tap a cover to open it; long press for Rename/Delete. Delete moves the whole notebook into recoverable Notebook trash, including its ink and pages.

On the Freehand paper, two-finger tap undoes and three-finger tap redoes. Short stationary finger-only taps count; drags, cancelled sequences, large contacts and touches during/recently after pen input do not. Toolbar history controls remain available.

Timing includes Show Freehand preview, remembered on this tablet. The preview keeps a fixed height and updates text at full opacity without flashing or moving the writing surface. Hide it there for an uninterrupted page.

Finger history taps are blocked while the pen hovers over the paper and for about half a second after pen contact/hover ends. Lift the pen clear, then tap fingers together briefly. Broad or closely clustered contacts, motion, rolled/slow releases and Android-cancelled touches are rejected. The toolbar Undo/Redo buttons remain immediate.

Notebook covers use a compact responsive grid; the toolbar chevron is a rounded vector icon with a fixed touch target.

Recognition commits text independently of the visible raster: recognized ink finishes its configured fade rather than vanishing when recognition returns. Manual Settle ink also fades after successful recognition and saving.

Preview text updates in place at full opacity; its former dim/fade animation has been removed. Handwriting ink fading is separate.

Routine save/recognition/pending-ink status is shown in Writing settings rather than below the page or notebook shelf. A save failure still raises a brief visible warning, with details and Retry saving in Settings.

The chevron now hides the entire controls palette, including mode switch and Manual settle controls. A small movable up-chevron restores it. Drag the ≡ grip at the left of the expanded bar to float the palette nearer your writing; drag the restore handle when collapsed. Drop near the bottom edge to dock. Position and collapsed state are remembered, and floating controls stay within the page when its size changes. The gear menu offers Show/Hide controls and Dock controls at bottom as recovery/reset actions. In Manual mode, reopen the controls to settle ink.
