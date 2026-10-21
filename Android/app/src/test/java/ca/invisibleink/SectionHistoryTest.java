package ca.invisibleink;

import org.junit.Test;
import static org.junit.Assert.*;

public class SectionHistoryTest {
    @Test public void adjacentTypingCoalescesButParagraphAndPasteStaySeparate() {
        Notebook.Section s = new Notebook.Section(); SectionHistory h = new SectionHistory();
        Notebook.Section before = s.copy(); s.replace(0, 0, "a", 1); h.record(before,s,"Typing",100,true);
        before = s.copy(); s.replace(1,0,"b",2); h.record(before,s,"Typing",200,true);
        before = s.copy(); s.paragraph(2,0,3); h.record(before,s,"Paragraph",300,false);
        before = s.copy(); s.replace(3,0,"paste",4); h.record(before,s,"Typing",400,false);
        assertEquals("Typing",h.undo(s)); assertEquals("ab\n",s.text);
        h.undo(s); assertEquals("ab",s.text); h.undo(s); assertEquals("",s.text);
        h.redo(s); assertEquals("ab",s.text); h.redo(s); h.redo(s); assertEquals("ab\npaste",s.text);
    }
    @Test public void typingAfterPasteDoesNotJoinThePasteAction() {
        Notebook.Section s=new Notebook.Section(); SectionHistory h=new SectionHistory();
        Notebook.Section before=s.copy(); s.replace(0,0,"pasted",1); h.record(before,s,"Typing",100,false);
        before=s.copy(); s.replace(6,0,"x",2); h.record(before,s,"Typing",200,true);
        before=s.copy(); s.replace(7,0,"y",3); h.record(before,s,"Typing",300,true);
        h.undo(s); assertEquals("pasted",s.text); h.undo(s); assertEquals("",s.text);
    }
    @Test public void recognitionUndoRestoresRawPressureAnchorAndDatesWithoutRenaming() {
        Notebook.Section s = new Notebook.Section(); s.text="Start"; s.caret=5;
        Notebook.Group g = new Notebook.Group(); g.anchor=5; g.started=10; g.ended=20;
        g.strokes.add(new Notebook.Stroke(java.util.Collections.singletonList(new Notebook.Point(1,2,.8f,15))));
        s.pending.add(g); SectionHistory h = new SectionHistory(); Notebook.Section before=s.copy();
        assertTrue(s.recognize(g.id,"words")); h.record(before,s,"Recognition",100,false);
        s.title="Renamed"; s.trashed=true; long captured=h.generation();
        h.undo(s); assertTrue(h.generation()>captured); assertEquals("Start",s.text);
        assertEquals(5,s.pending.get(0).anchor); assertEquals(.8f,s.pending.get(0).strokes.get(0).points.get(0).pressure,0);
        assertEquals("Renamed",s.title); assertTrue(s.trashed);
        h.redo(s); assertEquals("Start words",s.text); assertTrue(s.pending.isEmpty()); assertFalse(s.entries.isEmpty());
    }
    @Test public void newEditInvalidatesRedoAndHistoryIsBounded() {
        Notebook.Section s=new Notebook.Section(); SectionHistory h=new SectionHistory();
        for(int i=0;i<65;i++) { Notebook.Section before=s.copy(); s.replace(s.text.length(),0,"x",i); h.record(before,s,"Typing",i,false); }
        int count=0; while(h.canUndo()){h.undo(s);count++;} assertEquals(60,count); assertEquals("xxxxx",s.text);
        Notebook.Section before=s.copy(); s.replace(0,1,"z",100); h.record(before,s,"Typing",100,false);
        assertFalse(h.canRedo()); h.undo(s); assertEquals("xxxxx",s.text);
    }
    @Test public void caretNavigationDoesNotBecomeAnEditOrMergeDistantTyping() {
        Notebook.Section s=new Notebook.Section(); SectionHistory h=new SectionHistory();
        Notebook.Section before=s.copy();s.replace(0,0,"abc",1);h.record(before,s,"Typing",100,true);
        before=s.copy();s.caret=0;h.record(before,s,"Typing",150,true);
        before=s.copy();s.replace(0,0,"z",2);h.record(before,s,"Typing",200,true);
        h.undo(s); assertEquals("abc",s.text); assertEquals(0,s.caret);
        h.undo(s);assertEquals("",s.text);
    }
}
