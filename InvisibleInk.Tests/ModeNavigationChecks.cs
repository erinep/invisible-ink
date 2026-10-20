using System.IO;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Media;
using System.Windows.Threading;
using InvisibleInk;

internal static class ModeNavigationChecks
{
    internal static async Task<List<string>> Run(string root)
    {
        var report = new List<string>();
        void Check(bool ok, string message) { if (!ok) throw new Exception(message); report.Add("PASS: " + message); }
        var library = new LibraryStore(root); var store = library.OpenBook(library.GetBooks().Single());
        var section = store.CreateNotebook("Mode navigation"); var dir = store.NotebookDirectory(section);
        store.Commit(dir, "", "Saved writing stays intact.", new());
        var window = new MainWindow(root); window.Show(); await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
        void Click(string name) => ((Button)window.FindName(name)).RaiseEvent(new RoutedEventArgs(Button.ClickEvent));
        Click("OpenBookButton"); await Task.Delay(450);
        ((CheckBox)window.FindName("ManualSaveToggle")).IsChecked = true;
        var ink = (ResponsiveInkCanvas)window.FindName("Ink");
        var pane = (FrameworkElement)window.FindName("SplitPane");
        var reader = (FrameworkElement)window.FindName("Reader");
        var paper = (FrameworkElement)window.FindName("PaperHost");
        var workspace = (FrameworkElement)window.FindName("WorkspaceGrid");
        bool Selected(string name) => ((SolidColorBrush)((Button)window.FindName(name)).Background).Color == (Color)ColorConverter.ConvertFromString("#574834");
        async Task Layout() { window.UpdateLayout(); await Dispatcher.Yield(DispatcherPriority.ApplicationIdle); }
        Click("SplitButton"); await Layout();
        Check(pane.IsVisible && ink.IsVisible && !reader.IsVisible && Selected("SplitButton") && !Selected("WriteButton") && !Selected("ReadButton"), "Mix shows stacked text and ink with only Mix highlighted");
        Click("WriteButton"); await Layout();
        Program.Capture(window, "mix-to-write.png");
        Check(!pane.IsVisible && !reader.IsVisible && ink.IsVisible && paper.ActualHeight >= workspace.ActualHeight - 1 && Selected("WriteButton") && !Selected("SplitButton"), "Clicking Write from Mix opens the full writing page");
        var stroke = Program.Hello()[0]; ink.Strokes.Add(stroke);
        ink.RaiseEvent(new InkCanvasStrokeCollectedEventArgs(stroke) { RoutedEvent = InkCanvas.StrokeCollectedEvent });
        Click("SplitButton"); Click("SplitButton"); await Layout();
        Check(pane.IsVisible && ink.Strokes.Contains(stroke), "Clicking the selected Mix button keeps Mix open and preserves pending ink");
        Click("WriteButton"); await Layout();
        var hit = window.InputHitTest(ink.TranslatePoint(new Point(150, 100), window)) as DependencyObject;
        while (hit is not null && hit != ink) hit = VisualTreeHelper.GetParent(hit);
        Check(hit == ink && ink.Strokes.Contains(stroke) && store.ReadPending(dir).Count == 1, "The reopened Write page accepts input and retains journaled handwriting");
        Click("UndoButton");
        Click("SplitButton"); Click("ReadButton"); await Layout();
        Check(reader.IsVisible && !pane.IsVisible && Selected("ReadButton") && !Selected("WriteButton") && !Selected("SplitButton"), "Read from Mix highlights only Read");
        Click("WriteButton"); await Layout();
        Check(!reader.IsVisible && !pane.IsVisible && ink.IsVisible && Selected("WriteButton"), "Write from Read opens the full writing page even when Mix was used previously");
        Check(!store.LoadSettings().SplitView && store.ReadText(dir) == "Saved writing stays intact.", "Explicit Write selection is remembered without changing saved prose");
        window.Close();
        var reopened = new MainWindow(root); reopened.Show(); await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
        ((Button)reopened.FindName("OpenBookButton")).RaiseEvent(new RoutedEventArgs(Button.ClickEvent)); await Task.Delay(450);
        Check(!((FrameworkElement)reopened.FindName("SplitPane")).IsVisible && ((FrameworkElement)reopened.FindName("Ink")).IsVisible, "Reopening the book retains the full Write layout");
        reopened.Close();
        return report;
    }
}
