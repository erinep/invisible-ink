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
    private Button button(View view, String text) {
        if (view instanceof Button && ((Button)view).getText().toString().equals(text)) return (Button)view;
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
                button(root, "Mix").performClick();
                editor(root).setText("Android runtime check.\nUnicode café 🖋");
            });
            await(() -> app().library.selected().selected().text.contains("Unicode"), 5000);
            scenario.recreate();
            scenario.onActivity(activity -> assertTrue(editor(activity.getWindow().getDecorView()).getText().toString().contains("Unicode")));
            Bitmap preview = InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
            assertNotNull(preview);
            java.io.File directory = app().getExternalFilesDir("previews");
            assertNotNull(directory);
            try (java.io.FileOutputStream stream = new java.io.FileOutputStream(new java.io.File(directory, "mix-landscape.png"))) {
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
