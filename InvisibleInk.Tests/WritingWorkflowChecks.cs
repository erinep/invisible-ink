using System.IO;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Documents;
using System.Windows.Threading;
using InvisibleInk;

internal static class WritingWorkflowChecks
{
    internal static async Task<List<string>> Run(string root)
    {
        var report = new List<string>();
        void Check(bool ok, string message) { if (!ok) throw new Exception(message); report.Add("PASS: " + message); }
        var library = new LibraryStore(root); var store = library.OpenBook(library.GetBooks().Single());
        var section = store.CreateNotebook("Split writing"); var dir = store.NotebookDirectory(section);
        var window = new MainWindow(root); window.Show(); await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
        void Click(string name) => ((Button)window.FindName(name)).RaiseEvent(new RoutedEventArgs(Button.ClickEvent));
        Click("OpenBookButton"); await Task.Delay(450);
        var ink = (ResponsiveInkCanvas)window.FindName("Ink");
        var live = (RichTextBox)window.FindName("LiveText");
        string LiveBody() => string.Concat(live.Document.Blocks.OfType<Paragraph>().SelectMany(p => p.Inlines.OfType<Run>()).Select(r => r.Text));
        var manual = (CheckBox)window.FindName("ManualSaveToggle");
        var idle = (Slider)window.FindName("IdleSlider"); idle.Value = 0;
        void Write()
        {
            foreach (var stroke in Program.Hello())
            {
                ink.Strokes.Add(stroke);
                ink.RaiseEvent(new InkCanvasStrokeCollectedEventArgs(stroke) { RoutedEvent = InkCanvas.StrokeCollectedEvent });
            }
        }
        async Task WaitForSave()
        {
            var until = DateTime.UtcNow.AddSeconds(25);
            while (DateTime.UtcNow < until && (ink.Strokes.Count > 0 || store.ReadPending(dir).Count > 0)) await Task.Delay(100);
            Check(store.ReadPending(dir).Count == 0 && ink.Strokes.Count == 0, "Explicit or automatic recognition finishes and clears pending ink");
        }
        Click("SplitButton");
        Write(); await Task.Delay(200);
        Check(ink.Strokes.Count == 0, "Zero-idle ink starts fading before recognition");
        manual.IsChecked = true;
        await Task.Delay(3400);
        Check(ink.Strokes.Count == Program.Hello().Count && store.ReadPending(dir).Count == ink.Strokes.Count && store.ReadText(dir) == "",
            "Manual mode restores fading ink and keeps it visible and recoverable beyond the automatic recognition delay");
        Click("SaveButton"); await WaitForSave();
        Check(!live.IsReadOnly && LiveBody() == store.ReadText(dir) && LiveBody().Contains("HELLO", StringComparison.OrdinalIgnoreCase),
            "Split displays the exact saved text immediately after manual recognition");
        window.UpdateLayout(); await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
        var mixBefore = window.MixedCursor.Position;
        Click("ParagraphButton"); window.UpdateLayout(); await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
        var mixAfter = window.MixedCursor.Position;
        Check(!mixBefore.IsEmpty && !mixAfter.IsEmpty && mixAfter.Y > mixBefore.Y + 20 && LiveBody().EndsWith(Environment.NewLine),
            "Paragraph immediately moves the persistent Mix cursor down into the next paragraph without a popup");
        var bytes = File.ReadAllBytes(NotebookStore.TextPath(dir));
        Click("MarksButton");
        Check(!LiveBody().Contains("¶") && bytes.SequenceEqual(File.ReadAllBytes(NotebookStore.TextPath(dir))),
            "Paragraph marks reveal newlines without modifying the text file");
        Click("MarksButton"); manual.IsChecked = false;
        Write(); await Task.Delay(3300); await WaitForSave();
        Check(LiveBody() == store.ReadText(dir) && LiveBody().Length > System.Text.Encoding.UTF8.GetString(bytes).TrimStart('\uFEFF').Length,
            "Split also refreshes after automatic recognition without switching modes");
        window.Width = 1040; window.UpdateLayout(); await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
        var bar = (FrameworkElement)window.FindName("ControlBar");
        var controls = new[] { "WriteButton", "ReadButton", "ManualSaveToggle", "SplitButton", "MarksButton", "ZenButton", "SaveButton", "ParagraphButton" };
        Check(controls.All(name =>
        {
            var control = (FrameworkElement)window.FindName(name);
            var rect = control.TransformToAncestor(bar).TransformBounds(new Rect(control.RenderSize));
            return rect.Left >= 0 && rect.Right <= bar.ActualWidth + 1 && rect.Bottom <= bar.ActualHeight + 1;
        }) && bar.ActualHeight <= 64, "Mode, manual, split and paragraph controls fit the bottom toolbar at minimum width");
        var workspace = (FrameworkElement)window.FindName("WorkspaceGrid");
        var pane = (FrameworkElement)window.FindName("SplitPane");
        var paper = (FrameworkElement)window.FindName("PaperHost");
        foreach (var height in new[] { 760d, 940d })
        {
            window.Height = height; window.UpdateLayout(); await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
            var textBounds = pane.TransformToAncestor(workspace).TransformBounds(new Rect(pane.RenderSize));
            var inkBounds = paper.TransformToAncestor(workspace).TransformBounds(new Rect(paper.RenderSize));
            Check(textBounds.Bottom <= inkBounds.Top && textBounds.Height > inkBounds.Height && Math.Abs(textBounds.Width - inkBounds.Width) < 1 && inkBounds.Height == 180 && ink.ActualHeight >= 100,
                $"Text + Ink at {height}px gives saved text the larger upper pane and a compact full-width input area below");
        }
        var rows = ((Grid)workspace).RowDefinitions;
        rows[2].Height = new GridLength(150); window.UpdateLayout();
        Click("MarksButton"); window.UpdateLayout();
        Check(rows[2].Height.Value == 150, "Showing paragraph marks preserves the resized input area");
        Click("MarksButton");
        Program.Capture(window, "text-and-ink.png");
        Click("ReadButton"); await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
        Check(((FrameworkElement)window.FindName("Reader")).IsVisible && !((FrameworkElement)window.FindName("SplitPane")).IsVisible,
            "Toolbar Read opens the full reading page");
        window.UpdateLayout();
        Check(paper.ActualHeight > workspace.ActualHeight - 1, "Read uses the full page height after leaving Text + Ink");
        window.UpdateLayout(); await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
        var readBefore = window.ReadingCursor.Position;
        Click("ParagraphButton"); window.UpdateLayout(); await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
        var readAfter = window.ReadingCursor.Position;
        Check(!readBefore.IsEmpty && !readAfter.IsEmpty && readAfter.Y > readBefore.Y + 20 && ((FrameworkElement)window.FindName("ParagraphButton")).IsVisible,
            "Read keeps its end cursor visible without focus and moves it down when Paragraph is clicked");
        Program.Capture(window, "read-paragraph-cursor.png");
        var saved = File.ReadAllBytes(NotebookStore.TextPath(dir));
        Click("MarksButton");
        var reader = (RichTextBox)window.FindName("Reader");
        Check(!new TextRange(reader.Document.ContentStart, reader.Document.ContentEnd).Text.Contains("¶") && saved.SequenceEqual(File.ReadAllBytes(NotebookStore.TextPath(dir))),
            "Full Read displays paragraph marks without changing saved prose");
        Click("MarksButton");
        Click("WriteButton");
        Check(!((FrameworkElement)window.FindName("SplitPane")).IsVisible, "Write selects the full canvas instead of restoring Mix");
        Click("SplitButton");
        Check(((FrameworkElement)window.FindName("SplitPane")).IsVisible, "Mix restores the stacked text and ink view");
        Click("ZenButton"); await Task.Delay(100);
        Check(((FrameworkElement)window.FindName("SplitPane")).IsVisible && ((FrameworkElement)window.FindName("ReadButton")).IsVisible && ((FrameworkElement)window.FindName("WriteButton")).IsVisible,
            "Split and toolbar mode controls remain available in zen mode");
        Click("ZenButton");
        manual.IsChecked = true; Click("MarksButton"); Write(); window.Close();
        var reopened = new MainWindow(root); reopened.Show(); await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
        ((Button)reopened.FindName("OpenBookButton")).RaiseEvent(new RoutedEventArgs(Button.ClickEvent));
        await Task.Delay(400);
        Check(((CheckBox)reopened.FindName("ManualSaveToggle")).IsChecked == true && ((FrameworkElement)reopened.FindName("SplitPane")).IsVisible && !new TextRange(((RichTextBox)reopened.FindName("LiveText")).Document.ContentStart, ((RichTextBox)reopened.FindName("LiveText")).Document.ContentEnd).Text.Contains("¶") && ((ResponsiveInkCanvas)reopened.FindName("Ink")).Strokes.Count == Program.Hello().Count,
            "Manual mode, split, paragraph marks and unfinished ink survive restarting");
        reopened.Close();
        return report;
    }
}
