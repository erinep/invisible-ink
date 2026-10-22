package ca.invisibleink;
import android.view.MotionEvent;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=33)
public class FingerTapGestureTest {
    private int send(FingerTapGesture gesture,int action,int count,long time,float offset,int tool,boolean pen){
        MotionEvent.PointerProperties[] props=new MotionEvent.PointerProperties[count];MotionEvent.PointerCoords[] coords=new MotionEvent.PointerCoords[count];
        for(int i=0;i<count;i++){props[i]=new MotionEvent.PointerProperties();props[i].id=i;props[i].toolType=tool;coords[i]=new MotionEvent.PointerCoords();coords[i].x=50+i*40+offset;coords[i].y=80;coords[i].pressure=.5f;}
        MotionEvent event=MotionEvent.obtain(1000,time,action,count,props,coords,0,0,1,1,0,0,android.view.InputDevice.SOURCE_TOUCHSCREEN,0);
        try{return gesture.accept(event,pen);}finally{event.recycle();}
    }
    private int chord(int count,int extraAction,float offset,long end,boolean pen){
        FingerTapGesture g=new FingerTapGesture(1);send(g,0,1,1000,0,1,pen);
        for(int n=2;n<=count;n++)send(g,5|((n-1)<<8),n,1000+n*20,0,1,pen);
        if(extraAction>=0)send(g,extraAction,count,1100,offset,1,pen);
        for(int n=count;n>1;n--)assertEquals(0,send(g,6|((n-1)<<8),n,end-10,0,1,pen));
        return send(g,1,1,end,0,1,pen);
    }
    @Test public void fingerChordsFireOnceOnlyWhenReleased(){assertEquals(2,chord(2,-1,0,1150,false));assertEquals(3,chord(3,-1,0,1150,false));assertEquals(0,chord(1,-1,0,1150,false));}
    @Test public void dragsHoldsCancelExtraFingersAndPenCannotUndo(){assertEquals(0,chord(2,2,40,1150,false));assertEquals(0,chord(2,-1,0,1500,false));assertEquals(0,chord(2,3,0,1150,false));assertEquals(0,chord(4,-1,0,1150,false));assertEquals(0,chord(2,-1,0,1150,true));}
    @Test public void cancelledOrReboundGestureCannotLeakIntoAnotherPage(){FingerTapGesture g=new FingerTapGesture(1);send(g,0,1,1000,0,1,false);send(g,261,2,1040,0,1,false);g.reset();assertEquals(0,send(g,1,1,1100,0,1,false));}
}
