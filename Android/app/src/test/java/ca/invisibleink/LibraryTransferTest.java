package ca.invisibleink;

import org.junit.Test;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import static org.junit.Assert.*;

public class LibraryTransferTest {
    @Test public void importingSameBackupTwiceAddsIndependentBooksWithoutReplacingWriting() throws Exception {
        Notebook original = new Notebook(); Notebook.Book source = original.selected();
        Notebook.Section section = source.selected(); section.text = "Café 🖋";
        Notebook.Group group = new Notebook.Group(); group.anchor = 4;
        group.strokes.add(new Notebook.Stroke(Collections.singletonList(new Notebook.Point(5, 10, .8f, 1234))));
        section.pending.add(group); section.trashed = true;
        Notebook destination = new Notebook(); Notebook.Book existing = destination.selected();
        existing.selected().text = "Keep this writing"; String selection = destination.selectedBook;
        LibraryTransfer.merge(destination, NotebookStore.decode(NotebookStore.encode(original)));
        LibraryTransfer.merge(destination, original);
        assertEquals(3, destination.books.size()); assertEquals(selection, destination.selectedBook);
        assertEquals("Keep this writing", destination.selected().selected().text);
        Notebook.Book first = destination.books.get(1), second = destination.books.get(2);
        assertNotEquals(source.id, first.id); assertNotEquals(first.id, second.id);
        assertNotEquals(first.sections.get(0).id, second.sections.get(0).id);
        assertEquals(first.sections.get(0).id, first.selectedSection);
        assertEquals(section.text, first.sections.get(0).text); assertTrue(first.sections.get(0).trashed);
        assertEquals(.8f, first.sections.get(0).pending.get(0).strokes.get(0).points.get(0).pressure, .001f);
        first.sections.get(0).pending.clear(); assertEquals(1, section.pending.size());
    }
    @Test public void textImportPreservesUnicodeParagraphsAndCreatesDateMetadata() throws Exception {
        String text = "First paragraph.\r\n\r\nDeuxième 🖋";
        String decoded = LibraryTransfer.readUtf8(new ByteArrayInputStream(("\uFEFF" + text).getBytes(StandardCharsets.UTF_8)));
        Notebook imported = LibraryTransfer.textBook("writing.txt", decoded, 5000);
        Notebook.Section section = imported.selected().selected();
        assertEquals(text, section.text); assertEquals(text.length(), section.caret);
        assertEquals(5000, section.entries.get(0).started);
        assertEquals(text, NotebookStore.decode(NotebookStore.encode(imported)).selected().selected().text);
    }
    @Test(expected = java.nio.charset.CharacterCodingException.class) public void invalidUtf8IsRejectedWithoutReplacementCharacters() throws Exception {
        LibraryTransfer.readUtf8(new ByteArrayInputStream(new byte[]{(byte)0xC3, 0x28}));
    }
    @Test(expected = org.json.JSONException.class) public void duplicateBookIdsAreRejected() throws Exception {
        Notebook source = new Notebook(); source.selected(); source.books.add(source.selected().copy());
        NotebookStore.decode(NotebookStore.encode(source));
    }
    @Test(expected = org.json.JSONException.class) public void emptyInkGroupsAreRejectedBeforeImport() throws Exception {
        Notebook source = new Notebook(); source.selected().selected().pending.add(new Notebook.Group());
        NotebookStore.decode(NotebookStore.encode(source));
    }
}
