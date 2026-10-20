using System.IO;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Ink;
using System.Windows.Input;
using System.Windows.Media;
using System.Windows.Threading;
using InvisibleInk;

internal static class RecognitionAccuracyChecks
{
    internal static async Task<List<string>> Run(string root)
    {
        var report = new List<string>();
        using var service = new HandwritingService();
        var words = Program.Hello();
        var second = Program.Hello(); second.Transform(new Matrix(1, 0, 0, 1, 330, 0), false);
        words.Add(second);
        var expected = await service.RecognizeAsync(words);
        if (expected != "HELLO HELLO") throw new Exception("Accuracy fixture changed: " + expected);
        foreach (var idle in new[] { 0d, 3d })
        {
            var library = new LibraryStore(Path.Combine(root, "idle-" + idle));
            var window = new MainWindow(library.Root);
            window.Show(); await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
            ((Button)window.FindName("OpenBookButton")).RaiseEvent(new RoutedEventArgs(Button.ClickEvent));
            await Dispatcher.Yield(DispatcherPriority.ApplicationIdle); await Task.Delay(400);
            ((Slider)window.FindName("IdleSlider")).Value = idle;
            ((Slider)window.FindName("FadeSlider")).Value = 0;
            var ink = (ResponsiveInkCanvas)window.FindName("Ink");
            var store = library.OpenBook((BookInfo)((ListBox)window.FindName("BookPicker")).SelectedItem);
            var section = (NotebookInfo)((ListBox)window.FindName("NotebookPicker")).SelectedItem;
            var dir = store.NotebookDirectory(section);
            for (var i = 0; i < words.Count; i++)
            {
                ink.BeginPenStroke(); ink.AppendPenPacket(words[i].StylusPoints); ink.EndPenStroke();
                await Task.Delay(140); // Real pen lifts inside a letter/word.
                if (idle == 0 && i == 0)
                {
                    if (ink.Strokes.Count != 0) throw new Exception("Zero-idle ink did not disappear immediately.");
                    report.Add("PASS: Zero idle still removes visible ink between pen strokes");
                }
            }
            var deadline = DateTime.UtcNow.AddSeconds(15);
            while (store.ReadPending(dir).Count > 0 && DateTime.UtcNow < deadline) await Task.Delay(25);
            var actual = store.ReadText(dir).Trim();
            window.Close();
            if (actual != expected) throw new Exception($"Recognition at idle {idle}s fragmented complete words: expected '{expected}', got '{actual}'.");
            report.Add($"PASS: Real pen lifts at idle {idle}s produce the same complete words as whole-phrase recognition: {actual}");
        }
        return report;
    }
}
