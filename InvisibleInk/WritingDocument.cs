namespace InvisibleInk;

internal sealed class DocumentAnchor(string id, int position)
{
    internal string Id { get; } = id;
    internal int Position { get; set; } = position;
}

internal sealed record DocumentState(string Text, NotebookMetadata Metadata, int Caret, int SelectionLength, bool SelectionBackward, Dictionary<string, int> Anchors);

// View-independent text, selection and live insertion anchors. Character offsets
// are only the serialized form; every edit moves the live passage/ink anchors.
internal sealed class WritingDocument
{
    internal string Text { get; private set; } = "";
    internal NotebookMetadata Metadata { get; private set; } = NotebookMetadata.Empty;
    internal int Caret { get; private set; }
    internal int SelectionLength { get; private set; }
    internal bool SelectionBackward { get; private set; }
    internal int ActiveCaret => SelectionBackward ? Caret : Caret + SelectionLength;
    private readonly Dictionary<string, DocumentAnchor> anchors = [];

    internal void Load(string text, NotebookMetadata metadata)
    {
        Text = text;
        Metadata = NotebookStore.SessionsMatch(text, metadata.Sessions) ? metadata : metadata with
        { Sessions = text.Length == 0 ? [] : [new WritingSession(Guid.NewGuid().ToString("N"), null, null, 0, text.Length)] };
        anchors.Clear();
        Select(metadata.Caret ?? text.Length, metadata.SelectionLength, metadata.SelectionBackward);
    }
    internal void Select(int start, int length = 0, bool backward = false)
    { Caret = Math.Clamp(start, 0, Text.Length); SelectionLength = Math.Clamp(length, 0, Text.Length - Caret); SelectionBackward = length > 0 && backward; }
    internal DocumentAnchor Anchor(string? id = null, int? position = null)
    {
        id ??= Guid.NewGuid().ToString("N");
        if (!anchors.TryGetValue(id, out var anchor)) anchors[id] = anchor = new(id, Math.Clamp(position ?? Caret, 0, Text.Length));
        return anchor;
    }
    internal DocumentState Capture() => new(Text, Metadata, Caret, SelectionLength, SelectionBackward, anchors.ToDictionary(a => a.Key, a => a.Value.Position));
    internal void Restore(DocumentState state)
    {
        Text = state.Text; Metadata = state.Metadata; Select(state.Caret, state.SelectionLength, state.SelectionBackward);
        foreach (var (id, position) in state.Anchors) Anchor(id).Position = position;
    }
    internal NotebookMetadata SavedMetadata => Metadata with { Caret = Caret, SelectionLength = SelectionLength, SelectionBackward = SelectionBackward };

    internal void Replace(int start, int length, string insertion, DateTimeOffset? started = null, DateTimeOffset? ended = null)
    {
        start = Math.Clamp(start, 0, Text.Length); length = Math.Clamp(length, 0, Text.Length - start);
        var end = start + length; var delta = insertion.Length - length;
        var pieces = new List<WritingSession>();
        foreach (var session in Metadata.Sessions)
        {
            var stop = session.Start + session.Length;
            if (session.Start < start)
            { var count = Math.Min(stop, start) - session.Start; if (count > 0) pieces.Add(session with { Length = count }); }
        }
        if (insertion.Length > 0)
            pieces.Add(new WritingSession(Guid.NewGuid().ToString("N"), started ?? DateTimeOffset.Now, ended ?? DateTimeOffset.Now, start, insertion.Length));
        foreach (var session in Metadata.Sessions)
        {
            var stop = session.Start + session.Length;
            if (stop > end)
            {
                var from = Math.Max(end, session.Start);
                pieces.Add(session with { Start = from + delta, Length = stop - from });
            }
        }
        var merged = new List<WritingSession>();
        foreach (var piece in pieces)
        {
            if (merged.LastOrDefault() is { } previous && previous.Start + previous.Length == piece.Start && previous.Started?.Date == piece.Started?.Date)
                merged[^1] = previous with { Length = previous.Length + piece.Length, Ended = previous.Ended > piece.Ended ? previous.Ended : piece.Ended };
            else merged.Add(piece);
        }
        foreach (var anchor in anchors.Values)
        {
            // Pending handwriting stays before text typed at its original spot.
            if (anchor.Position > end) anchor.Position += delta;
            else if (anchor.Position > start) anchor.Position = start;
        }
        var selectionEnd = MoveCaret(Caret + SelectionLength);
        var selectionStart = MoveCaret(Caret);
        Text = Text[..start] + insertion + Text[end..];
        Metadata = Metadata with { Sessions = merged };
        Select(selectionStart, selectionEnd - selectionStart, SelectionBackward);
        int MoveCaret(int position) => position >= end ? position + delta : position >= start ? start + insertion.Length : position;
    }

    internal void InsertInk(DocumentAnchor anchor, string recognized, DateTimeOffset started, DateTimeOffset ended)
    {
        var words = NotebookStore.NormalizeHandwriting(recognized);
        if (words.Length == 0) return;
        var at = anchor.Position;
        var prefix = at > 0 && !char.IsWhiteSpace(Text[at - 1]) && !",.;:!?)]}".Contains(words[0]) ? " " : "";
        var suffix = at < Text.Length && !char.IsWhiteSpace(Text[at]) && !char.IsPunctuation(Text[at]) ? " " : "";
        var value = prefix + words + suffix;
        Replace(at, 0, value, started, ended);
        anchor.Position = at + value.Length;
    }
}
