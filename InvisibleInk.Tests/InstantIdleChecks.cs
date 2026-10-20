using System.Diagnostics;
using System.IO;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Ink;
using System.Windows.Input;
using System.Windows.Threading;
using InvisibleInk;

internal static class InstantIdleChecks
{
    internal static async Task<List<string>> Run(string root)
    {
        var report = new List<string>();
        void Check(bool condition, string message)
        { if (!condition) throw new Exception(message); report.Add("PASS: " + message); }
        using (var service = new HandwritingService())
        {
            Check(service.UnavailableReason is null && service.WorkerProcessId != Environment.ProcessId, "Windows recognition and language discovery run outside the writing process");
            using var originalWorker = Process.GetProcessById(service.WorkerProcessId!.Value);
            var interrupted = service.RecognizeAsync(Program.Hello());
            Check(!interrupted.IsCompleted, "The forced-worker-exit test interrupts a request awaiting recognition");
            originalWorker.Kill(entireProcessTree: true);
            var recovered = await interrupted;
            Check(!string.IsNullOrWhiteSpace(recovered) && service.WorkerRestarts == 1 && service.WorkerProcessId != originalWorker.Id, "A worker exit during recognition retries the same ink in a new worker without crashing its caller");
            var parallel = await Task.WhenAll(Enumerable.Range(0, 4).Select(_ => service.RecognizeAsync(Program.Hello())));
            Check(parallel.All(text => text == recovered), "Simultaneous recognition requests are serialized and keep their own replies");
        }
        var window = new MainWindow(root);
        window.Show(); await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
        ((Button)window.FindName("OpenBookButton")).RaiseEvent(new RoutedEventArgs(Button.ClickEvent));
        await Dispatcher.Yield(DispatcherPriority.ApplicationIdle); await Task.Delay(400);
        ((Slider)window.FindName("IdleSlider")).Value = 0;
        ((Slider)window.FindName("FadeSlider")).Value = 0;
        var ink = (ResponsiveInkCanvas)window.FindName("Ink");
        var library = new LibraryStore(root);
        var store = library.OpenBook((BookInfo)((ListBox)window.FindName("BookPicker")).SelectedItem);
        var section = (NotebookInfo)((ListBox)window.FindName("NotebookPicker")).SelectedItem;
        var dir = store.NotebookDirectory(section);
        var received = 0; ink.StrokeCollected += (_, _) => received++;
        foreach (var stroke in Program.Hello())
        {
            ink.Strokes.Add(stroke);
            ink.RaiseEvent(new InkCanvasStrokeCollectedEventArgs(stroke) { RoutedEvent = InkCanvas.StrokeCollectedEvent });
        }
        var completedCount = ink.Strokes.Count;
        ink.BeginPenStroke();
        ink.AppendPenPacket(Program.Hello()[0].StylusPoints);
        await Task.Delay(180);
        Check(ink.IsStrokeActive && ink.Strokes.Count == completedCount && store.ReadText(dir).Length == 0 && store.ReadPending(dir).Count == completedCount,
            "Zero idle never settles completed ink while the next stroke is still active, even without preview pen events");
        ink.EndPenStroke();
        await Drain();
        Check(store.ReadText(dir).Length > 0 && store.ReadPending(dir).Count == 0, "Lifting the pen allows the zero-idle batch to save normally");

        var beforeKill = store.ReadText(dir);
        var workerPid = window.RecognitionService.WorkerProcessId!.Value;
        using (var process = Process.GetProcessById(workerPid)) process.Kill(entireProcessTree: true);
        DrawWord();
        await Drain();
        Check(window.IsVisible && window.RecognitionService.WorkerRestarts >= 1 && store.ReadText(dir).Length > beforeKill.Length && store.ReadPending(dir).Count == 0,
            "The writing window keeps running and saves pending text after its worker is forcibly stopped");

        var firstStressStroke = received;
        for (var word = 0; word < 36; word++)
        {
            ((Slider)window.FindName("FadeSlider")).Value = word < 18 ? 0 : 0.3;
            DrawWord(word);
            await Task.Delay(55);
        }
        await Drain();
        Check(received - firstStressStroke == 36 * Program.Hello().Count && window.IsVisible && !ink.IsStrokeActive,
            "Rapid pen-up batches at zero idle remain responsive with instant and 0.3-second fades");
        Check(store.ReadPending(dir).Count == 0 && NotebookStore.SessionsMatch(store.ReadText(dir), store.ReadMetadata(dir).Sessions),
            "Zero-idle stress saves all pending batches with consistent text and date metadata");
        report.Add("Recognition worker restarts during zero-idle checks: " + window.RecognitionService.WorkerRestarts);
        var stoppedPid = window.RecognitionService.WorkerProcessId;
        window.Close(); await Task.Delay(100);
        var stopped = false;
        try { using var process = Process.GetProcessById(stoppedPid!.Value); stopped = process.HasExited; }
        catch (ArgumentException) { stopped = true; }
        Check(stopped, "Closing the writing window stops its local recognition helper");
        return report;

        void DrawWord(int? position = null)
        {
            var word = Program.Hello();
            if (position is int cell) word.Transform(new System.Windows.Media.Matrix(0.45, 0, 0, 0.45, 35 + cell % 6 * 155, 35 + cell / 6 * 65), false);
            foreach (var stroke in word)
            {
                ink.BeginPenStroke(); ink.AppendPenPacket(stroke.StylusPoints); ink.EndPenStroke();
            }
        }
        async Task Drain()
        {
            var limit = DateTime.UtcNow.AddSeconds(15);
            while (store.ReadPending(dir).Count > 0 && DateTime.UtcNow < limit) await Task.Delay(25);
            if (store.ReadPending(dir).Count > 0) throw new Exception("Zero-idle ink did not finish recognition: " + ((TextBlock)window.FindName("StatusText")).Text);
        }
    }
}
