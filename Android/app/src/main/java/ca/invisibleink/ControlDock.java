package ca.invisibleink;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

/** Page content plus a dockable palette. Position is its bottom-right anchor. */
final class ControlDock extends FrameLayout {
    interface Listener { void beforeMove(); void collapse(boolean value); }
    final LinearLayout page;
    final Button restore;
    private final SharedPreferences preferences;
    private final Listener listener;
    private LinearLayout palette;
    private boolean docked,collapsed,surfaceDragging;
    private View activeHandle;
    private View.OnTouchListener activeTouch;
    private float anchorX,anchorY;
    ControlDock(Context context,boolean hidden,InkPalette colors,Listener callback){
        super(context);listener=callback;preferences=context.getSharedPreferences("control-position",0);
        docked=preferences.getBoolean("docked",true);anchorX=preferences.getFloat("x",1);anchorY=preferences.getFloat("y",1);collapsed=hidden;
        page=new LinearLayout(context);page.setOrientation(LinearLayout.VERTICAL);addView(page,new LayoutParams(-1,-1));
        restore=new Button(context);restore.setText("");restore.setMinWidth(0);restore.setMinimumWidth(0);restore.setPadding(dp(12),dp(12),dp(12),dp(12));
        android.graphics.drawable.Drawable icon=context.getDrawable(R.drawable.ic_chevron_up).mutate();icon.setTint(colors.text);icon.setBounds(0,0,dp(24),dp(24));restore.setCompoundDrawables(icon,null,null,null);
        android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();bg.setColor(colors.button);bg.setCornerRadius(dp(18));restore.setBackground(bg);
        restore.setContentDescription("Expand controls");restore.setTooltipText("Show controls · drag to move");restore.setStateListAnimator(null);restore.setElevation(dp(4));
        restore.setOnClickListener(v -> listener.collapse(false));
        addView(restore,new LayoutParams(dp(48),dp(48)));bindDrag(restore,true);
    }
    private int dp(float value){return Math.round(value*getResources().getDisplayMetrics().density);}
    void install(LinearLayout value){palette=value;placeParent();setCollapsed(collapsed);}
    void bindGrip(View grip){bindDrag(grip,false);}
    boolean isDocked(){return docked;}
    void setCollapsed(boolean value){collapsed=value;if(preferences.getBoolean("collapsed",false)!=value)preferences.edit().putBoolean("collapsed",value).apply();if(palette==null)return;palette.setVisibility(value?GONE:VISIBLE);restore.setVisibility(value?VISIBLE:GONE);restore.bringToFront();requestLayout();}
    void dock(){listener.beforeMove();docked=true;anchorX=anchorY=1;placeParent();save();requestLayout();}
    private void save(){preferences.edit().putBoolean("docked",docked).putFloat("x",anchorX).putFloat("y",anchorY).apply();}
    private int paletteWidth(){return Math.min(dp(600),Math.max(dp(48),getWidth()-dp(16)));}
    private void placeParent(){
        if(palette==null)return;
        android.view.ViewGroup target=docked?page:this;
        if(palette.getParent()!=target){if(palette.getParent()!=null)((android.view.ViewGroup)palette.getParent()).removeView(palette);
            palette.setTranslationX(0);palette.setTranslationY(0);
            if(docked)page.addView(palette,new LinearLayout.LayoutParams(-1,-2));else addView(palette,new LayoutParams(paletteWidth(),-2));}
        palette.setElevation(docked?0:dp(8));restore.bringToFront();
    }
    @Override protected void onMeasure(int widthSpec,int heightSpec){
        if(palette!=null&&!docked)palette.getLayoutParams().width=Math.min(dp(600),Math.max(dp(48),MeasureSpec.getSize(widthSpec)-dp(16)));
        super.onMeasure(widthSpec,heightSpec);
    }
    @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
        super.onLayout(changed,l,t,r,b);
        if(palette!=null&&!docked&&!collapsed){
            palette.setX(Math.round(Math.max(0,Math.min(getWidth()-palette.getWidth(),anchorX*getWidth()-palette.getWidth()))));
            palette.setY(Math.round(Math.max(0,Math.min(getHeight()-palette.getHeight(),anchorY*getHeight()-palette.getHeight()))));
        }
        if(collapsed){
            restore.setX(Math.round(Math.max(0,Math.min(getWidth()-restore.getWidth(),anchorX*getWidth()-restore.getWidth()))));
            restore.setY(Math.round(Math.max(0,Math.min(getHeight()-restore.getHeight(),anchorY*getHeight()-restore.getHeight()))));
        }
    }
    @Override public boolean onInterceptTouchEvent(MotionEvent event){return surfaceDragging||super.onInterceptTouchEvent(event);}
    @Override public boolean onTouchEvent(MotionEvent event){
        if(activeTouch==null)return super.onTouchEvent(event);
        int action=event.getActionMasked();if(action==MotionEvent.ACTION_CANCEL)surfaceDragging=false;
        boolean handled=activeTouch.onTouch(activeHandle,event);
        if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){surfaceDragging=false;activeHandle=null;activeTouch=null;}
        return handled;
    }
    private void bindDrag(View handle,boolean small){
        final float[] start=new float[4];final boolean[] moved={false};
        final View.OnTouchListener[] touch={null};
        touch[0]=(v,event) -> {
            switch(event.getActionMasked()){
                case MotionEvent.ACTION_DOWN:
                    moved[0]=false;start[0]=event.getRawX();start[1]=event.getRawY();
                    View item=small?restore:palette;int[] itemAt=new int[2],surfaceAt=new int[2];item.getLocationInWindow(itemAt);getLocationInWindow(surfaceAt);
                    start[2]=itemAt[0]-surfaceAt[0];start[3]=itemAt[1]-surfaceAt[1]+item.getHeight();
                    if(v.getParent()!=null)v.getParent().requestDisallowInterceptTouchEvent(true);return true;
                case MotionEvent.ACTION_MOVE:
                    float dx=event.getRawX()-start[0],dy=event.getRawY()-start[1];
                    if(!moved[0]&&Math.hypot(dx,dy)<dp(6))return true;
                    if(!moved[0]){
                        v.cancelLongPress();listener.beforeMove();moved[0]=true;surfaceDragging=true;
                        activeHandle=v;activeTouch=touch[0];requestDisallowInterceptTouchEvent(false);
                        docked=false;placeParent();
                    }
                    int width=small?dp(48):paletteWidth();
                    anchorX=Math.max(width/(float)Math.max(1,getWidth()),Math.min(1,(start[2]+dx+width)/Math.max(1,getWidth())));
                    anchorY=Math.max(dp(48)/(float)Math.max(1,getHeight()),Math.min(1,(start[3]+dy)/Math.max(1,getHeight())));
                    requestLayout();return true;
                case MotionEvent.ACTION_UP:
                    if(v.getParent()!=null)v.getParent().requestDisallowInterceptTouchEvent(false);
                    if(moved[0]){if(anchorY*getHeight()>=getHeight()-dp(32))dock();else save();}else v.performClick();return true;
                case MotionEvent.ACTION_CANCEL:
                    if(surfaceDragging)return true; // Reparent/interception cancellation; the surface owns this drag now.
                    if(v.getParent()!=null)v.getParent().requestDisallowInterceptTouchEvent(false);if(moved[0])save();return true;
                default:return true;
            }
        };
        handle.setOnTouchListener(touch[0]);
    }
}
