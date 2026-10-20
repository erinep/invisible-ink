using System.IO;
using System.Runtime.InteropServices;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Documents;
using System.Windows.Input;
using System.Windows.Interop;
using System.Windows.Media;
using System.Windows.Threading;
using InvisibleInk;

internal static class WorkspaceLayoutChecks
{
    internal static async Task<List<string>> Run(string root)
    {
        var report = new List<string>();
        void Check(bool condition, string message) { if (!condition) throw new Exception(message); report.Add("PASS: " + message); }
        var library = new LibraryStore(root); var book = library.GetBooks().Single(); var store = library.OpenBook(book);
        var section = store.CreateNotebook("Reading layout"); var dir = store.NotebookDirectory(section);
        var prose = string.Join(" ", Enumerable.Repeat("One two three four five six seven eight nine ten.", 60)) + "\n\nA deliberate paragraph break stays here.";
        var when = DateTimeOffset.Now;
        var (text, metadata) = NotebookStore.AppendWriting("", NotebookMetadata.Empty, prose, when, when);
        store.Commit(dir, "", text, new(), metadata);
        var original = File.ReadAllBytes(NotebookStore.TextPath(dir));
        var window = new MainWindow(root); window.Show(); await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
        ((Button)window.FindName("OpenBookButton")).RaiseEvent(new RoutedEventArgs(Button.ClickEvent));
        await Dispatcher.Yield(DispatcherPriority.ApplicationIdle); await Task.Delay(400);
        ((Button)window.FindName("ReadButton")).RaiseEvent(new RoutedEventArgs(Button.ClickEvent));
        await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
        foreach (var width in new[] { 1040d, 1320d })
        {
            window.Width = width; window.UpdateLayout(); await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
            var reader = (RichTextBox)window.FindName("Reader"); reader.UpdateLayout();
            var paragraph = (Paragraph)reader.Document.Blocks.FirstBlock;
            var run = paragraph.Inlines.OfType<Run>().First();
            var start = run.ContentStart.GetCharacterRect(LogicalDirection.Forward);
            var later = run.ContentStart.GetPositionAtOffset(40)!.GetCharacterRect(LogicalDirection.Forward);
            Check(Math.Abs(start.Y - later.Y) < 1 && later.X > start.X + 300,
                $"Read uses the available page width at {width}px rather than wrapping after a few words");
            Check(run.Text == text && run.Text.Contains("\n\n") && !reader.IsReadOnly,
                "Read preserves deliberate paragraph breaks and the original prose without inserting display newlines");
        }
        Program.Capture(window, "reading-fluid.png");
        var fullReader = (RichTextBox)window.FindName("Reader");
        var readProse = new TextRange(fullReader.Document.ContentStart, fullReader.Document.ContentEnd).Text;
        var firstRun = ((Paragraph)fullReader.Document.Blocks.FirstBlock).Inlines.OfType<Run>().First();
        var firstPoint = firstRun.ContentStart.GetCharacterRect(LogicalDirection.Forward).TopLeft;
        var workspace = (FrameworkElement)window.FindName("WorkspaceGrid");
        var readOrigin = fullReader.TranslatePoint(firstPoint, workspace);
        ((Button)window.FindName("SplitButton")).RaiseEvent(new RoutedEventArgs(Button.ClickEvent));
        window.UpdateLayout(); await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
        var mixedReader = (RichTextBox)window.FindName("LiveText");
        var mixedRun = ((Paragraph)mixedReader.Document.Blocks.FirstBlock).Inlines.OfType<Run>().First();
        var mixedPoint = mixedRun.ContentStart.GetCharacterRect(LogicalDirection.Forward).TopLeft;
        var mixedOrigin = mixedReader.TranslatePoint(mixedPoint, workspace);
        Check(new TextRange(mixedReader.Document.ContentStart, mixedReader.Document.ContentEnd).Text == readProse && mixedReader.FontFamily.Source == fullReader.FontFamily.Source && mixedReader.FontSize == fullReader.FontSize && mixedReader.Document.PagePadding == fullReader.Document.PagePadding,
            "Mix and Read use identical prose, timestamp annotations, font and document padding");
        Check(Math.Abs(readOrigin.X - mixedOrigin.X) < 1 && Math.Abs(readOrigin.Y - mixedOrigin.Y) < 1 && ((Border)window.FindName("SplitPane")).Background == ((Border)window.FindName("PaperContent")).Background,
            "Opening Mix keeps the same text origin and paper as Read while revealing the input area below");
        var mixedLater = mixedRun.ContentStart.GetPositionAtOffset(40)!.GetCharacterRect(LogicalDirection.Forward);
        Check(Math.Abs(mixedPoint.Y - mixedLater.Y) < 1 && mixedLater.X > mixedPoint.X + 300,
            "Mix wraps prose at the same full-page width as Read");
        Program.Capture(window, "mix-reading-page.png");
        mixedReader.ScrollToEnd(); window.UpdateLayout(); await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
        var mixedOffset = mixedReader.VerticalOffset;
        Check(mixedOffset > 100, "The reading continuity check uses a document that requires scrolling");
        ((Button)window.FindName("ReadButton")).RaiseEvent(new RoutedEventArgs(Button.ClickEvent));
        window.UpdateLayout(); await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
        var readOffset = fullReader.VerticalOffset;
        Check(readOffset > 0 && Math.Abs(readOffset - Math.Min(mixedOffset, fullReader.ExtentHeight - fullReader.ViewportHeight)) < 1, "Read retains the Mix scroll position within its larger viewport");
        ((Button)window.FindName("SplitButton")).RaiseEvent(new RoutedEventArgs(Button.ClickEvent));
        window.UpdateLayout(); await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
        Check(Math.Abs(mixedReader.VerticalOffset - readOffset) < 1,
            "Mix restores the reading scroll position when switching from Read");
        ((Button)window.FindName("WriteButton")).RaiseEvent(new RoutedEventArgs(Button.ClickEvent));
        window.Width = 1040; window.UpdateLayout(); await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
        var bar = (FrameworkElement)window.FindName("ControlBar");
        var widgets = new[] { "IdleSlider", "FadeSlider", "ParagraphButton", "UndoButton", "SaveButton", "StatusText", "PaperButton", "ZenButton" };
        Check(bar.ActualHeight <= 64 && widgets.All(name =>
        {
            var element = (FrameworkElement)window.FindName(name);
            var bounds = element.TransformToAncestor(bar).TransformBounds(new Rect(element.RenderSize));
            return bounds.Left >= 0 && bounds.Top >= 0 && bounds.Right <= bar.ActualWidth + 1 && bounds.Bottom <= bar.ActualHeight + 1;
        }), "Writing controls fit in one compact bottom bar at the minimum window width");
        var themes = (ComboBox)window.FindName("PaperThemePicker"); var patterns = (ComboBox)window.FindName("PaperPatternPicker");
        var ink = (ResponsiveInkCanvas)window.FindName("Ink");
        foreach (var paper in PaperStyles.Themes)
        {
            themes.SelectedValue = paper.Id;
            foreach (var pattern in PaperStyles.Patterns)
            {
                patterns.SelectedValue = pattern.Id; window.UpdateLayout();
                var ruling = (PaperRuling)window.FindName("Ruling");
                Check(ink.DefaultDrawingAttributes.Color == PaperStyles.Brush(paper.Ink).Color && ruling.Pattern == pattern.Id,
                    $"Paper {paper.Title} / {pattern.Title} applies matching ink and ruling");
            }
            Program.Capture(window, "paper-" + paper.Id + ".png");
        }
        themes.SelectedValue = "slate"; patterns.SelectedValue = "dots";
        Check(File.ReadAllBytes(NotebookStore.TextPath(dir)).SequenceEqual(original), "Changing paper, reading and resizing leave saved prose unchanged");
        ((Slider)window.FindName("IdleSlider")).Value = 5;
        var pending = Program.Hello()[0]; pending.DrawingAttributes = ink.DefaultDrawingAttributes.Clone();
        ink.Strokes.Add(pending); ink.RaiseEvent(new System.Windows.Controls.InkCanvasStrokeCollectedEventArgs(pending) { RoutedEvent = InkCanvas.StrokeCollectedEvent });
        var originalPoints = pending.StylusPoints.ToArray();
        themes.SelectedValue = "white";
        Check(pending.DrawingAttributes.Color == PaperStyles.Brush(PaperStyles.Find("white").Ink).Color, "Unprocessed ink remains visible when switching from dark to light paper");
        themes.SelectedValue = "slate";
        Check(pending.DrawingAttributes.Color == ink.DefaultDrawingAttributes.Color && pending.StylusPoints.SequenceEqual(originalPoints), "Paper changes adapt ink contrast without changing pen points or pressure");
        var normalWidth = window.Width; var normalHeight = window.Height;
        PressKey(window, Key.F11); await Task.Delay(150); window.UpdateLayout();
        var shell = (FrameworkElement)window.FindName("ShellRoot");
        var screenStart = shell.PointToScreen(new Point(0, 0)); var screenEnd = shell.PointToScreen(new Point(shell.ActualWidth, shell.ActualHeight));
        var monitor = new MonitorInfo { Size = Marshal.SizeOf<MonitorInfo>() };
        if (!GetMonitorInfo(MonitorFromWindow(new WindowInteropHelper(window).Handle, 2), ref monitor)) throw new Exception("Cannot inspect full-screen bounds.");
        Check(new[] { "CaptionBar", "DeskHeader", "SectionTabs", "SectionHeading" }.All(name => ((UIElement)window.FindName(name)).Visibility == Visibility.Collapsed) && bar.IsVisible,
            "F11 enters zen writing with navigation and title bar hidden and the compact controls still available");
        Check(Math.Abs(screenStart.X - monitor.Monitor.Left) < 2 && Math.Abs(screenStart.Y - monitor.Monitor.Top) < 2 && Math.Abs(screenEnd.X - monitor.Monitor.Right) < 2 && Math.Abs(screenEnd.Y - monitor.Monitor.Bottom) < 2,
            "Zen mode fills the monitor rather than only the normal maximized work area");
        Program.Capture(window, "zen-writing.png");
        PressKey(window, Key.Escape); await Task.Delay(150); window.UpdateLayout();
        Check(window.WindowState == WindowState.Normal && window.Width == normalWidth && window.Height == normalHeight && ((UIElement)window.FindName("SectionTabs")).IsVisible,
            "Escape exits zen and restores the previous window size and section navigation");
        window.WindowState = WindowState.Maximized; await Task.Delay(100);
        PressKey(window, Key.F11); await Task.Delay(100);
        PressKey(window, Key.Escape); await Task.Delay(100); window.UpdateLayout();
        var normalBottom = shell.PointToScreen(new Point(shell.ActualWidth, shell.ActualHeight));
        Check(window.WindowState == WindowState.Maximized && normalBottom.Y <= monitor.Work.Bottom + 1 && ((UIElement)window.FindName("CaptionBar")).IsVisible,
            "Leaving zen restores an originally maximized window above the taskbar");
        Check(ink.Strokes.Count == 1 && store.ReadPending(dir).Count == 1 && File.ReadAllBytes(NotebookStore.TextPath(dir)).SequenceEqual(original),
            "Zen transitions preserve pending handwriting and saved text");
        window.Close();
        Check(store.LoadSettings().PaperTheme == "slate" && store.LoadSettings().PaperPattern == "dots", "Paper colour and ruling persist per book");
        var reopened = new MainWindow(root); reopened.Show(); await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
        ((Button)reopened.FindName("OpenBookButton")).RaiseEvent(new RoutedEventArgs(Button.ClickEvent));
        await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
        var recoveredInk = (ResponsiveInkCanvas)reopened.FindName("Ink");
        Check(recoveredInk.Strokes.Count == 1 && recoveredInk.Strokes[0].DrawingAttributes.Color == PaperStyles.Brush(PaperStyles.Find("slate").Ink).Color && (string)((ComboBox)reopened.FindName("PaperPatternPicker")).SelectedValue == "dots", "Reopening restores paper preferences and pending handwriting with readable contrast");
        reopened.Close();
        return report;
    }
    private static void PressKey(Window window, Key key) => window.RaiseEvent(new KeyEventArgs(Keyboard.PrimaryDevice, PresentationSource.FromVisual(window), Environment.TickCount, key) { RoutedEvent = Keyboard.PreviewKeyDownEvent });
    [StructLayout(LayoutKind.Sequential)] private struct NativeRect { public int Left, Top, Right, Bottom; }
    [StructLayout(LayoutKind.Sequential)] private struct MonitorInfo { public int Size; public NativeRect Monitor, Work; public int Flags; }
    [DllImport("user32.dll")] private static extern IntPtr MonitorFromWindow(IntPtr hwnd, uint flags);
    [DllImport("user32.dll", CharSet = CharSet.Auto)] private static extern bool GetMonitorInfo(IntPtr monitor, ref MonitorInfo info);
}
