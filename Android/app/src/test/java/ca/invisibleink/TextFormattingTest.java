package ca.invisibleink;

import org.junit.Test;
import static org.junit.Assert.*;

public class TextFormattingTest {
    @Test public void overlappingStylesToggleWithoutRemovingOtherAttributes() {
        Notebook.Section s=new Notebook.Section();s.text="abcdef";
        TextFormatting.toggle(s,0,4,1);TextFormatting.toggle(s,2,6,2);TextFormatting.toggle(s,3,5,4);
        assertEquals(1,TextFormatting.at(s.styles,0));assertEquals(3,TextFormatting.at(s.styles,2));
        assertEquals(7,TextFormatting.at(s.styles,3));assertEquals(6,TextFormatting.at(s.styles,4));
        TextFormatting.toggle(s,0,4,1);assertEquals(0,TextFormatting.at(s.styles,0));assertEquals(6,TextFormatting.at(s.styles,3));
        TextFormatting.toggle(s,0,6,1);assertTrue(TextFormatting.all(s.styles,0,6,1));
    }
    @Test public void typingDeletionRecognitionAndUndoKeepStyleOffsets() {
        Notebook.Section s=new Notebook.Section();s.text="one two";TextFormatting.toggle(s,4,7,1);
        s.replace(0,0,"Hi ",1);assertEquals(1,TextFormatting.at(s.styles,7));assertEquals(0,TextFormatting.at(s.styles,4));
        s.replace(8,1,"XY",2);assertEquals("Hi one tXYo",s.text);assertTrue(TextFormatting.all(s.styles,7,11,1));
        Notebook.Group g=new Notebook.Group();g.anchor=0;s.pending.add(g);
        Notebook.Section before=s.copy();assertTrue(s.recognize(g.id,"Start"));
        assertTrue(TextFormatting.all(s.styles,13,17,1));
        SectionHistory h=new SectionHistory();h.record(before,s,"Recognition",100,false);h.undo(s);
        assertEquals("Hi one tXYo",s.text);assertTrue(TextFormatting.equal(before.styles,s.styles));assertEquals(1,s.pending.size());
    }
    @Test public void insertionAtFormattedWordEndContinuesItsStyle() {
        Notebook.Section s=new Notebook.Section();s.text="bold plain";TextFormatting.toggle(s,0,4,1);
        s.replace(4,0,"er",1);assertEquals("bolder plain",s.text);assertTrue(TextFormatting.all(s.styles,0,6,1));
        assertEquals(0,TextFormatting.at(s.styles,6));
    }
    @Test public void stylesSurviveStoreAndFormattingOnlyUndo() throws Exception {
        Notebook n=new Notebook();Notebook.Section s=n.selected().selected();s.text="café 🖋 words";
        Notebook.Section before=s.copy();TextFormatting.toggle(s,0,s.text.length(),4);
        SectionHistory history=new SectionHistory();history.record(before,s,"Formatting",1,false);
        Notebook restored=NotebookStore.decode(NotebookStore.encode(n));assertTrue(TextFormatting.equal(s.styles,restored.selected().selected().styles));
        history.undo(s);assertTrue(s.styles.isEmpty());history.redo(s);assertEquals(4,s.styles.get(0).bits);
        org.json.JSONObject old=new org.json.JSONObject(NotebookStore.encode(n));
        old.getJSONArray("books").getJSONObject(0).getJSONArray("sections").getJSONObject(0).remove("styles");
        assertTrue(NotebookStore.decode(old.toString()).selected().selected().styles.isEmpty());
    }
    @Test public void invalidStyleRangesAreRejected() throws Exception {
        Notebook n=new Notebook();n.selected().selected().text="abc";
        org.json.JSONObject json=new org.json.JSONObject(NotebookStore.encode(n));
        json.getJSONArray("books").getJSONObject(0).getJSONArray("sections").getJSONObject(0)
                .put("styles",new org.json.JSONArray("[[0,4,1]]"));
        try {NotebookStore.decode(json.toString());fail("Invalid styles accepted");}catch(org.json.JSONException expected) { }
    }
    @Test public void listsAndIndentationAreReversibleAndMovePendingAnchors() {
        Notebook.Section s=new Notebook.Section();s.text="one\ntwo\nthree";Notebook.Group g=new Notebook.Group();g.anchor=4;s.pending.add(g);
        Notebook.Section before=s.copy();int[] range=ParagraphEditing.apply(s,0,8,"bullet",1);
        assertEquals("• one\n• two\nthree",s.text);assertEquals(8,g.anchor);
        ParagraphEditing.apply(s,range[0],range[1],"bullet",2);assertEquals(before.text,s.text);assertEquals(4,g.anchor);
        range=ParagraphEditing.apply(s,0,s.text.length(),"number",3);assertEquals("1. one\n2. two\n3. three",s.text);
        range=ParagraphEditing.apply(s,range[0],range[1],"indent",4);
        ParagraphEditing.apply(s,range[0],range[1],"outdent",5);assertEquals("1. one\n2. two\n3. three",s.text);
    }
}
