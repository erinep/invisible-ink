package ca.invisibleink;

import android.view.View;
import android.view.ViewGroup;
import android.view.MotionEvent;
import android.view.InputDevice;
import android.os.SystemClock;
import android.graphics.Bitmap;
import android.widget.Button;
import android.widget.EditText;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.Arrays;
import java.util.function.BooleanSupplier;
import static org.junit.Assert.*;

/** Runs on an Android device/emulator, including the actual ML Kit native library. */
@RunWith(AndroidJUnit4.class)
public class DeviceSmokeTest {
    @org.junit.Before public void isolatedTestLibrary() throws Exception {
        // Instrumentation is for dedicated test devices only. Avoid exponential
        // fixture growth when the additive-import test is run repeatedly.
        await(() -> !app().unsaved(),30000);
        main(() -> { app().getSharedPreferences("control-position",0).edit().clear().commit();app().library=new Notebook(); app().library.selected(); app().save(); });
        await(() -> !app().unsaved(),10000);
    }
    @Test public void burstSavingCommitsNewestRevisionAndPendingInk() throws Exception {
        final String expected="Final burst revision 99";
        main(() -> {
            Notebook.Section section=app().library.selected().selected();
            Notebook.Group group=new Notebook.Group(); group.strokes.add(stroke(10,10,20,20)); section.pending.add(group);
            for(int i=0;i<100;i++) { section.text="Final burst revision "+i; section.caret=section.text.length(); app().save(); }
            assertTrue(app().unsaved());
        });
        await(() -> !app().unsaved(),10000); assertNull(app().saveError);
        Notebook.Section restored=new NotebookStore(app().getFilesDir()).read().selected().selected();
        assertEquals(expected,restored.text); assertEquals(1,restored.pending.size());
    }
    private InkApplication app() {
        return (InkApplication)InstrumentationRegistry.getInstrumentation().getTargetContext().getApplicationContext();
    }
    private void main(Runnable runnable) { InstrumentationRegistry.getInstrumentation().runOnMainSync(runnable); }
    private void await(BooleanSupplier condition, long timeout) throws Exception {
        long end = System.currentTimeMillis() + timeout;
        while (System.currentTimeMillis() < end) {
            boolean[] value = {false}; main(() -> value[0] = condition.getAsBoolean());
            if (value[0]) return; Thread.sleep(100);
        }
        fail("Timed out awaiting Android operation: " + app().recognitionStatus);
    }
    private android.widget.Switch toggle(View root) {
        if(root instanceof android.widget.Switch)return (android.widget.Switch)root;
        if(root instanceof ViewGroup)for(int i=0;i<((ViewGroup)root).getChildCount();i++) {
            android.widget.Switch found=toggle(((ViewGroup)root).getChildAt(i));if(found!=null)return found;
        }
        return null;
    }
    private void mode(View root,String value) {
        android.widget.Switch control=toggle(root); assertNotNull(control);
        if(control.isChecked()!=value.equals("Read"))control.performClick();
    }
    private Button button(View view, String text) {
        if (view instanceof Button && (((Button)view).getText().toString().equals(text) || text.equals(view.getContentDescription()))) return (Button)view;
        if (view instanceof ViewGroup) for (int i = 0; i < ((ViewGroup)view).getChildCount(); i++) {
            Button found = button(((ViewGroup)view).getChildAt(i), text); if (found != null) return found;
        }
        return null;
    }
    private EditText editor(View view) {
        if (view instanceof EditText) return (EditText)view;
        if (view instanceof ViewGroup) for (int i = 0; i < ((ViewGroup)view).getChildCount(); i++) {
            EditText found = editor(((ViewGroup)view).getChildAt(i)); if (found != null) return found;
        }
        return null;
    }
    private InkView ink(View view) {
        if (view instanceof InkView) return (InkView)view;
        if (view instanceof ViewGroup) for (int i = 0; i < ((ViewGroup)view).getChildCount(); i++) {
            InkView found = ink(((ViewGroup)view).getChildAt(i)); if (found != null) return found;
        }
        return null;
    }
    private android.widget.TextView textContaining(View view, String value) {
        if (view instanceof android.widget.TextView && ((android.widget.TextView)view).getText().toString().contains(value))
            return (android.widget.TextView)view;
        if (view instanceof ViewGroup) for (int i = 0; i < ((ViewGroup)view).getChildCount(); i++) {
            android.widget.TextView found = textContaining(((ViewGroup)view).getChildAt(i), value);
            if (found != null) return found;
        }
        return null;
    }
    private android.view.accessibility.AccessibilityNodeInfo node(android.view.accessibility.AccessibilityNodeInfo root, String label) {
        if (root == null) return null;
        if (label.equalsIgnoreCase(root.getText() == null ? "" : root.getText().toString())
                || label.contentEquals(root.getContentDescription() == null ? "" : root.getContentDescription())) return root;
        for (int i=0;i<root.getChildCount();i++) {
            android.view.accessibility.AccessibilityNodeInfo found=node(root.getChild(i),label);
            if(found!=null)return found;
        }
        return null;
    }
    private android.view.accessibility.AccessibilityNodeInfo node(String label) {
        long end=SystemClock.uptimeMillis()+5000;
        android.view.accessibility.AccessibilityNodeInfo found;
        do {
            found=node(InstrumentationRegistry.getInstrumentation().getUiAutomation().getRootInActiveWindow(),label);
            if(found!=null)return found;
            SystemClock.sleep(100);
        } while(SystemClock.uptimeMillis()<end);
        return null;
    }
    private void fingerChord(InkView paper,int count) {
        long time=SystemClock.uptimeMillis()+600;
        for(int n=1;n<=count;n++)fingerEvent(paper,n==1?0:5|((n-1)<<8),n,time+n*20);
        for(int n=count;n>1;n--)fingerEvent(paper,6|((n-1)<<8),n,time+100+(count-n)*20);
        fingerEvent(paper,1,1,time+180);
    }
    private void fingerEvent(InkView paper,int action,int count,long time){
        MotionEvent.PointerProperties[] props=new MotionEvent.PointerProperties[count];MotionEvent.PointerCoords[] coords=new MotionEvent.PointerCoords[count];
        for(int i=0;i<count;i++){props[i]=new MotionEvent.PointerProperties();props[i].id=i;props[i].toolType=MotionEvent.TOOL_TYPE_FINGER;coords[i]=new MotionEvent.PointerCoords();coords[i].x=60+i*50;coords[i].y=100;coords[i].pressure=.5f;}
        MotionEvent event=MotionEvent.obtain(time-200,time,action,count,props,coords,0,0,1,1,0,0,InputDevice.SOURCE_TOUCHSCREEN,0);
        try{paper.onTouchEvent(event);}finally{event.recycle();}
    }
    private void click(String label) {
        android.view.accessibility.AccessibilityNodeInfo target=node(label); assertNotNull(label,target);
        assertTrue("Click failed: "+label,target.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK));
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
    }
    private void enter(String label,String value) {
        android.os.Bundle args=new android.os.Bundle();
        args.putCharSequence(android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,value);
        assertTrue(node(label).performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SET_TEXT,args));
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
    }
    @Test public void namedBookCreationAndSingleSectionNavigatorUseNativeDialogs() throws Exception {
        int[] before={0}; main(() -> before[0]=app().library.books.size());
        String name="Named journal " + Notebook.id();
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)) {
            click("+ New book"); click("Cancel"); main(() -> assertEquals(before[0],app().library.books.size()));
            click("+ New book"); click("Create book");
            main(() -> assertEquals(before[0],app().library.books.size()));
            enter("Book name",name); enter("First page name (optional)","Opening thoughts"); click("Create book");
            await(() -> app().library.selected().title.equals(name),5000);
            scenario.onActivity(activity -> {
                View root=activity.getWindow().getDecorView(); assertNull(button(root,"Rename page"));
                assertNull(button(root,"Reorder sections")); assertNull(button(root,"Backup and import"));
                assertEquals("Opening thoughts",app().library.selected().selected().title);
            });
            click("Settings and options"); click("Manage pages"); assertNotNull(node("1. Opening thoughts"));
            Bitmap preview=InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
            try(java.io.FileOutputStream stream=new java.io.FileOutputStream(new java.io.File(app().getExternalFilesDir("previews"),"sections-navigator.png"))) {
                assertTrue(preview.compress(Bitmap.CompressFormat.PNG,100,stream));
            }
            preview.recycle(); click("Done");
        }
        await(() -> !app().unsaved(),10000);
        Notebook disk=new NotebookStore(app().getFilesDir()).read(); assertEquals(name,disk.selected().title);
        assertEquals("Opening thoughts",disk.selected().selected().title);
    }
    @Test public void sectionCreationTrashRestoreAndSettingsKeepWriting() throws Exception {
        String name="Section workflow " + Notebook.id(); Notebook.Book[] book={null};
        main(() -> {
            book[0]=new Notebook.Book(); book[0].title=name; book[0].manual=true;
            book[0].selected().title="Opening"; book[0].selected().text="Preserve the opening words.";
            app().library.books.add(book[0]); app().library.selectedBook=book[0].id; app().save();
        });
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> button(activity.getWindow().getDecorView(),name).performClick());
            click("New page"); click("Save");
            main(() -> assertEquals(1,book[0].sections.size()));
            enter("Name","Second passage"); click("Save");
            main(() -> { assertEquals(2,book[0].sections.size()); assertEquals("Second passage",book[0].selected().title); });
            scenario.onActivity(activity -> {
                View root=activity.getWindow().getDecorView(); mode(root,"Read");
                editor(root).setText("Keep this second passage too.");
            });
            click("Settings and options"); click("Manage pages"); click("Options for Second passage"); click("Move to trash"); click("Move to trash");
            main(() -> { assertTrue(book[0].sections.get(1).trashed); assertEquals("Opening",book[0].selected().title); });
            click("Settings and options"); click("Manage pages"); click("Restore"); click("Second passage");
            main(() -> { assertFalse(book[0].sections.get(1).trashed);
                assertEquals("Keep this second passage too.",book[0].sections.get(1).text);
                assertEquals("Preserve the opening words.",book[0].sections.get(0).text); });
            click("Settings and options"); click("Writing settings"); assertNotNull(node("Retry saving")); click("Done");
            click("Back to notebooks"); assertNotNull(node("+ New book")); click(name);
            assertNotNull(node("Page: Opening"));
        }
        await(() -> !app().unsaved(),10000); assertNull(app().saveError);
    }
    @Test public void nativePageDragReordersAndPersistsWithoutChangingWriting() throws Exception {
        String name="Drag check " + Notebook.id(); Notebook.Book[] book={null}; Notebook.Section[] first={null};
        main(() -> {
            book[0]=new Notebook.Book(); book[0].title=name; first[0]=book[0].selected();
            first[0].title="First"; first[0].text="Keep my writing";
            Notebook.Group group=new Notebook.Group(); group.strokes.add(stroke(1,2,3,4)); first[0].pending.add(group);
            for(String title:new String[]{"Second","Third"}) { Notebook.Section section=new Notebook.Section(); section.title=title; book[0].sections.add(section); }
            app().library.books.add(book[0]); app().library.selectedBook=book[0].id; app().save();
        });
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> button(activity.getWindow().getDecorView(),name).performClick());
            InstrumentationRegistry.getInstrumentation().waitForIdleSync(); SystemClock.sleep(600);
            android.graphics.Rect from=new android.graphics.Rect(), to=new android.graphics.Rect();
            node("Page: First").getBoundsInScreen(from);
            node("Page: Third").getBoundsInScreen(to);
            android.app.UiAutomation automation=InstrumentationRegistry.getInstrumentation().getUiAutomation();
            float gripX=from.centerX();
            long down=SystemClock.uptimeMillis();
            MotionEvent event=MotionEvent.obtain(down,down,MotionEvent.ACTION_DOWN,gripX,from.centerY(),0);
            event.setSource(InputDevice.SOURCE_TOUCHSCREEN); assertTrue(automation.injectInputEvent(event,true)); event.recycle();
            SystemClock.sleep(30);
            for(int step=1;step<=16;step++) {
                float y=from.centerY()+(to.bottom-6-from.centerY())*step/16f;
                event=MotionEvent.obtain(down,SystemClock.uptimeMillis(),MotionEvent.ACTION_MOVE,gripX,y,0);
                event.setSource(InputDevice.SOURCE_TOUCHSCREEN); assertTrue(automation.injectInputEvent(event,true)); event.recycle(); SystemClock.sleep(30);
            }
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            scenario.onActivity(activity -> {
                assertNotNull("Insertion marker missing",button(activity.getWindow().getDecorView(),"Third").getForeground());
                int markers=0;
                for(String title:new String[]{"First","Second","Third"})
                    if(button(activity.getWindow().getDecorView(),title).getForeground()!=null)markers++;
                assertEquals("Multiple insertion highlights",1,markers);
                assertSame("Hover must not reorder",first[0],book[0].sections.get(0));
            });
            Bitmap hover=automation.takeScreenshot();
            try(java.io.FileOutputStream stream=new java.io.FileOutputStream(new java.io.File(app().getExternalFilesDir("previews"),"tab-insertion-marker.png"))) {
                assertTrue(hover.compress(Bitmap.CompressFormat.PNG,100,stream));
            }
            hover.recycle();
            event=MotionEvent.obtain(down,SystemClock.uptimeMillis(),MotionEvent.ACTION_UP,gripX,to.bottom-6,0);
            event.setSource(InputDevice.SOURCE_TOUCHSCREEN); assertTrue(automation.injectInputEvent(event,true)); event.recycle();
            await(() -> book[0].sections.get(2)==first[0],5000);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync(); SystemClock.sleep(300);
            scenario.onActivity(activity -> {
                View root=activity.getWindow().getDecorView();
                assertTrue("Pages did not visually reorder",button(root,"First").getTop()>button(root,"Third").getTop());
                assertNull("Marker stayed after drop",button(root,"Third").getForeground());
            });
            assertNotNull(node("Page: First"));
            main(() -> { assertEquals(first[0].id,book[0].selectedSection); assertEquals("Keep my writing",first[0].text); assertEquals(1,first[0].pending.size()); });
            Bitmap preview=automation.takeScreenshot();
            try(java.io.FileOutputStream stream=new java.io.FileOutputStream(new java.io.File(app().getExternalFilesDir("previews"),"pages-sidebar.png"))) {
                assertTrue(preview.compress(Bitmap.CompressFormat.PNG,100,stream));
            }
            preview.recycle(); click("Page: Second");
            main(() -> assertEquals("Second",book[0].selected().title));
            click("Page: First");
            main(() -> { assertEquals(first[0].id,book[0].selectedSection); assertEquals(1,first[0].pending.size()); });
        }
        await(() -> !app().unsaved(),10000);
        assertEquals(first[0].id,new NotebookStore(app().getFilesDir()).read().selected().sections.get(2).id);
    }
    private ControlDock dock(View view){
        if(view instanceof ControlDock)return (ControlDock)view;
        if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++){ControlDock found=dock(((ViewGroup)view).getChildAt(i));if(found!=null)return found;}
        return null;
    }
    private void dragControl(String label,float dx,float dy){
        android.graphics.Rect bounds=new android.graphics.Rect();assertNotNull(node(label));node(label).getBoundsInScreen(bounds);
        android.app.UiAutomation automation=InstrumentationRegistry.getInstrumentation().getUiAutomation();long down=SystemClock.uptimeMillis();
        float x=bounds.centerX(),y=bounds.centerY();
        MotionEvent event=MotionEvent.obtain(down,down,0,x,y,0);event.setSource(InputDevice.SOURCE_TOUCHSCREEN);assertTrue(automation.injectInputEvent(event,true));event.recycle();
        try{for(int i=1;i<=12;i++){event=MotionEvent.obtain(down,SystemClock.uptimeMillis(),2,x+dx*i/12,y+dy*i/12,0);event.setSource(InputDevice.SOURCE_TOUCHSCREEN);assertTrue(automation.injectInputEvent(event,true));event.recycle();SystemClock.sleep(20);}}
        finally{event=MotionEvent.obtain(down,SystemClock.uptimeMillis(),1,x+dx,y+dy,0);event.setSource(InputDevice.SOURCE_TOUCHSCREEN);automation.injectInputEvent(event,true);event.recycle();}
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();SystemClock.sleep(250);
    }
    @Test public void controlsFloatFullyHideRestoreAndDockWithoutLosingInk() throws Exception {
        String name="Move controls"+Notebook.id();Notebook.Section[] section={null};
        main(() -> {Notebook.Book book=new Notebook.Book();book.title=name;book.manual=true;section[0]=book.selected();section[0].text="Keep this writing";section[0].caret=section[0].text.length();
            Notebook.Group group=new Notebook.Group();group.strokes.add(stroke(30,120,90,120));section[0].pending.add(group);app().library.books.add(book);app().library.selectedBook=book.id;app().save();});
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){
            click(name);InstrumentationRegistry.getInstrumentation().waitForIdleSync();SystemClock.sleep(500);
            android.graphics.Rect before=new android.graphics.Rect(),after=new android.graphics.Rect();node("Move controls").getBoundsInScreen(before);
            dragControl("Move controls",90,-260);node("Move controls").getBoundsInScreen(after);
            assertTrue("Palette stopped following the drag",after.top<before.top-150);
            scenario.onActivity(activity -> {View root=activity.getWindow().getDecorView();assertFalse(dock(root).isDocked());assertTrue(button(root,"Undo").isShown());});
            Bitmap floating=InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
            try(java.io.FileOutputStream stream=new java.io.FileOutputStream(new java.io.File(app().getExternalFilesDir("previews"),"floating-controls.png"))){assertTrue(floating.compress(Bitmap.CompressFormat.PNG,100,stream));}floating.recycle();
            scenario.onActivity(activity -> activity.setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT));
            await(() -> app().getResources().getConfiguration().orientation==android.content.res.Configuration.ORIENTATION_PORTRAIT,10000);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();SystemClock.sleep(400);
            scenario.onActivity(activity -> {
                View root=activity.getWindow().getDecorView();View palette=(View)button(root,"Move controls").getParent().getParent();android.graphics.Rect bounds=new android.graphics.Rect();
                assertTrue(palette.getGlobalVisibleRect(bounds));assertEquals(palette.getWidth(),bounds.width());assertEquals(palette.getHeight(),bounds.height());
                for(String action:new String[]{"Move controls","Settle ink","Undo","Redo","+ Paragraph","Timing","Pen options","Collapse controls"}){
                    Button control=button(root,action);assertTrue(action,control.getGlobalVisibleRect(bounds));assertEquals(action,control.getWidth(),bounds.width());
                }
            });
            scenario.recreate();scenario.onActivity(activity -> assertFalse(dock(activity.getWindow().getDecorView()).isDocked()));
            click("Collapse controls");scenario.onActivity(activity -> {View root=activity.getWindow().getDecorView();assertFalse(toggle(root).isShown());assertFalse(button(root,"Settle ink").isShown());assertFalse(button(root,"Undo").isShown());});
            dragControl("Expand controls",-60,-60);click("Expand controls");
            int[] distance={0};scenario.onActivity(activity -> {
                View root=activity.getWindow().getDecorView();View palette=(View)button(root,"Move controls").getParent().getParent();android.graphics.Rect surface=new android.graphics.Rect(),bar=new android.graphics.Rect();
                dock(root).getGlobalVisibleRect(surface);assertTrue(palette.getGlobalVisibleRect(bar));assertEquals(palette.getWidth(),bar.width());assertEquals(palette.getHeight(),bar.height());distance[0]=surface.bottom-bar.bottom+10;
            });
            dragControl("Move controls",0,distance[0]);scenario.onActivity(activity -> {View root=activity.getWindow().getDecorView();assertTrue(dock(root).isDocked());assertTrue(button(root,"Undo").isShown());assertEquals("Keep this writing",section[0].text);assertEquals(1,section[0].pending.size());});
            scenario.recreate();scenario.onActivity(activity -> assertTrue(dock(activity.getWindow().getDecorView()).isDocked()));
        }
    }
    @Test public void notebookCoversRenameTrashRestoreAndPreviewPreference() throws Exception {
        String name="Field notes";Notebook.Book[] chosen={null};
        main(() -> {
            app().library.books.clear();
            for(String title:new String[]{name,"Small observations","The next chapter"}){
                Notebook.Book book=new Notebook.Book();book.title=title;book.selected().text="A place for the next idea.";book.selected().caret=book.selected().text.length();
                app().library.books.add(book);if(chosen[0]==null)chosen[0]=book;
            }
            app().library.selectedBook=chosen[0].id;app().save();
        });
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();SystemClock.sleep(300);
            Bitmap shelf=InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
            try(java.io.FileOutputStream stream=new java.io.FileOutputStream(new java.io.File(app().getExternalFilesDir("previews"),"notebook-shelf.png"))){assertTrue(shelf.compress(Bitmap.CompressFormat.PNG,100,stream));}shelf.recycle();
            click(name);click("Timing");click("Show Freehand preview");scenario.recreate();
            scenario.onActivity(activity -> assertEquals(View.GONE,textContaining(activity.getWindow().getDecorView(),"A place for the next idea.").getVisibility()));
            click("Timing");click("Show Freehand preview");click("Close writing controls");click("Back to notebooks");
            assertTrue(node(name).performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_LONG_CLICK));
            click("Rename notebook");enter("Name","Field notes, revised");click("Save");
            assertTrue(node("Field notes, revised").performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_LONG_CLICK));
            click("Delete notebook");click("Move to trash");main(() -> {assertTrue(chosen[0].trashed);assertEquals("A place for the next idea.",chosen[0].selected().text);});
            click("Notebook trash");click("Field notes, revised");assertNotNull(node("Field notes, revised"));main(() -> assertFalse(chosen[0].trashed));
        }
        await(() -> !app().unsaved(),10000);assertFalse(new NotebookStore(app().getFilesDir()).read().books.get(0).trashed);
    }
    @Test public void pageLongPressActionsAndAlwaysVisibleBackPreserveWriting() throws Exception {
        String name="Page actions "+Notebook.id();Notebook.Section[] first={null};
        main(() -> {
            Notebook.Book book=new Notebook.Book();book.title=name;book.manual=true;first[0]=book.selected();first[0].title="First";first[0].text="Retain deleted writing";
            Notebook.Group group=new Notebook.Group();group.strokes.add(stroke(1,2,3,4));first[0].pending.add(group);
            Notebook.Section second=new Notebook.Section();second.title="Second";book.sections.add(second);
            app().library.books.add(book);app().library.selectedBook=book.id;app().save();
        });
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)) {
            click(name);click("Show or hide pages");assertNotNull(node("Back to notebooks"));click("Back to notebooks");
            click(name);click("Show or hide pages");
            assertTrue(node("Page: First").performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_LONG_CLICK));
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();SystemClock.sleep(200);
            Bitmap actions=InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
            try(java.io.FileOutputStream stream=new java.io.FileOutputStream(new java.io.File(app().getExternalFilesDir("previews"),"page-actions.png"))) {
                assertTrue(actions.compress(Bitmap.CompressFormat.PNG,100,stream));
            }
            actions.recycle();click("Rename page");enter("Name","Renamed");click("Save");
            assertNotNull(node("Page: Renamed"));
            assertTrue(node("Page: Renamed").performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_LONG_CLICK));
            assertNotNull(node("Rename page"));click("Delete page");
            main(() -> {assertTrue(first[0].trashed);assertEquals("Retain deleted writing",first[0].text);assertEquals(1,first[0].pending.size());assertEquals("Second",app().library.selected().selected().title);});
        }
        await(() -> !app().unsaved(),10000);
        assertTrue(new NotebookStore(app().getFilesDir()).read().selected().sections.get(0).trashed);
    }
    @Test public void bottomWriteControlsSavePenAppearanceAndKeepReadClean() throws Exception {
        String name="Pen controls " + Notebook.id();Notebook.Section[] section={null};
        main(() -> {
            app().getSharedPreferences("pen",0).edit().clear().commit();
            Notebook.Book book=new Notebook.Book();book.title=name;book.manual=true;section[0]=book.selected();
            section[0].text="Keep existing text";TextFormatting.toggle(section[0],0,4,1);
            app().library.books.add(book);app().library.selectedBook=book.id;app().save();
        });
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> button(activity.getWindow().getDecorView(),name).performClick());
            boolean[] dark={false};scenario.onActivity(activity -> dark[0]=InkPalette.dark(activity));
            click(dark[0]?"Switch to day mode":"Switch to night mode");
            scenario.onActivity(activity -> assertEquals(!dark[0],InkPalette.dark(activity)));
            click(dark[0]?"Switch to night mode":"Switch to day mode");
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();SystemClock.sleep(400);
            click("Pen options");click("Thick");click("Blue");click("Close writing controls");
            click("Timing");assertNotNull(node("Idle delay"));
            click("Manual settle");scenario.onActivity(activity -> assertEquals(View.GONE,button(activity.getWindow().getDecorView(),"Settle ink").getVisibility()));
            click("Manual settle");scenario.onActivity(activity -> assertEquals(View.VISIBLE,button(activity.getWindow().getDecorView(),"Settle ink").getVisibility()));
            assertNotNull(node("Fade duration"));click("Close writing controls");
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            scenario.onActivity(activity -> {
                View root=activity.getWindow().getDecorView();assertNull(button(root,"B"));
                InkView paper=ink(root);pen(paper,MotionEvent.ACTION_DOWN,30,.3f);pen(paper,MotionEvent.ACTION_UP,60,.8f);
                assertEquals(1,section[0].pending.size());Notebook.Stroke drawn=section[0].pending.get(0).strokes.get(0);
                assertEquals(1.65f,drawn.width,.001f);assertEquals(0xff446ab3,drawn.color);
                fingerChord(paper,2);assertTrue(section[0].pending.isEmpty());fingerChord(paper,3);assertFalse(section[0].pending.isEmpty());
                button(root,"+ Paragraph").performClick();button(root,"Undo").performClick();
                mode(root,"Read");assertEquals(View.GONE,button(root,"Pen options").getVisibility());
                assertTrue(editor(root).getText().getSpans(0,4,android.text.style.StyleSpan.class).length>0);
                mode(root,"Write");
            });
            scenario.recreate();
            scenario.onActivity(activity -> {
                View root=activity.getWindow().getDecorView();assertNotNull(button(root,"Pen options"));assertEquals(0xff446ab3,app().getSharedPreferences("pen",0).getInt("color",0));
                assertEquals(1.65f,section[0].pending.get(0).strokes.get(0).width,.001f);
            });
            scenario.onActivity(activity -> activity.setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT));
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();SystemClock.sleep(700);
            click("Timing");
            scenario.onActivity(activity -> {
                View root=activity.getWindow().getDecorView();android.graphics.Rect bounds=new android.graphics.Rect();
                for(String action:new String[]{"Settle ink","Undo","Redo","+ Paragraph","Timing","Pen options"}) {
                    Button control=button(root,action);assertTrue(control.getGlobalVisibleRect(bounds));
                    assertEquals(control.getWidth(),bounds.width());
                }
            });
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();SystemClock.sleep(300);
            Bitmap preview=InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
            try(java.io.FileOutputStream stream=new java.io.FileOutputStream(new java.io.File(app().getExternalFilesDir("previews"),"bottom-write-controls.png"))) {
                assertTrue(preview.compress(Bitmap.CompressFormat.PNG,100,stream));
            }
            preview.recycle();click("Collapse controls");
            scenario.recreate();scenario.onActivity(activity -> {
                View root=activity.getWindow().getDecorView();assertTrue(button(root,"Expand controls").isShown());
                assertFalse(button(root,"Undo").isShown());assertFalse(button(root,"Settle ink").isShown());
            });
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();SystemClock.sleep(300);
            Bitmap collapsed=InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
            try(java.io.FileOutputStream stream=new java.io.FileOutputStream(new java.io.File(app().getExternalFilesDir("previews"),"collapsed-controls.png"))) {
                assertTrue(collapsed.compress(Bitmap.CompressFormat.PNG,100,stream));
            }
            collapsed.recycle();click("Expand controls");
        }
        await(() -> !app().unsaved(),10000);
        Notebook.Section saved=new NotebookStore(app().getFilesDir()).read().selected().selected();
        assertEquals(0xff446ab3,saved.pending.get(0).strokes.get(0).color);assertTrue(TextFormatting.all(saved.styles,0,4,1));
    }
    @Test public void darkPreviewParagraphAndSectionControlsPreserveInk() throws Exception {
        final Notebook.Book[] draft = {null}; final Notebook.Section[] first = {null}, second = {null};
        main(() -> {
            app().getSharedPreferences("appearance", 0).edit().putBoolean("dark", true).commit();
            draft[0] = new Notebook.Book(); draft[0].title = "Feature check " + Notebook.id(); draft[0].manual = true;
            first[0] = draft[0].selected(); first[0].text = "Before the break"; first[0].caret = first[0].text.length();
            Notebook.Group pending = new Notebook.Group(); pending.anchor = first[0].caret;
            pending.strokes.add(stroke(30,60,60,70,100,60)); first[0].pending.add(pending);
            second[0] = new Notebook.Section(); second[0].text = "Keep the second section"; draft[0].sections.add(second[0]);
            app().library.books.add(draft[0]); app().library.selectedBook = draft[0].id; app().save();
        });
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> {
                View root = activity.getWindow().getDecorView(); button(root, draft[0].title).performClick();
                assertEquals(new InkPalette(true).text, editor(root).getCurrentTextColor());
                assertNotNull(textContaining(root, "Before the break")); button(root, "+ Paragraph").performClick();
                assertEquals("Before the break\n", first[0].text);
                assertEquals(16, first[0].pending.get(0).anchor);
                assertTrue(textContaining(root, "¶").getText().toString().contains("¶"));
            });
            scenario.recreate();
            scenario.onActivity(activity -> {
                View root = activity.getWindow().getDecorView();
                assertEquals(new InkPalette(true).text, editor(root).getCurrentTextColor());
                assertNotNull(textContaining(root, "¶"));
            });
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            Bitmap preview = InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
            try (java.io.FileOutputStream stream = new java.io.FileOutputStream(new java.io.File(app().getExternalFilesDir("previews"), "dark-write.png"))) {
                assertTrue(preview.compress(Bitmap.CompressFormat.PNG, 100, stream));
            }
            preview.recycle();
            // Dialog interaction is covered by Robolectric; verify persisted ordering on Android too.
            main(() -> {
                first[0].title = "Opening"; assertTrue(draft[0].moveSection(second[0].id, -1)); app().save();
                assertEquals(first[0].id, draft[0].selectedSection);
                assertEquals("Keep the second section", draft[0].sections.get(0).text);
                assertEquals(1, first[0].pending.size());
            });
        }
        await(() -> !app().unsaved(), 10000);
        Notebook disk = new NotebookStore(app().getFilesDir()).read();
        assertEquals(second[0].id, disk.selected().sections.get(0).id);
        assertEquals("Opening", disk.selected().selected().title);
        assertEquals(1, disk.selected().selected().pending.size());
    }
    @Test public void recognizedInkFinishesItsVisualFadeInAutomaticAndManualModes() throws Exception {
        for(boolean manual:new boolean[]{false,true}){
            InkView[] paper={null};Notebook.Section section=new Notebook.Section();int[] initial={0},remaining={0};
            main(() -> {
                paper[0]=new InkView(app());android.widget.FrameLayout parent=new android.widget.FrameLayout(app());parent.addView(paper[0]);paper[0].layout(0,0,600,400);
                paper[0].bind(section,new InkView.Listener(){
                    public String begin(){return "native-fade";}public void completed(String id,Notebook.Stroke stroke){Notebook.Group group=new Notebook.Group();group.id=id;group.strokes.add(stroke);section.pending.add(group);}
                    public void settled(){}public void eraser(){}
                });
                paper[0].timing(0,1500,manual);pen(paper[0],0,30,.8f);pen(paper[0],1,90,.8f);paper[0].seal();initial[0]=inkContrast(paper[0]);assertTrue(initial[0]>40);
            });
            SystemClock.sleep(manual?1700:100);
            main(() -> {section.pending.clear();paper[0].syncPending();remaining[0]=inkContrast(paper[0]);assertTrue("Recognition removed ink abruptly",remaining[0]>initial[0]*.7f);});
            SystemClock.sleep(500);
            main(() -> {int middle=inkContrast(paper[0]);assertTrue("Ink must fade gradually",middle>10&&middle<initial[0]*.9f);});
            SystemClock.sleep(1200);main(() -> assertTrue("Fade did not finish",inkContrast(paper[0])<8));
        }
    }
    private int inkContrast(InkView paper){
        Bitmap frame=Bitmap.createBitmap(600,400,Bitmap.Config.ARGB_8888);paper.draw(new android.graphics.Canvas(frame));int pixel=frame.getPixel(60,120);frame.recycle();
        int background=new InkPalette(InkPalette.dark(app())).paper;
        return Math.abs(android.graphics.Color.red(pixel)-android.graphics.Color.red(background))+Math.abs(android.graphics.Color.green(pixel)-android.graphics.Color.green(background))+Math.abs(android.graphics.Color.blue(pixel)-android.graphics.Color.blue(background));
    }
    private void pen(InkView view, int action, float x, float pressure) {
        MotionEvent.PointerProperties pointer = new MotionEvent.PointerProperties(); pointer.id = 1;
        pointer.toolType = MotionEvent.TOOL_TYPE_STYLUS;
        MotionEvent.PointerCoords coordinates = new MotionEvent.PointerCoords();
        coordinates.x = x; coordinates.y = 120; coordinates.pressure = pressure;
        long time = SystemClock.uptimeMillis();
        MotionEvent event = MotionEvent.obtain(time, time, action, 1, new MotionEvent.PointerProperties[]{pointer},
                new MotionEvent.PointerCoords[]{coordinates}, 0, 0, 1, 1, 0, 0, InputDevice.SOURCE_STYLUS, 0);
        view.onTouchEvent(event); event.recycle();
    }
    @Test public void startupEditingAndRecreationUseRealAndroid() throws Exception {
        assertNull(app().loadError); assertNull(app().recognitionSetupError);
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> {
                View root = activity.getWindow().getDecorView();
                button(root, app().library.selected().title).performClick();
                assertNull(button(root,"Mix")); mode(root,"Read");
                editor(root).setText("Android runtime check.\nUnicode café 🖋");
            });
            await(() -> app().library.selected().selected().text.contains("Unicode"), 5000);
            scenario.recreate();
            scenario.onActivity(activity -> {
                View root=activity.getWindow().getDecorView();
                assertTrue(editor(root).getText().toString().contains("Unicode"));
                assertTrue("Read mode did not survive recreation",toggle(root).isChecked());
            });
            Bitmap preview = InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
            assertNotNull(preview);
            java.io.File directory = app().getExternalFilesDir("previews");
            assertNotNull(directory);
            try (java.io.FileOutputStream stream = new java.io.FileOutputStream(new java.io.File(directory, "read-landscape.png"))) {
                assertTrue(preview.compress(Bitmap.CompressFormat.PNG, 100, stream));
            }
            preview.recycle();
        }
        await(() -> !app().unsaved(), 10000);
        assertNull(app().saveError);
        Notebook disk = new NotebookStore(InstrumentationRegistry.getInstrumentation().getTargetContext().getFilesDir()).read();
        assertTrue(disk.selected().selected().text.contains("Unicode"));
    }
    @Test public void partialPenStrokeSurvivesActivityRecreationAndDiskReload() throws Exception {
        main(() -> { app().library.selected().manual = true; app().library.selected().selected().pending.clear(); });
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> {
                View root = activity.getWindow().getDecorView();
                button(root, app().library.selected().title).performClick();
            });
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            scenario.onActivity(activity -> {
                View root = activity.getWindow().getDecorView();
                InkView writing = ink(root);
                pen(writing, MotionEvent.ACTION_DOWN, 30, .2f);
                pen(writing, MotionEvent.ACTION_MOVE, 50, .9f);
            });
            scenario.recreate();
            main(() -> {
                Notebook.Section section = app().library.selected().selected();
                assertEquals(1, section.pending.size());
                assertEquals(2, section.pending.get(0).strokes.get(0).points.size());
            });
        }
        await(() -> !app().unsaved(), 10000);
        Notebook disk = new NotebookStore(InstrumentationRegistry.getInstrumentation().getTargetContext().getFilesDir()).read();
        assertEquals(.9f, disk.selected().selected().pending.get(0).strokes.get(0).points.get(1).pressure, .001f);
    }
    private Notebook.Stroke stroke(float... xy) {
        java.util.List<Notebook.Point> points = new java.util.ArrayList<>();
        for (int i = 0; i < xy.length; i += 2) points.add(new Notebook.Point(xy[i], xy[i + 1], .6f, 1000 + i * 10));
        return new Notebook.Stroke(points);
    }
    @android.annotation.TargetApi(30)
    @androidx.test.filters.SdkSuppress(minSdkVersion = 30)
    @Test public void readKeepsEditorAndControlsAboveKeyboardInBothOrientations() throws Exception {
        main(() -> app().getSharedPreferences("appearance",0).edit().putBoolean("dark",false).commit());
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> {
                View root = activity.getWindow().getDecorView();
                button(root, app().library.selected().title).performClick(); assertNull(button(root,"Mix")); mode(root,"Read");
                assertEquals(2f,editor(root).getLineSpacingMultiplier(),.001f);
                assertEquals("Freehand / Type mode",toggle(root).getContentDescription());
                editor(root).setText("A paragraph to review and correct.\nThe second paragraph keeps its place.");
            });
            for (int orientation : new int[]{android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE,
                    android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT}) {
                scenario.onActivity(activity -> activity.setRequestedOrientation(orientation));
                int expected = orientation == android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                        ? android.content.res.Configuration.ORIENTATION_PORTRAIT : android.content.res.Configuration.ORIENTATION_LANDSCAPE;
                await(() -> app().getResources().getConfiguration().orientation == expected, 10000);
                final View[] decor = {null};
                scenario.onActivity(activity -> {
                    decor[0] = activity.getWindow().getDecorView(); EditText text = editor(decor[0]); text.requestFocus();
                });
                await(() -> decor[0].hasWindowFocus(), 10000);
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                scenario.onActivity(activity -> activity.getWindow().getInsetsController().show(android.view.WindowInsets.Type.ime()));
                await(() -> decor[0].getRootWindowInsets() != null
                        && decor[0].getRootWindowInsets().isVisible(android.view.WindowInsets.Type.ime()), 10000);
                Thread.sleep(600); // Wait for the system keyboard's inset animation, not just visibility.
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                scenario.onActivity(activity -> {
                    float density = activity.getResources().getDisplayMetrics().density;
                    assertTrue("Editor collapsed under keyboard: " + editor(decor[0]).getHeight() / density,
                            editor(decor[0]).getHeight() > 100 * density);
                    assertEquals(View.GONE,ink(decor[0]).getVisibility());
                    android.graphics.Rect controls = new android.graphics.Rect(), prose = new android.graphics.Rect();
                    assertTrue("Read text is clipped",editor(decor[0]).getGlobalVisibleRect(prose));
                    assertTrue("Read text collapsed",prose.height() >= 100*density);
                    android.graphics.Rect sidebar=new android.graphics.Rect();
                    assertTrue(button(decor[0],"+ Add page").getGlobalVisibleRect(sidebar));
                    assertTrue("Page sidebar overlaps text",prose.left>=sidebar.right);
                    assertTrue("Page sidebar leaves too little text width",prose.width()>250*density);
                    assertTrue(button(decor[0], "Undo").getGlobalVisibleRect(controls));
                    int ime = decor[0].getRootWindowInsets().getInsets(android.view.WindowInsets.Type.ime()).bottom;
                    int screen = activity.getWindowManager().getCurrentWindowMetrics().getBounds().height();
                    assertTrue("Undo is behind the keyboard", controls.bottom <= screen - ime);
                    assertTrue("Read text is behind the keyboard",prose.bottom <= screen-ime);
                    assertTrue("Read text overlaps controls",prose.bottom <= controls.top);
                });
                Bitmap preview = InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
                java.io.File output = new java.io.File(app().getExternalFilesDir("previews"),
                        expected == android.content.res.Configuration.ORIENTATION_PORTRAIT ? "read-portrait-keyboard.png" : "read-landscape-keyboard.png");
                try (java.io.FileOutputStream stream = new java.io.FileOutputStream(output)) {
                    assertTrue(preview.compress(Bitmap.CompressFormat.PNG, 100, stream));
                }
                preview.recycle();
                scenario.onActivity(activity -> ((android.view.inputmethod.InputMethodManager)activity.getSystemService(
                        android.content.Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(decor[0].getWindowToken(), 0));
                scenario.onActivity(activity -> mode(activity.getWindow().getDecorView(),"Write"));
                await(() -> !decor[0].getRootWindowInsets().isVisible(android.view.WindowInsets.Type.ime()),10000);
                Thread.sleep(600);
                scenario.onActivity(activity -> {
                    View root=activity.getWindow().getDecorView(); android.graphics.Rect visible=new android.graphics.Rect();
                    assertEquals(View.GONE,editor(root).getVisibility());
                    assertTrue("Write ink clipped after keyboard closes",ink(root).getGlobalVisibleRect(visible));
                    assertTrue(visible.height()>100*activity.getResources().getDisplayMetrics().density);
                    mode(root,"Read");
                });
            }
        }
    }
    @Test public void fullBackupImportAndInvalidImportPreserveExistingLibrary() throws Exception {
        java.io.File backup = new java.io.File(app().getCacheDir(), "runtime-backup.json");
        final int[] count = {0}; final String[] selection = {null}, originalText = {null};
        main(() -> {
            count[0] = app().library.books.size(); selection[0] = app().library.selectedBook;
            originalText[0] = app().library.selected().selected().text;
            app().exportLibrary(android.net.Uri.fromFile(backup));
        });
        await(() -> !app().transferring, 10000);
        assertTrue(app().transferStatus, app().transferStatus.contains("written"));
        Notebook copy = NotebookStore.decode(new String(java.nio.file.Files.readAllBytes(backup.toPath()), java.nio.charset.StandardCharsets.UTF_8));
        assertEquals(count[0], copy.books.size());
        main(() -> app().importDocument(android.net.Uri.fromFile(backup), false, null));
        await(() -> !app().transferring && !app().unsaved(), 10000);
        main(() -> {
            assertEquals(count[0] * 2, app().library.books.size());
            assertEquals(selection[0], app().library.selectedBook);
            assertEquals(originalText[0], app().library.selected().selected().text);
        });
        java.io.File invalid = new java.io.File(app().getCacheDir(), "invalid-backup.json");
        java.nio.file.Files.write(invalid.toPath(), "not a backup".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        main(() -> app().importDocument(android.net.Uri.fromFile(invalid), false, null));
        await(() -> !app().transferring, 10000);
        main(() -> {
            assertTrue(app().transferStatus.startsWith("Import failed"));
            assertEquals(count[0] * 2, app().library.books.size());
        });
    }
    @Test public void recognitionUndoRedoAndInFlightUndoUseNativeEngine() throws Exception {
        main(() -> app().downloadModel()); await(() -> app().ready,180000);
        Notebook.Section[] destination={null};
        final String name="Undo runtime check " + Notebook.id();
        main(() -> {
            Notebook.Book book=new Notebook.Book(); book.title=name; book.manual=true;
            Notebook.Section section=book.selected(); destination[0]=section;
            app().library.books.add(book); app().library.selectedBook=book.id;
            Notebook.Group group=new Notebook.Group(); group.started=1000; group.ended=1200;
            group.strokes.addAll(Arrays.asList(stroke(20,20,20,80),stroke(20,50,50,50),stroke(50,20,50,80),
                    stroke(80,20,100,20),stroke(90,20,90,80),stroke(80,80,100,80)));
            Notebook.Section before=section.copy(); section.pending.add(group);
            app().record(before,section,"Handwriting",false); app().save(); app().recognize(section,null);
            // Main-thread callbacks cannot run until this undo has advanced the generation.
            app().undo(section,false);
        });
        await(() -> !app().recognizing,30000);
        main(() -> { assertEquals("",destination[0].text); assertTrue(destination[0].pending.isEmpty());
            app().undo(destination[0],true); app().resumeRecognition(destination[0]); app().recognize(destination[0],null); });
        await(() -> !app().recognizing,30000);
        final String[] recognized={null};
        main(() -> { recognized[0]=destination[0].text; assertFalse(recognized[0].trim().isEmpty()); });
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> { View root=activity.getWindow().getDecorView();
                button(root,name).performClick(); button(root,"Undo").performClick();
                assertEquals("",destination[0].text); assertEquals(1,destination[0].pending.size());
                assertTrue(app().recognitionPaused(destination[0])); });
            scenario.recreate();
            scenario.onActivity(activity -> { View root=activity.getWindow().getDecorView();
                assertEquals(1,destination[0].pending.size()); button(root,"Redo").performClick();
                assertEquals(recognized[0],destination[0].text); assertTrue(destination[0].pending.isEmpty()); });
        }
        await(() -> !app().unsaved(),10000); assertNull(app().saveError);
        assertEquals(recognized[0],new NotebookStore(app().getFilesDir()).read().selected().selected().text);
    }
    @Test public void downloadedEnglishModelRecognizesInkAndCommitsText() throws Exception {
        main(() -> app().downloadModel());
        await(() -> app().ready, 180000);
        Notebook.Section[] destination = {null};
        main(() -> {
            Notebook.Book book = new Notebook.Book(); book.title = "Recognition runtime check";
            Notebook.Section section = book.selected(); destination[0] = section;
            app().library.books.add(book);
            Notebook.Group group = new Notebook.Group(); group.started = System.currentTimeMillis(); group.ended = group.started;
            group.strokes.addAll(Arrays.asList(stroke(20,20,20,35,20,50,20,65,20,80),
                    stroke(20,50,30,50,40,50,50,50), stroke(50,20,50,35,50,50,50,65,50,80),
                    stroke(80,20,90,20,100,20), stroke(90,20,90,40,90,60,90,80), stroke(80,80,90,80,100,80)));
            section.pending.add(group); app().save(); app().recognize(section, null);
        });
        await(() -> !app().recognizing, 30000);
        main(() -> {
            assertFalse("No recognized words: " + app().recognitionStatus, destination[0].text.trim().isEmpty());
            assertTrue(destination[0].pending.isEmpty());
        });
        await(() -> !app().unsaved(), 10000); assertNull(app().saveError);
    }
}
