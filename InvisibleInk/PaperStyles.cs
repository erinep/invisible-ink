using System.Windows.Media;

namespace InvisibleInk;

public sealed record PaperStyle(string Id, string Title, string Top, string Bottom, string Ink, string Muted, string Lines, string Margin, bool Grain);
public sealed record PaperPattern(string Id, string Title);
public static class PaperStyles
{
    public static IReadOnlyList<PaperStyle> Themes { get; } =
    [
        new("parchment", "Parchment", "#F9F0DA", "#E7D6B1", "#2B2521", "#877354", "#23856C48", "#2DA55E46", true),
        new("ivory", "Ivory", "#FFFEF7", "#F3EEE0", "#302D28", "#8C826D", "#287F8A90", "#2DBA8682", false),
        new("white", "White", "#FFFFFF", "#FAFAF8", "#262B31", "#7B848D", "#2A7C92A6", "#30C78A8A", false),
        new("slate", "Slate", "#2C333B", "#232930", "#EEE8DA", "#A8B3BE", "#485E7182", "#506E7988", false)
    ];
    public static IReadOnlyList<PaperPattern> Patterns { get; } =
    [new("plain", "Plain"), new("lined", "Lined"), new("dots", "Dots"), new("grid", "Grid")];
    public static PaperStyle Find(string? id) => Themes.FirstOrDefault(p => p.Id == id) ?? Themes[0];
    public static SolidColorBrush Brush(string color)
    {
        var brush = new SolidColorBrush((Color)ColorConverter.ConvertFromString(color)); brush.Freeze(); return brush;
    }
}
