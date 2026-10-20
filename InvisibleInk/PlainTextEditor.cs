using System.Windows;
using System.Windows.Controls;
using System.Windows.Documents;

namespace InvisibleInk;

internal static class PlainTextEditor
{
    private sealed record Piece(string Text, TextPointer Start, TextPointer End, bool Run);
    private static List<Piece> Pieces(RichTextBox editor)
    {
        var result = new List<Piece>(); Paragraph? previous = null;
        foreach (var paragraph in editor.Document.Blocks.OfType<Paragraph>())
        {
            if (previous is not null) result.Add(new(Environment.NewLine, previous.ContentEnd, paragraph.ContentStart, false));
            Walk(paragraph.Inlines); previous = paragraph;
        }
        return result;
        void Walk(InlineCollection inlines)
        {
            foreach (var inline in inlines)
                if (inline is Run run) result.Add(new(run.Text, run.ContentStart, run.ContentEnd, true));
                else if (inline is LineBreak line) result.Add(new(Environment.NewLine, line.ContentStart, line.ContentEnd, false));
                else if (inline is Span span) Walk(span.Inlines);
        }
    }
    internal static string Text(RichTextBox editor) => string.Concat(Pieces(editor).Select(p => p.Text));
    internal static int Offset(RichTextBox editor, TextPointer pointer)
    {
        var offset = 0;
        foreach (var piece in Pieces(editor))
        {
            if (pointer.CompareTo(piece.Start) <= 0) return offset;
            if (pointer.CompareTo(piece.End) <= 0)
                return offset + (piece.Run ? Math.Clamp(piece.Start.GetOffsetToPosition(pointer), 0, piece.Text.Length) : pointer.CompareTo(piece.End) == 0 ? piece.Text.Length : 0);
            offset += piece.Text.Length;
        }
        return offset;
    }
    internal static TextPointer Pointer(RichTextBox editor, int offset)
    {
        offset = Math.Max(0, offset);
        foreach (var piece in Pieces(editor))
        {
            if (offset <= piece.Text.Length)
                return piece.Run ? piece.Start.GetPositionAtOffset(offset) ?? piece.End : offset == 0 ? piece.Start : piece.End;
            offset -= piece.Text.Length;
        }
        return editor.Document.ContentEnd.GetInsertionPosition(LogicalDirection.Backward) ?? editor.Document.ContentEnd;
    }
    internal static void Select(RichTextBox editor, int start, int length, bool backward = false)
        => editor.Selection.Select(Pointer(editor, backward ? start + length : start), Pointer(editor, backward ? start : start + length));
}
