package ca.invisibleink;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/** Platform-independent document state. Mutated only on the application main thread. */
public final class Notebook {
    public static String id() { return UUID.randomUUID().toString(); }

    public static final class Point {
        public final float x, y, pressure;
        public final long time;
        public Point(float x, float y, float pressure, long time) {
            this.x = x; this.y = y; this.pressure = pressure; this.time = time;
        }
    }
    public static final class Stroke {
        public final String id;
        public final List<Point> points;
        public final float width;
        public final int color;
        public Stroke(List<Point> points) { this(Notebook.id(), points); }
        public Stroke(List<Point> points,float width,int color) { this(Notebook.id(),points,width,color); }
        public Stroke(String id,List<Point> points) { this(id,points,1,0); }
        public Stroke(String id,List<Point> points,float width,int color) {
            this.id = id; this.width=width; this.color=color;
            this.points = Collections.unmodifiableList(new ArrayList<>(points));
        }
    }
    public static final class Group {
        public String id = Notebook.id();
        public int anchor;
        public long started, ended;
        public final List<Stroke> strokes = new ArrayList<>();
        public Group copy() {
            Group result = new Group(); result.id = id; result.anchor = anchor;
            result.started = started; result.ended = ended; result.strokes.addAll(strokes);
            return result;
        }
    }
    public static final class Entry {
        public int start, length;
        public long started, ended;
        public Entry(int start, int length, long started, long ended) {
            this.start = start; this.length = length; this.started = started; this.ended = ended;
        }
    }
    public static final class Section {
        public String id = Notebook.id(), title = "", text = "";
        public boolean trashed;
        public int caret;
        public final List<Group> pending = new ArrayList<>();
        public final List<Entry> entries = new ArrayList<>();
        public final List<TextFormatting.Run> styles = new ArrayList<>();
        public Group findGroup(String groupId) {
            for (Group group : pending) if (group.id.equals(groupId)) return group;
            return null;
        }
        public Section copy() {
            Section result = new Section(); result.id = id; result.title = title;
            result.text = text; result.caret = caret; result.trashed = trashed;
            for(TextFormatting.Run r:styles)result.styles.add(new TextFormatting.Run(r.start,r.length,r.bits));
            for (Group group : pending) result.pending.add(group.copy());
            for (Entry e : entries) result.entries.add(new Entry(e.start, e.length, e.started, e.ended));
            return result;
        }
        /** Start a paragraph after existing ink, independently of recognition timing. */
        public void paragraph(int start, int before, long when) {
            List<Group> preceding = new ArrayList<>();
            for (Group group : pending)
                if (group.anchor >= start && group.anchor <= start + before) preceding.add(group);
            replace(start, before, "\n", when);
            // Ink written before this action belongs before the break. New handwriting
            // captures the caret after the break, so recognition cannot swap paragraphs.
            for (Group group : preceding) group.anchor = start;
        }
        /** Keep pending ink destinations attached to surviving text while the user edits. */
        public void replace(int start, int before, String inserted, long when) {
            if (start < 0 || before < 0 || start + before > text.length())
                throw new IllegalArgumentException("Invalid edit range");
            TextFormatting.replace(this,start,before,inserted.length());
            for (Group group : pending)
                group.anchor = move(group.anchor, start, before, inserted.length());
            List<Entry> surviving = new ArrayList<>();
            int removedEnd = start + before, delta = inserted.length() - before;
            for (Entry entry : entries) {
                int end = entry.start + entry.length;
                int leftEnd = Math.min(end, start);
                if (leftEnd > entry.start)
                    surviving.add(new Entry(entry.start, leftEnd - entry.start, entry.started, entry.ended));
                int rightStart = Math.max(entry.start, removedEnd);
                if (end > rightStart)
                    surviving.add(new Entry(rightStart + delta, end - rightStart, entry.started, entry.ended));
            }
            entries.clear(); entries.addAll(surviving);
            text = text.substring(0, start) + inserted + text.substring(start + before);
            caret = start + inserted.length();
            if (!inserted.isEmpty()) entries.add(new Entry(start, inserted.length(), when, when));
        }
        public boolean recognize(String groupId, String words) {
            Group group = findGroup(groupId);
            if (group == null || words.trim().isEmpty()) return false;
            int at = Math.max(0, Math.min(group.anchor, text.length()));
            String value = words.trim().replace('\r', ' ').replace('\n', ' ').replaceAll(" +", " ");
            if (at > 0 && !Character.isWhitespace(text.charAt(at - 1))) value = " " + value;
            if (at < text.length() && !Character.isWhitespace(text.charAt(at))) value += " ";
            pending.remove(group);
            int oldCaret = caret;
            int insertLength = value.length();
            replace(at, 0, value, group.started);
            Entry added = entries.get(entries.size() - 1);
            added.ended = group.ended;
            caret = move(oldCaret, at, 0, insertLength);
            return true;
        }
        /** Apply an asynchronous result only if its complete captured input still exists. */
        public boolean applyRecognition(List<Group> captured, String words) {
            if (captured.isEmpty() || words.trim().isEmpty()) return false;
            for (Group snapshot : captured) {
                Group current = findGroup(snapshot.id);
                if (current == null || current.strokes.size() != snapshot.strokes.size()) return false;
                for (int i = 0; i < current.strokes.size(); i++)
                    if (!current.strokes.get(i).id.equals(snapshot.strokes.get(i).id)) return false;
            }
            Group first = findGroup(captured.get(0).id);
            for (int i = 1; i < captured.size(); i++) {
                Group group = findGroup(captured.get(i).id);
                if (group.anchor != first.anchor) return false;
            }
            for (int i = 1; i < captured.size(); i++) {
                Group group = findGroup(captured.get(i).id);
                first.ended = Math.max(first.ended, group.ended);
                first.strokes.addAll(group.strokes); pending.remove(group);
            }
            return recognize(first.id, words);
        }
    }
    public static int move(int position, int start, int before, int after) {
        if (position < start) return position;
        if (position >= start + before) return position + after - before;
        return start + after;
    }
    public static final class Book {
        public String id = Notebook.id(), title = "Untitled book", selectedSection = "";
        public long idleMillis = 3000, fadeMillis = 300;
        public boolean manual, trashed;
        public final List<Section> sections = new ArrayList<>();
        public boolean moveSection(String id, int direction) {
            int from = -1;
            for (int i = 0; i < sections.size(); i++)
                if (!sections.get(i).trashed && sections.get(i).id.equals(id)) from = i;
            if (from < 0 || direction == 0) return false;
            int to = from + (direction < 0 ? -1 : 1);
            while (to >= 0 && to < sections.size() && sections.get(to).trashed)
                to += direction < 0 ? -1 : 1;
            if (to < 0 || to >= sections.size()) return false;
            Collections.swap(sections, from, to);
            return true;
        }
        /** Place one active section before/after another, keeping trash slots and identity. */
        public boolean dropSection(String sourceId, String targetId, boolean after) {
            if (sourceId.equals(targetId)) return false;
            List<Section> active = new ArrayList<>(); Section source = null, target = null;
            for (Section item : sections) if (!item.trashed) {
                active.add(item); if (item.id.equals(sourceId)) source = item;
                if (item.id.equals(targetId)) target = item;
            }
            if (source == null || target == null) return false;
            List<Section> original = new ArrayList<>(active);
            active.remove(source); active.add(active.indexOf(target) + (after ? 1 : 0), source);
            if (active.equals(original)) return false;
            int index = 0;
            for (int i = 0; i < sections.size(); i++) if (!sections.get(i).trashed) sections.set(i, active.get(index++));
            return true;
        }
        public Book copy() {
            Book result = new Book(); result.id = id; result.title = title;
            result.selectedSection = selectedSection; result.idleMillis = idleMillis;
            result.fadeMillis = fadeMillis; result.manual = manual;result.trashed=trashed;
            for (Section section : sections) result.sections.add(section.copy());
            return result;
        }
        public Section selected() {
            for (Section section : sections)
                if (!section.trashed && section.id.equals(selectedSection)) return section;
            for (Section section : sections) if (!section.trashed) return section;
            Section section = new Section(); sections.add(section); selectedSection = section.id;
            return section;
        }
    }
    public String selectedBook = "";
    public final List<Book> books = new ArrayList<>();
    public Notebook copy() {
        Notebook result = new Notebook(); result.selectedBook = selectedBook;
        for (Book book : books) result.books.add(book.copy());
        return result;
    }
    public Book selected() {
        for (Book book : books) if (!book.trashed && book.id.equals(selectedBook)) return book;
        for(Book book:books)if(!book.trashed){selectedBook=book.id;return book;}
        Book book=new Book();book.selected();books.add(book);selectedBook=book.id;return book;
    }
}
