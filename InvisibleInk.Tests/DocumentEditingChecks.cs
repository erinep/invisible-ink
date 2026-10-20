using System.IO;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Documents;
using System.Windows.Input;
using System.Windows.Threading;
using InvisibleInk;

internal static class DocumentEditingChecks
{
    internal static async Task<List<string>> Run(string root)
    {
        var report = new List<string>();
        void Check(bool ok, string message) { if (!ok) throw new Exception(message); report.Add("PASS: " + message); }
        var oldDate = new DateTimeOffset(2025, 12, 31, 20, 30, 0, TimeSpan.FromHours(-5));
        const string initial = "Alpha beta gamma.";
        var originalMetadata = new NotebookMetadata([new("original", oldDate, oldDate, 0, initial.Length)]);
        var model = new WritingDocument(); model.Load(initial, originalMetadata); model.Select(6);
        var anchor = model.Anchor(); model.Replace(0, 0, "Intro: ");
        Check(anchor.Position == 13 && NotebookStore.SessionsMatch(model.Text, model.Metadata.Sessions), "Editing before pending ink moves its insertion anchor and keeps date ranges valid");
        model.Replace(7, 8, "X");
        Check(anchor.Position == 7, "Deleting across an ink destination keeps the pending ink anchored at the surviving passage boundary");
        model.InsertInk(anchor, "hello\nworld", oldDate, oldDate);
        Check(model.Text.Contains("hello world") && model.Metadata.Sessions.Any(s => s.Started == oldDate) && NotebookStore.SessionsMatch(model.Text, model.Metadata.Sessions), "Mid-document recognition joins handwriting rows while preserving existing passage dates");
        var library = new LibraryStore(root); var store = library.OpenBook(library.GetBooks().Single());
        var section = store.CreateNotebook("Editable document"); var dir = store.NotebookDirectory(section);
        store.Commit(dir, "", initial, new(), originalMetadata);
        var window = new MainWindow(root); window.Show(); window.Activate(); await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
        void Click(string name) => ((Button)window.FindName(name)).RaiseEvent(new RoutedEventArgs(Button.ClickEvent));
        Click("OpenBookButton"); await Task.Delay(450);
        ((CheckBox)window.FindName("ManualSaveToggle")).IsChecked = true;
        var reader = (RichTextBox)window.FindName("Reader"); var mix = (RichTextBox)window.FindName("LiveText");
        var ink = (ResponsiveInkCanvas)window.FindName("Ink");
        async Task Layout() { window.UpdateLayout(); await Dispatcher.Yield(DispatcherPriority.ApplicationIdle); }
        async Task Select(RichTextBox editor, int start, int length = 0)
        { editor.Focus(); Keyboard.Focus(editor); PlainTextEditor.Select(editor, start, length); await Layout(); }
        async Task Type(RichTextBox editor, string value)
        {
            editor.RaiseEvent(new TextCompositionEventArgs(Keyboard.PrimaryDevice, new TextComposition(InputManager.Current, editor, value)) { RoutedEvent = TextCompositionManager.TextInputEvent });
            await Layout();
        }
        void Write()
        {
            foreach (var stroke in Program.Hello())
            { ink.Strokes.Add(stroke); ink.RaiseEvent(new InkCanvasStrokeCollectedEventArgs(stroke) { RoutedEvent = InkCanvas.StrokeCollectedEvent }); }
        }
        async Task Recognize()
        {
            Click("SaveButton"); var until = DateTime.UtcNow.AddSeconds(30);
            while (DateTime.UtcNow < until && store.ReadPending(dir).Count > 0) await Task.Delay(100);
            Check(store.ReadPending(dir).Count == 0, "Recognition completes and removes only the processed pending ink");
            await Layout();
        }
        Click("ReadButton"); await Select(reader, 6);
        await Type(reader, "brave ");
        Check(PlainTextEditor.Text(reader) == "Alpha brave beta gamma." && window.InsertionPosition == 12 && !reader.IsReadOnly, "Read accepts real text input at the selected cursor and advances that cursor");
        await Task.Delay(450);
        Check(store.ReadText(dir) == "Alpha brave beta gamma." && NotebookStore.SessionsMatch(store.ReadText(dir), store.ReadMetadata(dir).Sessions), "Keyboard edits autosave to plain text with rebased date annotations");
        Click("SplitButton"); await Layout();
        Check(PlainTextEditor.Text(mix) == PlainTextEditor.Text(reader) && PlainTextEditor.Offset(mix, mix.Selection.Start) == 12 && !mix.IsReadOnly,
            "Mix and Read share editable text and selection without moving the cursor");
        Click("WriteButton"); await Layout();
        Check(window.InsertionPosition == 12 && ((FrameworkElement)window.FindName("ContextStrip")).IsVisible && ((TextBlock)window.FindName("InsertionContext")).Text.Contains("│"), "Write preserves the insertion point and shows sentence context beside Go to end");
        Click("SplitButton"); await Select(mix, 6); Write();
        Check(window.PendingPositions.SequenceEqual(new[] { 6 }), "A handwriting group captures the cursor where its first stroke begins");
        await Select(mix, PlainTextEditor.Text(mix).Length);
        var count = ink.Strokes.Count; Click("ParagraphButton"); await Layout();
        Check(ink.Strokes.Count == count && PlainTextEditor.Text(mix).EndsWith(Environment.NewLine) && window.PendingPositions.SequenceEqual(new[] { 6 }),
            "Paragraph inserts a break immediately at the current cursor without recognizing or clearing pending ink");
        await Select(mix, 0); await Type(mix, "Intro: ");
        Check(window.PendingPositions.SequenceEqual(new[] { 13 }), "Typing before existing ink moves its destination without redirecting it to the new cursor");
        await Recognize();
        Check(store.ReadText(dir).StartsWith("Intro: Alpha HELLO brave beta gamma.", StringComparison.OrdinalIgnoreCase) && window.InsertionPosition == 7,
            "Recognition inserts at its original rebased destination while preserving the user's newer cursor");
        Check(!store.ReadText(dir).Contains("Dec 31") && !store.ReadText(dir).Contains("ink") && store.ReadMetadata(dir).Sessions.Any(s => s.Started == oldDate),
            "Dates and pending-ink markers stay outside editable text and existing passage dates survive edits");
        Click("UndoButton"); await Layout();
        Check(!PlainTextEditor.Text(mix).Contains("HELLO") && ink.Strokes.Count == count, "Shared Undo reverses recognition and restores its anchored handwriting safely");
        Click("RedoButton"); await Layout();
        Check(PlainTextEditor.Text(mix).Contains("HELLO") && ink.Strokes.Count == 0, "Shared Redo reapplies recognition without duplicating text or ink");
        Click("UndoButton"); Click("UndoButton"); await Layout();
        Check(!PlainTextEditor.Text(mix).StartsWith("Intro:") && ink.Strokes.Count == count, "The same undo history includes keyboard changes and pending-ink positions");
        Click("RedoButton"); Click("RedoButton"); await Layout();
        await Select(mix, 0, 7); await Type(mix, "Opening: ");
        Check(PlainTextEditor.Text(mix).StartsWith("Opening: Alpha HELLO"), "Keyboard typing replaces selected text using normal editor behavior");
        Program.Capture(window, "editable-mix.png");
        await Select(mix, 9); Write();
        var expectedAnchor = window.PendingPositions.Single();
        Click("WriteButton");
        // Switching layouts and moving the cursor do not redirect pending strokes.
        var context = (TextBlock)window.FindName("InsertionContext");
        var go = FindButton((DependencyObject)window.FindName("ContextStrip"), "Go to end"); go!.RaiseEvent(new RoutedEventArgs(Button.ClickEvent));
        Check(window.PendingPositions.Single() == expectedAnchor && window.InsertionPosition == PlainTextEditor.Text(mix).Length, "Go to end moves only the cursor, leaving earlier ink attached to its own passage");
        window.Close();
        var reopened = new MainWindow(root); reopened.Show(); reopened.Activate(); await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
        ((Button)reopened.FindName("OpenBookButton")).RaiseEvent(new RoutedEventArgs(Button.ClickEvent)); await Task.Delay(450);
        Check(reopened.PendingPositions.SequenceEqual(new[] { expectedAnchor }) && store.ReadPendingPeriod(dir)?.Targets?.All(t => t.Position == expectedAnchor) == true,
            "Recovery restores the saved insertion destination of every pending stroke");
        ((Button)reopened.FindName("SplitButton")).RaiseEvent(new RoutedEventArgs(Button.ClickEvent));
        ((Button)reopened.FindName("SaveButton")).RaiseEvent(new RoutedEventArgs(Button.ClickEvent));
        var deadline = DateTime.UtcNow.AddSeconds(30);
        while (DateTime.UtcNow < deadline && store.ReadPending(dir).Count > 0) await Task.Delay(100);
        Check(store.ReadText(dir).StartsWith("Opening: HELLO Alpha HELLO", StringComparison.OrdinalIgnoreCase), "Recovered handwriting still inserts at its original position rather than appending at the cursor");
        var reopenedMix = (RichTextBox)reopened.FindName("LiveText");
        var reopenedInk = (ResponsiveInkCanvas)reopened.FindName("Ink");
        void ReopenedClick(string name) => ((Button)reopened.FindName(name)).RaiseEvent(new RoutedEventArgs(Button.ClickEvent));
        async Task SelectReopened(int at)
        { reopenedMix.Focus(); Keyboard.Focus(reopenedMix); PlainTextEditor.Select(reopenedMix, at, 0); reopened.UpdateLayout(); await Dispatcher.Yield(DispatcherPriority.ApplicationIdle); }
        void WriteReopened()
        {
            foreach (var stroke in Program.Hello())
            { reopenedInk.Strokes.Add(stroke); reopenedInk.RaiseEvent(new InkCanvasStrokeCollectedEventArgs(stroke) { RoutedEvent = InkCanvas.StrokeCollectedEvent }); }
        }
        await SelectReopened(0); WriteReopened();
        await SelectReopened(PlainTextEditor.Text(reopenedMix).Length); WriteReopened();
        Check(reopened.PendingPositions.Count == 2, "Handwriting captured at two cursor positions keeps two independent insertion destinations");
        await SelectReopened(0);
        var requestGate = (SemaphoreSlim)typeof(HandwritingService).GetField("requests", System.Reflection.BindingFlags.Instance | System.Reflection.BindingFlags.NonPublic)!.GetValue(reopened.RecognitionService)!;
        await requestGate.WaitAsync();
        ReopenedClick("SaveButton");
        try
        {
        // Keep the request queued while WPF completes its native text input and caret update.
        reopenedMix.RaiseEvent(new TextCompositionEventArgs(Keyboard.PrimaryDevice, new TextComposition(InputManager.Current, reopenedMix, "Typed ")) { RoutedEvent = TextCompositionManager.TextInputEvent });
        await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
        Check(PlainTextEditor.Text(reopenedMix).StartsWith("Typed "), "Typing is delivered before the in-flight undo check");
        ReopenedClick("UndoButton");
        Check(!PlainTextEditor.Text(reopenedMix).StartsWith("Typed ") && reopened.PendingPositions.Count == 2,
            "Keyboard edits can be undone while recognition is running without cancelling or moving pending ink");
        ReopenedClick("RedoButton");
        Check(PlainTextEditor.Text(reopenedMix).StartsWith("Typed ") && reopened.InsertionPosition == 6, "Keyboard redo also restores the text and cursor while recognition is running");
        }
        finally { requestGate.Release(); }
        deadline = DateTime.UtcNow.AddSeconds(30);
        while (DateTime.UtcNow < deadline && store.ReadPending(dir).Count > 0) await Task.Delay(100);
        Check(store.ReadText(dir).StartsWith("HELLO Typed Opening:", StringComparison.OrdinalIgnoreCase) && store.ReadText(dir).EndsWith("HELLO", StringComparison.OrdinalIgnoreCase),
            "Typing during recognition is preserved and each ink group is inserted at its own live anchor");
        await SelectReopened(PlainTextEditor.Text(reopenedMix).Length);
        EditingCommands.EnterParagraphBreak.Execute(null, reopenedMix);
        reopened.UpdateLayout(); await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
        Check(PlainTextEditor.Text(reopenedMix).EndsWith(Environment.NewLine) && reopened.InsertionPosition == PlainTextEditor.Text(reopenedMix).Length,
            "Native Enter and the Paragraph button use the same document newline and cursor behavior");
        var beforePaste = PlainTextEditor.Text(reopenedMix);
        var paste = new DataObject(DataFormats.UnicodeText, "Unicode café — 你好 🚀\r\nSecond line");
        reopenedMix.RaiseEvent(new DataObjectPastingEventArgs(paste, false, DataFormats.UnicodeText));
        reopened.UpdateLayout(); await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
        Check(PlainTextEditor.Text(reopenedMix).Contains("Unicode café — 你好 🚀") && PlainTextEditor.Text(reopenedMix).Contains("Second line"),
            "Plain-text paste preserves Unicode and multiple lines without importing formatting or annotations");
        Check(reopened.InsertionPosition == PlainTextEditor.Text(reopenedMix).Length && reopenedMix.Selection.IsEmpty,
            "Paste leaves an empty selection and the cursor after the inserted text");
        ReopenedClick("UndoButton");
        Check(PlainTextEditor.Text(reopenedMix) == beforePaste, "Paste is one shared undo step, separate from the preceding paragraph");
        ReopenedClick("RedoButton");
        Check(PlainTextEditor.Text(reopenedMix).Contains("Unicode café — 你好 🚀"), "Redo restores pasted Unicode text");
        var plain = PlainTextEditor.Text(reopenedMix);
        EditingCommands.ToggleBullets.Execute(null, reopenedMix);
        EditingCommands.ToggleBold.Execute(null, reopenedMix);
        Check(PlainTextEditor.Text(reopenedMix) == plain && reopenedMix.Document.Blocks.All(b => b is Paragraph),
            "Rich-text commands cannot silently turn the plain document into lists or formatting lost on a view switch");
        await SelectReopened(0);
        PlainTextEditor.Select(reopenedMix, 2, 5, backward: true);
        var activeEnd = PlainTextEditor.Offset(reopenedMix, reopenedMix.CaretPosition);
        ReopenedClick("ReadButton");
        var reopenedRead = (RichTextBox)reopened.FindName("Reader");
        Check(PlainTextEditor.Offset(reopenedRead, reopenedRead.Selection.Start) == 2 && PlainTextEditor.Offset(reopenedRead, reopenedRead.Selection.End) == 7 && PlainTextEditor.Offset(reopenedRead, reopenedRead.CaretPosition) == activeEnd,
            "Switching views retains both a backwards selection and its active cursor end");
        ReopenedClick("SplitButton");
        Check(PlainTextEditor.Offset(reopenedMix, reopenedMix.CaretPosition) == activeEnd, "Returning to Mix preserves selection direction as well as its character range");
        reopened.Close();
        var legacyRoot = Path.Combine(root, "legacy-pending");
        var legacyLibrary = new LibraryStore(legacyRoot); var legacyStore = legacyLibrary.OpenBook(legacyLibrary.GetBooks().Single());
        var legacySection = legacyStore.CreateNotebook("Older pending ink"); var legacyDir = legacyStore.NotebookDirectory(legacySection);
        legacyStore.Commit(legacyDir, "", "Legacy", new());
        legacyStore.SavePending(legacyDir, Program.Hello(), new InkPeriod(DateTimeOffset.Now.AddMinutes(-1), DateTimeOffset.Now));
        legacyStore.SaveSettings(new AppSettings { ManualSave = true, LastNotebook = legacySection.Id });
        var legacyWindow = new MainWindow(legacyRoot); legacyWindow.Show(); await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
        ((Button)legacyWindow.FindName("OpenBookButton")).RaiseEvent(new RoutedEventArgs(Button.ClickEvent)); await Task.Delay(450);
        Check(legacyWindow.PendingPositions.Count == 1, "Pending ink from older releases migrates as one whole-word group at the document end");
        ((Button)legacyWindow.FindName("SaveButton")).RaiseEvent(new RoutedEventArgs(Button.ClickEvent));
        deadline = DateTime.UtcNow.AddSeconds(30);
        while (DateTime.UtcNow < deadline && legacyStore.ReadPending(legacyDir).Count > 0) await Task.Delay(100);
        Check(legacyStore.ReadText(legacyDir) == "Legacy HELLO", "Older pending strokes still recognize complete words after upgrading to anchored insertion");
        legacyWindow.Close();
        return report;
    }
    private static Button? FindButton(DependencyObject parent, string content)
    {
        if (parent is Button button && Equals(button.Content, content)) return button;
        for (var i = 0; i < System.Windows.Media.VisualTreeHelper.GetChildrenCount(parent); i++)
            if (FindButton(System.Windows.Media.VisualTreeHelper.GetChild(parent, i), content) is { } found) return found;
        return null;
    }
}


