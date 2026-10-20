# Invisible Ink

Android tablet development is on the `android` branch, in [Android](Android/README.md).
See [the Android plan](ANDROID_PLAN.md) for progress and remaining work. The Windows
app below remains separate.

A local Windows writing desk: warm paper, pressure-sensitive pen strokes, an inkwell, and words that slowly sink out of sight. Choose a book from your private library, then write in its chapter or section tabs. **Write** lets you write; **Read** brings that section back with dates quietly in the margin.

## Open the app

Double-click **Launch Invisible Ink.cmd**, or open **release → InvisibleInk-v25 → InvisibleInk.exe**. Close any earlier version first. The title bar should say **Invisible Ink · v25**. Keep the files in the release folder together. This portable build uses the .NET 8 Desktop Runtime already installed on this computer. Writing and recognition work without an account, server, subscription, or internet connection.

The slim title bar matches the writing desk. Drag its empty area to move the window, double-click it to maximize or restore, or use the minimize, maximize/restore, and close buttons. Window resizing and Alt+F4 remain available. Closing still waits for any recognition to finish and saves pending handwriting.

## Your library, books, and sections

The app opens to a library of cloth-style book covers. Click a cover once to open its book. The **Open book** button also opens the selected cover using the keyboard. **+ New book** adds a book; **Rename book** changes its name. Opening a book has a short slide-and-fade transition that follows Windows' animation preference. Animation ends before normal writing and adds no effects or caches to live ink.

Inside a book, tabs are numbered sections. **+ Section** adds an untitled section; **Title** opens an inline field. Enter or **Save** applies it; Escape or **Cancel** discards the edit. The title is optional: an untitled tab reads **Section 1**, while a titled tab reads **1. Opening**. Book names also use inline editing. New books start with one untitled section.

**Drag a section tab** to move it before or after another; a gold edge marks the insertion point. Drag near either end of the tab strip to scroll it. With a tab focused, **Alt+Left / Alt+Right** also moves it. Positions renumber after a move. Each section retains a permanent ID regardless of its position or title. Saved section order is the basis for future compilation/export.

**Move to trash** removes the current section from the tabs, preserving its permanent ID, text, date annotations, and unfinished handwriting. **Trash** at the top of the book opens the restore panel. **Restore** reopens the section and normally returns it to its former position; if the book has fewer sections now, it returns at the nearest available position. Trash is separate for each book and is retained across restarts. Removing the only section leaves a new blank section. There is no automatic expiry or permanent-delete button.

**‹ Library** saves unfinished handwriting and returns to the book covers. Each book remembers its selected section and timing settings.

1. Connect your Intuos Pro. Enable **Use Windows Ink** in Wacom Tablet Properties, and map the pen to the monitor with the app.
2. Select **Write** and write on the paper. The app accepts pen pressure and, by default, mouse input for trying it out. Touch drawing is ignored. **Pen only** in Settings ignores mouse drawing too.
3. All current ink stays visible as you write. After the **Idle delay** (3 seconds by default), that group begins fading together. Every new stroke before that pause restarts the wait. The slider below the paper adjusts the delay from **instant to 5 seconds**, in 0.1-second steps.
4. The **Fade duration** slider below the paper adjusts the next group's fade from **instant to 5 seconds**, in 0.1-second steps, with 0.3 seconds as the default. Zero means instant. Changing it does not restart a fade already in progress. This update resets older timing preferences once to a 3-second idle delay and a 0.3-second fade; subsequent slider choices, including zero, are preserved. Start another group while the previous one fades. Recognition runs asynchronously through the local Windows handwriting engine.
5. Select **Read** to see the entire section, with dates and writing-time ranges in the left margin. Read lays out normal paragraphs across the available page width, with date annotations in the margin. Resizing reflows the text, without adding newlines to the saved file. Deliberate paragraph breaks are preserved. Both Read and Mix support keyboard editing, selection, cut, copy and plain-text paste. Typing autosaves after a brief pause; leaving the section or closing also saves.

Date records are broad: successive writing groups on the same day extend the day's record, including its first and last writing timestamps. Typing and recognition keep date annotations attached to their surviving text passages as edits move or split them. New inserted passages receive the current date, and adjacent ranges from the same day are combined. Dates are drawn outside the editable prose and never enter copied text. An inactivity pause does not create an entry or a new metadata record. A different day starts another date annotation within the same continuous reading view.

**Save ink** recognizes and clears pending handwriting. Ink is inserted at the position captured when that handwriting began, even if you subsequently move the cursor or edit elsewhere. Edits before that destination move it with the surrounding passage; deleting across it retains the ink at the surviving boundary. An amber “ink” marker shows pending destinations in Read and Mix. Multiple destinations are recognized as separate groups. The pen's eraser end can erase unprocessed ink.

**Undo / Redo** share one history for typing, paste, paragraph breaks, ink strokes, erasing and recognition. Undoing recognition brings its handwriting back with its insertion destination intact; restored ink waits for an explicit Save ink or further writing before automatic recognition resumes. History retains up to 100 recent edit groups in the active section and resets when changing sections or restarting. Rapid adjacent typing is grouped; paste and paragraph actions remain separate steps.

The writing surface is reusable as words disappear; it is not an infinitely scrolling canvas. The reading view scrolls through the whole section. A single compact bar below the paper contains Write/Mix/Read, Manual, the idle/fade sliders, Paragraph, Undo, Redo, Save ink, status, ¶, Paper and Zen. The sliders control idle delay and fade duration during writing; values apply immediately and are stored per book when writing or leaving the desk. Settings contains pen width, recognition language, and the reading font (typewriter or Segoe Print).

**Manual** keeps ink visible indefinitely and pauses automatic recognition. Choose **Save ink** (Ctrl+S) when ready to recognize and clear it. Switching views and inserting a paragraph do not process pending ink. Completed strokes are still saved for recovery while waiting. Turning Manual on restores any ink that has faded but has not yet been recognized. Turning it off resumes the selected idle delay.

**Mix** gives most of the workspace to saved text, with a compact handwriting area underneath, immediately above the toolbar. Drag the horizontal divider to adjust the input height. Its text display matches Read: the same font, paper, paragraph layout, section heading, word count and timestamps in the margin. It refreshes after each successful recognition or paragraph insertion, and switching between Read and Mix preserves the reading scroll position where space allows. Both text views edit the same document; unrecognized ink appears as text after recognition. Read opens the full reading page; Write opens the full handwriting canvas; Mix opens the stacked text and ink layout. Selecting a mode again keeps that mode open. **¶** shows or hides paragraph marks in both reading views, without adding symbols to the saved file. Read and Mix share a movable text cursor and selection, including when the pen or toolbar has focus. Switching views keeps the insertion point. Write shows the surrounding sentence with a **Go to end** button; that button moves only the cursor, never the destination of ink already written. Paragraph inserts the same newline as Enter at the cursor, immediately, without saving or clearing ink. The cursor is a visual marker, never part of the saved text. These view preferences are remembered per book.

| Shortcut | Action |
| --- | --- |
| Ctrl+S | Save text and recognize pending ink |
| Ctrl+Z | Undo the latest edit or ink action |
| Ctrl+Y | Redo |
| Ctrl+Enter | Start a paragraph |
| F11 | Toggle full-screen zen writing |
| Escape | Exit zen |
| Alt+Left / Alt+Right | Move the focused section tab |

Recognized handwriting rows are joined with spaces, including across automatic saves. Reaching the edge of the paper does not insert a paragraph. Choose **Paragraph** (or **Ctrl+Enter**) for an intentional paragraph break. Paragraph operates independently of pending ink. Enter in the text editor and Paragraph both insert one newline; repeat for a blank line. Paste preserves intentional newlines. Existing saved text is not reformatted simply by opening a view.

Automatic saving leaves toolbar buttons visually steady and does not cycle through recognition/saved labels. Actions that would interrupt recognition stay blocked until it finishes; errors and recovered ink still show a notice.

At **0 s idle**, completed ink begins fading on the next available timer tick after pen-up. Fading and recognition are separate: recognition waits for at least **3 seconds without writing** (or the idle delay if longer), so pen lifts within a word do not produce separate fragments. The hidden strokes remain in `pending.isf` until recognized. **Save ink** or **Ctrl+S** explicitly processes them sooner. Closing the app or switching sections preserves hidden pending strokes for recovery. The app checks the canvas's active stroke/capture state as well as preview events, so earlier strokes cannot settle while the next stroke is still being drawn. A fatal failure in the Windows recognition helper cannot terminate the writing window; pending ink remains journaled while a replacement helper retries. A repeated failure returns that ink to the canvas.

## Paper and zen mode

**Paper** in the bottom bar opens colour and ruling choices. Choose **Parchment**, **Ivory**, **White**, or dark **Slate**, independently of **Plain**, **Lined**, **Dots**, or **Grid**. Ink and reading colours adapt for contrast. Choices are saved per book. Unprocessed and recovered strokes adapt to the selected paper's ink colour for contrast, without changing their points or pressure.

**Zen** or **F11** opens full-screen writing, hiding the title bar, book navigation and section headers. The paper expands and the compact control bar stays available. **Exit zen**, **F11**, or **Escape** restores the previous window size or maximized state. Alt+Tab continues to work normally. The full-screen window uses the monitor bounds; normal maximizing continues to respect the taskbar. Mode changes are deferred while a pen stroke is active to preserve input.

## Existing writing and recovery

Versions 9–12 wrap version 8's existing tabs in **My book**, preserving their writing, date annotations, and pending ink. It does not reset those files. Any **Old format backup** from the earlier page/space reset stays separate and unchanged.

Completed strokes and their pending timestamps are saved locally. A stroke still being drawn has not yet been saved. If recognition fails, the handwriting returns to the live canvas. You can retry, choose another language, or use **Transcribe**. Recognition may make mistakes; correct its text directly in Read or Mix.

After recognition, successful text and metadata saves remove the processed ink from active recovery files. If you close with pending ink, it reappears when the notebook is opened. Only one normal app instance runs at a time to protect the files.

Text, date records, and the remaining ink use a write-ahead transaction. Interrupted saves recover without duplicating a phrase. If a save partially completes, writing pauses and the app asks you to close and reopen to finish recovery. Conflicting external edits are preserved and reported rather than silently replaced.

If no handwriting language is installed, add **Handwriting** under Windows Settings → Time & language → Language & region → the language's options, then restart the app. English (US) and English (Canada) recognizers were detected on this computer. There are no cloud models or image uploads; recognition uses the original pen-stroke geometry and pressure.

## Your files

Books live under **Documents\Invisible Ink**, using Windows' configured Documents location. **Your files** inside a book opens the current section folder. Names include a unique identifier so duplicate book or section titles are safe.

```
Documents/Invisible Ink/
  Recovery guide.txt
  Books/
    Book - My book--<id>/
      book.json
      settings.json
      section-order.json     # Section IDs in reading/compilation order
      pen-input-diagnostics.json
      Trash/                 # Complete removed section folders, named by ID
        <section-id>/
          trash.json         # Previous position, title and removal time
          writing.txt        # Prose remains readable in Notepad
          ...                # All other section files kept together
      Sections/
        Section - Notebook--<id>/
          notebook.json       # Section name and identity
          writing.txt         # This section's entire prose, in UTF-8
          sessions.json       # Passage dates and saved cursor/selection
          pending.isf         # Unprocessed handwriting, when needed
          pending-time.json   # Original timing and insertion destinations
          transaction.json    # Only during save recovery
  Old format backup/          # Earlier experimental files, if present
```

`section-order.json` is an ordered list of permanent section IDs. The one-based position in that list is the section number. `notebook.json` contains the permanent ID and optional title; neither changes when reordering. If an order file is missing, all sections remain recoverable and are listed alphabetically until reordered. Existing saved order is preserved on upgrade.

Existing section folder names may still begin with `Notebook -`; they are the same sections, preserved during the upgrade. Renaming one updates that prefix. `notebook.json` is retained as the section metadata filename for compatibility.

**Recover prose:** open a section's `writing.txt` in Notepad. No database, JSON, or app is required. **Back up or restore everything:** copy the entire **Invisible Ink** folder with the app closed, including any pending-ink or interrupted-save files. Reopen the relevant book and section to resume recovery. Date annotations are separate from your prose. Settings and pen timing diagnostics contain no prose.

Files are ordinary local files, not encrypted. If Windows redirects Documents into a sync service, that service may sync the folder.

## Development

Native WPF / C# on .NET 8, targeting Windows 10 build 19041 or newer and Windows 11. The `Related Projects` references are independent and unchanged.

```powershell
./Build.ps1          # Publish the portable release
./Build.ps1 -Test    # Integration checks, rendered previews, then publish
```

The first build restores Microsoft's Windows SDK reference package. Caches stay in `.packages` and `.build-home`. Another computer needs the .NET 8 Desktop Runtime and a handwriting language. This is an unsigned portable build without an installer or automatic updates.

`LibraryStore.cs` owns books and the upgrade from standalone tabs. `NotebookStore.cs` owns each book's continuous sections, daily metadata, readable folders, and recoverable saves. `HandwritingService.cs` sends local recognition requests to a hidden helper process over standard-input/output pipes. `RecognitionWorker.cs` hosts the helper, and `NativeHandwritingRecognizer.cs` keeps Windows ink objects on its STA dispatcher. No WinRT ink objects are created in the writing window process. Requests are serialized; a dead or timed-out helper is replaced and the same batch retried once before the app offers manual transcription. The helper shuts down with its parent. No recognition data is sent over a network. `InkFadeLayer.cs` uses one retained drawing per group, with composition animations for opacity and position. It avoids per-stroke redraws and a blank frame when fading starts. The live and fading layers exchange strokes in the same interface turn; settling does not rebuild the hidden reading view or resize the paper.

`ResponsiveInkCanvas.cs` captures stylus packets directly from routed pen events and draws through `LiveInkRenderer.cs`. Live rendering uses one fixed-size, pressure-sensitive pixel buffer. Each display frame paints only new segments and uploads their dirty region. It never accumulates vector drawing objects as a stroke grows. Image locks are nonblocking, and painting has a small per-frame work budget to avoid starving input. A separate list retains every original point and pressure value; it becomes a completed vector stroke on pen-up for recognition and recovery. There are no journal writes or recognition calls during the active stroke. Press-and-hold, flicks, and pen feedback gestures are disabled; promoted mouse events are ignored for pen input. Mouse fallback and erasing remain available.

The live ink tree has no bitmap effects or ancestor caches. Paper depth is a simple offset shape, and grain is a frozen texture tile. Earlier tests that only timed callbacks or rendered after the entire input loop did not establish responsiveness. Tests now stream 12,000 samples while allowing display frames throughout the stroke, including rendered checks at increasing lengths. They verify fixed raster memory and drawing-object counts, frame catch-up, complete point/pressure recovery, the pen-up handoff, erasing, routed mouse capture, and pen-only mode. These checks still do not measure physical Wacom-to-screen latency. Focused tests use the executable's `--pen-input-only` flag.

After pen-up, the app writes **Documents\Invisible Ink\Books\<book folder>\pen-input-diagnostics.json**. It retains timing summaries for up to eight recent completed strokes: sample and packet counts, event delivery age, processing time, and raster-frame work. It records no coordinates, handwriting, recognized text, or pressure samples, and does no file I/O for an in-progress packet. This log can distinguish input-queue delays from increasing drawing work if the tablet still feels slow. Nothing is uploaded.

Tests cover Unicode text, pressure recovery, interrupted text/metadata saves, external-edit conflicts, safe archival of the retired format, notebook folder renaming, repeated recognition with object cleanup, configurable idle and fade timing (including migration from older long fades), trash/restore with byte-preserved recovery files and pending ink, saved section ordering and routed drag-drop, inline title editing, monitor work-area bounds, rendered frames across the fade transition, book and section isolation, saving/restoring pending ink while switching books, shared keyboard editing and cursor selection, paragraph actions independent of ink, anchored recognition during typing and undo/redo, older pending-ink migration, and timestamp annotations outside editable text. Previews and results are in `.test-output`. Rendered checks cannot rule out every display-driver or tablet-specific artifact; the actual Wacom interaction still needs a hands-on trial.

Zero-idle checks exercise rapid live strokes with instant and 0.3-second fades, hold a stroke across recognition timer ticks, forcibly stop a helper while awaiting recognition, verify restart and serialized replies, and check that worker shutdown leaves no child process. Focused runs use the test executable's `--instant-stress` flag. These are simulated input tests, not a replacement for a physical Wacom trial.

Recognition accuracy checks write HELLO HELLO with 140 ms between individual strokes, verify zero-idle ink disappears between them, and require the saved phrase to exactly match whole-phrase recognition at both 0 s and 3 s idle. Before the batching fix, the zero-idle case produced punctuation instead. Focused runs use `--recognition-accuracy`.

Workspace layout checks verify text character positions at narrow and wide window sizes, preserved paragraph breaks, a one-row toolbar, all paper/ruling combinations, per-book preferences, full-monitor zen bounds and restoration to normal or maximized windows with pending handwriting intact. Previews are written alongside test results. Focused runs use `--workspace-layout`.
