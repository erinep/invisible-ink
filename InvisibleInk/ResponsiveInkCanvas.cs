using System.Windows;
using System.Windows.Controls;
using System.Windows.Ink;
using System.Windows.Input;
using System.ComponentModel;
using System.Diagnostics;

namespace InvisibleInk;

public sealed class InkEraseRequestEventArgs(Stroke stroke) : CancelEventArgs
{
    public Stroke Stroke { get; } = stroke;
}

public sealed class ResponsiveInkCanvas : InkCanvas
{
    private readonly LiveInkRenderer live = new();
    private bool erasing;
    private string input = "simulation";
    private DateTimeOffset started;
    private int packets, samples, largestPacket;
    private int? maximumDeliveryAge;
    private double maximumProcessing;
    private readonly List<PenPacketTrace> firstPackets = [];
    private readonly Queue<PenPacketTrace> lastPackets = new();
    public PenInputTrace? LastInputTrace { get; private set; }
    public bool PenOnlyInput { get; set; }
    public event EventHandler<InkEraseRequestEventArgs>? EraseRequested;
    internal int LiveSampleCount => live.SampleCount;
    internal bool IsStrokeActive => live.IsDrawing || erasing || IsStylusCaptured || IsMouseCaptured;
    internal LiveInkRenderer LiveRenderer => live;
    public ResponsiveInkCanvas()
    {
        // The stock InkCanvas stores completed strokes. Live input is painted
        // into one pixel buffer and does not create a growing vector scene.
        EditingMode = EditingModeInverted = InkCanvasEditingMode.None;
        Stylus.SetIsPressAndHoldEnabled(this, false);
        Stylus.SetIsFlicksEnabled(this, false);
        Stylus.SetIsTapFeedbackEnabled(this, false);
        Stylus.SetIsTouchFeedbackEnabled(this, false);
        Children.Add(live);
        SizeChanged += (_, e) => { live.Width = e.NewSize.Width; live.Height = e.NewSize.Height; };
    }
    protected override void OnStylusDown(StylusDownEventArgs e)
    {
        if (e.StylusDevice.TabletDevice.Type == TabletDeviceType.Touch) { e.Handled = true; return; }
        BeginPenStroke(e.StylusDevice.Inverted, "pen");
        CaptureStylus();
        ReadStylusPacket(e); e.Handled = true;
    }
    protected override void OnStylusMove(StylusEventArgs e)
    {
        if (!IsStylusCaptured || e.StylusDevice.InAir) return;
        ReadStylusPacket(e); e.Handled = true;
    }
    protected override void OnStylusUp(StylusEventArgs e)
    {
        if (!IsStylusCaptured) return;
        ReadStylusPacket(e); EndPenStroke();
        ReleaseStylusCapture(); e.Handled = true;
    }
    protected override void OnLostStylusCapture(StylusEventArgs e)
    { FinishStroke(); erasing = false; base.OnLostStylusCapture(e); }
    protected override void OnMouseDown(MouseButtonEventArgs e)
    {
        // Handled stylus events must never enter the promoted mouse path too.
        if (e.StylusDevice is not null || PenOnlyInput || e.ChangedButton != MouseButton.Left) return;
        BeginPenStroke(false, "mouse");
        CaptureMouse(); AcceptMouse(e); e.Handled = true;
    }
    protected override void OnMouseMove(MouseEventArgs e)
    {
        if (e.StylusDevice is not null || !IsMouseCaptured || e.LeftButton != MouseButtonState.Pressed) return;
        AcceptMouse(e); e.Handled = true;
    }
    protected override void OnMouseUp(MouseButtonEventArgs e)
    {
        if (e.StylusDevice is not null || !IsMouseCaptured || e.ChangedButton != MouseButton.Left) return;
        AcceptMouse(e); FinishStroke(); ReleaseMouseCapture(); e.Handled = true;
    }
    protected override void OnLostMouseCapture(MouseEventArgs e)
    { FinishStroke(); base.OnLostMouseCapture(e); }
    private void AcceptMouse(MouseEventArgs e)
    {
        var point = e.GetPosition(this);
        AppendPenPacket(new StylusPointCollection { new StylusPoint(point.X, point.Y, 0.5f) });
    }
    internal void BeginPenStroke(bool inverted = false, string source = "simulation")
    {
        FinishStroke(); erasing = inverted;
        input = source; started = DateTimeOffset.Now;
        packets = samples = largestPacket = 0; maximumDeliveryAge = null; maximumProcessing = 0;
        firstPackets.Clear(); lastPackets.Clear();
        if (!erasing) live.Begin(DefaultDrawingAttributes);
    }
    private void ReadStylusPacket(StylusEventArgs e)
    {
        var watch = Stopwatch.StartNew();
        var age = Math.Max(0, unchecked(Environment.TickCount - e.Timestamp));
        var packet = e.GetStylusPoints(this);
        Accept(packet);
        Record(packet.Count, age, watch.Elapsed.TotalMilliseconds);
    }
    internal void AppendPenPacket(StylusPointCollection packet)
    {
        var watch = Stopwatch.StartNew(); Accept(packet);
        Record(packet.Count, null, watch.Elapsed.TotalMilliseconds);
    }
    private void Record(int count, int? age, double ms)
    {
        packets++; samples += count; largestPacket = Math.Max(largestPacket, count);
        if (age is not null) maximumDeliveryAge = Math.Max(maximumDeliveryAge ?? 0, age.Value);
        maximumProcessing = Math.Max(maximumProcessing, ms);
        var trace = new PenPacketTrace(samples, count, age, ms);
        if (firstPackets.Count < 8) firstPackets.Add(trace);
        if (lastPackets.Count == 16) lastPackets.Dequeue();
        lastPackets.Enqueue(trace);
    }
    internal void EndPenStroke() { FinishStroke(); erasing = false; }
    private void Accept(StylusPointCollection packet)
    {
        if (!erasing) { live.Append(packet); return; }
        foreach (var point in packet)
        {
            foreach (var stroke in Strokes.HitTest(new Point(point.X, point.Y), 12).ToArray())
            {
                var args = new InkEraseRequestEventArgs(stroke);
                EraseRequested?.Invoke(this, args);
                if (!args.Cancel) Strokes.Remove(stroke);
            }
        }
    }
    private void FinishStroke()
    {
        var stroke = live.Snapshot();
        if (stroke is null) { live.Clear(); return; }
        LastInputTrace = new PenInputTrace(input, started, samples, packets, largestPacket, maximumDeliveryAge, maximumProcessing,
            live.SampleCount - live.PendingSampleCount, live.FrameCount, live.DeferredFrameCount, live.MaxFrameWorkMs, firstPackets.ToList(), lastPackets.ToList());
        // Swap live and completed visuals in one turn, before disk work/events.
        Strokes.Add(stroke); live.Clear();
        OnStrokeCollected(new InkCanvasStrokeCollectedEventArgs(stroke));
    }
}
