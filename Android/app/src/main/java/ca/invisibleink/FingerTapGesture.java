package ca.invisibleink;

import android.graphics.PointF;
import android.util.SparseArray;
import android.view.MotionEvent;

/** Short, stationary finger chords; pen/palm sequences never become history actions. */
final class FingerTapGesture {
    private final SparseArray<PointF> origins=new SparseArray<>();
    private final float slop;
    private boolean valid,lifting;
    private int peak;
    private long started,lastPen=-1000;
    FingerTapGesture(float density){slop=18*density;}
    void reset(){valid=false;origins.clear();}
    int accept(MotionEvent event,boolean penActive){
        int action=event.getActionMasked();
        boolean fingers=true;
        for(int i=0;i<event.getPointerCount();i++)if(event.getToolType(i)!=MotionEvent.TOOL_TYPE_FINGER){fingers=false;lastPen=event.getEventTime();}
        if(action==MotionEvent.ACTION_DOWN){origins.clear();started=event.getEventTime();peak=0;lifting=false;valid=fingers&&!penActive&&started-lastPen>=200;}
        if(!fingers||penActive||action==MotionEvent.ACTION_CANCEL)valid=false;
        if(action==MotionEvent.ACTION_DOWN||action==MotionEvent.ACTION_POINTER_DOWN){
            if(lifting||event.getEventTime()-started>180)valid=false;
            int i=event.getActionIndex();origins.put(event.getPointerId(i),new PointF(event.getX(i),event.getY(i)));
            peak=Math.max(peak,event.getPointerCount());if(peak>3)valid=false;
        }
        for(int i=0;i<event.getPointerCount();i++){
            PointF start=origins.get(event.getPointerId(i));
            if(start==null||Math.hypot(event.getX(i)-start.x,event.getY(i)-start.y)>slop)valid=false;
            if(event.getTouchMajor(i)>slop*2)valid=false;
            if(start!=null)for(int h=0;h<event.getHistorySize();h++)
                if(Math.hypot(event.getHistoricalX(i,h)-start.x,event.getHistoricalY(i,h)-start.y)>slop)valid=false;
        }
        if(event.getEventTime()-started>350)valid=false;
        if(action==MotionEvent.ACTION_POINTER_UP)lifting=true;
        if(action==MotionEvent.ACTION_UP){int result=valid&&(peak==2||peak==3)?peak:0;valid=false;origins.clear();return result;}
        if(action==MotionEvent.ACTION_CANCEL)origins.clear();
        return 0;
    }
}
