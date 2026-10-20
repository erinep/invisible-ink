package ca.invisibleink;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import java.util.ArrayList;
import java.util.List;

/** Stylus-only capture. Original samples survive visual fading for recognition. */
public final class InkView extends View {
    public static final class Sample {
        public final float x, y, pressure;
        public final long time;
        Sample(float x, float y, float pressure, long time) {
            this.x = x; this.y = y; this.pressure = pressure; this.time = time;
        }
    }
    private final List<List<Sample>> strokes = new ArrayList<>();
    private List<Sample> active;
    private int pointer = -1;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ruling = new Paint();
    private long lastUp;
    private long idleMillis = 3000, fadeMillis = 300;
    private boolean manual;

    public InkView(Context context) {
        super(context);
        setContentDescription("Handwriting paper. Write with your digital pen.");
        setBackgroundColor(Color.rgb(250, 245, 231));
        paint.setColor(Color.rgb(43, 39, 35));
        paint.setStrokeCap(Paint.Cap.ROUND);
        ruling.setColor(Color.rgb(225, 218, 200));
    }

    public void setManual(boolean value) { manual = value; invalidate(); }
    public void setTiming(long idle, long fade) {
        idleMillis = Math.max(0, idle); fadeMillis = Math.max(0, fade); invalidate();
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        int index = event.getActionIndex();
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
            if (pointer != -1 || event.getToolType(index) != MotionEvent.TOOL_TYPE_STYLUS)
                return true;
            pointer = event.getPointerId(index);
            active = new ArrayList<>();
            append(event, index, -1);
            getParent().requestDisallowInterceptTouchEvent(true);
        } else if (action == MotionEvent.ACTION_MOVE && pointer != -1) {
            index = event.findPointerIndex(pointer);
            if (index < 0) return true;
            for (int h = 0; h < event.getHistorySize(); h++) append(event, index, h);
            append(event, index, -1);
        } else if ((action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP)
                && event.getPointerId(index) == pointer) {
            append(event, index, -1);
            strokes.add(active);
            active = null;
            pointer = -1;
            lastUp = SystemClock.uptimeMillis();
            getParent().requestDisallowInterceptTouchEvent(false);
        } else if (action == MotionEvent.ACTION_CANCEL) {
            active = null; pointer = -1;
            getParent().requestDisallowInterceptTouchEvent(false);
        }
        invalidate();
        return true;
    }

    private void append(MotionEvent event, int index, int history) {
        if (active == null) return;
        active.add(history < 0
                ? new Sample(event.getX(index), event.getY(index), event.getPressure(index), event.getEventTime())
                : new Sample(event.getHistoricalX(index, history), event.getHistoricalY(index, history),
                    event.getHistoricalPressure(index, history), event.getHistoricalEventTime(history)));
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float density = getResources().getDisplayMetrics().density;
        for (float y = 40 * density; y < getHeight(); y += 40 * density)
            canvas.drawLine(0, y, getWidth(), y, ruling);
        long elapsed = SystemClock.uptimeMillis() - lastUp - idleMillis;
        float opacity = manual || active != null || elapsed <= 0 ? 1
                : fadeMillis == 0 ? 0 : Math.max(0, 1 - elapsed / (float) fadeMillis);
        paint.setAlpha(Math.round(opacity * 255));
        for (List<Sample> stroke : strokes) drawStroke(canvas, stroke, density);
        paint.setAlpha(255);
        if (active != null) drawStroke(canvas, active, density);
        if (!manual && active == null && !strokes.isEmpty() && opacity > 0)
            postInvalidateDelayed(elapsed < 0 ? Math.max(1, -elapsed) : 16);
    }

    private void drawStroke(Canvas canvas, List<Sample> stroke, float density) {
        for (int i = 0; i < stroke.size(); i++) {
            Sample b = stroke.get(i), a = stroke.get(Math.max(0, i - 1));
            paint.setStrokeWidth(density * (0.8f + 2.8f * Math.max(0, Math.min(1, b.pressure))));
            if (i == 0) canvas.drawCircle(b.x, b.y, paint.getStrokeWidth() / 2, paint);
            else canvas.drawLine(a.x, a.y, b.x, b.y, paint);
        }
    }
}
