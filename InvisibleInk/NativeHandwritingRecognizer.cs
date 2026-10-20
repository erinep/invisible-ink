using System.Numerics;
using System.Windows.Ink;
using Windows.UI.Input.Inking;

namespace InvisibleInk;

internal sealed class NativeHandwritingRecognizer
{
    // Keep Windows ink objects on the creating WPF apartment. Recognition itself
    // is asynchronous; moving these COM objects across dispatchers is unsafe.
    private readonly InkRecognizerContainer? recognizer;
    public string? UnavailableReason { get; }
    public IReadOnlyList<string> Languages { get; } = [];
    public NativeHandwritingRecognizer()
    {
        try
        {
            recognizer = new InkRecognizerContainer();
            Languages = recognizer.GetRecognizers().Select(r => r.Name).ToList();
            if (Languages.Count == 0) UnavailableReason = "Install a handwriting language in Windows Settings → Time & language → Language & region → Language options → Handwriting, then restart Invisible Ink.";
        }
        catch (Exception ex) { UnavailableReason = "Windows handwriting recognition is unavailable: " + ex.Message; }
    }
    public void SelectLanguage(string? name)
    {
        var selected = recognizer?.GetRecognizers().FirstOrDefault(r => r.Name == name);
        if (selected is not null) recognizer!.SetDefaultRecognizer(selected);
    }
    public async Task<string> RecognizeAsync(StrokeCollection strokes)
    {
        if (UnavailableReason is not null) throw new InvalidOperationException(UnavailableReason);
        var container = new InkStrokeContainer();
        var builder = new InkStrokeBuilder();
        foreach (var stroke in strokes)
        {
            var points = stroke.StylusPoints.Select(p => new InkPoint(new Windows.Foundation.Point(p.X, p.Y), p.PressureFactor));
            container.AddStroke(builder.CreateStrokeFromInkPoints(points, Matrix3x2.Identity));
        }
        var results = await recognizer!.RecognizeAsync(container, InkRecognitionTarget.All);
        var words = results.Select(r => new { r.BoundingRect, Text = r.GetTextCandidates().FirstOrDefault() ?? "" })
            .Where(r => !string.IsNullOrWhiteSpace(r.Text)).OrderBy(r => r.BoundingRect.Y).ToList();
        var lines = new List<List<(double X, double Y, double Height, string Text)>>();
        foreach (var word in words)
        {
            var box = word.BoundingRect;
            var center = box.Y + box.Height / 2;
            var line = lines.FirstOrDefault(l => Math.Abs(l.Average(w => w.Y) - center) < Math.Max(l.Average(w => w.Height), box.Height) * 0.65);
            if (line is null) { line = []; lines.Add(line); }
            line.Add((box.X, center, box.Height, word.Text));
        }
        var text = NotebookStore.NormalizeHandwriting(string.Join(" ", lines.OrderBy(l => l.Average(w => w.Y)).Select(l => string.Join(" ", l.OrderBy(w => w.X).Select(w => w.Text)))));
        if (string.IsNullOrWhiteSpace(text)) throw new InvalidOperationException("No words were recognized. Your ink is still here. Try writing larger, choose another language, or use ‘Keep as text’ to transcribe it yourself.");
        GC.KeepAlive(results); GC.KeepAlive(container); GC.KeepAlive(builder);
        return text;
    }
}
