package ca.invisibleink;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import static org.junit.Assert.*;

public class NotebookTest {
    private Notebook.Group group(Notebook.Section section, int anchor) {
        Notebook.Group group = new Notebook.Group(); group.anchor = anchor;
        group.started = 100; group.ended = 250;
        group.strokes.add(new Notebook.Stroke(Arrays.asList(
                new Notebook.Point(10.5f, 20, 0.2f, 1000), new Notebook.Point(15, 22, 0.9f, 1010))));
        section.pending.add(group); return group;
    }
    @Test public void typingBeforeCapturedInkMovesItsDestination() {
        Notebook.Section s = new Notebook.Section(); s.text = "left right";
        Notebook.Group g = group(s, 5); List<Notebook.Group> captured = Collections.singletonList(g.copy());
        s.replace(0, 0, "new ", 1);
        assertTrue(s.applyRecognition(captured, "middle"));
        assertEquals("new left middle right", s.text); assertTrue(s.pending.isEmpty());
    }
    @Test public void deletionAcrossDestinationKeepsInkAtSurvivingBoundary() {
        Notebook.Section s = new Notebook.Section(); s.text = "abcdef";
        Notebook.Group g = group(s, 3); s.replace(1, 4, "", 1);
        assertEquals(1, g.anchor); assertTrue(s.recognize(g.id, "word"));
        assertEquals("a word f", s.text);
    }
    @Test public void newInkWrittenDuringRecognitionSurvivesAndMovesAfterResult() {
        Notebook.Section s = new Notebook.Section();
        Notebook.Group old = group(s, 0); Notebook.Group captured = old.copy();
        Notebook.Group later = group(s, 0);
        assertTrue(s.applyRecognition(Collections.singletonList(captured), "first"));
        assertEquals(1, s.pending.size()); assertSame(later, s.pending.get(0));
        assertEquals(5, later.anchor);
        assertTrue(s.recognize(later.id, "second")); assertEquals("first second", s.text);
    }
    @Test public void changedInputRejectsResultWithoutRemovingAnyGroup() {
        Notebook.Section s = new Notebook.Section(); Notebook.Group a = group(s, 0), b = group(s, 0);
        List<Notebook.Group> captured = Arrays.asList(a.copy(), b.copy());
        b.strokes.set(0, new Notebook.Stroke(b.strokes.get(0).points));
        assertFalse(s.applyRecognition(captured, "wrong"));
        assertEquals(2, s.pending.size()); assertEquals("", s.text);
    }
    @Test public void emptyRecognitionPreservesAllInput() {
        Notebook.Section s = new Notebook.Section(); Notebook.Group g = group(s, 0);
        assertFalse(s.applyRecognition(Collections.singletonList(g.copy()), "  "));
        assertEquals(1, s.pending.size()); assertEquals("", s.text);
    }
    @Test public void groupsAtSameCursorAreRecognizedAsOnePhrase() {
        Notebook.Section s = new Notebook.Section(); Notebook.Group a = group(s, 0), b = group(s, 0);
        b.ended = 500;
        assertTrue(s.applyRecognition(Arrays.asList(a.copy(), b.copy()), "hello hello"));
        assertEquals("hello hello", s.text); assertTrue(s.pending.isEmpty());
        assertEquals(100, s.entries.get(0).started); assertEquals(500, s.entries.get(0).ended);
    }
    @Test public void distinctDestinationsCannotBeCombined() {
        Notebook.Section s = new Notebook.Section(); s.text = "abcd";
        Notebook.Group a = group(s, 0), b = group(s, 4);
        assertFalse(s.applyRecognition(Arrays.asList(a.copy(), b.copy()), "words"));
        assertEquals("abcd", s.text); assertEquals(2, s.pending.size());
    }
    @Test public void recognitionInOldSectionDoesNotWriteIntoNewSelection() {
        Notebook n = new Notebook(); Notebook.Book b = n.selected(); Notebook.Section old = b.selected();
        Notebook.Group g = group(old, 0); Notebook.Section next = new Notebook.Section();
        b.sections.add(next); b.selectedSection = next.id;
        assertTrue(old.applyRecognition(Collections.singletonList(g.copy()), "old section"));
        assertEquals("", b.selected().text); assertEquals("old section", old.text);
    }
    @Test public void snapshotDoesNotChangeAsLibraryIsEdited() {
        Notebook n = new Notebook(); Notebook.Section s = n.selected().selected();
        group(s, 0); Notebook snapshot = n.copy();
        s.text = "changed"; s.pending.get(0).strokes.clear();
        assertEquals("", snapshot.selected().selected().text);
        assertEquals(1, snapshot.selected().selected().pending.get(0).strokes.size());
    }
    @Test public void unicodeTextPressureTimingAndTrashRoundTripTogether() throws Exception {
        Notebook n = new Notebook(); Notebook.Book b = n.selected(); Notebook.Section s = b.selected();
        s.text = "Café 🖋\n第二段"; s.caret = s.text.length(); s.trashed = true;
        Notebook.Group g = group(s, 3); s.entries.add(new Notebook.Entry(0, 4, 50, 100));
        b.idleMillis = 0; b.fadeMillis = 5000; b.manual = true;
        Notebook restored = NotebookStore.decode(NotebookStore.encode(n));
        Notebook.Section r = restored.books.get(0).sections.get(0);
        assertEquals(s.text, r.text); assertEquals(s.caret, r.caret); assertTrue(r.trashed);
        assertEquals(g.id, r.pending.get(0).id);
        assertEquals(0.9f, r.pending.get(0).strokes.get(0).points.get(1).pressure, 0.00001);
        assertEquals(1010, r.pending.get(0).strokes.get(0).points.get(1).time);
        assertEquals(50, r.entries.get(0).started);
        assertEquals(0, restored.books.get(0).idleMillis); assertTrue(restored.books.get(0).manual);
    }
    @Test public void recognizedSnapshotHasTextAndNoDuplicatePendingInk() throws Exception {
        Notebook n = new Notebook(); Notebook.Section s = n.selected().selected(); Notebook.Group g = group(s, 0);
        String before = NotebookStore.encode(n); s.recognize(g.id, "saved"); String after = NotebookStore.encode(n);
        assertEquals(1, NotebookStore.decode(before).selected().selected().pending.size());
        Notebook.Section restored = NotebookStore.decode(after).selected().selected();
        assertEquals("saved", restored.text); assertTrue(restored.pending.isEmpty());
    }
    @Test(expected = org.json.JSONException.class) public void unknownFormatIsRejected() throws Exception {
        NotebookStore.decode("{\"version\":2}");
    }
    @Test public void trashingLastSectionCreatesAnotherWithoutLosingInk() {
        Notebook n = new Notebook(); Notebook.Book b = n.selected(); Notebook.Section old = b.selected();
        group(old, 0); old.trashed = true;
        assertNotEquals(old.id, b.selected().id); assertEquals(1, old.pending.size());
        old.trashed = false; b.selectedSection = old.id; assertSame(old, b.selected());
    }
    @Test public void editingSplitsDateRangesWithoutGivingInsertedWordsAnOldDate() {
        Notebook.Section s = new Notebook.Section(); s.text = "old text";
        s.entries.add(new Notebook.Entry(0, 8, 10, 20));
        s.replace(4, 0, "new ", 30);
        assertEquals("old new text", s.text); assertEquals(3, s.entries.size());
        assertEquals(0, s.entries.get(0).start); assertEquals(4, s.entries.get(0).length);
        assertEquals(8, s.entries.get(1).start); assertEquals(4, s.entries.get(1).length);
        assertEquals(4, s.entries.get(2).start); assertEquals(30, s.entries.get(2).started);
        s.replace(0, s.text.length(), "", 40); assertTrue(s.entries.isEmpty());
    }
}
