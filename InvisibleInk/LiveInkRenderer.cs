using System.Diagnostics;
using System.Runtime.InteropServices;
using System.Windows;
using System.Windows.Ink;
using System.Windows.Input;
using System.Windows.Media;
using System.Windows.Media.Imaging;

namespace InvisibleInk;

// One fixed-size image is presented for the entire active stroke. Input only
// appends raw samples. Once per display frame, new segments are painted into the
// image; no vector objects accumulate and no old portion of the word is replayed.
public sealed class LiveInkRenderer : FrameworkElement
{
    private readonly List<StylusPoint> points = new(2048);
    private DrawingAttributes? attributes;
    private WriteableBitmap? bitmap;
    private byte[] pixels = [];
    private int width, height, stride, rendered;
    private int left, top, right, bottom;
    private double scaleX, scaleY, minPressureScale, maxPressureScale;
    public bool IsDrawing => attributes is not null;
    public int SampleCount => points.Count;
    public int PendingSampleCount => points.Count - rendered;
    public long RasterBytes => pixels.LongLength;
    public int FrameCount { get; private set; }
    public int DeferredFrameCount { get; private set; }
    public double MaxFrameWorkMs { get; private set; }
    public LiveInkRenderer()
    {
        IsHitTestVisible = false; ClipToBounds = true;
        Unloaded += (_, _) => Clear();
    }

    public void Begin(DrawingAttributes pen)
    {
        Clear(); attributes = pen.Clone(); attributes.FitToCurve = false;
        var dpi = VisualTreeHelper.GetDpi(this);
        scaleX = dpi.DpiScaleX; scaleY = dpi.DpiScaleY;
        width = Math.Max(1, (int)Math.Ceiling(ActualWidth * scaleX));
        height = Math.Max(1, (int)Math.Ceiling(ActualHeight * scaleY));
        stride = checked(width * 4); pixels = new byte[checked(stride * height)];
        bitmap = new WriteableBitmap(width, height, dpi.PixelsPerInchX, dpi.PixelsPerInchY, PixelFormats.Pbgra32, null);
        minPressureScale = PressureScale(0); maxPressureScale = PressureScale(1);
        CompositionTarget.Rendering += OnFrame;
        InvalidateVisual();
    }
    private double PressureScale(float pressure)
    {
        if (attributes!.IgnorePressure) return 1;
        var dot = new Stroke(new StylusPointCollection { new StylusPoint(0, 0, pressure) }, attributes.Clone());
        return dot.GetBounds().Width / attributes.Width;
    }
    public void Append(IEnumerable<StylusPoint> packet)
    {
        if (attributes is null) return;
        foreach (var point in packet) points.Add(point);
    }
    private void OnFrame(object? sender, EventArgs args)
    {
        if (bitmap is null || attributes is null || rendered >= points.Count) return;
        // A compositor upload must never stall the input queue. Retry next frame
        // if the image is currently being read by WPF's render thread.
        if (!bitmap.TryLock(new Duration(TimeSpan.Zero))) { DeferredFrameCount++; return; }
        var watch = Stopwatch.StartNew();
        left = width; top = height; right = bottom = -1;
        try
        {
            var processed = 0;
            var target = points.Count;
            while (rendered < target)
            {
                if (rendered == 0) Stamp(points[0].X * scaleX, points[0].Y * scaleY, Radius(points[0].PressureFactor));
                else Segment(points[rendered - 1], points[rendered]);
                rendered++; processed++;
                // Keep the display callback bounded even if Windows delivers a
                // large burst after the app was briefly unable to process input.
                if ((processed & 7) == 0 && watch.Elapsed.TotalMilliseconds >= 3) break;
            }
            if (right >= left && bottom >= top)
            {
                var rowBytes = (right - left + 1) * 4;
                for (var y = top; y <= bottom; y++)
                    Marshal.Copy(pixels, y * stride + left * 4, IntPtr.Add(bitmap.BackBuffer, y * bitmap.BackBufferStride + left * 4), rowBytes);
                bitmap.AddDirtyRect(new Int32Rect(left, top, right - left + 1, bottom - top + 1));
            }
        }
        finally { bitmap.Unlock(); }
        FrameCount++;
        MaxFrameWorkMs = Math.Max(MaxFrameWorkMs, watch.Elapsed.TotalMilliseconds);
    }
    private double Radius(float pressure) => (minPressureScale + (maxPressureScale - minPressureScale) * pressure) * attributes!.Width * scaleX / 2;
    private void Segment(StylusPoint a, StylusPoint b)
    {
        var x0 = a.X * scaleX; var y0 = a.Y * scaleY;
        var dx = b.X * scaleX - x0; var dy = b.Y * scaleY - y0;
        var r0 = Radius(a.PressureFactor); var r1 = Radius(b.PressureFactor);
        var margin = Math.Max(r0, r1) + 1;
        var enter = 0d; var exit = 1d;
        if (!ClipSegment(-dx, x0 + margin, ref enter, ref exit) || !ClipSegment(dx, width + margin - x0, ref enter, ref exit) ||
            !ClipSegment(-dy, y0 + margin, ref enter, ref exit) || !ClipSegment(dy, height + margin - y0, ref enter, ref exit)) return;
        var length = Math.Sqrt(dx * dx + dy * dy) * (exit - enter);
        var steps = Math.Max(1, (int)Math.Ceiling(length / 0.4));
        for (var i = 0; i <= steps; i++)
        {
            var t = enter + (exit - enter) * i / steps;
            Stamp(x0 + dx * t, y0 + dy * t, r0 + (r1 - r0) * t);
        }
    }
    private static bool ClipSegment(double p, double q, ref double enter, ref double exit)
    {
        if (p == 0) return q >= 0;
        var t = q / p;
        if (p < 0) { if (t > exit) return false; enter = Math.Max(enter, t); }
        else { if (t < enter) return false; exit = Math.Min(exit, t); }
        return true;
    }
    private void Stamp(double x, double y, double radius)
    {
        if (!double.IsFinite(x) || !double.IsFinite(y)) return;
        var rx = Math.Max(0.05, radius);
        var ry = rx * attributes!.Height * scaleY / (attributes.Width * scaleX);
        if (x + rx + 1 < 0 || x - rx - 1 > width || y + ry + 1 < 0 || y - ry - 1 > height) return;
        var x0 = Math.Max(0, (int)Math.Floor(x - rx - 1)); var x1 = Math.Min(width - 1, (int)Math.Ceiling(x + rx + 1));
        var y0 = Math.Max(0, (int)Math.Floor(y - ry - 1)); var y1 = Math.Min(height - 1, (int)Math.Ceiling(y + ry + 1));
        var color = attributes.Color;
        for (var py = y0; py <= y1; py++)
        for (var px = x0; px <= x1; px++)
        {
            var nx = (px + 0.5 - x) / rx; var ny = (py + 0.5 - y) / ry;
            var coverage = Math.Clamp((1 - Math.Sqrt(nx * nx + ny * ny)) * Math.Min(rx, ry) + 0.5, 0, 1);
            var alpha = (byte)(coverage * color.A);
            var offset = py * stride + px * 4;
            if (alpha <= pixels[offset + 3]) continue;
            pixels[offset] = (byte)(color.B * alpha / 255); pixels[offset + 1] = (byte)(color.G * alpha / 255);
            pixels[offset + 2] = (byte)(color.R * alpha / 255); pixels[offset + 3] = alpha;
            left = Math.Min(left, px); top = Math.Min(top, py); right = Math.Max(right, px); bottom = Math.Max(bottom, py);
        }
    }
    protected override void OnRender(DrawingContext context)
    { if (bitmap is not null) context.DrawImage(bitmap, new Rect(0, 0, bitmap.PixelWidth / scaleX, bitmap.PixelHeight / scaleY)); }
    public Stroke? Snapshot() => attributes is null || points.Count == 0 ? null : new Stroke(new StylusPointCollection(points), attributes.Clone());
    public void Clear()
    {
        CompositionTarget.Rendering -= OnFrame;
        points.Clear(); attributes = null; bitmap = null; pixels = [];
        rendered = FrameCount = DeferredFrameCount = 0; MaxFrameWorkMs = 0;
        InvalidateVisual();
    }
}
