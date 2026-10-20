using System.Windows;
using System.Windows.Media;
using System.Windows.Media.Imaging;

namespace InvisibleInk;

public sealed class PaperRuling : FrameworkElement
{
    private static readonly ImageBrush Grain = CreateGrain();
    public bool Ruled { get; set; } = true;
    public string Pattern { get; set; } = "lined";
    public bool ShowGrain { get; set; } = true;
    public Color LineColor { get; set; } = Color.FromArgb(35, 133, 108, 72);
    public Color MarginColor { get; set; } = Color.FromArgb(45, 165, 94, 70);
    private static ImageBrush CreateGrain()
    {
        const int size = 96;
        var pixels = new byte[size * size * 4];
        var random = new Random(81);
        for (var i = 0; i < size * size / 140; i++)
        {
            var offset = (random.Next(size) * size + random.Next(size)) * 4;
            // Premultiplied faint brown flecks, built once and reused as a tile.
            pixels[offset] = 1; pixels[offset + 1] = 3; pixels[offset + 2] = 4; pixels[offset + 3] = 13;
        }
        var bitmap = BitmapSource.Create(size, size, 96, 96, PixelFormats.Pbgra32, null, pixels, size * 4);
        bitmap.Freeze();
        var brush = new ImageBrush(bitmap) { TileMode = TileMode.Tile, ViewportUnits = BrushMappingMode.Absolute, Viewport = new Rect(0, 0, size, size), Stretch = Stretch.Fill };
        brush.Freeze();
        return brush;
    }
    protected override void OnRender(DrawingContext dc)
    {
        if (ShowGrain) dc.DrawRectangle(Grain, null, new Rect(RenderSize));
        if (!Ruled || Pattern == "plain") return;
        var ink = new SolidColorBrush(LineColor); ink.Freeze();
        var pen = new Pen(ink, 0.7); pen.Freeze();
        if (Pattern == "dots")
        {
            for (double y = 28; y < ActualHeight - 20; y += 24)
                for (double x = 28; x < ActualWidth - 20; x += 24) dc.DrawEllipse(ink, null, new Point(x, y), 0.9, 0.9);
            return;
        }
        if (Pattern == "grid")
        {
            for (double y = 28; y < ActualHeight - 20; y += 24) dc.DrawLine(pen, new Point(28, y), new Point(ActualWidth - 28, y));
            for (double x = 28; x < ActualWidth - 20; x += 24) dc.DrawLine(pen, new Point(x, 28), new Point(x, ActualHeight - 20));
            return;
        }
        for (double y = 52; y < ActualHeight - 20; y += 38) dc.DrawLine(pen, new Point(28, y), new Point(ActualWidth - 28, y));
        dc.DrawLine(new Pen(new SolidColorBrush(MarginColor), 1), new Point(66, 20), new Point(66, ActualHeight - 20));
    }
}
