using System.Globalization;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Documents;
using System.Windows.Media;

namespace InvisibleInk;

// Cursor, passage dates and pending ink are visuals, outside the editable text.
internal sealed class SavedTextCursor : Adorner
{
    private Rect position = Rect.Empty;
    private readonly Func<int> caret;
    private readonly Func<IReadOnlyList<WritingSession>> sessions;
    private readonly Func<IReadOnlyList<int>> targets;
    private readonly Func<bool> marks;
    private readonly Func<string> text;
    internal Rect Position => position;
    private SavedTextCursor(FrameworkElement editor, Func<int> caret, Func<IReadOnlyList<WritingSession>> sessions, Func<IReadOnlyList<int>> targets, Func<bool> marks, Func<string> text) : base(editor)
    {
        this.caret = caret; this.sessions = sessions; this.targets = targets; this.marks = marks; this.text = text;
        IsHitTestVisible = false; ClipToBounds = true;
        editor.LayoutUpdated += (_, _) => Refresh();
        editor.IsVisibleChanged += (_, _) => Refresh();
        editor.AddHandler(ScrollViewer.ScrollChangedEvent, new ScrollChangedEventHandler((_, _) => { Refresh(); InvalidateVisual(); }));
    }
    internal static SavedTextCursor Attach(FrameworkElement editor, Func<int> caret, Func<IReadOnlyList<WritingSession>> sessions, Func<IReadOnlyList<int>> targets, Func<bool> marks, Func<string> text)
    {
        var cursor = new SavedTextCursor(editor, caret, sessions, targets, marks, text);
        editor.Loaded += (_, _) =>
        {
            if (VisualTreeHelper.GetParent(cursor) is null) AdornerLayer.GetAdornerLayer(editor)?.Add(cursor);
            cursor.Refresh();
        };
        return cursor;
    }
    private Rect RectAt(int offset) => PlainTextEditor.Pointer((RichTextBox)AdornedElement, offset).GetCharacterRect(LogicalDirection.Forward);
    internal void Refresh()
    {
        var next = AdornedElement.IsVisible && AdornedElement.IsArrangeValid ? RectAt(caret()) : Rect.Empty;
        if (position == next) return;
        position = next; InvalidateVisual();
    }
    protected override void OnRender(DrawingContext dc)
    {
        if (!AdornedElement.IsVisible) return;
        var editor = (RichTextBox)AdornedElement;
        var brush = editor.Foreground;
        if (!position.IsEmpty && position.Height > 0)
            dc.DrawRectangle(brush, null, new Rect(position.X, position.Y, 2, position.Height));
        var bottom = -100d;
        var value = text();
        var paragraphs = sessions().GroupBy(s => s.Start == 0 ? 0 : value.LastIndexOf('\n', Math.Min(value.Length - 1, s.Start - 1)) + 1);
        foreach (var paragraph in paragraphs)
        {
            var first = paragraph.Where(s => s.Started.HasValue).Select(s => s.Started!.Value).OrderBy(t => t).FirstOrDefault();
            var last = paragraph.Where(s => s.Ended.HasValue).Select(s => s.Ended!.Value).OrderByDescending(t => t).FirstOrDefault();
            var rect = RectAt(paragraph.Key);
            if (rect.IsEmpty || rect.Y < -40 || rect.Y > editor.ActualHeight) continue;
            var y = Math.Max(rect.Y, bottom + 6);
            if (y > editor.ActualHeight) break;
            var label = first == default ? "Unstamped writing" : first.ToString("MMM d, yyyy") + "\n" +
                (last.Date > first.Date ? "Edited " + last.ToString("MMM d, yyyy") : first.ToString("h:mm tt"));
            var stamp = new FormattedText(label, CultureInfo.CurrentCulture, FlowDirection.LeftToRight, new Typeface("Segoe UI"), 11, brush, VisualTreeHelper.GetDpi(this).PixelsPerDip) { MaxTextWidth = 120 };
            dc.PushOpacity(.65); dc.DrawText(stamp, new Point(24, y)); dc.Pop();
            bottom = y + stamp.Height;
        }
        foreach (var target in targets())
        {
            var rect = RectAt(target);
            if (rect.IsEmpty || rect.Y < 0 || rect.Bottom > editor.ActualHeight) continue;
            var gold = new SolidColorBrush(Color.FromRgb(173, 123, 49));
            dc.DrawRectangle(gold, null, new Rect(rect.X, rect.Y, 2, rect.Height));
            var label = new FormattedText("ink", CultureInfo.CurrentCulture, FlowDirection.LeftToRight, new Typeface("Segoe UI"), 9, gold, VisualTreeHelper.GetDpi(this).PixelsPerDip);
            dc.DrawText(label, new Point(Math.Max(0, rect.X - 19), rect.Y));
        }
        if (marks())
        {
            for (var i = 0; i < value.Length; i++)
            {
                if (value[i] != '\n') continue;
                var rect = RectAt(i > 0 && value[i - 1] == '\r' ? i - 1 : i);
                if (rect.IsEmpty || rect.Y < 0 || rect.Y > editor.ActualHeight) continue;
                var mark = new FormattedText("¶", CultureInfo.CurrentCulture, FlowDirection.LeftToRight, new Typeface("Segoe UI"), 12, brush, VisualTreeHelper.GetDpi(this).PixelsPerDip);
                dc.PushOpacity(.45); dc.DrawText(mark, rect.TopLeft); dc.Pop();
            }
        }
    }
}
