using System.IO;
using System.Text;
using System.Text.Json;
using System.Text.Json.Serialization;
using System.Text.RegularExpressions;
using System.Windows.Ink;

namespace InvisibleInk;

public sealed record NotebookInfo(string Id, string Title)
{
    [JsonIgnore] public int Index { get; init; }
    [JsonIgnore] public string DisplayTitle => string.IsNullOrWhiteSpace(Title) ? $"Section {Index}" : $"{Index}. {Title}";
}
public sealed record WritingSession(string Id, DateTimeOffset? Started, DateTimeOffset? Ended, int Start, int Length);
public sealed record PendingInkTarget(int StrokeIndex, string Id, int Position);
public sealed record InkPeriod(DateTimeOffset Started, DateTimeOffset Ended, List<PendingInkTarget>? Targets = null);
public sealed record NotebookMetadata(List<WritingSession> Sessions, int? Caret = null, int SelectionLength = 0, bool SelectionBackward = false)
{
    public static NotebookMetadata Empty => new([]);
}
public sealed record NotebookSnapshot(string Directory, string Text, NotebookMetadata Metadata, StrokeCollection Pending, InkPeriod? Period = null);
public sealed record TrashedSection(NotebookInfo Section, DateTimeOffset Deleted, int FormerIndex)
{
    public string Label => (Section with { Index = FormerIndex }).DisplayTitle;
    public string DeletedLabel => Deleted.ToLocalTime().ToString("MMM d, yyyy · h:mm tt");
}
public sealed class AppSettings
{
    public double FadeSeconds { get; set; } = 0.3;
    public int TimingVersion { get; set; }
    public double SettleSeconds { get; set; } = 3;
    public double PenWidth { get; set; } = 2.3;
    public bool Ruled { get; set; } = true;
    public string PaperTheme { get; set; } = "parchment";
    public string? PaperPattern { get; set; }
    public bool Handwritten { get; set; }
    public bool ManualSave { get; set; }
    public bool SplitView { get; set; }
    public bool ShowParagraphMarks { get; set; }
    public bool PenOnly { get; set; }
    public string? Recognizer { get; set; }
    public string? LastNotebook { get; set; }
}

// Plain text is the canonical document. Ink exists only while it needs recognition.
// A write-ahead transaction makes text + pending ink recoverable as one operation.
public sealed class NotebookStore
{
    private static readonly JsonSerializerOptions Json = new() { WriteIndented = true };
    public string Root { get; }
    private readonly string collectionFolder;
    public NotebookStore(string? root = null, string collectionFolder = "Notebooks")
    {
        if (collectionFolder is not ("Notebooks" or "Sections")) throw new ArgumentException("Invalid section folder.");
        this.collectionFolder = collectionFolder;
        Root = root ?? Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.MyDocuments), "Invisible Ink");
        Directory.CreateDirectory(Root);
        Directory.CreateDirectory(Path.Combine(Root, collectionFolder));
        foreach (var old in Directory.GetDirectories(Root).Where(d => Guid.TryParseExact(Path.GetFileName(d), "N", out _)))
        {
            var backup = Path.Combine(Root, "Old format backup");
            Directory.CreateDirectory(backup);
            Directory.Move(old, Path.Combine(backup, Path.GetFileName(old)));
        }
        File.WriteAllText(Path.Combine(Root, "Recovery guide.txt"),
            "Open " + collectionFolder + ", then a section folder, then writing.txt in Notepad. This UTF-8 text is your writing.\r\n" +
            "notebook.json stores the name; sessions.json stores date annotations. Neither is needed to read the text.\r\n" +
            "Back up this entire Invisible Ink folder. Restore it with the app closed.\r\n" +
            "Keep pending.isf, pending-time.json and transaction.json with their notebook: reopen the app to recover unfinished writing.\r\n" +
            "Trash holds removed sections with all their files. Use Trash in the app to restore them.\r\n" +
            "section-order.json lists the permanent section IDs in reading order.\r\n");
    }
    private string NotebookPath(string id)
    {
        SafeChild(Root, id);
        return Directory.GetDirectories(Path.Combine(Root, collectionFolder), "*--" + id).SingleOrDefault()
            ?? throw new DirectoryNotFoundException("Notebook not found.");
    }
    private string NewNotebookPath(NotebookInfo notebook)
    {
        var safe = new string(notebook.Title.Select(c => Path.GetInvalidFileNameChars().Contains(c) ? '_' : c).ToArray()).Trim().TrimEnd('.');
        if (safe.Length == 0) safe = "Notebook";
        if (safe.Length > 28) safe = safe[..28].TrimEnd('.', ' ');
        return Path.Combine(Root, collectionFolder, (collectionFolder == "Sections" ? "Section - " : "Notebook - ") + safe + "--" + notebook.Id);
    }
    private static string SafeChild(string parent, string id)
    {
        if (!Guid.TryParseExact(id, "N", out _)) throw new InvalidDataException("Invalid notebook identifier.");
        return Path.Combine(parent, id);
    }
    public AppSettings LoadSettings()
    {
        var path = Path.Combine(Root, "settings.json");
        if (!File.Exists(path) || new FileInfo(path).Length == 0) return new();
        try { return JsonSerializer.Deserialize<AppSettings>(File.ReadAllText(path)) ?? new(); }
        catch (JsonException) { return new(); }
    }
    public void SaveSettings(AppSettings settings) => WriteJson(Path.Combine(Root, "settings.json"), settings);
    public List<NotebookInfo> GetNotebooks()
    {
        var sections = Directory.GetDirectories(Path.Combine(Root, collectionFolder))
            .Where(d => File.Exists(Path.Combine(d, "notebook.json")))
            .Select(d => Read<NotebookInfo>(Path.Combine(d, "notebook.json"))).OrderBy(n => n.Title).ThenBy(n => n.Id).ToList();
        var path = Path.Combine(Root, "section-order.json");
        var order = File.Exists(path) ? Read<List<string>>(path) : [];
        var ids = order.Where(id => sections.Any(s => s.Id == id)).Distinct().ToList();
        ids.AddRange(sections.Select(s => s.Id).Where(id => !ids.Contains(id)));
        if (!File.Exists(path) || !order.SequenceEqual(ids)) WriteJson(path, ids);
        return ids.Select((id, index) => sections.Single(s => s.Id == id) with { Index = index + 1 }).ToList();
    }
    public void ReorderSections(IReadOnlyList<string> ids)
    {
        var existing = GetNotebooks().Select(s => s.Id).ToHashSet();
        if (ids.Count != existing.Count || ids.Distinct().Count() != ids.Count || !existing.SetEquals(ids))
            throw new InvalidDataException("The section order must contain each section exactly once.");
        WriteJson(Path.Combine(Root, "section-order.json"), ids);
    }
    public NotebookInfo CreateNotebook(string title)
    {
        var existing = GetNotebooks();
        var notebook = new NotebookInfo(Guid.NewGuid().ToString("N"), CleanTitle(title)) { Index = existing.Count + 1 };
        var dir = NewNotebookPath(notebook);
        Directory.CreateDirectory(dir);
        WriteJson(Path.Combine(dir, "notebook.json"), notebook);
        AtomicWrite(TextPath(dir), []);
        WriteJson(Path.Combine(Root, "section-order.json"), existing.Select(s => s.Id).Append(notebook.Id).ToList());
        return notebook;
    }
    public NotebookInfo RenameNotebook(NotebookInfo notebook, string title)
    {
        var renamed = notebook with { Title = CleanTitle(title) };
        var old = NotebookPath(notebook.Id);
        var next = NewNotebookPath(renamed);
        if (!string.Equals(old, next, StringComparison.OrdinalIgnoreCase)) Directory.Move(old, next);
        WriteJson(Path.Combine(NotebookPath(notebook.Id), "notebook.json"), renamed);
        return renamed;
    }
    public string NotebookDirectory(NotebookInfo notebook) => NotebookPath(notebook.Id);
    public List<TrashedSection> GetTrash()
    {
        var dir = Path.Combine(Root, "Trash");
        if (!Directory.Exists(dir)) return [];
        return Directory.GetDirectories(dir).Where(d => Guid.TryParseExact(Path.GetFileName(d), "N", out _))
            .Select(d => Read<TrashedSection>(Path.Combine(d, "trash.json")))
            .OrderByDescending(t => t.Deleted).ToList();
    }
    public void TrashSection(NotebookInfo section)
    {
        var actual = GetNotebooks().Single(s => s.Id == section.Id);
        var source = NotebookPath(actual.Id);
        Recover(source);
        var trash = Path.Combine(Root, "Trash");
        Directory.CreateDirectory(trash);
        var destination = SafeChild(trash, actual.Id);
        // Write the restore information before the atomic folder move. If this
        // stops early, either the active section or its complete trash copy exists.
        WriteJson(Path.Combine(source, "trash.json"), new TrashedSection(actual, DateTimeOffset.Now, actual.Index));
        Directory.Move(source, destination);
        // GetNotebooks reconciles the order manifest on the next read. No work
        // after this move can turn a successful removal into a reported failure.
    }
    public NotebookInfo RestoreSection(string id)
    {
        var source = SafeChild(Path.Combine(Root, "Trash"), id);
        var entry = Read<TrashedSection>(Path.Combine(source, "trash.json"));
        if (entry.Section.Id != id) throw new InvalidDataException("The trashed section has an invalid identity.");
        var active = GetNotebooks();
        if (active.Any(s => s.Id == id)) throw new IOException("This section is already in the book.");
        var section = Read<NotebookInfo>(Path.Combine(source, "notebook.json"));
        if (section.Id != id) throw new InvalidDataException("The trashed section has an invalid identity.");
        var position = Math.Clamp(entry.FormerIndex - 1, 0, active.Count);
        var order = active.Select(s => s.Id).ToList(); order.Insert(position, id);
        Directory.Move(source, NewNotebookPath(section));
        // If saving the order is interrupted, the restored folder is still
        // discoverable and retains all writing; reconciliation lists it again.
        WriteJson(Path.Combine(Root, "section-order.json"), order);
        return section with { Index = position + 1 };
    }
    public static string TextPath(string dir) => Path.Combine(dir, "writing.txt");
    public NotebookMetadata ReadMetadata(string dir)
    {
        Recover(dir);
        var path = Path.Combine(dir, "sessions.json");
        return File.Exists(path) ? Read<NotebookMetadata>(path) : NotebookMetadata.Empty;
    }
    public NotebookSnapshot OpenNotebook(NotebookInfo notebook)
    {
        var dir = NotebookDirectory(notebook);
        Directory.CreateDirectory(dir);
        if (!File.Exists(TextPath(dir))) AtomicWrite(TextPath(dir), []);
        Recover(dir);
        var text = ReadText(dir);
        var metadata = ReadMetadata(dir);
        var pending = ReadPending(dir);
        var period = ReadPendingPeriod(dir);
        return new NotebookSnapshot(dir, text, metadata, pending, period);
    }
    public static bool SessionsMatch(string text, IReadOnlyList<WritingSession> sessions)
    {
        var end = 0;
        foreach (var session in sessions)
        {
            if (session.Start != end || session.Length < 0 || session.Length > text.Length - end) return false;
            end += session.Length;
        }
        return end == text.Length;
    }
    public static (string Text, NotebookMetadata Metadata) AppendWriting(string before, NotebookMetadata metadata, string addition, DateTimeOffset started, DateTimeOffset ended, bool flow = false)
    {
        var sessions = metadata.Sessions.ToList();
        if (!SessionsMatch(before, sessions))
            sessions = before.Length == 0 ? [] : [new WritingSession(Guid.NewGuid().ToString("N"), null, null, 0, before.Length)];
        if (flow) addition = NormalizeHandwriting(addition);
        var separator = flow ? (before.Length > 0 && !char.IsWhiteSpace(before[^1]) ? " " : "") : (before.Length > 0 && !before.EndsWith('\n') ? Environment.NewLine : "");
        var after = before + separator + addition + (!flow && !addition.EndsWith('\n') ? Environment.NewLine : "");
        var last = sessions.LastOrDefault();
        if (last?.Started?.Date == started.Date)
            sessions[^1] = last with { Ended = ended > last.Ended ? ended : last.Ended, Length = after.Length - last.Start };
        else sessions.Add(new WritingSession(Guid.NewGuid().ToString("N"), started, ended, before.Length, after.Length - before.Length));
        return (after, metadata with { Sessions = sessions });
    }
    public static string NormalizeHandwriting(string text) => Regex.Replace(text, @"\s+", " ").Trim();
    private static string CleanTitle(string title) => string.IsNullOrWhiteSpace(title) ? "" : title.Trim()[..Math.Min(120, title.Trim().Length)];
    private static T Read<T>(string path) => JsonSerializer.Deserialize<T>(File.ReadAllText(path)) ?? throw new InvalidDataException($"Cannot read {path}");
    public string ReadText(string dir) { Recover(dir); return File.ReadAllText(TextPath(dir)); }
    public StrokeCollection ReadPending(string dir)
    {
        Recover(dir);
        var path = Path.Combine(dir, "pending.isf");
        if (!File.Exists(path) || new FileInfo(path).Length == 0) return new();
        using var stream = File.OpenRead(path);
        return new StrokeCollection(stream);
    }
    public InkPeriod? ReadPendingPeriod(string dir)
    {
        Recover(dir);
        var path = Path.Combine(dir, "pending-time.json");
        return File.Exists(path) ? Read<InkPeriod>(path) : null;
    }
    public void SavePending(string dir, StrokeCollection strokes, InkPeriod? period = null)
    {
        // Recovery must precede any new input; never replace an unresolved transaction.
        Recover(dir);
        if (strokes.Count > 0 && period is not null) WriteJson(Path.Combine(dir, "pending-time.json"), period);
        AtomicWrite(Path.Combine(dir, "pending.isf"), EncodeInk(strokes));
        if (strokes.Count == 0)
        { File.Delete(Path.Combine(dir, "pending.isf")); File.Delete(Path.Combine(dir, "pending-time.json")); }
    }
    public void Commit(string dir, string before, string after, StrokeCollection remaining, NotebookMetadata? metadata = null, InkPeriod? pendingPeriod = null)
    {
        Recover(dir);
        var current = File.ReadAllText(TextPath(dir));
        if (current != before) throw new IOException("This writing was changed outside the app. Close and reopen the app to load those changes; your ink has been kept.");
        var transaction = new TextTransaction(before, after, Convert.ToBase64String(EncodeInk(remaining)), metadata, pendingPeriod);
        WriteJson(Path.Combine(dir, "transaction.json"), transaction);
        Recover(dir);
    }
    public void Recover(string dir)
    {
        var txPath = Path.Combine(dir, "transaction.json");
        if (!File.Exists(txPath)) return;
        var tx = Read<TextTransaction>(txPath);
        var textPath = TextPath(dir);
        var current = File.ReadAllText(textPath);
        if (current != tx.Before && current != tx.After)
            throw new IOException("A recovery transaction conflicts with an external text edit. Keep writing.txt, transaction.json and pending.isf together and resolve the text before reopening.");
        AtomicWrite(textPath, Encoding.UTF8.GetBytes(tx.After));
        var ink = Convert.FromBase64String(tx.PendingInk);
        var pendingPath = Path.Combine(dir, "pending.isf");
        AtomicWrite(pendingPath, ink);
        if (tx.Metadata is not null) WriteJson(Path.Combine(dir, "sessions.json"), tx.Metadata);
        if (tx.PendingPeriod is not null) WriteJson(Path.Combine(dir, "pending-time.json"), tx.PendingPeriod);
        else File.Delete(Path.Combine(dir, "pending-time.json"));
        File.Delete(txPath);
        if (ink.Length == 0) File.Delete(pendingPath);
    }
    public static byte[] EncodeInk(StrokeCollection strokes)
    {
        if (strokes.Count == 0) return [];
        using var stream = new MemoryStream();
        // Plain strokes only: visual fading never changes stored pressure or points.
        var plain = new StrokeCollection(strokes.Select(s => new Stroke(s.StylusPoints.Clone(), s.DrawingAttributes.Clone())));
        plain.Save(stream);
        return stream.ToArray();
    }
    private static void WriteJson<T>(string path, T value) => AtomicWrite(path, Encoding.UTF8.GetBytes(JsonSerializer.Serialize(value, Json)));
    private static void AtomicWrite(string path, byte[] bytes)
    {
        var temporary = path + ".writing";
        using (var stream = new FileStream(temporary, FileMode.Create, FileAccess.Write, FileShare.None))
        { stream.Write(bytes); stream.Flush(true); }
        File.Move(temporary, path, true);
    }
    private sealed record TextTransaction(string Before, string After, string PendingInk, NotebookMetadata? Metadata = null, InkPeriod? PendingPeriod = null);
}
