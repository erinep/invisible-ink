using System.IO;
using System.Text.Json;

namespace InvisibleInk;

public sealed record BookInfo(string Id, string Title)
{
    public string CoverColor => new[] { "#354C49", "#533D46", "#43465C", "#64503A" }[Convert.ToInt32(Id[..2], 16) % 4];
}

// Books contain the same recoverable plain-text sections as the original tabs.
public sealed class LibraryStore
{
    public string Root { get; }
    public LibraryStore(string? root = null)
    {
        Root = root ?? Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.MyDocuments), "Invisible Ink");
        Directory.CreateDirectory(Path.Combine(Root, "Books"));
        var books = GetBooks();
        if (books.Count == 0) books.Add(CreateBook("My book"));
        // Resume safely if an earlier launch stopped after creating the wrapper book.
        var destination = BookDirectory(books[0]);
        var previous = Path.Combine(Root, "Notebooks");
        if (Directory.Exists(previous))
        {
            var sections = Path.Combine(destination, "Sections");
            Directory.CreateDirectory(sections);
            foreach (var dir in Directory.GetDirectories(previous))
                Directory.Move(dir, Path.Combine(sections, Path.GetFileName(dir)));
            Directory.Delete(previous); // Empty only; never recursively deletes writing.
            var settings = Path.Combine(Root, "settings.json");
            if (File.Exists(settings) && !File.Exists(Path.Combine(destination, "settings.json")))
                File.Copy(settings, Path.Combine(destination, "settings.json"));
        }
        File.WriteAllText(Path.Combine(Root, "Recovery guide.txt"),
            "Open Books, then your book, then Sections. Each section contains writing.txt, readable in Notepad.\r\n" +
            "book.json and notebook.json hold names. sessions.json holds dates. Text is ordinary UTF-8.\r\n" +
            "Each book's Trash folder contains removed sections, including writing.txt and unfinished ink. Restore them through Trash in the app.\r\n" +
            "Back up the entire Invisible Ink folder with the app closed. Restore it with the app closed.\r\n" +
            "Keep pending.isf, pending-time.json and transaction.json with their section, then reopen the book to recover unfinished writing.\r\n");
    }
    public List<BookInfo> GetBooks() => Directory.GetDirectories(Path.Combine(Root, "Books"))
        .Where(d => File.Exists(Path.Combine(d, "book.json")))
        .Select(d => JsonSerializer.Deserialize<BookInfo>(File.ReadAllText(Path.Combine(d, "book.json")))
            ?? throw new InvalidDataException("Cannot read book information."))
        .OrderBy(b => b.Title).ToList();
    public string BookDirectory(BookInfo book)
    {
        if (!Guid.TryParseExact(book.Id, "N", out _)) throw new InvalidDataException("Invalid book identifier.");
        return Directory.GetDirectories(Path.Combine(Root, "Books"), "*--" + book.Id).Single();
    }
    public NotebookStore OpenBook(BookInfo book) => new(BookDirectory(book), "Sections");
    public BookInfo CreateBook(string title)
    {
        var book = new BookInfo(Guid.NewGuid().ToString("N"), CleanTitle(title));
        var dir = PathFor(book);
        Directory.CreateDirectory(dir);
        Save(dir, book);
        return book;
    }
    public BookInfo RenameBook(BookInfo book, string title)
    {
        var renamed = book with { Title = CleanTitle(title) };
        var old = BookDirectory(book); var next = PathFor(renamed);
        if (!string.Equals(old, next, StringComparison.OrdinalIgnoreCase)) Directory.Move(old, next);
        Save(BookDirectory(renamed), renamed);
        return renamed;
    }
    private string PathFor(BookInfo book)
    {
        var name = new string(book.Title.Select(c => Path.GetInvalidFileNameChars().Contains(c) ? '_' : c).ToArray()).Trim().TrimEnd('.');
        if (name.Length == 0) name = "Untitled";
        return Path.Combine(Root, "Books", "Book - " + name[..Math.Min(24, name.Length)] + "--" + book.Id);
    }
    private static string CleanTitle(string title) => string.IsNullOrWhiteSpace(title) ? "Untitled book" : title.Trim()[..Math.Min(120, title.Trim().Length)];
    private static void Save(string dir, BookInfo book)
    {
        var path = Path.Combine(dir, "book.json");
        using (var stream = new FileStream(path + ".writing", FileMode.Create, FileAccess.Write, FileShare.None))
        {
            JsonSerializer.Serialize(stream, book, new JsonSerializerOptions { WriteIndented = true });
            stream.Flush(true);
        }
        File.Move(path + ".writing", path, true);
    }
}
