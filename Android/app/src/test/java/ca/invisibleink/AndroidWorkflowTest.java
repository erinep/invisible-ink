package ca.invisibleink;

import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.Shadows;
import org.robolectric.util.ReflectionHelpers;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, application = AndroidWorkflowTest.TestApp.class, qualifiers = "w1280dp-h800dp-land")
public class AndroidWorkflowTest {
    public static class TestApp extends InkApplication {
        public int saves;
        @Override public void onCreate() { library = new Notebook(); library.selected(); recognitionStatus = "Test model unavailable"; }
        @Override public void save() { saves++; changed(); }
    }
    @Test @Config(qualifiers="w800dp-h1280dp-port") public void compactControlsAndInlineTimersFitPortrait() {
        try(ActivityController<MainActivity> controller=Robolectric.buildActivity(MainActivity.class).setup().visible()) {
            MainActivity activity=controller.get();View decor=activity.getWindow().getDecorView();
            button(decor,app().library.selected().title).performClick();
            decor.measure(View.MeasureSpec.makeMeasureSpec(800,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(1280,View.MeasureSpec.EXACTLY));decor.layout(0,0,800,1280);
            Button pen=button(decor,"Pen options");Button save=button(decor,"Settle ink");
            assertNotNull(pen);assertEquals(44,pen.getWidth());assertTrue(pen.getRight()<=((View)pen.getParent()).getWidth());
            assertEquals("",save.getText().toString());assertEquals(View.GONE,save.getVisibility());button(decor,"Timing").performClick();
            android.widget.CheckBox manual=find(decor,android.widget.CheckBox.class);assertNotNull(manual);manual.performClick();
            assertTrue(app().library.selected().manual);assertEquals(View.VISIBLE,save.getVisibility());
            android.widget.SeekBar timer=find(decor,android.widget.SeekBar.class);assertNotNull(timer);assertTrue(timer.isShown());
            timer.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId(),
                progress(17));assertEquals(1700,app().library.selected().idleMillis);
            mode(decor,"Read");assertFalse(timer.isShown());assertEquals(View.GONE,pen.getVisibility());assertEquals(View.GONE,save.getVisibility());
            mode(decor,"Write");assertEquals(View.VISIBLE,save.getVisibility());button(decor,"Timing").performClick();
            find(decor,android.widget.CheckBox.class).performClick();assertFalse(app().library.selected().manual);assertEquals(View.GONE,save.getVisibility());
            find(decor,android.widget.CheckBox.class).performClick();button(decor,"Collapse controls").performClick();
            assertFalse(timer.isShown());assertEquals(View.VISIBLE,save.getVisibility());assertEquals(View.GONE,pen.getVisibility());
            controller.recreate();decor=controller.get().getWindow().getDecorView();
            assertTrue(button(decor,"Expand controls").isShown());assertEquals(View.GONE,button(decor,"Undo").getVisibility());
            mode(decor,"Read");assertEquals(View.GONE,button(decor,"Settle ink").getVisibility());
            button(decor,"Expand controls").performClick();assertEquals(View.VISIBLE,button(decor,"Undo").getVisibility());
        }
    }
    private Bundle progress(float value) { Bundle bundle=new Bundle();bundle.putFloat(android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE,value);return bundle; }
    private TestApp app() { return (TestApp) RuntimeEnvironment.getApplication(); }
    private <T extends View> T find(View view, Class<T> type) {
        if (type.isInstance(view)) return type.cast(view);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup)view;
            for (int i = 0; i < group.getChildCount(); i++) {
                T result = find(group.getChildAt(i), type); if (result != null) return result;
            }
        }
        return null;
    }
    private void mode(View root,String value) {
        android.widget.Switch toggle=find(root,android.widget.Switch.class);
        assertNotNull(toggle); if(toggle.isChecked()!=value.equals("Read"))toggle.performClick();
    }
    private Button button(View view, String text) {
        if (view instanceof Button && (((Button)view).getText().toString().equals(text) || text.equals(view.getContentDescription()))) return (Button)view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup)view;
            for (int i = 0; i < group.getChildCount(); i++) {
                Button b = button(group.getChildAt(i), text); if (b != null) return b;
            }
        }
        return null;
    }
    private void event(InkView view, int action, int tool, float x, float pressure, int flags) {
        MotionEvent.PointerProperties p = new MotionEvent.PointerProperties(); p.id = 7; p.toolType = tool;
        MotionEvent.PointerCoords c = new MotionEvent.PointerCoords(); c.x = x; c.y = 40; c.pressure = pressure;
        long now = SystemClock.uptimeMillis();
        MotionEvent event = MotionEvent.obtain(now, now, action, 1, new MotionEvent.PointerProperties[]{p},
                new MotionEvent.PointerCoords[]{c}, 0, 0, 1, 1, 0, 0, InputDevice.SOURCE_STYLUS, flags);
        view.onTouchEvent(event); event.recycle();
    }
    @Test public void sharedUndoSurvivesRecreationAndPausesRestoredInk() {
        ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class).setup();
        View decor = controller.get().getWindow().getDecorView();
        button(decor, "Untitled book").performClick(); mode(decor,"Read");
        EditText editor = find(decor, EditText.class); editor.setText("My words");
        Notebook.Section section = app().library.selected().selected();
        button(decor, "Undo").performClick(); assertEquals("",section.text);
        assertTrue(app().recognitionPaused(section));
        controller.recreate(); decor=controller.get().getWindow().getDecorView();
        button(decor,"Redo").performClick(); assertEquals("My words",section.text);
        button(decor,"+ Paragraph").performClick(); assertEquals("My words\n",section.text);
        button(decor,"Undo").performClick(); assertEquals("My words",section.text);
        Notebook.Section before=section.copy(); Notebook.Group group=new Notebook.Group(); group.anchor=section.caret;
        group.strokes.add(new Notebook.Stroke(java.util.Collections.singletonList(new Notebook.Point(1,2,.7f,10))));
        section.pending.add(group); app().record(before,section,"Handwriting",false);
        before=section.copy(); section.recognize(group.id,"more"); app().record(before,section,"Recognition",false);
        button(decor,"Undo").performClick(); assertEquals("My words",section.text);
        assertEquals(group.id,section.pending.get(0).id); assertTrue(app().recognitionPaused(section));
        button(decor,"Redo").performClick(); assertTrue(section.text.contains("more")); assertTrue(section.pending.isEmpty());
        controller.pause().stop().destroy();
    }
    @Test public void firstRunRequiresNamedCreationAndCancellationLeavesNoBook() throws Exception {
        assertTrue(new NotebookStore(Files.createTempDirectory("empty-library").toFile()).read().books.isEmpty());
        app().library = new Notebook();
        ActivityController<MainActivity> controller=Robolectric.buildActivity(MainActivity.class).setup();
        View decor=controller.get().getWindow().getDecorView();
        assertNull(button(decor,"Untitled book")); button(decor,"+ New book").performClick();
        android.app.AlertDialog dialog=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        dialog.getButton(android.content.DialogInterface.BUTTON_NEGATIVE).performClick();
        assertTrue(app().library.books.isEmpty());
        button(decor,"+ New book").performClick();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        dialog=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick();
        assertTrue(dialog.isShowing()); assertTrue(app().library.books.isEmpty());
        EditText title=find(dialog.getWindow().getDecorView(),EditText.class);
        title.setText("My journal");
        ((EditText)((ViewGroup)title.getParent()).getChildAt(1)).setText("Opening thoughts");
        dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertEquals(1,app().library.books.size()); assertEquals("My journal",app().library.selected().title);
        assertEquals("Opening thoughts",app().library.selected().selected().title);
        assertNotNull(find(decor,android.widget.ImageButton.class)); assertNull(button(decor,"Backup and import"));
        controller.pause().stop().destroy();
    }
    @Test public void legacyMixRecreationOpensWriteWithoutChangingWriting() {
        Notebook.Section section=app().library.selected().selected(); section.text="Keep these words"; section.caret=4;
        android.os.Bundle state=new android.os.Bundle(); state.putString("mode","Mix"); state.putBoolean("library",false);
        ActivityController<MainActivity> controller=Robolectric.buildActivity(MainActivity.class).create(state).start().resume().visible();
        View decor=controller.get().getWindow().getDecorView();
        assertNull(button(decor,"Mix")); assertFalse(find(decor,android.widget.Switch.class).isChecked());
        assertEquals(View.GONE,find(decor,EditText.class).getVisibility());
        assertEquals("Keep these words",section.text); assertEquals(4,section.caret);
        controller.pause().stop().destroy();
    }
    @Test public void boundedSaveRetainsNewestRevisionAndRecoversAfterFailure() throws Exception {
        InkApplication saving=new InkApplication(); saving.library=new Notebook();
        File blocked=Files.createTempFile("blocked-library", ".tmp").toFile();
        ReflectionHelpers.setField(saving,"store",new NotebookStore(blocked));
        try {
            for(int i=0;i<100;i++) { saving.library.selected().selected().text="Revision "+i; saving.save(); }
            Notebook waiting=ReflectionHelpers.getField(saving,"pendingSnapshot");
            assertNotNull(waiting); assertEquals("Revision 99",waiting.selected().selected().text);
            long deadline=System.currentTimeMillis()+5000;
            while(System.currentTimeMillis()<deadline) {
                Shadows.shadowOf(Looper.getMainLooper()).idle();
                boolean active=ReflectionHelpers.getField(saving,"writingSnapshot");
                if(!active && saving.saveError!=null)break;
                Thread.sleep(10);
            }
            assertNotNull(saving.saveError); assertTrue(saving.unsaved());
            NotebookStore working=new NotebookStore(Files.createTempDirectory("retry-library").toFile());
            ReflectionHelpers.setField(saving,"store",working); saving.save();
            deadline=System.currentTimeMillis()+5000;
            while(saving.unsaved() && System.currentTimeMillis()<deadline) {
                Shadows.shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(10);
            }
            assertFalse(saving.unsaved()); assertNull(saving.saveError);
            assertEquals("Revision 99",working.read().selected().selected().text);
        } finally {
            java.util.concurrent.ExecutorService disk=ReflectionHelpers.getField(saving,"disk"); disk.shutdownNow();
        }
    }
    @Test public void tabsSwitchDirectlyAndAccessibleReorderKeepsSelectionAndInk() {
        Notebook.Book book=app().library.selected(); Notebook.Section first=book.selected(); first.title="First";
        first.text="Keep these words"; Notebook.Group group=new Notebook.Group(); first.pending.add(group);
        Notebook.Section second=new Notebook.Section(); second.title="Second"; book.sections.add(second);
        ActivityController<MainActivity> controller=Robolectric.buildActivity(MainActivity.class).setup();
        View decor=controller.get().getWindow().getDecorView(); button(decor,"Untitled book").performClick();
        assertNull(button(decor,"‹ Library")); assertNull(button(decor,"Untitled book ▾"));
        assertNotNull(button(decor,"‹ Notebooks")); assertNotNull(button(decor,"+ Add page"));
        button(decor,"Show or hide pages").performClick();assertTrue(button(decor,"‹ Notebooks").isShown());
        assertFalse(button(decor,"+ Add page").isShown());button(decor,"Show or hide pages").performClick();
        InkView sameSurface=find(decor,InkView.class);
        assertTrue(button(decor,"First").isSelected()); button(decor,"Second").performClick();
        assertSame(sameSurface,find(decor,InkView.class));
        assertEquals(second.id,book.selectedSection); assertTrue(button(decor,"Second").isSelected());
        assertTrue(button(decor,"Second").performAccessibilityAction(R.id.section_move_earlier,null));
        assertSame(second,book.sections.get(0)); assertEquals(second.id,book.selectedSection);
        button(decor,"First").performClick(); assertEquals(first.id,book.selectedSection);
        assertEquals("Keep these words",first.text); assertSame(group,first.pending.get(0));
        controller.pause().stop().destroy();
    }
    @Test public void capturesPressureAndRejectsFingersAndCancellation() {
        Application context = app(); FrameLayout parent = new FrameLayout(context); InkView view = new InkView(context);
        parent.addView(view); view.layout(0, 0, 1000, 600);
        List<Notebook.Stroke> completed = new ArrayList<>();
        view.bind(new Notebook.Section(), new InkView.Listener() {
            public String begin() { return "group"; }
            public void completed(String id, Notebook.Stroke stroke) { completed.add(stroke); }
            public void settled() { }
            public void eraser() { }
        });
        event(view, MotionEvent.ACTION_DOWN, MotionEvent.TOOL_TYPE_FINGER, 10, 1, 0);
        event(view, MotionEvent.ACTION_UP, MotionEvent.TOOL_TYPE_FINGER, 11, 1, 0);
        assertTrue(completed.isEmpty());
        event(view, MotionEvent.ACTION_DOWN, MotionEvent.TOOL_TYPE_STYLUS, 10, .2f, 0);
        event(view, MotionEvent.ACTION_MOVE, MotionEvent.TOOL_TYPE_STYLUS, 20, .8f, 0);
        event(view, MotionEvent.ACTION_UP, MotionEvent.TOOL_TYPE_STYLUS, 30, .9f, 0);
        assertEquals(1, completed.size()); assertEquals(3, completed.get(0).points.size());
        assertEquals(.8f, completed.get(0).points.get(1).pressure, .001);
        event(view, MotionEvent.ACTION_DOWN, MotionEvent.TOOL_TYPE_STYLUS, 40, .5f, 0);
        event(view, MotionEvent.ACTION_UP, MotionEvent.TOOL_TYPE_STYLUS, 41, .5f, 0x20);
        assertEquals(1, completed.size()); assertFalse(view.isWriting());
        event(view, MotionEvent.ACTION_DOWN, MotionEvent.TOOL_TYPE_STYLUS, 50, .5f, 0);
        event(view, MotionEvent.ACTION_CANCEL, MotionEvent.TOOL_TYPE_STYLUS, 51, .5f, 0);
        assertEquals(1, completed.size());
    }
    @Test public void longStrokeKeepsAllSamplesAndLifecycleFinishesItOnce() {
        FrameLayout parent = new FrameLayout(app()); InkView view = new InkView(app()); parent.addView(view);
        view.layout(0, 0, 1000, 600); List<Notebook.Stroke> completed = new ArrayList<>();
        view.bind(new Notebook.Section(), new InkView.Listener() {
            public String begin() { return "long"; }
            public void completed(String id, Notebook.Stroke stroke) { completed.add(stroke); }
            public void settled() { }
            public void eraser() { }
        });
        event(view, MotionEvent.ACTION_DOWN, MotionEvent.TOOL_TYPE_STYLUS, 0, .2f, 0);
        for (int i = 1; i <= 12000; i++) {
            event(view, MotionEvent.ACTION_MOVE, MotionEvent.TOOL_TYPE_STYLUS, i % 900, .6f, 0);
            if (i % 1000 == 0) view.draw(new Canvas(Bitmap.createBitmap(1000, 600, Bitmap.Config.ARGB_8888)));
        }
        view.finishPartial(); view.finishPartial();
        assertEquals(1, completed.size()); assertEquals(12001, completed.get(0).points.size());
    }
    @Test public void recognitionFinishesTheConfiguredFadeInsteadOfRemovingPixels() {
        for(boolean manual:new boolean[]{false,true}) {
            FrameLayout parent=new FrameLayout(app());InkView paper=new InkView(app());parent.addView(paper);paper.layout(0,0,600,400);
            Notebook.Section section=new Notebook.Section();boolean[] durable={true};
            paper.bind(section,new InkView.Listener(){
                public String begin(){return "fade-group";}
                public void completed(String id,Notebook.Stroke stroke){Notebook.Group group=new Notebook.Group();group.id=id;group.strokes.add(stroke);section.pending.add(group);}
                public void settled(){} public void eraser(){} public boolean canFade(){return durable[0];}
            });
            paper.timing(0,1000,manual);event(paper,0,MotionEvent.TOOL_TYPE_STYLUS,10,.5f,0);event(paper,1,MotionEvent.TOOL_TYPE_STYLUS,20,.5f,0);paper.seal();
            List<?> layers=ReflectionHelpers.getField(paper,"layers");Object layer=layers.get(0);long started=ReflectionHelpers.getField(layer,"fadeStart");
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(manual?2000:100));
            durable[0]=!manual;section.pending.clear();paper.syncPending();
            Canvas canvas=new Canvas(Bitmap.createBitmap(600,400,Bitmap.Config.ARGB_8888));paper.draw(canvas);assertEquals(1,layers.size());
            if(!manual)assertEquals(started,(long)ReflectionHelpers.getField(layer,"fadeStart"));
            else {Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1500));paper.draw(canvas);assertEquals(1,layers.size());durable[0]=true;paper.syncPending();}
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(400));paper.syncPending();paper.draw(canvas);assertEquals(1,layers.size());
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(700));paper.draw(canvas);assertTrue(layers.isEmpty());
        }
    }
    @Test public void inkWaitsForDurableSaveBeforeFadingAndNewInputDoesNotRestoreIt() {
        FrameLayout parent = new FrameLayout(app()); InkView view = new InkView(app()); parent.addView(view);
        view.layout(0, 0, 1000, 600); Notebook.Section section = new Notebook.Section();
        boolean[] durable = {false}; int[] sequence = {0};
        view.bind(section, new InkView.Listener() {
            public String begin() { return "group-" + sequence[0]++; }
            public void completed(String id, Notebook.Stroke stroke) {
                Notebook.Group group = new Notebook.Group(); group.id = id; group.strokes.add(stroke);
                section.pending.add(group);
            }
            public void settled() { }
            public void eraser() { }
            public boolean canFade() { return durable[0]; }
        });
        view.timing(0, 0, false);
        event(view, MotionEvent.ACTION_DOWN, MotionEvent.TOOL_TYPE_STYLUS, 10, .2f, 0);
        event(view, MotionEvent.ACTION_UP, MotionEvent.TOOL_TYPE_STYLUS, 20, .8f, 0);
        view.seal(); // This standalone view is not attached to a window timer queue.
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100));
        Canvas canvas = new Canvas(Bitmap.createBitmap(1000, 600, Bitmap.Config.ARGB_8888)); view.draw(canvas);
        List<?> layers = ReflectionHelpers.getField(view, "layers"); assertEquals(1, layers.size());
        durable[0] = true; view.syncPending();
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100)); view.draw(canvas);
        assertEquals(0, layers.size()); assertEquals(1, section.pending.size());
        event(view, MotionEvent.ACTION_DOWN, MotionEvent.TOOL_TYPE_STYLUS, 30, .5f, 0); view.draw(canvas);
        assertEquals(0, layers.size()); // active raster is separate; the faded group stays hidden
        view.finishPartial(); view.timing(0, 0, true); view.draw(canvas);
        assertEquals(1, layers.size()); // Manual restores every pending group into one recovery raster
    }
    @Test public void opensBookTypesInReadAndRestoresAfterRecreation() {
        ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity activity = controller.get(); View decor = activity.getWindow().getDecorView();
        button(decor, "Untitled book").performClick();
        assertNull(button(decor, "Mix")); mode(decor,"Read");
        EditText editor = find(decor, EditText.class); editor.setText("A saved paragraph.\nSecond line.");
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500));
        assertEquals(editor.getText().toString(), app().library.selected().selected().text);
        assertTrue(app().saves > 0);
        controller.recreate();
        assertEquals("A saved paragraph.\nSecond line.", find(controller.get().getWindow().getDecorView(), EditText.class).getText().toString());
        controller.pause().stop().destroy();
    }
    @Test public void atomicStoreRecoversPreviousSnapshotAfterInterruptedWrite() throws Exception {
        File directory = Files.createTempDirectory("invisible-ink-atomic").toFile();
        NotebookStore store = new NotebookStore(directory); Notebook original = new Notebook();
        original.selected().selected().text = "Recovered text"; store.write(original);
        // An interrupted write leaves .new beside the last committed snapshot.
        Files.write(new File(directory, "library-v1.json.new").toPath(), "{incomplete".getBytes(StandardCharsets.UTF_8));
        assertEquals("Recovered text", store.read().selected().selected().text);
        Notebook next = original.copy(); next.selected().selected().text = "Next transaction"; store.write(next);
        assertEquals("Next transaction", store.read().selected().selected().text);
    }
    @Test public void corruptCommittedLibraryIsRejectedAndPreserved() throws Exception {
        File directory = Files.createTempDirectory("invisible-ink-corrupt").toFile();
        File file = new File(directory, "library-v1.json"); Files.write(file.toPath(), "broken".getBytes(StandardCharsets.UTF_8));
        try { new NotebookStore(directory).read(); fail("Corrupt library was accepted"); }
        catch (org.json.JSONException expected) { assertEquals("broken", new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8)); }
    }
    @Test public void backupAndImportOpenSystemDocumentPickerAndCancellationIsHarmless() {
        ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity activity = controller.get(); View decor = activity.getWindow().getDecorView();
        for (int choice = 0; choice < 3; choice++) {
            assertNull(button(decor, "Backup and import"));
            ReflectionHelpers.callInstanceMethod(activity, "transferMenu");
            android.app.AlertDialog dialog = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
            dialog.getListView().performItemClick(null, choice, choice);
            org.robolectric.shadows.ShadowActivity.IntentForResult result = Shadows.shadowOf(activity).getNextStartedActivityForResult();
            assertEquals(choice == 0 ? android.content.Intent.ACTION_CREATE_DOCUMENT : android.content.Intent.ACTION_OPEN_DOCUMENT,
                    result.intent.getAction());
            assertEquals(700 + choice, result.requestCode);
            assertEquals(choice == 2 ? "text/*" : "application/json", result.intent.getType());
            activity.onActivityResult(result.requestCode, android.app.Activity.RESULT_CANCELED, null);
            assertEquals(1, app().library.books.size());
        }
        controller.pause().stop().destroy();
    }
    @Test public void darkAppearanceAndWriteExcerptSurviveRecreation() {
        app().getSharedPreferences("appearance", 0).edit().putBoolean("dark", true).commit();
        Notebook.Section section = app().library.selected().selected(); section.text = "A quiet sentence."; section.caret = section.text.length();
        ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class).setup();
        View decor = controller.get().getWindow().getDecorView();
        assertNotNull(button(decor, "Light mode"));
        button(decor, "Untitled book").performClick();
        android.widget.TextView excerpt = ReflectionHelpers.getField(controller.get(), "excerpt");
        assertTrue(excerpt.getText().toString().contains("A quiet sentence."));
        assertEquals(View.VISIBLE, excerpt.getVisibility());
        android.widget.TextView status=ReflectionHelpers.getField(controller.get(),"status");assertEquals(View.GONE,status.getVisibility());
        app().saveError="Disk error";app().changed();assertEquals(View.VISIBLE,status.getVisibility());
        app().saveError=null;app().changed();assertEquals(View.GONE,status.getVisibility());
        section.text+=" Another thought.";section.caret=section.text.length();app().changed();
        assertTrue(excerpt.getText().toString().contains("Another thought."));assertEquals(1f,excerpt.getAlpha(),.001f);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(120));assertEquals(1f,excerpt.getAlpha(),.001f);
        assertEquals(new InkPalette(true).text, find(decor, EditText.class).getCurrentTextColor());
        mode(decor,"Read"); assertEquals(View.GONE, excerpt.getVisibility());
        mode(decor,"Write"); controller.recreate();
        assertTrue(InkPalette.dark(controller.get()));
        controller.pause().stop().destroy();
    }
    @Test public void renameAndMoveSectionThroughManagerPreserveItsText() {
        Notebook.Book book = app().library.selected(); Notebook.Section second = new Notebook.Section();
        second.text = "Keep this section"; book.sections.add(second);
        ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class).setup();
        View decor = controller.get().getWindow().getDecorView(); button(decor, "Untitled book").performClick();
        assertNull(button(decor, "Rename page")); assertNull(button(decor, "Reorder sections"));
        ReflectionHelpers.callInstanceMethod(controller.get(),"manageSections");
        android.app.AlertDialog navigator = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        button(navigator.getWindow().getDecorView(), "⋮").performClick();
        android.app.AlertDialog options = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        options.getListView().performItemClick(null,0,0);
        android.app.AlertDialog rename = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        find(rename.getWindow().getDecorView(), EditText.class).setText("Opening");
        rename.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertEquals("Opening", book.selected().title);
        android.app.AlertDialog manager = navigator;
        Button grip = button(manager.getWindow().getDecorView(), "≡");
        assertTrue(grip.performAccessibilityAction(R.id.section_move_later, null));
        assertSame(second, book.sections.get(0)); assertEquals("Keep this section", second.text);
        manager.dismiss(); controller.pause().stop().destroy();
    }
}
