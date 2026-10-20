using System.Diagnostics;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Input;
using System.Windows.Threading;
using System.Windows.Media;
using System.IO;
using InvisibleInk;

internal static class PenInputChecks
{
    internal static async Task<List<string>> Run(string root)
    {
        var report = new List<string>();
        void Check(bool condition, string message)
        { if (!condition) throw new Exception(message); report.Add(message); }
        var window = new MainWindow(root);
        window.Show(); await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
        ((Button)window.FindName("OpenBookButton")).RaiseEvent(new RoutedEventArgs(Button.ClickEvent));
        await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
        await Task.Delay(400);
        var ink = (ResponsiveInkCanvas)window.FindName("Ink");
        var store = new LibraryStore(root).OpenBook((BookInfo)((ListBox)window.FindName("BookPicker")).SelectedItem);
        var notebook = (NotebookInfo)((ListBox)window.FindName("NotebookPicker")).SelectedItem;
        var dir = store.NotebookDirectory(notebook);
        var received = 0;
        ink.StrokeCollected += (_, _) => received++;
        var points = Enumerable.Range(0, 12000).Select(i =>
        {
            var t = i / 12000.0;
            return new StylusPoint(100 + t * 780 + 12 * Math.Sin(t * Math.PI * 160), 170 + 45 * Math.Sin(t * Math.PI * 160), (float)(0.5 + 0.3 * Math.Sin(t * Math.PI * 20)));
        }).ToArray();
        ink.BeginPenStroke();
        var timings = new List<double>();
        var rasterBytes = ink.LiveRenderer.RasterBytes;
        var frameStages = new List<(int Samples, double RenderMs)>();
        for (var offset = 0; offset < points.Length; offset += 16)
        {
            var packet = new StylusPointCollection(points.Skip(offset).Take(16));
            var watch = Stopwatch.StartNew();
            ink.AppendPenPacket(packet);
            watch.Stop(); timings.Add(watch.Elapsed.TotalMilliseconds);
            // Let the screen render during the stroke, not just after input ends.
            if ((offset + 16) % 128 == 0) await NextFrame();
            if (offset is 112 or 1008 or 4080 or 11984)
            {
                await CatchUp(ink.LiveRenderer);
                var render = Stopwatch.StartNew();
                Program.CountInk((FrameworkElement)window.FindName("WritingSurface"));
                frameStages.Add((ink.LiveSampleCount, render.Elapsed.TotalMilliseconds));
            }
        }
        await CatchUp(ink.LiveRenderer);
        Check(ink.LiveSampleCount == points.Length && ink.Strokes.Count == 0 && received == 0, "A continuous 12,000-sample stroke stays live until pen-up");
        Check(ink.LiveRenderer.RasterBytes == rasterBytes && rasterBytes > 0 && VisualTreeHelper.GetChildrenCount(ink.LiveRenderer) == 0, "A growing stroke uses a fixed-size image with no accumulating drawing objects");
        Check(ink.LiveRenderer.FrameCount >= 80 && ink.LiveRenderer.PendingSampleCount == 0, "Display frames are processed throughout the long stroke and catch up with all input");
        Check(store.ReadPending(dir).Count == 0, "Live pen packets do not trigger journal writes or recognition");
        var surface = (FrameworkElement)window.FindName("WritingSurface");
        var livePixels = Program.CountInk(surface);
        ink.EndPenStroke(); ink.EndPenStroke();
        Check(received == 1 && ink.Strokes.Count == 1 && ink.LiveSampleCount == 0, "Pen-up collects one stroke exactly once and clears the temporary live layer");
        window.UpdateLayout();
        var completedPixels = Program.CountInk(surface);
        if (!(livePixels > 100 && completedPixels >= livePixels * 0.65)) Program.Capture(window, "pen-handoff-failure.png");
        Check(livePixels > 100 && completedPixels >= livePixels * 0.65, $"The live-to-completed stroke handoff keeps the writing visible (live {livePixels}, completed {completedPixels}, surface {surface.RenderSize}, bounds {VisualTreeHelper.GetDescendantBounds(surface)}, offset {VisualTreeHelper.GetOffset(surface)})");
        var saved = store.ReadPending(dir).Single();
        Check(ink.LastInputTrace is { Samples: 12000, LargestPacket: 16, RenderedSamples: 12000 } && File.Exists(Path.Combine(store.Root, "pen-input-diagnostics.json")), "Input and frame timing diagnostics are saved after pen-up");
        Check(saved.StylusPoints.Count == points.Length && Enumerable.Range(0, points.Length).All(i =>
            Math.Abs(saved.StylusPoints[i].X - points[i].X) < 0.04 && Math.Abs(saved.StylusPoints[i].Y - points[i].Y) < 0.04 && Math.Abs(saved.StylusPoints[i].PressureFactor - points[i].PressureFactor) < 0.02), "The full 12,000-sample stroke and its pressure survive recovery");
        EventHandler<InkEraseRequestEventArgs> cancel = (_, args) => args.Cancel = true;
        ink.EraseRequested += cancel;
        ink.BeginPenStroke(true); ink.AppendPenPacket(new StylusPointCollection { points[0] }); ink.EndPenStroke();
        Check(ink.Strokes.Count == 1, "The pen eraser respects a cancelled erase request");
        ink.EraseRequested -= cancel;
        ink.BeginPenStroke(true); ink.AppendPenPacket(new StylusPointCollection { points[0] }); ink.EndPenStroke();
        await Dispatcher.Yield(DispatcherPriority.ApplicationIdle);
        Check(ink.Strokes.Count == 0 && store.ReadPending(dir).Count == 0, "The pen eraser removes completed ink from both canvas and recovery");
        Check(!Stylus.GetIsPressAndHoldEnabled(ink) && !Stylus.GetIsFlicksEnabled(ink) && !Stylus.GetIsTapFeedbackEnabled(ink), "Writing bypasses press-and-hold, flicks, and pen feedback gestures");
        ink.RaiseEvent(new MouseButtonEventArgs(Mouse.PrimaryDevice, Environment.TickCount, MouseButton.Left) { RoutedEvent = Mouse.MouseDownEvent });
        Check(ink.IsMouseCaptured && ink.LiveSampleCount >= 1 && ink.Strokes.Count == 0, "Routed mouse-down enters the live capture path");
        ink.RaiseEvent(new MouseButtonEventArgs(Mouse.PrimaryDevice, Environment.TickCount, MouseButton.Left) { RoutedEvent = Mouse.MouseUpEvent });
        Check(!ink.IsMouseCaptured && ink.Strokes.Count == 1 && received == 2, "Routed mouse-up finishes capture and journals one stroke");
        ink.Strokes.Clear();
        ink.PenOnlyInput = true;
        ink.RaiseEvent(new MouseButtonEventArgs(Mouse.PrimaryDevice, Environment.TickCount, MouseButton.Left) { RoutedEvent = Mouse.MouseDownEvent });
        Check(!ink.IsMouseCaptured && ink.LiveSampleCount == 0, "Pen-only mode ignores mouse capture and drawing");
        var first = timings.Take(150).Order().ToArray();
        var last = timings.TakeLast(150).Order().ToArray();
        report.Add($"Input packet callback costs (not hardware latency): early median {first[75]:F3} ms, late median {last[75]:F3} ms, late 95th percentile {last[142]:F3} ms");
        report.Add("Rendered stroke stages (not hardware latency): " + string.Join("; ", frameStages.Select(s => $"{s.Samples} samples: {s.RenderMs:F2} ms")));
        window.Close();
        return report;
    }
    private static async Task NextFrame()
    {
        var ready = new TaskCompletionSource(TaskCreationOptions.RunContinuationsAsynchronously);
        EventHandler handler = (_, _) => ready.TrySetResult();
        CompositionTarget.Rendering += handler;
        try
        {
            if (await Task.WhenAny(ready.Task, Task.Delay(5000)) != ready.Task) throw new Exception("No display frame was delivered during the live stroke test.");
            await ready.Task;
        }
        finally { CompositionTarget.Rendering -= handler; }
    }
    private static async Task CatchUp(LiveInkRenderer live)
    {
        for (var frame = 0; live.PendingSampleCount > 0 && frame < 120; frame++) await NextFrame();
        if (live.PendingSampleCount > 0) throw new Exception("Live raster painting failed to catch up with input.");
    }
}
