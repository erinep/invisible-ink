package ca.invisibleink;

import android.graphics.PointF;
import android.util.SparseArray;
import android.view.MotionEvent;

/** Short, stationary finger chords; pen/palm sequences never become history actions. */
final class FingerTapGesture {
    private final SparseArray<PointF> origins=new SparseArray<>();
    private final float slop, maxContact, minSeparation;
    private boolean valid,lifting,penNearby;
    private int peak;
    private long started,peakAt,firstLift,lastPen=-1000;
    FingerTapGesture(float density){slop=8*density;maxContact=22*density;minSeparation=16*density;}
    void hover(MotionEvent event){
        int tool=event.getToolType(0);
        if(tool==MotionEvent.TOOL_TYPE_STYLUS||tool==MotionEvent.TOOL_TYPE_ERASER){
            penNearby=event.getActionMasked()!=MotionEvent.ACTION_HOVER_EXIT;lastPen=event.getEventTime();valid=false;
        }
    }
    void penLeft(long time){penNearby=false;lastPen=time;reset();}
    void reset(){valid=false;origins.clear();}
    int accept(MotionEvent event,boolean penActive){
        int action=event.getActionMasked();
        boolean fingers=true;
        for(int i=0;i<event.getPointerCount();i++)if(event.getToolType(i)!=MotionEvent.TOOL_TYPE_FINGER){fingers=false;lastPen=event.getEventTime();}
        if(action==MotionEvent.ACTION_DOWN){origins.clear();started=event.getEventTime();peak=0;lifting=false;firstLift=0;valid=fingers&&!penActive&&!penNearby&&started-lastPen>=450;}
        if(!fingers||penActive||penNearby||action==MotionEvent.ACTION_CANCEL||(event.getFlags()&0x20)!=0)valid=false;
        if(action==MotionEvent.ACTION_DOWN||action==MotionEvent.ACTION_POINTER_DOWN){
            if(lifting||event.getEventTime()-started>100)valid=false;
            int i=event.getActionIndex();origins.put(event.getPointerId(i),new PointF(event.getX(i),event.getY(i)));
            peak=Math.max(peak,event.getPointerCount());peakAt=event.getEventTime();if(peak>3)valid=false;
        }
        for(int i=0;i<event.getPointerCount();i++){
            PointF start=origins.get(event.getPointerId(i));
            if(start==null||Math.hypot(event.getX(i)-start.x,event.getY(i)-start.y)>slop)valid=false;
            if(event.getTouchMajor(i)>maxContact)valid=false;
            for(int j=0;j<i;j++)if(Math.hypot(event.getX(i)-event.getX(j),event.getY(i)-event.getY(j))<minSeparation)valid=false;
            if(start!=null)for(int h=0;h<event.getHistorySize();h++)
                if(Math.hypot(event.getHistoricalX(i,h)-start.x,event.getHistoricalY(i,h)-start.y)>slop)valid=false;
        }
        if(event.getEventTime()-started>280)valid=false;
        if(lifting&&event.getEventTime()-firstLift>90)valid=false;
        if(action==MotionEvent.ACTION_POINTER_UP&&!lifting){
            if(event.getEventTime()-peakAt<30)valid=false;
            lifting=true;firstLift=event.getEventTime();
        }
        if(action==MotionEvent.ACTION_UP){int result=valid&&(peak==2||peak==3)?peak:0;valid=false;origins.clear();return result;}
        if(action==MotionEvent.ACTION_CANCEL)origins.clear();
        return 0;
    }
}
