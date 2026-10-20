using System.ComponentModel;
using System.Diagnostics;
using System.Text.RegularExpressions;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Documents;
using System.Windows.Ink;
using System.Windows.Input;
using System.Windows.Media;
using System.Windows.Media.Animation;
using System.Windows.Threading;
using System.IO;
using System.Text.Json;

namespace InvisibleInk;

public partial class MainWindow : Window
{
    private NotebookStore store;
    private readonly LibraryStore library;
    private BookInfo? book;
    private readonly HandwritingService handwriting = new();
    private readonly DispatcherTimer clock = new() { Interval = TimeSpan.FromMilliseconds(45) };
    private AppSettings settings;
    private readonly StrokeCollection inFlight = new();
    private readonly List<Guid> pendingFadeLayers = [];
    private readonly Queue<PenInputTrace> penTraces = new();
    private NotebookInfo? notebook;
    private string? currentDir;
    private string text = "";
    private NotebookMetadata metadata = NotebookMetadata.Empty;
    private bool loading = true, busy, reading, penDown, recognitionBlocked, closing, recoveryRequired;
    private DateTime lastInput = DateTime.UtcNow;
    private DateTimeOffset burstStarted = DateTimeOffset.Now;
    private InkPeriod? flightPeriod;
    internal HandwritingService RecognitionService => handwriting;
    internal SavedTextCursor ReadingCursor { get; }
    internal SavedTextCursor MixedCursor { get; }
    private StrokeCollection Pending => new(inFlight.Concat(Ink.Strokes));

    public MainWindow() : this(null) { }
    public MainWindow(string? root)
    {
        InitializeComponent();
        ReadingCursor = SavedTextCursor.Attach(Reader, () => document.ActiveCaret, () => document.Metadata.Sessions, () => PendingPositions, () => settings?.ShowParagraphMarks == true, () => document.Text);
        MixedCursor = SavedTextCursor.Attach(LiveText, () => document.ActiveCaret, () => document.Metadata.Sessions, () => PendingPositions, () => settings?.ShowParagraphMarks == true, () => document.Text);
        InitializeEditing();
        WindowBounds.Attach(this);
        library = new LibraryStore(root);
        store = library.OpenBook(library.GetBooks()[0]); settings = store.LoadSettings();
        NormalizeTiming();
        settings.PenWidth = Math.Clamp(settings.PenWidth, 1, 5);

        // ResponsiveInkCanvas renders bounded pieces while retaining the complete
        // input separately. Recognition receives every original tablet sample.
        Ink.DefaultDrawingAttributes = new DrawingAttributes { Color = Color.FromRgb(43, 37, 33), Width = settings.PenWidth, Height = settings.PenWidth, FitToCurve = false, IgnorePressure = false };
        ApplySettings();
        Ink.PreviewTouchDown += (_, e) => e.Handled = true;
        Ink.PreviewStylusMove += (_, e) => { if (!e.StylusDevice.InAir) lastInput = DateTime.UtcNow; };
        Ink.PreviewMouseMove += (_, e) => { if (e.LeftButton == MouseButtonState.Pressed && (!settings.PenOnly || e.StylusDevice is not null)) lastInput = DateTime.UtcNow; };
        Ink.LostStylusCapture += (_, _) => penDown = false;
        Ink.LostMouseCapture += (_, _) => penDown = false;
        PreviewKeyDown += OnKey;
        Loaded += (_, _) => InitializeLibrary();
        clock.Tick += Tick;
    }
    private void InitializeLibrary()
    {
        try
        {
            RefreshBooks();
            loading = false;
            EngineText.Text = handwriting.Languages.Count > 0 ? "" : "Handwriting language needs setup";
        }
        catch (Exception ex) { loading = false; Ink.IsEnabled = false; ShowNotice("Couldn't open this notebook. Your files have been kept. " + ex.Message); }
    }
    private void RefreshBooks(string? selectedId = null)
    {
        var books = library.GetBooks();
        BookPicker.ItemsSource = books;
        BookPicker.SelectedItem = books.FirstOrDefault(b => b.Id == selectedId) ?? books.FirstOrDefault();
    }
    private void Minimize_Click(object sender, RoutedEventArgs e) => SystemCommands.MinimizeWindow(this);
    private void Maximize_Click(object sender, RoutedEventArgs e)
    {
        if (WindowState == WindowState.Maximized) SystemCommands.RestoreWindow(this);
        else SystemCommands.MaximizeWindow(this);
    }
    private void Close_Click(object sender, RoutedEventArgs e) => SystemCommands.CloseWindow(this);
    private void Window_StateChanged(object? sender, EventArgs e)
    {
        if (ShellRoot is null) return;
        // The native resize frame extends beyond the screen when maximized.
        // Keep the custom caption and writing surface inside the visible bounds.
        ShellRoot.Margin = !zenMode && WindowState == WindowState.Maximized ? SystemParameters.WindowResizeBorderThickness : new Thickness(0);
        MaximizeGlyph.Text = WindowState == WindowState.Maximized ? "\uE923" : "\uE922";
        MaximizeButton.ToolTip = WindowState == WindowState.Maximized ? "Restore" : "Maximize";
    }
    private void BookCover_Click(object sender, RoutedEventArgs e)
    {
        if (sender is not FrameworkElement { DataContext: BookInfo selected }) return;
        BookPicker.SelectedItem = selected;
        OpenBook_Click(sender, e);
        e.Handled = true;
    }
    private void BookPicker_Changed(object sender, SelectionChangedEventArgs e)
    {
        if (OpenBookButton is null) return;
        OpenBookButton.IsEnabled = RenameBookButton.IsEnabled = BookPicker.SelectedItem is BookInfo;
        LibraryStatus.Text = BookPicker.SelectedItem is BookInfo selected ? "Open “" + selected.Title + "”" : "Choose a book to begin.";
    }
    private void OpenBook_Click(object sender, RoutedEventArgs e)
    {
        if (BookPicker.SelectedItem is not BookInfo selected || busy || penDown || recoveryRequired) return;
        try
        {
            if (!SaveCurrent()) return;
            var next = library.OpenBook(selected);
            var sections = next.GetNotebooks();
            if (sections.Count == 0) sections.Add(next.CreateNotebook(""));
            store = next; book = selected; settings = store.LoadSettings();
            NormalizeTiming();
            settings.PenWidth = Math.Clamp(settings.PenWidth, 1, 5);
    
            ApplySettings();
            BookTitle.Text = book.Title;
            loading = true;
            NotebookPicker.ItemsSource = sections;
            NotebookPicker.SelectedItem = sections.FirstOrDefault(n => n.Id == settings.LastNotebook) ?? sections[0];
            loading = false;
            LoadNotebook((NotebookInfo)NotebookPicker.SelectedItem);
            RefreshTrash(); TrashOverlay.Visibility = Visibility.Collapsed;
            LibraryView.Visibility = Visibility.Collapsed;
            Desk.Visibility = Visibility.Visible;
            clock.Start();
            // Transition only while opening; live handwriting keeps its original visual tree.
            if (SystemParameters.ClientAreaAnimation)
            {
                var duration = TimeSpan.FromMilliseconds(360);
                var shift = new TranslateTransform(28, 0); Desk.RenderTransform = shift;
                var ease = new CubicEase { EasingMode = EasingMode.EaseOut };
                var motion = new DoubleAnimation(28, 0, duration) { EasingFunction = ease, FillBehavior = FillBehavior.Stop };
                motion.Completed += (_, _) => Desk.RenderTransform = Transform.Identity;
                shift.BeginAnimation(TranslateTransform.XProperty, motion);
                Desk.BeginAnimation(OpacityProperty, new DoubleAnimation(0, 1, duration) { FillBehavior = FillBehavior.Stop });
            }
        }
        catch (Exception ex) { loading = false; LibraryStatus.Text = "Couldn't open this book. Your files are kept. " + ex.Message; }
    }
    private void Library_Click(object sender, RoutedEventArgs e)
    {
        if (busy || penDown || recoveryRequired || !SaveCurrent()) return;
        if (zenMode) SetZenMode(false);
        CancelSectionTitle_Click(sender, e);
        clock.Stop();
        InkFades.Clear(); Ink.Strokes.Clear(); inFlight.Clear(); flightPeriod = null; pendingFadeLayers.Clear();
        currentDir = null; notebook = null; text = ""; metadata = NotebookMetadata.Empty;
        Desk.BeginAnimation(OpacityProperty, null); Desk.RenderTransform = Transform.Identity;
        Desk.Visibility = Visibility.Collapsed; LibraryView.Visibility = Visibility.Visible;
        RefreshBooks(book?.Id);
    }
    private void NewBook_Click(object sender, RoutedEventArgs e)
    {
        try { RefreshBooks(library.CreateBook("Untitled book").Id); RenameBook_Click(sender, e); }
        catch (Exception ex) { LibraryStatus.Text = "Couldn't create this book. " + ex.Message; }
    }
    private void RenameBook_Click(object sender, RoutedEventArgs e)
    {
        if (BookPicker.SelectedItem is not BookInfo selected) return;
        editingBook = selected;
        BookTitleInput.Text = selected.Title;
        BookNameEditor.Visibility = Visibility.Visible;
        BookTitleInput.Focus(); BookTitleInput.SelectAll();
    }
    private void ApplySettings()
    {
        ApplyPaper();
        Reader.FontFamily = new FontFamily(settings.Handwritten ? "Segoe Print" : "Courier New");
        Reader.FontSize = settings.Handwritten ? 21 : 19;
        handwriting.SelectLanguage(settings.Recognizer);
        Ink.DefaultDrawingAttributes.Width = Ink.DefaultDrawingAttributes.Height = settings.PenWidth;
        Ink.PenOnlyInput = settings.PenOnly;
        updatingTiming = true;
        IdleSlider.Value = settings.SettleSeconds; FadeSlider.Value = settings.FadeSeconds;
        updatingTiming = false;
        ApplyWorkflowSettings();
    }
    private void LoadNotebook(NotebookInfo selected)
    {
        var space = store.OpenNotebook(selected);
        notebook = selected; currentDir = space.Directory; text = space.Text; metadata = space.Metadata;
        Ink.Strokes.Clear(); inFlight.Clear(); flightPeriod = null; pendingFadeLayers.Clear(); InkFades.Clear();
        RestoreInk(space.Pending, space.Period);
        LoadDocument(space);
        PageTitle.Text = notebook.DisplayTitle; PaperHeading.Text = notebook.DisplayTitle.ToUpperInvariant();
        settings.LastNotebook = notebook.Id; store.SaveSettings(settings);
        RenderReading(); UpdateCounts(); UpdateMode();
    }
    private void RestoreInk(StrokeCollection pending, InkPeriod? period)
    {
        foreach (var stroke in pending)
        {
            var attributes = stroke.DrawingAttributes.Clone(); attributes.Color = Ink.DefaultDrawingAttributes.Color;
            Ink.Strokes.Add(new Stroke(stroke.StylusPoints.Clone(), attributes));
        }
        recognitionBlocked = pending.Count > 0;
        burstStarted = period?.Started ?? DateTimeOffset.Now;
        lastInput = period?.Ended.UtcDateTime ?? DateTime.UtcNow;
        Notice.Visibility = Visibility.Collapsed;
        StatusText.Text = pending.Count > 0 ? "Recovered ink" : "";
        if (pending.Count > 0) ShowNotice("Recovered handwriting is on the paper. Use ‘Save ink’ to recognize it, or ‘Transcribe’ to type it yourself.");
        else if (handwriting.UnavailableReason is not null) ShowNotice(handwriting.UnavailableReason);
    }
    private bool SaveCurrent()
    {
        if (recoveryRequired) return true;
        try
        {
            SaveTiming();
            if (currentDir is not null)
            {
                if (document.Text != persistedText) return SaveDocument();
                store.SavePending(currentDir, Pending, CurrentPeriod());
            }
            return true;
        }
        catch (Exception ex) { ReportSaveFailure("Your writing couldn't be saved. Keep the app open. " + ex.Message); return false; }
    }
    private void Notebook_Changed(object sender, SelectionChangedEventArgs e)
    {
        if (loading || recoveryRequired || NotebookPicker.SelectedItem is not NotebookInfo selected) return;
        if (busy || penDown || !SaveCurrent())
        { loading = true; NotebookPicker.SelectedItem = notebook; loading = false; return; }
        try { CancelSectionTitle_Click(sender, e); LoadNotebook(selected); }
        catch (Exception ex) { loading = true; NotebookPicker.SelectedItem = notebook; loading = false; ShowNotice("Couldn't open that notebook. " + ex.Message); }
    }
    private void NewNotebook_Click(object sender, RoutedEventArgs e)
    {
        if (busy || recoveryRequired || !SaveCurrent()) return;
        var created = store.CreateNotebook("");
        loading = true; NotebookPicker.ItemsSource = store.GetNotebooks(); NotebookPicker.SelectedItem = created; loading = false;
        LoadNotebook(created);
    }
    private void RenameSpace_Click(object sender, RoutedEventArgs e)
    {
        if (busy || penDown || recoveryRequired || notebook is null) return;
        clock.Stop();
        SectionTitleInput.Text = notebook.Title;
        SectionNameEditor.Visibility = Visibility.Visible; PageTitle.Visibility = Visibility.Collapsed;
        SectionTitleInput.Focus(); SectionTitleInput.SelectAll();
    }
    private void Ink_StylusDown(object sender, StylusDownEventArgs e) { BeginPenTarget(); penDown = true; lastInput = DateTime.UtcNow; }
    private void Ink_StylusUp(object sender, StylusEventArgs e) { penDown = false; lastInput = DateTime.UtcNow; }
    private void Ink_MouseDown(object sender, MouseButtonEventArgs e)
    {
        if (settings.PenOnly && e.StylusDevice is null) { e.Handled = true; return; }
        BeginPenTarget(); penDown = true; lastInput = DateTime.UtcNow;
    }
    private void Ink_MouseUp(object sender, MouseButtonEventArgs e) { penDown = false; lastInput = DateTime.UtcNow; }
    private void Ink_StrokeCollected(object sender, InkCanvasStrokeCollectedEventArgs e)
    {
        CollectTarget(e.Stroke);
        if (Ink.Strokes.Count == 1) burstStarted = DateTimeOffset.Now;
        // Keep the collected stroke in place: no remove/re-add handoff at pen-up.
        lastInput = DateTime.UtcNow; recognitionBlocked = false;
        Welcome.Visibility = Visibility.Collapsed;
        if (StatusText.Text == "¶ New paragraph") StatusText.Text = "";
        if (!SaveCurrent()) recognitionBlocked = true;
        UpdateControls();
        // Timing only: no coordinates, handwriting, or recognized text. Written
        // after pen-up, never for an in-progress packet or display frame.
        if (Ink.LastInputTrace is PenInputTrace trace)
        {
            if (penTraces.Count == 8) penTraces.Dequeue();
            penTraces.Enqueue(trace);
            try { File.WriteAllText(Path.Combine(store.Root, "pen-input-diagnostics.json"), JsonSerializer.Serialize(new { Renderer = "raster-v7", Strokes = penTraces }, new JsonSerializerOptions { WriteIndented = true })); }
            catch (Exception ex) when (ex is IOException or UnauthorizedAccessException) { /* Diagnostics must not block writing. */ }
        }
    }
    private void Ink_StrokeErasing(object? sender, InkEraseRequestEventArgs e)
    {
        if (busy) { e.Cancel = true; return; }
        var before = CaptureWorkspace();
        var erased = e.Stroke;
        lastInput = DateTime.UtcNow;
        Dispatcher.BeginInvoke(() =>
        {
            if (!SaveCurrent()) { if (!Ink.Strokes.Contains(erased)) Ink.Strokes.Add(erased); return; }
            inkTargets.Remove(erased); RecordEdit(before, "ink"); UpdateControls();
            ReadingCursor.InvalidateVisual(); MixedCursor.InvalidateVisual();
        });
    }
    private async void Tick(object? sender, EventArgs e)
    {
        if (recoveryRequired || Desk.Visibility != Visibility.Visible || TrashOverlay.Visibility == Visibility.Visible) return;
        InkFades.Prune();
        if (settings.ManualSave || busy || penDown || Ink.IsStrokeActive || recognitionBlocked) return;
        var quiet = (DateTime.UtcNow - lastInput).TotalSeconds;
        if (quiet >= settings.SettleSeconds && Ink.Strokes.Count > 0)
        {
            busy = true;
            try { FadeCompletedInk(); }
            catch (Exception ex) { RestoreUnrecognizedInk(); recognitionBlocked = true; ReportSaveFailure(ex.Message); }
            finally { busy = false; }
        }
        // Ink may vanish immediately, but recognition needs neighboring strokes
        // to distinguish whole words from individual pen marks and letter parts.
        if (!recognitionBlocked && quiet >= Math.Max(settings.SettleSeconds, 3) && Pending.Count > 0)
            await SettleAsync();
    }
    private void FadeCompletedInk()
    {
        if (Ink.Strokes.Count == 0) return;
        var batch = new StrokeCollection(Ink.Strokes);
        var ended = new DateTimeOffset(lastInput, TimeSpan.Zero).ToLocalTime();
        flightPeriod = new InkPeriod(flightPeriod?.Started ?? burstStarted, ended);
        pendingFadeLayers.Add(InkFades.Add(batch, settings.FadeSeconds));
        foreach (var stroke in batch) { inFlight.Add(stroke); Ink.Strokes.Remove(stroke); }
    }
    private void RestoreUnrecognizedInk()
    {
        foreach (var layer in pendingFadeLayers) InkFades.Remove(layer);
        pendingFadeLayers.Clear();
        foreach (var stroke in inFlight.ToArray()) if (!Ink.Strokes.Contains(stroke)) Ink.Strokes.Add(stroke);
        inFlight.Clear(); flightPeriod = null;
    }
    private async Task SettleAsync()
    {
        if (busy || penDown || Ink.IsStrokeActive || recoveryRequired || Pending.Count == 0 || currentDir is not string dir) return;
        busy = true;
        WorkspaceState? before = null;
        try
        {
            FadeCompletedInk();
            var batch = new StrokeCollection(inFlight);
            var started = flightPeriod?.Started ?? burstStarted;
            var ended = flightPeriod?.Ended ?? DateTimeOffset.Now;
            UpdateControls();
            if (!SaveDocument()) { RestoreUnrecognizedInk(); recognitionBlocked = true; return; }
            var results = new List<(DocumentAnchor Target, string Words)>();
            foreach (var group in batch.GroupBy(stroke => inkTargets.TryGetValue(stroke, out var target) ? target : inkTargets[stroke] = document.Anchor()))
                results.Add((group.Key, await handwriting.RecognizeAsync(new StrokeCollection(group))));
            // Typing can continue while recognition runs. Apply to the live anchors,
            // not a stale copy of the text or wherever the user has moved the cursor.
            before = CaptureWorkspace();
            foreach (var (target, words) in results) document.InsertInk(target, words, started, ended);
            var remainder = new StrokeCollection(Ink.Strokes);
            store.Commit(dir, persistedText, document.Text, remainder, document.SavedMetadata, CurrentPeriod(remainder));
            persistedText = document.Text;
            foreach (var stroke in batch) inkTargets.Remove(stroke);
            inFlight.Clear(); flightPeriod = null; pendingFadeLayers.Clear();
            recognitionBlocked = false;
            RecordEdit(before, "recognition");
            if (StatusText.Text is "Recovered ink" or "Recognition failed · ink kept")
            { StatusText.Text = ""; Notice.Visibility = Visibility.Collapsed; }
            AfterDocumentChange();
        }
        catch (Exception ex)
        {
            if (before is not null) { document.Restore(before.Document); text = document.Text; metadata = document.Metadata; }
            RestoreUnrecognizedInk(); recognitionBlocked = true;
            StatusText.Text = "Recognition failed · ink kept";
            ReportSaveFailure(ex.Message);
        }
        finally { busy = false; UpdateControls(); }
    }
    private async void Settle_Click(object sender, RoutedEventArgs e) => await SettleAsync();
    private void Undo_Click(object sender, RoutedEventArgs e) => UndoDocument();
    private void Transcribe_Click(object sender, RoutedEventArgs e)
    {
        if (busy || recoveryRequired || Pending.Count == 0 || currentDir is not string dir) return;
        var values = new List<(DocumentAnchor Target, string Words)>();
        foreach (var target in Pending.Select(stroke => inkTargets[stroke]).Distinct())
        {
            var at = target.Position;
            var context = document.Text[Math.Max(0, at - 35)..at] + "│" + document.Text[at..Math.Min(document.Text.Length, at + 35)];
            var value = WithPausedInk(() => Dialogs.Prompt(this, "Transcribe handwriting", "Type the words for the handwriting at: " + context, multiline: true));
            if (value is null) return;
            values.Add((target, value));
        }
        var before = CaptureWorkspace();
        foreach (var (target, value) in values) document.InsertInk(target, value, burstStarted, DateTimeOffset.Now);
        inFlight.Clear(); Ink.Strokes.Clear(); inkTargets.Clear(); flightPeriod = null; pendingFadeLayers.Clear(); InkFades.Clear();
        if (!SaveDocument())
        { document.Restore(before.Document); foreach (var item in before.Ink) { inkTargets[item.Stroke] = document.Anchor(item.Target); Ink.Strokes.Add(item.Stroke); } return; }
        recognitionBlocked = false; Notice.Visibility = Visibility.Collapsed; StatusText.Text = "";
        RecordEdit(before, "recognition"); AfterDocumentChange(); UpdateControls();
    }
    private void Write_Click(object sender, RoutedEventArgs e)
    {
        if (penDown || Ink.IsStrokeActive || recoveryRequired) return;
        if (!SaveDocument()) return;
        settings.SplitView = false;
        reading = false;
        UpdateMode(); SaveWorkflowSettings();
    }
    private void Read_Click(object sender, RoutedEventArgs e)
    {
        if (penDown || Ink.IsStrokeActive || recoveryRequired || !SaveDocument()) return;
        var offset = SplitPane.Visibility == Visibility.Visible ? LiveText.VerticalOffset : Reader.VerticalOffset;
        reading = true; RenderReading(); UpdateMode(); Reader.Focus();
        Reader.UpdateLayout(); Reader.ScrollToVerticalOffset(offset);
    }
    private void RenderReading()
    {
        var offset = Reader.VerticalOffset;
        SetEditorDocument(Reader);
        Reader.ScrollToVerticalOffset(offset);
    }
    private FlowDocument CreateReadingDocument()
    {
        var document = new FlowDocument { ColumnWidth = double.PositiveInfinity, PagePadding = new Thickness(24, 22, 28, 22), FontFamily = Reader.FontFamily, FontSize = Reader.FontSize, Foreground = Reader.Foreground };
        document.Blocks.Add(new Paragraph(new Run(text)) { Margin = new Thickness(145, 0, 0, 0), LineHeight = 30 });
        return document;
    }
    private void UpdateMode()
    {
        Reader.Visibility = reading ? Visibility.Visible : Visibility.Collapsed;
        Ink.Visibility = InkFades.Visibility = reading ? Visibility.Collapsed : Visibility.Visible;
        Ruling.Visibility = reading ? Visibility.Collapsed : Visibility.Visible;
        Welcome.Visibility = !reading && Ink.Strokes.Count == 0 && text.Length == 0 ? Visibility.Visible : Visibility.Collapsed;
        PageFooter.Text = "";
        TimingControls.Visibility = reading ? Visibility.Collapsed : Visibility.Visible;
        WriteButton.Background = new SolidColorBrush((Color)ColorConverter.ConvertFromString(reading || settings.SplitView ? "#332F29" : "#574834"));
        ReadButton.Background = new SolidColorBrush((Color)ColorConverter.ConvertFromString(reading ? "#574834" : "#332F29"));
        UpdateSplitLayout();
        UpdateLiveText();
        ManualSaveToggle.Visibility = reading ? Visibility.Collapsed : Visibility.Visible;
        UpdateControls();
    }
    private void Settings_Click(object sender, RoutedEventArgs e)
    {
        if (busy || recoveryRequired) return;
        if (WithPausedInk(() => Dialogs.Settings(this, settings, handwriting.Languages)))
        { store.SaveSettings(settings); ApplySettings(); if (reading) RenderReading(); }
    }
    private void OpenFiles_Click(object sender, RoutedEventArgs e)
    {
        if (!SaveCurrent()) return;
        Process.Start(new ProcessStartInfo("explorer.exe", $"\"{currentDir ?? store.Root}\"") { UseShellExecute = true });
    }
    private void UpdateControls()
    {
        TrashSectionButton.IsEnabled = !recoveryRequired && notebook is not null;
        TrashButton.IsEnabled = !recoveryRequired;
        ParagraphButton.IsEnabled = !recoveryRequired;
        RenameSectionButton.IsEnabled = !recoveryRequired;
        UndoButton.IsEnabled = RedoButton.IsEnabled = !recoveryRequired;
        Reader.IsReadOnly = LiveText.IsReadOnly = recoveryRequired;
        SaveButton.IsEnabled = !recoveryRequired;
        RetryButton.Visibility = !reading && Pending.Count > 0 && (recognitionBlocked || handwriting.UnavailableReason is not null) ? Visibility.Visible : Visibility.Collapsed;
        RetryButton.IsEnabled = !recoveryRequired;
        // Routine saves never change button appearance. Each action guards busy,
        // pen-down and empty-ink states in its handler; recovery errors still lock controls.
        NotebookPicker.IsEnabled = ReadButton.IsEnabled = WriteButton.IsEnabled = !recoveryRequired;
        LibraryButton.IsEnabled = !recoveryRequired;
        InkActions.Visibility = reading ? Visibility.Collapsed : Visibility.Visible;
    }
    private void UpdateCounts()
    {
        WordCount.Text = Regex.Matches(text, @"\S+").Count + " words";
        UpdateLiveText();
    }
    private T WithPausedInk<T>(Func<T> showDialog)
    {
        var running = clock.IsEnabled; clock.Stop();
        try { return showDialog(); }
        finally { penDown = false; lastInput = DateTime.UtcNow; if (running) clock.Start(); }
    }
    private void ShowNotice(string message) { NoticeText.Text = message; Notice.Visibility = Visibility.Visible; }
    private void ReportSaveFailure(string message)
    {
        if (currentDir is string dir && File.Exists(Path.Combine(dir, "transaction.json")))
        {
            recoveryRequired = true; Ink.IsEnabled = false; UpdateControls();
            StatusText.Text = "Save interrupted · recovery files kept";
            ShowNotice("A save was interrupted. Close and reopen Invisible Ink to finish recovery. Your text and pending ink are kept in the notebook folder. " + message);
        }
        else ShowNotice(message);
    }
    private async void OnKey(object sender, KeyEventArgs e)
    {
        if (e.Key == Key.F11 && Desk.Visibility == Visibility.Visible && TrashOverlay.Visibility != Visibility.Visible) { e.Handled = true; Zen_Click(sender, e); return; }
        if (e.Key == Key.Escape && zenMode) { e.Handled = true; Zen_Click(sender, e); return; }
        if (TrashOverlay.Visibility == Visibility.Visible) { if (e.Key == Key.Escape) { e.Handled = true; CloseTrash_Click(sender, e); } return; }
        if (Desk.Visibility != Visibility.Visible || Keyboard.Modifiers != ModifierKeys.Control) return;
        if (SectionNameEditor.Visibility == Visibility.Visible) return;
        if (e.Key == Key.Enter) { e.Handled = true; Paragraph_Click(sender, e); }
        else if (e.Key == Key.S) { e.Handled = true; if (Pending.Count > 0) await SettleAsync(); else SaveDocument(); }
        else if (e.Key == Key.Z) { e.Handled = true; Undo_Click(sender, e); }
        else if (e.Key == Key.Y) { e.Handled = true; Redo_Click(sender, e); }
    }
    private void Window_Closing(object? sender, CancelEventArgs e)
    {
        if (closing) return;
        if (busy) { e.Cancel = true; ShowNotice("The ink is still settling. Close the window once it finishes."); return; }
        if (!SaveCurrent()) { e.Cancel = true; return; }
        if (!SaveDocument()) { e.Cancel = true; return; }
        closing = true; clock.Stop(); documentSaveTimer.Stop(); handwriting.Dispose();
    }
}
