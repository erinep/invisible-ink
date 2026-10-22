package ca.invisibleink;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Incremental raster drawing; no whole-stroke redraw while the pen is moving. */
public final class InkView extends View {
    public interface Listener {
        String begin();
        void completed(String groupId, Notebook.Stroke stroke);
        void settled();
        void eraser();
        default void history(boolean redo) { }
        default boolean canFade() { return true; }
    }
    private static final class Layer {
        String id;
        Bitmap bitmap;
        Canvas canvas;
        long fadeStart = Long.MAX_VALUE, duration;
        boolean recovered;
        boolean awaitingSave;
        final List<String> groupIds = new ArrayList<>();
        Layer(String id) { this.id = id; }
    }
    private final FingerTapGesture fingerTaps;
    private final List<Layer> layers = new ArrayList<>();
    private List<Notebook.Point> active;
    private int pointer = -1;
    private String currentGroup;
    private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint composite = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint ruling = new Paint();
    private Bitmap activeBitmap;
    private Canvas activeCanvas;
    private float rasterScale = 1, density;
    private long idleMillis = 3000, fadeMillis = 300;
    private float penWidth=1;
    private int penColor, defaultInkColor;
    private long wallTimeOffset;
    private boolean manual;
    private Listener listener;
    private Notebook.Section section;
    private final Runnable settle = () -> {
        if (active != null || manual) return;
        seal();
        if (listener != null) listener.settled();
    };

    public InkView(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;fingerTaps=new FingerTapGesture(density);
        setContentDescription("Handwriting paper. Write with your digital pen; fingers do not draw. Two-finger tap undoes; three-finger tap redoes.");
        InkPalette colors = new InkPalette(InkPalette.dark(context));
        setBackgroundColor(colors.paper);
        defaultInkColor=colors.text;
        pen.setColor(colors.text); pen.setStrokeCap(Paint.Cap.ROUND);
        ruling.setColor(colors.line);
    }
    public void bind(Notebook.Section value, Listener callback) {
        fingerTaps.reset();finishPartial(); removeCallbacks(settle); clearLayers();
        section = value; listener = callback; currentGroup = null;
        restore(); invalidate();
    }
    public void appearance(float width,int color) {
        if(!Float.isFinite(width) || width<.25f || width>3 || (color!=0 && (color>>>24)!=255))
            throw new IllegalArgumentException("Invalid pen appearance");
        finishPartial();seal();penWidth=width;penColor=color;
    }
    public boolean isWriting() { return pointer != -1; }
    public void timing(long idle, long fade, boolean isManual) {
        boolean restoreInk = !manual && isManual;
        manual = isManual; idleMillis = idle; fadeMillis = fade;
        removeCallbacks(settle);
        if (restoreInk) { clearLayers(); restore(); }
        if (!manual && currentGroup != null && active == null) postDelayed(settle, idleMillis);
        if (!manual) for (Layer layer : layers) if (layer.recovered) {
            layer.recovered = false;
            layer.fadeStart = SystemClock.uptimeMillis() + idleMillis;
            layer.duration = fadeMillis;
        }
        invalidate();
    }
    public void seal() {
        removeCallbacks(settle);
        if (currentGroup != null) {
            Layer layer = find(currentGroup);
            if (layer != null) {
                layer.duration = fadeMillis;
                layer.awaitingSave = listener != null && !listener.canFade();
                if (!layer.awaitingSave) layer.fadeStart = SystemClock.uptimeMillis();
            }
            currentGroup = null;
        }
        invalidate();
    }
    public void reloadPending() {
        removeCallbacks(settle); currentGroup = null; clearLayers(); restore(); invalidate();
    }
    public void syncPending() {
        if (section == null) return;
        Iterator<Layer> iterator = layers.iterator();
        while (iterator.hasNext()) {
            Layer layer = iterator.next();
            if (layer.awaitingSave && listener != null && listener.canFade()) {
                layer.awaitingSave = false; layer.fadeStart = SystemClock.uptimeMillis();
            }
            if (layer.groupIds.isEmpty()) {
                if (section.findGroup(layer.id) == null) { recycle(layer.bitmap); iterator.remove(); }
            } else {
                boolean removed = false;
                for (String id : layer.groupIds) if (section.findGroup(id) == null) removed = true;
                if (removed) {
                    layer.bitmap.eraseColor(Color.TRANSPARENT);
                    Iterator<String> ids = layer.groupIds.iterator();
                    while (ids.hasNext()) {
                        Notebook.Group group = section.findGroup(ids.next());
                        if (group == null) ids.remove();
                        else for (Notebook.Stroke stroke : group.strokes) drawStroke(layer.canvas, stroke);
                    }
                    if (layer.groupIds.isEmpty()) { recycle(layer.bitmap); iterator.remove(); }
                }
            }
        }
        invalidate();
    }
    private Layer find(String id) {
        for (Layer layer : layers) if (layer.id.equals(id)) return layer;
        return null;
    }
    private Layer layer(String id) {
        Layer result = find(id);
        if (result != null) return result;
        // Bound raster memory for instant-idle scribbling. Original strokes are kept.
        if (layers.size() >= 6) { Layer old = layers.remove(0); recycle(old.bitmap); }
        result = new Layer(id); result.bitmap = newBitmap(); result.canvas = canvas(result.bitmap);
        layers.add(result); return result;
    }
    private Bitmap newBitmap() {
        return Bitmap.createBitmap(Math.max(1, Math.round(getWidth() * rasterScale / density)),
                Math.max(1, Math.round(getHeight() * rasterScale / density)), Bitmap.Config.ARGB_8888);
    }
    private Canvas canvas(Bitmap bitmap) { Canvas c = new Canvas(bitmap); c.scale(rasterScale, rasterScale); return c; }
    private void restore() {
        if (section == null || getWidth() == 0 || getHeight() == 0) return;
        if (section.pending.isEmpty()) return;
        Layer layer = layer("recovered"); layer.recovered = true;
        for (Notebook.Group group : section.pending) {
            layer.groupIds.add(group.id);
            for (Notebook.Stroke stroke : group.strokes) drawStroke(layer.canvas, stroke);
        }
    }
    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        finishPartial(); clearLayers(); recycle(activeBitmap);
        rasterScale = Math.min(density, 1600f / Math.max(1, Math.max(w, h)) * density);
        activeBitmap = newBitmap(); activeCanvas = canvas(activeBitmap);
        currentGroup = null; restore();
    }
    @Override protected void onVisibilityChanged(View changedView,int visibility) {
        super.onVisibilityChanged(changedView,visibility);
        if(visibility!=VISIBLE&&fingerTaps!=null)fingerTaps.penLeft(SystemClock.uptimeMillis());
    }
    @Override public boolean onHoverEvent(MotionEvent event) {
        fingerTaps.hover(event);return super.onHoverEvent(event);
    }
    @Override public boolean onTouchEvent(MotionEvent event) {
        int history=fingerTaps.accept(event,pointer!=-1);
        if(history!=0&&listener!=null){listener.history(history==3);return true;}
        if (activeBitmap == null || getWidth() == 0 || getHeight() == 0) return true;
        int action = event.getActionMasked(), index = event.getActionIndex();
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
            if (pointer != -1) return true;
            if (event.getToolType(index) == MotionEvent.TOOL_TYPE_ERASER) {
                seal(); if (listener != null) listener.eraser(); return true;
            }
            if (event.getToolType(index) != MotionEvent.TOOL_TYPE_STYLUS || listener == null) return true;
            removeCallbacks(settle);
            if (currentGroup == null) currentGroup = listener.begin();
            if (currentGroup == null) return true;
            pointer = event.getPointerId(index); active = new ArrayList<>();
            wallTimeOffset = System.currentTimeMillis() - SystemClock.uptimeMillis();
            activeBitmap.eraseColor(Color.TRANSPARENT); append(event, index, -1);
            getParent().requestDisallowInterceptTouchEvent(true);
        } else if (action == MotionEvent.ACTION_MOVE && pointer != -1) {
            index = event.findPointerIndex(pointer);
            if (index < 0) { cancel(); return true; }
            for (int h = 0; h < event.getHistorySize(); h++) append(event, index, h);
            append(event, index, -1);
        } else if ((action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP)
                && event.getPointerId(index) == pointer) {
            if ((event.getFlags() & 0x20) != 0) cancel(); // MotionEvent.FLAG_CANCELED (API 33)
            else { append(event, index, -1); finishPartial(); performClick(); }
        } else if (action == MotionEvent.ACTION_CANCEL) cancel();
        invalidate(); return true;
    }
    @Override public boolean performClick() { super.performClick(); return true; }
    private void cancel() {
        pointer = -1; active = null;
        if (activeBitmap != null) activeBitmap.eraseColor(Color.TRANSPARENT);
        getParent().requestDisallowInterceptTouchEvent(false);
        if (!manual) postDelayed(settle, idleMillis);
        invalidate();
    }
    /** Lifecycle interruption retains received samples; actual cancellation discards them. */
    public void finishPartial() {
        if (active == null) return;
        if (!active.isEmpty() && listener != null) {
            Notebook.Stroke stroke = new Notebook.Stroke(active,penWidth,penColor);
            Layer layer = layer(currentGroup);
            layer.canvas.save(); layer.canvas.scale(1 / rasterScale, 1 / rasterScale);
            layer.canvas.drawBitmap(activeBitmap, 0, 0, null); layer.canvas.restore();
            listener.completed(currentGroup, stroke);
        }
        active = null; pointer = -1;
        if (activeBitmap != null) activeBitmap.eraseColor(Color.TRANSPARENT);
        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
        if (!manual) postDelayed(settle, idleMillis);
        invalidate();
    }
    private void append(MotionEvent event, int index, int history) {
        if (active == null) return;
        Notebook.Point p = history < 0
                ? new Notebook.Point(event.getX(index) / density, event.getY(index) / density,
                    event.getPressure(index), event.getEventTime() + wallTimeOffset)
                : new Notebook.Point(event.getHistoricalX(index, history) / density,
                    event.getHistoricalY(index, history) / density, event.getHistoricalPressure(index, history),
                    event.getHistoricalEventTime(history) + wallTimeOffset);
        Notebook.Point previous = active.isEmpty() ? p : active.get(active.size() - 1);
        active.add(p); segment(activeCanvas, previous, p,penWidth,penColor);
    }
    private void segment(Canvas canvas, Notebook.Point a, Notebook.Point b,float width,int color) {
        pen.setColor(color==0?defaultInkColor:color);
        pen.setStrokeWidth(width*(0.7f + 2.5f * Math.max(0, Math.min(1, b.pressure))));
        if (a == b) canvas.drawCircle(b.x, b.y, pen.getStrokeWidth() / 2, pen);
        else canvas.drawLine(a.x, a.y, b.x, b.y, pen);
    }
    private void drawStroke(Canvas canvas, Notebook.Stroke stroke) {
        for (int i = 0; i < stroke.points.size(); i++)
            segment(canvas, stroke.points.get(Math.max(0, i - 1)), stroke.points.get(i),stroke.width,stroke.color);
    }
    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        for (float y = 40 * density; y < getHeight(); y += 40 * density)
            canvas.drawLine(0, y, getWidth(), y, ruling);
        long now = SystemClock.uptimeMillis(); boolean animating = false;
        canvas.save(); canvas.scale(density / rasterScale, density / rasterScale);
        Iterator<Layer> iterator = layers.iterator();
        while (iterator.hasNext()) {
            Layer layer = iterator.next();
            float alpha = manual || layer.fadeStart == Long.MAX_VALUE || now <= layer.fadeStart ? 1
                    : layer.duration == 0 ? 0 : Math.max(0, 1 - (now - layer.fadeStart) / (float) layer.duration);
            if (alpha == 0) { recycle(layer.bitmap); iterator.remove(); continue; }
            composite.setAlpha(Math.round(alpha * 255)); canvas.drawBitmap(layer.bitmap, 0, 0, composite);
            if (!manual && layer.fadeStart != Long.MAX_VALUE) animating = true;
        }
        composite.setAlpha(255);
        if (activeBitmap != null) canvas.drawBitmap(activeBitmap, 0, 0, composite);
        canvas.restore(); if (animating) postInvalidateOnAnimation();
    }
    private static void recycle(Bitmap b) { if (b != null && !b.isRecycled()) b.recycle(); }
    private void clearLayers() { for (Layer layer : layers) recycle(layer.bitmap); layers.clear(); }
    @Override protected void onDetachedFromWindow() {
        finishPartial(); removeCallbacks(settle); clearLayers(); recycle(activeBitmap);
        activeBitmap = null; super.onDetachedFromWindow();
    }
}
