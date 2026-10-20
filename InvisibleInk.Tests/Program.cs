using System.IO;
using System.Text.Json;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Ink;
using System.Windows.Input;
using System.Windows.Media;
using System.Windows.Media.Imaging;
using System.Windows.Threading;
using System.Windows.Documents;
using InvisibleInk;

internal static class Program
{
    private static readonly List<string> Report = [];
    private static string output = "";
    [STAThread]
    private static int Main(string[] args)
    {
        if (args.Contains("--recognition-worker")) return RecognitionWorker.Run();
        output = Path.GetFullPath(args.FirstOrDefault(a => !a.StartsWith("--")) ?? ".test-output");
        Directory.CreateDirectory(output);
        var app = new App { OpenMainWindowOnStartup = false };
        app.InitializeComponent(); app.ShutdownMode = ShutdownMode.OnExplicitShutdown;
        app.Startup += async (_, _) =>
        {
            var exit = 0;
            try
            {
                if (args.Contains("--document-editing"))
                    foreach (var line in await DocumentEditingChecks.Run(Path.Combine(output, "editing-" + Guid.NewGuid().ToString("N")))) Log(line);
                else if (args.Contains("--mode-navigation"))
                    foreach (var line in await ModeNavigationChecks.Run(Path.Combine(output, "modes-" + Guid.NewGuid().ToString("N")))) Log(line);
                else if (args.Contains("--writing-workflow"))
                    foreach (var line in await WritingWorkflowChecks.Run(Path.Combine(output, "workflow-" + Guid.NewGuid().ToString("N")))) Log(line);
                else if (args.Contains("--workspace-layout"))
                    foreach (var line in await WorkspaceLayoutChecks.Run(Path.Combine(output, "layout-" + Guid.NewGuid().ToString("N")))) Log(line);
                else if (args.Contains("--recognition-accuracy"))
                    foreach (var line in await RecognitionAccuracyChecks.Run(Path.Combine(output, "accuracy-" + Guid.NewGuid().ToString("N")))) Log(line);
                else if (args.Contains("--instant-stress"))
                    foreach (var line in await InstantIdleChecks.Run(Path.Combine(output, "instant-" + Guid.NewGuid().ToString("N")))) Log(line);
                else if (args.Contains("--pen-input-only"))
                    foreach (var line in await PenInputChecks.Run(Path.Combine(output, "pen-" + Guid.NewGuid().ToString("N")))) Log(line);
                else await Run();
            }
            catch (Exception ex) { Log("FAIL: " + ex); exit = 1; }
            File.WriteAllLines(Path.Combine(output, "results.txt"), Report);
            app.Shutdown(exit);
        };
        return app.Run();
    }
    private static void Log(string line) { Report.Add(line); Console.WriteLine(line); }
    private static void Check(bool condition, string name)
    { if (!condition) throw new Exception(name); Log("PASS: " + name); }
    private static async Task Run()
    {
        var root = Path.Combine(output, "library-" + Guid.NewGuid().ToString("N"));
        var library = new LibraryStore(root);
        var book = library.GetBooks().Single();
        var store = library.OpenBook(book);
        var notebook = store.CreateNotebook("The writer’s notebook / draft");
        var dir = store.OpenNotebook(notebook).Directory;
        Check(store.GetNotebooks().Single() == notebook && !Directory.Exists(Path.Combine(dir, "pages")) && !Directory.Exists(Path.Combine(dir, "space")), "One named folder per notebook, without pages or spaces");
        var renamed = store.RenameNotebook(notebook, "Renamed / draft");
        Check(store.NotebookDirectory(renamed) != dir && File.Exists(NotebookStore.TextPath(store.NotebookDirectory(renamed))), "Renaming updates the readable folder and preserves writing");
        notebook = store.RenameNotebook(renamed, notebook.Title);
        dir = store.NotebookDirectory(notebook);
        var strokes = Hello();
        store.SavePending(dir, strokes);
        Check(store.ReadPending(dir).Count == strokes.Count, "Pending strokes survive restart");
        Check(Math.Abs(store.ReadPending(dir)[0].StylusPoints[0].PressureFactor - 0.65) < 0.02, "Pen pressure survives recovery");
        store.Commit(dir, "", "Hello, paper.\nCafé — 你好\n", new());
        Check(store.ReadText(dir).Contains("Café — 你好") && store.ReadPending(dir).Count == 0 && !File.Exists(Path.Combine(dir, "pending.isf")), "UTF-8 text saved and recognized ink removed");
        var before = store.ReadText(dir); var after = before + "Recovered exactly once.\n";
        var transaction = JsonSerializer.Serialize(new { Before = before, After = after, PendingInk = "" });
        File.WriteAllText(Path.Combine(dir, "transaction.json"), transaction);
        Check(store.ReadText(dir) == after, "Crash before text write replays the transaction");
        File.WriteAllText(Path.Combine(dir, "transaction.json"), transaction);
        Check(store.ReadText(dir) == after, "Crash after text write does not duplicate recognition");
        File.WriteAllBytes(Path.Combine(dir, "pending.isf"), []);
        Check(store.ReadPending(dir).Count == 0, "Interrupted empty-ink cleanup can be reopened");
        var conflict = false;
        try { store.Commit(dir, "outdated text", "overwrite", new()); } catch (IOException) { conflict = true; }
        Check(conflict && store.ReadText(dir) == after, "External edits are protected from stale appends");
        File.WriteAllText(Path.Combine(dir, "transaction.json"), JsonSerializer.Serialize(new { Before = "old", After = "other", PendingInk = "" }));
        conflict = false; try { store.Recover(dir); } catch (IOException) { conflict = true; }
        Check(conflict && File.Exists(Path.Combine(dir, "transaction.json")) && File.ReadAllText(Path.Combine(dir, "writing.txt")) == after, "Conflicting recovery preserves both user text and transaction");
        File.Delete(Path.Combine(dir, "transaction.json"));
        store.SavePending(dir, strokes);
        var interrupted = false;
        var recovered = after + "A real interrupted save.\n";
        using (var locked = new FileStream(Path.Combine(dir, "pending.isf"), FileMode.Open, FileAccess.Read, FileShare.Read))
        {
            try { store.Commit(dir, after, recovered, new()); }
            catch (Exception ex) when (ex is IOException or UnauthorizedAccessException) { interrupted = true; }
            Check(interrupted && File.Exists(Path.Combine(dir, "transaction.json")), "A failed ink-file replacement retains the write-ahead transaction");
        }
        Check(store.ReadText(dir) == recovered && store.ReadPending(dir).Count == 0, "Real partial commit recovers with no lost or duplicated text");
        after = recovered;
        var invalid = false;
        try { store.OpenNotebook(new NotebookInfo("../escape", "bad")); } catch (InvalidDataException) { invalid = true; }
        Check(invalid, "Invalid notebook paths rejected");
        var space = store.OpenNotebook(notebook);
        Check(space.Text == after, "Reopening preserves the single canonical text file");
        var (externalText, externalMetadata) = NotebookStore.AppendWriting("Text edited outside the app.", space.Metadata, "New writing.", DateTimeOffset.Now, DateTimeOffset.Now);
        Check(externalMetadata.Sessions[0].Started is null && NotebookStore.SessionsMatch(externalText, externalMetadata.Sessions), "External text edits are preserved without assigning inaccurate date stamps");
        dir = space.Directory; after = space.Text;
        var tomorrow = new DateTimeOffset(2025, 12, 31, 20, 30, 0, TimeSpan.FromHours(-5));
        var (nextText, nextMetadata) = NotebookStore.AppendWriting(after, space.Metadata, "A new day's writing.", tomorrow, tomorrow.AddMinutes(12));
        store.Commit(dir, after, nextText, new(), nextMetadata);
        var (sameDayText, sameDayMetadata) = NotebookStore.AppendWriting(nextText, nextMetadata, "Another thought.", tomorrow.AddHours(1), tomorrow.AddHours(1));
        Check(sameDayMetadata.Sessions.Count == nextMetadata.Sessions.Count && sameDayMetadata.Sessions[^1].Ended == tomorrow.AddHours(1), "Short writing bursts extend one daily record rather than creating entries");
        var metadataFailure = false;
        using (var locked = new FileStream(Path.Combine(dir, "sessions.json"), FileMode.Open, FileAccess.Read, FileShare.Read))
        {
            try { store.Commit(dir, nextText, sameDayText, new(), sameDayMetadata); }
            catch (Exception ex) when (ex is IOException or UnauthorizedAccessException) { metadataFailure = true; }
            Check(metadataFailure && File.Exists(Path.Combine(dir, "transaction.json")), "Interrupted metadata save retains a recovery transaction");
        }
        Check(store.ReadText(dir) == sameDayText && NotebookStore.SessionsMatch(sameDayText, store.ReadMetadata(dir).Sessions), "Text and date metadata recover together after an interrupted save");
        after = sameDayText;
        var legacyRoot = Path.Combine(output, "legacy-" + Guid.NewGuid().ToString("N"));
        var legacyId = Guid.NewGuid().ToString("N");
        var legacyDir = Path.Combine(legacyRoot, legacyId, "pages");
        Directory.CreateDirectory(legacyDir);
        File.WriteAllText(Path.Combine(legacyDir, "page.txt"), "Old experiment");
        var resetStore = new NotebookStore(legacyRoot);
        Check(resetStore.GetNotebooks().Count == 0 && File.ReadAllText(Path.Combine(legacyRoot, "Old format backup", legacyId, "pages", "page.txt")) == "Old experiment", "Old format is archived intact and the new library starts fresh");
        Check(new NotebookStore(legacyRoot).GetNotebooks().Count == 0, "Restarting an archived library is safe and repeatable");
        var version8Root = Path.Combine(output, "v8-" + Guid.NewGuid().ToString("N"));
        var version8 = new NotebookStore(version8Root);
        var oldTab = version8.CreateNotebook("An existing section");
        var oldTabDir = version8.OpenNotebook(oldTab).Directory;
        version8.Commit(oldTabDir, "", "Keep this writing.\n", new());
        var originalPeriod = new InkPeriod(DateTimeOffset.Now.AddMinutes(-1), DateTimeOffset.Now);
        version8.SavePending(oldTabDir, strokes, originalPeriod);
        var upgraded = new LibraryStore(version8Root);
        var upgradedStore = upgraded.OpenBook(upgraded.GetBooks().Single());
        var restored = upgradedStore.OpenNotebook(upgradedStore.GetNotebooks().Single());
        Check(restored.Text == "Keep this writing.\n" && restored.Pending.Count == strokes.Count && restored.Period == originalPeriod, "Existing tabs become sections in one book without losing text, ink or timestamps");
        Check(new LibraryStore(version8Root).GetBooks().Count == 1 && !Directory.Exists(Path.Combine(version8Root, "Notebooks")), "Book migration is repeatable without duplicate books or sections");
        var orderRoot = Path.Combine(output, "order-" + Guid.NewGuid().ToString("N"));
        var orderStore = new NotebookStore(orderRoot);
        var orderA = orderStore.CreateNotebook("Zulu");
        var orderB = orderStore.CreateNotebook("");
        var orderC = orderStore.CreateNotebook("Alpha");
        var originalDirectory = orderStore.NotebookDirectory(orderA);
        orderStore.SavePending(originalDirectory, strokes);
        Check(orderStore.GetNotebooks().Select(s => s.Id).SequenceEqual(new[] { orderA.Id, orderB.Id, orderC.Id }), "Section numbering follows creation order rather than alphabetical titles");
        orderStore.ReorderSections(new[] { orderC.Id, orderA.Id, orderB.Id });
        var reloadedOrder = new NotebookStore(orderRoot).GetNotebooks();
        Check(reloadedOrder.Select(s => s.Id).SequenceEqual(new[] { orderC.Id, orderA.Id, orderB.Id }) && reloadedOrder.Select(s => s.Index).SequenceEqual(new[] { 1, 2, 3 }), "Section order and contiguous position numbers survive reopening");
        Check(orderStore.NotebookDirectory(orderA) == originalDirectory && orderStore.ReadPending(originalDirectory).Count == strokes.Count, "Reordering retains permanent IDs, writing folders and unfinished ink");
        var rejectedOrder = false;
        try { orderStore.ReorderSections(new[] { orderA.Id, orderA.Id, orderB.Id }); } catch (InvalidDataException) { rejectedOrder = true; }
        Check(rejectedOrder && orderStore.GetNotebooks().Select(s => s.Id).SequenceEqual(reloadedOrder.Select(s => s.Id)), "An incomplete or duplicate section order cannot overwrite the saved order");
        var untitled = orderStore.RenameNotebook(reloadedOrder[1], "");
        Check(untitled.Id == orderA.Id && untitled.DisplayTitle == "Section 2" && orderStore.ReadPending(orderStore.NotebookDirectory(untitled)).Count == strokes.Count, "Clearing an optional title keeps the section identity, number and pending writing");
        var flowTime = DateTimeOffset.Now;
        var (flowA, flowMetaA) = NotebookStore.AppendWriting("", NotebookMetadata.Empty, "First row.\r\nSecond row.", flowTime, flowTime, flow: true);
        var (flowB, flowMetaB) = NotebookStore.AppendWriting(flowA, flowMetaA, "Third row.\nLast row.", flowTime, flowTime, flow: true);
        Check(flowB == "First row. Second row. Third row. Last row." && NotebookStore.SessionsMatch(flowB, flowMetaB.Sessions), "Handwriting row wraps and separate recognition bursts join as continuous prose");
        var (manualText, _) = NotebookStore.AppendWriting("", NotebookMetadata.Empty, "Paragraph one.\n\nParagraph two.", flowTime, flowTime);
        Check(manualText.Contains("\n\n"), "Manually entered paragraph breaks are preserved");
        var trashRoot = Path.Combine(output, "trash-" + Guid.NewGuid().ToString("N"));
        var trashStore = new NotebookStore(trashRoot);
        var trashFirst = trashStore.CreateNotebook("First");
        var trashMiddle = trashStore.CreateNotebook("Middle");
        var trashLast = trashStore.CreateNotebook("Last");
        var trashDir = trashStore.NotebookDirectory(trashMiddle);
        var trashTime = new InkPeriod(DateTimeOffset.Now.AddMinutes(-2), DateTimeOffset.Now);
        var (trashText, trashMetadata) = NotebookStore.AppendWriting("", NotebookMetadata.Empty, "Recover café — 你好.", trashTime.Started, trashTime.Ended);
        trashStore.Commit(trashDir, "", trashText, strokes, trashMetadata, trashTime);
        var originals = Directory.GetFiles(trashDir).ToDictionary(path => Path.GetFileName(path)!, File.ReadAllBytes);
        trashStore.TrashSection(trashMiddle);
        trashStore = new NotebookStore(trashRoot);
        Check(trashStore.GetTrash().Single().Section.Id == trashMiddle.Id && trashStore.GetNotebooks().Select(s => s.Id).SequenceEqual(new[] { trashFirst.Id, trashLast.Id }), "Trashed sections remain discoverable after restart and are excluded from active order");
        var trashedDir = Path.Combine(trashRoot, "Trash", trashMiddle.Id);
        Check(originals.All(pair => File.ReadAllBytes(Path.Combine(trashedDir, pair.Key!)).SequenceEqual(pair.Value)), "Moving to trash preserves every text, date and pending-ink file byte for byte");
        var restoredTrash = trashStore.RestoreSection(trashMiddle.Id);
        var restoredTrashSnapshot = trashStore.OpenNotebook(restoredTrash);
        Check(trashStore.GetNotebooks().Select(s => s.Id).SequenceEqual(new[] { trashFirst.Id, trashMiddle.Id, trashLast.Id }) && trashStore.GetTrash().Count == 0, "Restore returns a section to its former position without changing its ID");
        Check(restoredTrashSnapshot.Text == trashText && restoredTrashSnapshot.Period == trashTime && restoredTrashSnapshot.Pending.Count == strokes.Count && NotebookStore.SessionsMatch(trashText, restoredTrashSnapshot.Metadata.Sessions), "Restored sections retain Unicode prose, daily metadata, pending strokes and original timing");
        var invalidTrash = false;
        try { trashStore.RestoreSection("../outside"); } catch (InvalidDataException) { invalidTrash = true; }
        Check(invalidTrash, "Invalid trash identifiers cannot address paths outside the book");
        var otherBookStore = new NotebookStore(Path.Combine(trashRoot, "OtherBook"));
        Check(otherBookStore.GetTrash().Count == 0, "A book cannot see another book's trashed sections");
        using var service = new HandwritingService();
        Log("Installed recognizers: " + string.Join(", ", service.Languages));
        if (service.UnavailableReason is not null) throw new Exception(service.UnavailableReason);
        var recognized = await service.RecognizeAsync(strokes);
        Check(!string.IsNullOrWhiteSpace(recognized), "Windows local recognition accepts real pen-stroke data: " + recognized);
        var repeated = true;
        for (var attempt = 0; attempt < 8; attempt++)
        {
            repeated &= !string.IsNullOrWhiteSpace(await service.RecognizeAsync(strokes));
            GC.Collect();
            await Task.Delay(30);
        }
        Check(repeated, "Repeated asynchronous recognition survives Windows object cleanup");

        var fiction = store.CreateNotebook("A novel");
        var fictionDir = store.OpenNotebook(fiction).Directory;
        store.Commit(fictionDir, "", "Fiction stays in this space.\n", new());
        store.SaveSettings(new AppSettings { LastNotebook = notebook.Id, FadeSeconds = 12 });
        // These checks deliver their own input; physical clicks on the temporary
        // test window must not add extra strokes while the desktop is in use.
        var window = new MainWindow(root) { IsHitTestVisible = false };
        window.Show(); await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
        Check(((Grid)window.FindName("LibraryView")).Visibility == Visibility.Visible && ((Grid)window.FindName("Desk")).Visibility == Visibility.Collapsed, "Launch opens the book library before the writing desk");
        Check(window.WindowStyle == WindowStyle.None && System.Windows.Shell.WindowChrome.GetWindowChrome(window).CaptionHeight == 34, "The native title bar is replaced with a styled caption and native resize frame");
        ((Button)window.FindName("MaximizeButton")).RaiseEvent(new RoutedEventArgs(Button.ClickEvent));
        await Task.Delay(100);
        var shell = (FrameworkElement)window.FindName("ShellRoot");
        var screenBottomRight = shell.PointToScreen(new Point(shell.ActualWidth, shell.ActualHeight));
        var work = MonitorWorkArea(window);
        Check(screenBottomRight.Y <= work.Bottom + 1 && screenBottomRight.X <= work.Right + 1, "Maximized content stays within the monitor work area above the taskbar");
        Check(window.WindowState == WindowState.Maximized && ((Grid)window.FindName("ShellRoot")).Margin.Left > 0 && ((TextBlock)window.FindName("MaximizeGlyph")).Text == "\uE923", "Custom maximize keeps content inside the screen and switches to the restore icon");
        ((Button)window.FindName("MaximizeButton")).RaiseEvent(new RoutedEventArgs(Button.ClickEvent));
        await Task.Delay(100);
        Check(window.WindowState == WindowState.Normal && ((Grid)window.FindName("ShellRoot")).Margin.Left == 0, "Custom restore returns to the resizable window");
        ((Button)window.FindName("MinimizeButton")).RaiseEvent(new RoutedEventArgs(Button.ClickEvent));
        await Task.Delay(100);
        Check(window.WindowState == WindowState.Minimized, "Custom minimize uses the normal Windows minimize behavior");
        SystemCommands.RestoreWindow(window); await Task.Delay(100); window.UpdateLayout();
        ((Button)window.FindName("RenameBookButton")).RaiseEvent(new RoutedEventArgs(Button.ClickEvent));
        Check(((StackPanel)window.FindName("BookNameEditor")).Visibility == Visibility.Visible && window.OwnedWindows.Count == 0, "Book renaming uses an inline field without a modal");
        ((TextBox)window.FindName("BookTitleInput")).Text = "Draft book";
        ((Button)window.FindName("SaveBookTitleButton")).RaiseEvent(new RoutedEventArgs(Button.ClickEvent));
        book = library.GetBooks().Single();
        Check(book.Title == "Draft book", "The inline book title saves to disk");
        store = library.OpenBook(book);
        dir = store.NotebookDirectory(notebook);
        Capture(window, "book-library.png");
        OpenBook(window, book.Id);
        await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
        await Task.Delay(400);
        window.UpdateLayout();
        Check(((Slider)window.FindName("FadeSlider")).Minimum == 0 && ((Slider)window.FindName("FadeSlider")).Maximum == 5 && ((Slider)window.FindName("FadeSlider")).Value == 0.3 && ((Slider)window.FindName("IdleSlider")).Value == 3 && ((Slider)window.FindName("IdleSlider")).Minimum == 0 && ((Slider)window.FindName("IdleSlider")).Maximum == 5, "Both timing sliders allow instant to 5 seconds with a 3-second idle delay and 0.3-second fade");
        Check(((TextBlock)window.FindName("PageTitle")).Text == notebook.DisplayTitle, "Desktop window opens the continuous notebook");
        Check(((ListBox)window.FindName("NotebookPicker")).Items.Count == 2 && window.FindName("EntriesButton") is null && window.FindName("ArchiveDrawer") is null, "Notebook tabs have no entry browser or entry navigation");
        ((Button)window.FindName("RenameSectionButton")).RaiseEvent(new RoutedEventArgs(Button.ClickEvent));
        Check(((StackPanel)window.FindName("SectionNameEditor")).Visibility == Visibility.Visible && window.OwnedWindows.Count == 0, "Section renaming uses an inline field without a modal");
        ((TextBox)window.FindName("SectionTitleInput")).Text = "";
        ((Button)window.FindName("SaveSectionTitleButton")).RaiseEvent(new RoutedEventArgs(Button.ClickEvent));
        notebook = store.GetNotebooks().Single(s => s.Id == notebook.Id); dir = store.NotebookDirectory(notebook);
        Check(notebook.Title == "" && ((TextBlock)window.FindName("PageTitle")).Text == "Section 1", "An empty inline title displays the section number and preserves the writing");
        Capture(window, "writing-desk.png");
        var ink = (InkCanvas)window.FindName("Ink");
        void Draw(Stroke stroke)
        {
            ink.Strokes.Add(stroke);
            ink.RaiseEvent(new InkCanvasStrokeCollectedEventArgs(stroke) { RoutedEvent = InkCanvas.StrokeCollectedEvent });
        }
        var steadyControls = new[] { "UndoButton", "SaveButton", "TrashSectionButton", "RenameSectionButton", "TrashButton", "ParagraphButton", "LibraryButton" }.Select(name => (Button)window.FindName(name)).ToList();
        var enabledChanges = 0; var statusChanges = 0;
        DependencyPropertyChangedEventHandler onEnabled = (_, _) => enabledChanges++;
        foreach (var control in steadyControls) control.IsEnabledChanged += onEnabled;
        var statusDescriptor = System.ComponentModel.DependencyPropertyDescriptor.FromProperty(TextBlock.TextProperty, typeof(TextBlock));
        var previousStatus = ((TextBlock)window.FindName("StatusText")).Text;
        EventHandler onStatus = (_, _) => { var next = ((TextBlock)window.FindName("StatusText")).Text; if (next != previousStatus) { statusChanges++; previousStatus = next; } };
        statusDescriptor.AddValueChanged(window.FindName("StatusText"), onStatus);
        var steadyFrames = steadyControls.Select(ControlPixels).ToList();
        foreach (var stroke in strokes.Take(4)) Draw(stroke);
        await Task.Delay(1700);
        foreach (var stroke in strokes.Skip(4)) Draw(stroke);
        ((Slider)window.FindName("IdleSlider")).Value = 4;
        ((Slider)window.FindName("FadeSlider")).Value = 5;
        var lastStroke = DateTime.UtcNow;
        await Task.Delay(1700);
        Check(ink.Strokes.Count == strokes.Count, "Earlier words remain visible while writing continues past three seconds");
        Check(store.ReadPending(dir).Count == strokes.Count, "Drawing surface journals every completed stroke");
        var fadeDeadline = DateTime.UtcNow.AddSeconds(8);
        var surface = (FrameworkElement)window.FindName("WritingSurface");
        var sizeBefore = surface.RenderSize;
        var baseline = CountInk(surface);
        var minimum = baseline;
        while (ink.Strokes.Count > 0 && DateTime.UtcNow < fadeDeadline) { minimum = Math.Min(minimum, CountInk(surface)); await Task.Delay(25); }
        Check(ink.Strokes.Count == 0 && (DateTime.UtcNow - lastStroke).TotalSeconds >= 3.95, "The live idle-delay slider changes when recognition and the fade begin");
        for (var i = 0; i < 12; i++) { minimum = Math.Min(minimum, CountInk(surface)); await Task.Delay(20); }
        Check(baseline > 100 && minimum >= baseline * 0.65 && surface.RenderSize == sizeBefore, "The fade transition keeps the ink visible and the canvas stationary across rendered frames");
        var deadline = DateTime.UtcNow.AddSeconds(20);
        while (store.ReadPending(dir).Count > 0 && DateTime.UtcNow < deadline) await Task.Delay(50);
        Check(store.ReadText(dir).Length > after.Length && store.ReadPending(dir).Count == 0, "Canvas → local recognition → plain text → ink cleanup works end to end");
        Check(enabledChanges == 0 && steadyControls.Select((control, index) => ControlPixels(control).SequenceEqual(steadyFrames[index])).All(same => same), "Writing and automatic recognition leave toolbar enabled states and rendered button appearance unchanged");
        Check(statusChanges == 0 && ((TextBlock)window.FindName("StatusText")).Text == "", "Automatic saves do not cycle recognition or saved status labels");
        foreach (var control in steadyControls) control.IsEnabledChanged -= onEnabled;
        statusDescriptor.RemoveValueChanged(window.FindName("StatusText"), onStatus);
        Capture(window, "ink-on-paper.png");
        ((Button)window.FindName("ReadButton")).RaiseEvent(new RoutedEventArgs(Button.ClickEvent));
        await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
        var reader = (RichTextBox)window.FindName("Reader");
        string ReadView() => new TextRange(reader.Document.ContentStart, reader.Document.ContentEnd).Text;
        Check(reader.Visibility == Visibility.Visible && ReadView().Contains(recognized) && ReadView().Contains("Hello, paper."), "Read recalls all notebook writing in one continuous view");
        Check(!reader.IsReadOnly && ((StackPanel)window.FindName("InkActions")).Visibility == Visibility.Collapsed, "Read permits keyboard editing while hiding pen-only actions");
        Check(!ReadView().Contains("Dec 31, 2025") && store.ReadMetadata(dir).Sessions.Any(s => s.Started?.Year == 2025 && s.Started?.Hour == 20), "Dates remain passage annotations outside editable document text");
        ((Button)window.FindName("WriteButton")).RaiseEvent(new RoutedEventArgs(Button.ClickEvent));
        ((Button)window.FindName("ParagraphButton")).RaiseEvent(new RoutedEventArgs(Button.ClickEvent));
        Check(store.ReadText(dir).EndsWith(Environment.NewLine) && NotebookStore.SessionsMatch(store.ReadText(dir), store.ReadMetadata(dir).Sessions), "Explicit paragraph breaks save with valid date ranges");
        ((Button)window.FindName("ReadButton")).RaiseEvent(new RoutedEventArgs(Button.ClickEvent));
        Capture(window, "reading-view.png");
        var tabs = (ListBox)window.FindName("NotebookPicker");
        tabs.SelectedItem = tabs.Items.Cast<NotebookInfo>().Single(n => n.Id == fiction.Id);
        Check(ReadView().Contains("Fiction stays in this space.") && !ReadView().Contains("Hello, paper."), "Tabs keep notebook writing separate");
        tabs.SelectedItem = tabs.Items.Cast<NotebookInfo>().Single(n => n.Id == notebook.Id);
        Check(ReadView().Contains(recognized), "Switching back recalls the whole notebook");
        window.Close();
        var resumed = new MainWindow(root);
        resumed.Show(); await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
        OpenBook(resumed, book.Id);
        await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
        Check(((Slider)resumed.FindName("IdleSlider")).Value == 4 && ((Slider)resumed.FindName("FadeSlider")).Value == 5, "Idle-delay and fade sliders persist per book across reopening");
        var resumedReader = (RichTextBox)resumed.FindName("Reader");
        Check(new TextRange(resumedReader.Document.ContentStart, resumedReader.Document.ContentEnd).Text.Contains(recognized), "Notebook writing and date annotations survive reopening");
        ((Button)resumed.FindName("LibraryButton")).RaiseEvent(new RoutedEventArgs(Button.ClickEvent));
        var secondBook = library.CreateBook("A second world");
        // Re-enter the library to refresh its covers after adding through storage.
        resumed.Close();
        var switcher = new MainWindow(root);
        switcher.Show(); await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
        OpenBook(switcher, secondBook.Id); await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
        var secondInk = (ResponsiveInkCanvas)switcher.FindName("Ink");
        var pendingStroke = Hello()[0]; secondInk.Strokes.Add(pendingStroke);
        secondInk.RaiseEvent(new InkCanvasStrokeCollectedEventArgs(pendingStroke) { RoutedEvent = InkCanvas.StrokeCollectedEvent });
        ((Button)switcher.FindName("LibraryButton")).RaiseEvent(new RoutedEventArgs(Button.ClickEvent));
        Check(((Grid)switcher.FindName("Desk")).Visibility == Visibility.Collapsed, "Returning to the library saves unfinished ink and closes the desk");
        OpenBook(switcher, book.Id); await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
        var firstReader = (RichTextBox)switcher.FindName("Reader");
        Check(new TextRange(firstReader.Document.ContentStart, firstReader.Document.ContentEnd).Text.Contains(recognized) && ((ListBox)switcher.FindName("NotebookPicker")).Items.Count == 2 && secondInk.Strokes.Count == 0, "Books keep their own section tabs and prose separate");
        ((Button)switcher.FindName("LibraryButton")).RaiseEvent(new RoutedEventArgs(Button.ClickEvent));
        OpenBook(switcher, secondBook.Id); await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
        Check(secondInk.Strokes.Count == 1 && ((ListBox)switcher.FindName("NotebookPicker")).Items.Count == 1, "Unfinished handwriting is restored only inside its original book");
        switcher.Close();
        var renamedBook = library.RenameBook(secondBook, "Renamed world");
        Check(library.OpenBook(renamedBook).ReadPending(library.OpenBook(renamedBook).NotebookDirectory(library.OpenBook(renamedBook).GetNotebooks().Single())).Count == 1, "Renaming a book preserves its sections and pending ink");
        var freshRoot = Path.Combine(output, "fresh-" + Guid.NewGuid().ToString("N"));
        var fresh = new MainWindow(freshRoot);
        fresh.Show(); await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
        Check(((ListBox)fresh.FindName("BookPicker")).Items.Count == 1, "A fresh library has one book to open");
        OpenBook(fresh);
        await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
        await Task.Delay(400);
        Check(((ListBox)fresh.FindName("NotebookPicker")).Items.Cast<NotebookInfo>().Single().DisplayTitle == "Section 1", "A new book starts with one numbered section and an optional title");
        Capture(fresh, "new-desk.png");
        ((Button)fresh.FindName("NewSectionButton")).RaiseEvent(new RoutedEventArgs(Button.ClickEvent));
        ((Button)fresh.FindName("NewSectionButton")).RaiseEvent(new RoutedEventArgs(Button.ClickEvent));
        fresh.UpdateLayout();
        var reorderTabs = (ListBox)fresh.FindName("NotebookPicker");
        var lastSection = (NotebookInfo)reorderTabs.SelectedItem;
        var reorderInk = (InkCanvas)fresh.FindName("Ink");
        var reorderStroke = Hello()[0]; reorderInk.Strokes.Add(reorderStroke);
        reorderInk.RaiseEvent(new InkCanvasStrokeCollectedEventArgs(reorderStroke) { RoutedEvent = InkCanvas.StrokeCollectedEvent });
        var firstTab = (ListBoxItem)reorderTabs.ItemContainerGenerator.ContainerFromIndex(0);
        // WPF's drag event constructor is internal; dispatch a real routed drop
        // onto the first tab to exercise the application drop and refresh path.
        var drop = (DragEventArgs)Activator.CreateInstance(typeof(DragEventArgs), System.Reflection.BindingFlags.Instance | System.Reflection.BindingFlags.NonPublic, null,
            new object[] { new DataObject("InvisibleInk.SectionId", lastSection.Id), DragDropKeyStates.LeftMouseButton, DragDropEffects.Move, firstTab, new Point(2, 4) }, null)!;
        drop.RoutedEvent = DragDrop.DropEvent; firstTab.RaiseEvent(drop);
        var orderedTabs = reorderTabs.Items.Cast<NotebookInfo>().ToList();
        var freshLibrary = new LibraryStore(freshRoot); var freshStore = freshLibrary.OpenBook(freshLibrary.GetBooks().Single());
        Check(orderedTabs[0].Id == lastSection.Id && ((NotebookInfo)reorderTabs.SelectedItem).Id == lastSection.Id && reorderInk.Strokes.Count == 1, "Dropping a section before another reorders tabs while retaining the selected section and its ink");
        Check(freshStore.GetNotebooks().Select(s => s.Id).SequenceEqual(orderedTabs.Select(s => s.Id)) && freshStore.ReadPending(freshStore.NotebookDirectory(lastSection)).Count == 1, "The routed drag-drop saves the new order without moving or losing pending handwriting");
        Capture(fresh, "reordered-sections.png");
        ((Button)fresh.FindName("TrashSectionButton")).RaiseEvent(new RoutedEventArgs(Button.ClickEvent));
        Check(reorderTabs.Items.Count == 2 && reorderTabs.Items.Cast<NotebookInfo>().All(s => s.Id != lastSection.Id) && reorderInk.Strokes.Count == 0, "Moving the current section to trash selects a neighboring section and isolates its ink");
        ((Button)fresh.FindName("TrashButton")).RaiseEvent(new RoutedEventArgs(Button.ClickEvent));
        fresh.UpdateLayout();
        var trashPicker = (ListBox)fresh.FindName("TrashPicker");
        Check(((Grid)fresh.FindName("TrashOverlay")).Visibility == Visibility.Visible && trashPicker.Items.Cast<TrashedSection>().Single().Section.Id == lastSection.Id, "The in-book trash panel lists the removed section");
        Capture(fresh, "section-trash.png");
        Button? FindRestore(DependencyObject element)
        {
            if (element is Button { DataContext: TrashedSection entry } button && entry.Section.Id == lastSection.Id) return button;
            for (var i = 0; i < VisualTreeHelper.GetChildrenCount(element); i++)
                if (FindRestore(VisualTreeHelper.GetChild(element, i)) is Button found) return found;
            return null;
        }
        var restoreButton = FindRestore(trashPicker) ?? throw new Exception("Restore button was not rendered.");
        restoreButton.RaiseEvent(new RoutedEventArgs(Button.ClickEvent));
        Check(reorderTabs.Items.Count == 3 && ((NotebookInfo)reorderTabs.SelectedItem).Id == lastSection.Id && reorderInk.Strokes.Count == 1 && freshStore.GetTrash().Count == 0, "Restore reopens the original section with its pending handwriting and clears it from trash");
        ((Button)fresh.FindName("CloseButton")).RaiseEvent(new RoutedEventArgs(Button.ClickEvent));
        await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
        Check(!fresh.IsVisible, "Custom close uses the normal save-and-close path");
        var lastRoot = Path.Combine(output, "last-section-" + Guid.NewGuid().ToString("N"));
        var lastWindow = new MainWindow(lastRoot); lastWindow.Show(); await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
        OpenBook(lastWindow); await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
        var lastPicker = (ListBox)lastWindow.FindName("NotebookPicker");
        var removedLastId = ((NotebookInfo)lastPicker.SelectedItem).Id;
        ((Button)lastWindow.FindName("TrashSectionButton")).RaiseEvent(new RoutedEventArgs(Button.ClickEvent));
        Check(lastPicker.Items.Count == 1 && ((NotebookInfo)lastPicker.SelectedItem).Id != removedLastId && (string)((Button)lastWindow.FindName("TrashButton")).Content == "Trash (1)", "Removing the last section leaves a new blank section while retaining the original in trash");
        ((Slider)lastWindow.FindName("IdleSlider")).Value = 0;
        ((Slider)lastWindow.FindName("FadeSlider")).Value = 0;
        var instantInk = (InkCanvas)lastWindow.FindName("Ink");
        foreach (var stroke in Hello())
        {
            instantInk.Strokes.Add(stroke);
            instantInk.RaiseEvent(new InkCanvasStrokeCollectedEventArgs(stroke) { RoutedEvent = InkCanvas.StrokeCollectedEvent });
        }
        var instantLibrary = new LibraryStore(lastRoot); var instantStore = instantLibrary.OpenBook(instantLibrary.GetBooks().Single());
        var instantDir = instantStore.NotebookDirectory((NotebookInfo)lastPicker.SelectedItem);
        var instantDeadline = DateTime.UtcNow.AddSeconds(15);
        while ((instantInk.Strokes.Count > 0 || instantStore.ReadPending(instantDir).Count > 0) && DateTime.UtcNow < instantDeadline) await Task.Delay(25);
        Check(instantInk.Strokes.Count == 0 && instantStore.ReadPending(instantDir).Count == 0 && instantStore.ReadText(instantDir).Length > 0 && CountInk((FrameworkElement)lastWindow.FindName("WritingSurface")) == 0, "Instant idle and fade remove visible ink and still save recognized text");
        lastWindow.Close();
        Check(instantStore.LoadSettings().SettleSeconds == 0 && instantStore.LoadSettings().FadeSeconds == 0, "Instant values persist without being replaced by defaults");
        foreach (var line in await WorkspaceLayoutChecks.Run(Path.Combine(output, "layout-" + Guid.NewGuid().ToString("N")))) Log(line);
        foreach (var line in await WritingWorkflowChecks.Run(Path.Combine(output, "workflow-" + Guid.NewGuid().ToString("N")))) Log(line);
        foreach (var line in await ModeNavigationChecks.Run(Path.Combine(output, "modes-" + Guid.NewGuid().ToString("N")))) Log(line);
        foreach (var line in await DocumentEditingChecks.Run(Path.Combine(output, "editing-" + Guid.NewGuid().ToString("N")))) Log(line);
        foreach (var line in await RecognitionAccuracyChecks.Run(Path.Combine(output, "accuracy-" + Guid.NewGuid().ToString("N")))) Log(line);
        foreach (var line in await InstantIdleChecks.Run(Path.Combine(output, "instant-" + Guid.NewGuid().ToString("N")))) Log(line);
        foreach (var result in await PenInputChecks.Run(Path.Combine(output, "pen-input-" + Guid.NewGuid().ToString("N")))) Log(result.StartsWith("Input packet") || result.StartsWith("Rendered stroke") ? result : "PASS: " + result);
        Log("All checks passed. Screenshots: " + output);
    }
    [System.Runtime.InteropServices.StructLayout(System.Runtime.InteropServices.LayoutKind.Sequential)]
    private struct TestRect { public int Left, Top, Right, Bottom; }
    [System.Runtime.InteropServices.StructLayout(System.Runtime.InteropServices.LayoutKind.Sequential)]
    private struct TestMonitor { public int Size; public TestRect Monitor, Work; public int Flags; }
    [System.Runtime.InteropServices.DllImport("user32.dll")] private static extern IntPtr MonitorFromWindow(IntPtr hwnd, uint flags);
    [System.Runtime.InteropServices.DllImport("user32.dll", CharSet = System.Runtime.InteropServices.CharSet.Auto)] private static extern bool GetMonitorInfo(IntPtr monitor, ref TestMonitor info);
    private static TestRect MonitorWorkArea(Window window)
    {
        var info = new TestMonitor { Size = System.Runtime.InteropServices.Marshal.SizeOf<TestMonitor>() };
        if (!GetMonitorInfo(MonitorFromWindow(new System.Windows.Interop.WindowInteropHelper(window).Handle, 2), ref info)) throw new Exception("Cannot inspect monitor work area.");
        return info.Work;
    }
    private static void OpenBook(MainWindow window, string? id = null)
    {
        var picker = (ListBox)window.FindName("BookPicker");
        var target = id is null ? (BookInfo)picker.SelectedItem : picker.Items.Cast<BookInfo>().Single(b => b.Id == id);
        picker.ScrollIntoView(target); picker.UpdateLayout();
        Button? Cover(DependencyObject element)
        {
            if (element is Button { DataContext: BookInfo candidate, ToolTip: "Open this book" } button && candidate.Id == target.Id) return button;
            for (var i = 0; i < VisualTreeHelper.GetChildrenCount(element); i++)
                if (Cover(VisualTreeHelper.GetChild(element, i)) is Button found) return found;
            return null;
        }
        var cover = Cover(picker) ?? throw new Exception("Book cover button was not rendered.");
        cover.RaiseEvent(new RoutedEventArgs(Button.ClickEvent));
        Check(((Grid)window.FindName("Desk")).Visibility == Visibility.Visible && ((TextBlock)window.FindName("BookTitle")).Text == target.Title, "A single cover click opens the correct book");
    }

    private static byte[] ControlPixels(FrameworkElement control)
    {
        var width = Math.Max(1, (int)control.ActualWidth); var height = Math.Max(1, (int)control.ActualHeight);
        var bitmap = new RenderTargetBitmap(width, height, 96, 96, PixelFormats.Pbgra32);
        var visual = new DrawingVisual();
        using (var drawing = visual.RenderOpen()) drawing.DrawRectangle(new VisualBrush(control) { Stretch = Stretch.Fill }, null, new Rect(0, 0, width, height));
        bitmap.Render(visual); var pixels = new byte[width * height * 4]; bitmap.CopyPixels(pixels, width * 4, 0); return pixels;
    }
    internal static void Capture(Window window, string name)
    {
        window.UpdateLayout();
        var content = (FrameworkElement)window.Content;
        var bitmap = new RenderTargetBitmap((int)content.ActualWidth, (int)content.ActualHeight, 96, 96, PixelFormats.Pbgra32);
        var visual = new DrawingVisual();
        using (var drawing = visual.RenderOpen())
        {
            var bounds = new Rect(0, 0, content.ActualWidth, content.ActualHeight);
            drawing.DrawRectangle(window.Background, null, bounds);
            drawing.DrawRectangle(new VisualBrush(content) { Stretch = Stretch.Fill }, null, bounds);
        }
        bitmap.Render(visual);
        var encoder = new PngBitmapEncoder(); encoder.Frames.Add(BitmapFrame.Create(bitmap));
        using var stream = File.Create(Path.Combine(output, name)); encoder.Save(stream);
    }
    internal static int CountInk(FrameworkElement surface)
    {
        // VisualBrush includes the root visual's layout offset. Sample the same
        // local ink coordinates even when the context strip changes that offset.
        var offset = VisualTreeHelper.GetOffset(surface);
        var bitmap = new RenderTargetBitmap(240, 100, 96, 96, PixelFormats.Pbgra32);
        var visual = new DrawingVisual();
        using (var drawing = visual.RenderOpen())
        {
            drawing.DrawRectangle(Brushes.Bisque, null, new Rect(0, 0, 240, 100));
            drawing.DrawRectangle(new VisualBrush(surface) { ViewboxUnits = BrushMappingMode.Absolute, Viewbox = new Rect(105 + offset.X, 80 + offset.Y, 240, 100), Stretch = Stretch.Fill }, null, new Rect(0, 0, 240, 100));
        }
        bitmap.Render(visual);
        var pixels = new byte[240 * 100 * 4]; bitmap.CopyPixels(pixels, 240 * 4, 0);
        var count = 0;
        for (var i = 0; i < pixels.Length; i += 4) if (pixels[i] < 110 && pixels[i + 1] < 110 && pixels[i + 2] < 110) count++;
        return count;
    }
    internal static StrokeCollection Hello()
    {
        var strokes = new StrokeCollection();
        void Add(params (double X, double Y)[] points) => strokes.Add(new Stroke(new StylusPointCollection(points.Select(p => new StylusPoint(p.X + 115, p.Y + 90, 0.65f)))));
        Add((0, 0), (0, 55)); Add((30, 0), (30, 55)); Add((0, 27), (30, 27));
        Add((75, 0), (47, 0), (47, 55), (75, 55)); Add((47, 27), (70, 27));
        Add((92, 0), (92, 55), (119, 55)); Add((137, 0), (137, 55), (164, 55));
        var oval = Enumerable.Range(0, 41).Select(i => (193 + Math.Cos(i * Math.PI / 20) * 17, 27 + Math.Sin(i * Math.PI / 20) * 28)).ToArray();
        Add(oval);
        return strokes;
    }
}
