package ca.invisibleink;

import org.junit.Test;
import static org.junit.Assert.*;

public class TabletFeaturesTest {
    @Test public void notebookTrashRoundTripsWithoutLosingPagesOrSelectingDeletedBook() throws Exception {
        Notebook library=new Notebook();Notebook.Book removed=library.selected();removed.selected().text="Keep my words";removed.trashed=true;
        Notebook.Book active=new Notebook.Book();active.title="Still writing";library.books.add(active);
        Notebook restored=NotebookStore.decode(NotebookStore.encode(library));
        assertTrue(restored.books.get(0).trashed);assertEquals("Keep my words",restored.books.get(0).selected().text);
        assertEquals(active.id,restored.selected().id);assertTrue(restored.copy().books.get(0).trashed);
    }
    @Test public void dragDropMovesAcrossSectionsWithoutChangingTrashSelectionOrInk() {
        Notebook.Book book=new Notebook.Book(); Notebook.Section a=book.selected();
        Notebook.Section trash=new Notebook.Section(); trash.trashed=true; book.sections.add(trash);
        Notebook.Section b=new Notebook.Section(), c=new Notebook.Section(); book.sections.add(b); book.sections.add(c);
        a.text="Original words"; Notebook.Group ink=new Notebook.Group(); a.pending.add(ink);
        assertTrue(book.dropSection(a.id,c.id,true));
        assertSame(b,book.sections.get(0)); assertSame(trash,book.sections.get(1)); assertSame(a,book.sections.get(3));
        assertEquals(a.id,book.selectedSection); assertEquals("Original words",a.text); assertSame(ink,a.pending.get(0));
        assertFalse(book.dropSection(a.id,c.id,true)); assertTrue(book.dropSection(a.id,b.id,false));
        assertSame(a,book.sections.get(0)); assertFalse(book.dropSection(trash.id,a.id,true));
        assertFalse(book.dropSection(a.id,a.id,true)); assertFalse(book.dropSection("missing",a.id,false));
    }
    @Test public void penAppearancePersistsWithRawInkAndOldStrokesGetDefaults() throws Exception {
        Notebook n=new Notebook();Notebook.Section section=n.selected().selected();Notebook.Group group=new Notebook.Group();
        group.strokes.add(new Notebook.Stroke(java.util.Collections.singletonList(new Notebook.Point(1,2,.8f,10)),1.65f,0xff446ab3));
        section.pending.add(group);
        Notebook copy=NotebookStore.decode(NotebookStore.encode(n));Notebook.Stroke stroke=copy.selected().selected().pending.get(0).strokes.get(0);
        assertEquals(1.65f,stroke.width,.001f);assertEquals(0xff446ab3,stroke.color);assertEquals(.8f,stroke.points.get(0).pressure,.001f);
        org.json.JSONObject json=new org.json.JSONObject(NotebookStore.encode(n));
        org.json.JSONObject old=json.getJSONArray("books").getJSONObject(0).getJSONArray("sections").getJSONObject(0)
                .getJSONArray("pending").getJSONObject(0).getJSONArray("strokes").getJSONObject(0);
        old.remove("width");old.remove("color");
        stroke=NotebookStore.decode(json.toString()).selected().selected().pending.get(0).strokes.get(0);
        assertEquals(1,stroke.width,0);assertEquals(0,stroke.color);
    }
    @Test public void movingSectionsPreservesSelectionTrashAndPendingInk() throws Exception {
        Notebook n = new Notebook(); Notebook.Book b = n.selected(); Notebook.Section first = b.selected();
        Notebook.Section trash = new Notebook.Section(); trash.trashed = true; b.sections.add(trash);
        Notebook.Section second = new Notebook.Section(); second.title = "Second"; second.text = "Keep my words"; b.sections.add(second);
        Notebook.Group pending = new Notebook.Group(); pending.anchor = 2;
        pending.strokes.add(new Notebook.Stroke(java.util.Collections.singletonList(new Notebook.Point(3, 4, .8f, 50))));
        second.pending.add(pending);
        assertFalse(b.moveSection(first.id, -1)); assertTrue(b.moveSection(second.id, -1));
        assertSame(second, b.sections.get(0)); assertSame(trash, b.sections.get(1));
        assertEquals(first.id, b.selectedSection); assertEquals("Keep my words", second.text);
        Notebook restored = NotebookStore.decode(NotebookStore.encode(n));
        assertEquals(second.id, restored.selected().sections.get(0).id);
        assertEquals("Second", restored.selected().sections.get(0).title);
        assertEquals(pending.id, restored.selected().sections.get(0).pending.get(0).id);
        assertEquals(.8f, restored.selected().sections.get(0).pending.get(0).strokes.get(0).points.get(0).pressure, .001f);
        assertTrue(b.moveSection(second.id, 1)); assertSame(first, b.sections.get(0));
    }
    @Test public void excerptTracksInsertionPointWithoutChangingTextOrSplittingEmoji() {
        String text = "Before 🖋 after";
        assertEquals("Before 🖋", TextExcerpt.around(text, 9));
        String split = TextExcerpt.around(text, 8);
        assertEquals("Before ",split);
        String longText = new String(new char[300]).replace('\0', 'a');
        assertTrue(TextExcerpt.around(longText, 150).startsWith("…"));
        assertFalse(TextExcerpt.around(longText,150).contains("▏"));
        assertEquals("",TextExcerpt.around(text,0));
        assertEquals("Before 🖋 after", text);
        assertTrue(TextExcerpt.around("", 100).isEmpty());
    }
    @Test public void paragraphKeepsEarlierInkBeforeBreakAndLaterInkAfterIt() throws Exception {
        Notebook.Section section = new Notebook.Section(); section.text = "Start"; section.caret = 5;
        Notebook.Group earlier = new Notebook.Group(); earlier.anchor = 5;
        earlier.strokes.add(new Notebook.Stroke(java.util.Collections.singletonList(new Notebook.Point(1, 2, .5f, 10))));
        section.pending.add(earlier);
        java.util.List<Notebook.Group> inFlight = java.util.Collections.singletonList(earlier.copy());
        section.paragraph(5, 0, 100);
        assertEquals("Start\n", section.text); assertEquals(5, earlier.anchor); assertEquals(6, section.caret);
        Notebook.Group later = new Notebook.Group(); later.anchor = section.caret;
        later.strokes.add(new Notebook.Stroke(earlier.strokes.get(0).points)); section.pending.add(later);
        assertTrue(section.applyRecognition(inFlight, "first"));
        assertTrue(section.recognize(later.id, "second"));
        assertEquals("Start first\nsecond", section.text);
        assertEquals(2, TextExcerpt.paragraphNumber(section.text, section.caret));
        assertTrue(TextExcerpt.around(section.text, section.caret).contains("¶\n"));
    }
    @Test public void paragraphReplacesSelectionAndRepeatedBreaksStayDeliberate() {
        Notebook.Section section = new Notebook.Section(); section.text = "one middle two";
        section.paragraph(3, 8, 1); assertEquals("one\ntwo", section.text);
        section.paragraph(4, 0, 2); assertEquals("one\n\ntwo", section.text);
        assertEquals(3, TextExcerpt.paragraphNumber(section.text, section.caret));
    }
    @Test public void handwritingLineWrapDoesNotCreateAnUnrequestedParagraph() {
        Notebook.Section section = new Notebook.Section(); Notebook.Group group = new Notebook.Group();
        section.pending.add(group);
        assertTrue(section.recognize(group.id, "first line\r\nsecond line"));
        assertEquals("first line second line", section.text);
        assertEquals(1, TextExcerpt.paragraphNumber(section.text, section.caret));
    }
}
