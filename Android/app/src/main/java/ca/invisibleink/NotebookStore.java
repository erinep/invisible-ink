package ca.invisibleink;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/** One atomic snapshot commits text and remaining ink together. Never reset a corrupt library. */
public final class NotebookStore {
    private final File file;
    private final File next;
    public NotebookStore(File directory) {
        file = new File(directory, "library-v1.json"); next = new File(directory, "library-v1.json.new");
    }
    public Notebook read() throws IOException, JSONException {
        byte[] bytes;
        try { bytes = Files.readAllBytes(file.toPath()); }
        catch (java.nio.file.NoSuchFileException e) {
            if (next.exists()) throw e;
            return new Notebook();
        }
        return decode(new String(bytes, StandardCharsets.UTF_8));
    }
    public void write(Notebook notebook) throws IOException, JSONException {
        byte[] bytes = encode(notebook).getBytes(StandardCharsets.UTF_8);
        try (FileOutputStream stream = new FileOutputStream(next)) {
            stream.write(bytes); stream.getFD().sync();
        }
        // API 26+ supports NIO atomic replacement. A failed rename throws, rather than
        // silently reporting a save that was not committed. Keep the old file intact.
        Files.move(next.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    }
    public static String encode(Notebook notebook) throws JSONException {
        JSONObject root = new JSONObject().put("version", 1).put("selectedBook", notebook.selectedBook);
        JSONArray books = new JSONArray(); root.put("books", books);
        for (Notebook.Book book : notebook.books) {
            JSONObject b = new JSONObject().put("id", book.id).put("title", book.title)
                    .put("selectedSection", book.selectedSection).put("idle", book.idleMillis)
                    .put("fade", book.fadeMillis).put("manual", book.manual).put("trashed",book.trashed);
            books.put(b); JSONArray sections = new JSONArray(); b.put("sections", sections);
            for (Notebook.Section section : book.sections) {
                JSONObject s = new JSONObject().put("id", section.id).put("title", section.title)
                        .put("text", section.text).put("caret", section.caret).put("trashed", section.trashed);
                JSONArray styles=new JSONArray();
                for(TextFormatting.Run r:section.styles)styles.put(new JSONArray().put(r.start).put(r.length).put(r.bits));
                s.put("styles",styles);
                sections.put(s); JSONArray groups = new JSONArray(); s.put("pending", groups);
                for (Notebook.Group group : section.pending) {
                    JSONObject g = new JSONObject().put("id", group.id).put("anchor", group.anchor)
                            .put("started", group.started).put("ended", group.ended);
                    groups.put(g); JSONArray strokes = new JSONArray(); g.put("strokes", strokes);
                    for (Notebook.Stroke stroke : group.strokes) {
                        JSONArray points = new JSONArray();
                        for (Notebook.Point p : stroke.points)
                            points.put(new JSONArray().put(p.x).put(p.y).put(p.pressure).put(p.time));
                        strokes.put(new JSONObject().put("id", stroke.id).put("points", points).put("width",stroke.width).put("color",stroke.color));
                    }
                }
                JSONArray entries = new JSONArray(); s.put("entries", entries);
                for (Notebook.Entry e : section.entries)
                    entries.put(new JSONArray().put(e.start).put(e.length).put(e.started).put(e.ended));
            }
        }
        return root.toString();
    }
    public static Notebook decode(String json) throws JSONException {
        JSONObject root = new JSONObject(json);
        if (root.getInt("version") != 1) throw new JSONException("Unsupported library version");
        Notebook result = new Notebook(); result.selectedBook = root.getString("selectedBook");
        JSONArray books = root.getJSONArray("books");
        java.util.Set<String> bookIds = new java.util.HashSet<>();
        for (int bi = 0; bi < books.length(); bi++) {
            JSONObject b = books.getJSONObject(bi); Notebook.Book book = new Notebook.Book();
            book.id = b.getString("id"); book.title = b.getString("title");
            if (book.id.isEmpty() || !bookIds.add(book.id)) throw new JSONException("Duplicate or empty book ID");
            book.selectedSection = b.getString("selectedSection");
            book.idleMillis = Math.max(0, Math.min(5000, b.getLong("idle")));
            book.fadeMillis = Math.max(0, Math.min(5000, b.getLong("fade")));
            book.manual = b.getBoolean("manual");book.trashed=b.optBoolean("trashed",false); result.books.add(book);
            JSONArray sections = b.getJSONArray("sections");
            java.util.Set<String> sectionIds = new java.util.HashSet<>();
            for (int si = 0; si < sections.length(); si++) {
                JSONObject s = sections.getJSONObject(si); Notebook.Section section = new Notebook.Section();
                section.id = s.getString("id"); section.title = s.getString("title");
                if (section.id.isEmpty() || !sectionIds.add(section.id)) throw new JSONException("Duplicate or empty section ID");
                section.text = s.getString("text"); section.trashed = s.getBoolean("trashed");
                section.caret = Math.max(0, Math.min(section.text.length(), s.getInt("caret")));
                JSONArray styles=s.optJSONArray("styles");int previousEnd=0;
                if(s.has("styles") && styles==null)throw new JSONException("Invalid text styles");
                if(styles!=null)for(int ri=0;ri<styles.length();ri++) {
                    JSONArray r=styles.getJSONArray(ri);int start=r.getInt(0),length=r.getInt(1),bits=r.getInt(2);
                    if(start<previousEnd || length<=0 || start>section.text.length() || length>section.text.length()-start || bits<=0 || bits>7)
                        throw new JSONException("Invalid text style range");
                    section.styles.add(new TextFormatting.Run(start,length,bits));previousEnd=start+length;
                }
                book.sections.add(section); JSONArray groups = s.getJSONArray("pending");
                java.util.Set<String> groupIds = new java.util.HashSet<>();
                java.util.Set<String> strokeIds = new java.util.HashSet<>();
                for (int gi = 0; gi < groups.length(); gi++) {
                    JSONObject g = groups.getJSONObject(gi); Notebook.Group group = new Notebook.Group();
                    group.id = g.getString("id"); group.anchor = Math.max(0, Math.min(section.text.length(), g.getInt("anchor")));
                    if (group.id.isEmpty() || !groupIds.add(group.id)) throw new JSONException("Duplicate or empty ink group ID");
                    group.started = g.getLong("started"); group.ended = g.getLong("ended");
                    section.pending.add(group); JSONArray strokes = g.getJSONArray("strokes");
                    for (int ti = 0; ti < strokes.length(); ti++) {
                        JSONObject t = strokes.getJSONObject(ti); JSONArray samples = t.getJSONArray("points");
                        String strokeId = t.getString("id");
                        if (strokeId.isEmpty() || !strokeIds.add(strokeId)) throw new JSONException("Duplicate or empty stroke ID");
                        java.util.List<Notebook.Point> points = new java.util.ArrayList<>();
                        for (int pi = 0; pi < samples.length(); pi++) {
                            JSONArray p = samples.getJSONArray(pi);
                            float x = (float)p.getDouble(0), y = (float)p.getDouble(1), pressure = (float)p.getDouble(2);
                            if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(pressure))
                                throw new JSONException("Invalid ink sample");
                            points.add(new Notebook.Point(x, y, pressure, p.getLong(3)));
                        }
                        if (points.isEmpty()) throw new JSONException("Empty ink stroke");
                        float width=(float)t.optDouble("width",1);int color=t.optInt("color",0);
                        if(!Float.isFinite(width) || width<.25f || width>3 || (color!=0 && (color>>>24)!=255))
                            throw new JSONException("Invalid pen appearance");
                        group.strokes.add(new Notebook.Stroke(strokeId, points,width,color));
                    }
                    if (group.strokes.isEmpty()) throw new JSONException("Empty ink group");
                }
                JSONArray entries = s.getJSONArray("entries");
                for (int ei = 0; ei < entries.length(); ei++) {
                    JSONArray e = entries.getJSONArray(ei);
                    int start = e.getInt(0), length = e.getInt(1);
                    if (start < 0 || start > section.text.length() || length < 0 || length > section.text.length() - start)
                        throw new JSONException("Invalid date annotation range");
                    section.entries.add(new Notebook.Entry(e.getInt(0), e.getInt(1), e.getLong(2), e.getLong(3)));
                }
            }
        }
        return result;
    }
}
