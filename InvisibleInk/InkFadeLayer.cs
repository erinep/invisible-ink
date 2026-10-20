using System.Windows;
using System.Windows.Ink;
using System.Windows.Media;
using System.Windows.Media.Animation;

namespace InvisibleInk;

// One retained drawing per writing burst. WPF animates opacity/translation without
// invalidating the InkCanvas, remeasuring the paper, or redrawing every stroke.
public sealed class InkFadeLayer : FrameworkElement
{
    private sealed record Batch(Guid Id, DrawingGroup Drawing, DateTime Ends);
    private readonly List<Batch> batches = [];
    public Guid Add(StrokeCollection strokes, double seconds)
    {
        var id = Guid.NewGuid();
        if (seconds <= 0) return id; // Instant: remove live ink without an animated drawing.
        var drawing = new DrawingGroup();
        using (var context = drawing.Open())
            foreach (var stroke in strokes)
                new Stroke(stroke.StylusPoints.Clone(), stroke.DrawingAttributes.Clone()).Draw(context);
        var translate = new TranslateTransform();
        drawing.Transform = translate;
        var duration = TimeSpan.FromSeconds(seconds);
        drawing.BeginAnimation(DrawingGroup.OpacityProperty, new DoubleAnimation(1, 0, duration));
        translate.BeginAnimation(TranslateTransform.YProperty, new DoubleAnimation(0, 3, duration));
        batches.Add(new Batch(id, drawing, DateTime.UtcNow.Add(duration)));
        InvalidateVisual();
        return id;
    }
    public void Remove(Guid id)
    {
        batches.RemoveAll(b => b.Id == id);
        InvalidateVisual();
    }
    public void Clear() { batches.Clear(); InvalidateVisual(); }
    public void Prune()
    {
        if (batches.RemoveAll(b => b.Ends <= DateTime.UtcNow) > 0) InvalidateVisual();
    }
    protected override void OnRender(DrawingContext context)
    {
        foreach (var batch in batches) context.DrawDrawing(batch.Drawing);
    }
}
