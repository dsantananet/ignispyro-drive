package pt.ignispyro.drive;

import android.content.Context;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import org.maplibre.android.maps.MapView;

/** Watches touch without consuming ordinary MapLibre taps, pans or pinches. */
final class HoldMapView extends MapView {
    interface Listener {
        boolean canHold();
        void held(float x,float y);
    }
    private final MapHold hold;
    private final Listener listener;
    private boolean consumed;
    private long downAt;
    private final Runnable trigger=this::trigger;
    HoldMapView(Context context,Listener listener){
        super(context);
        this.listener=listener;
        hold=new MapHold(ViewConfiguration.get(context).getScaledTouchSlop());
    }
    private void trigger(){
        long now=SystemClock.uptimeMillis();
        if(!hold.fire(now,listener.canHold()))return;
        MotionEvent stop=MotionEvent.obtain(downAt,now,MotionEvent.ACTION_CANCEL,hold.x(),hold.y(),0);
        try{super.dispatchTouchEvent(stop);}finally{stop.recycle();}
        consumed=true;
        listener.held(hold.x(),hold.y());
    }
    void cancelPending(){
        if(hold!=null)hold.cancel();
        if(trigger!=null)removeCallbacks(trigger);
    }
    @Override public boolean dispatchTouchEvent(MotionEvent event){
        final int action=event.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){
            cancelPending();
            consumed=false; downAt=event.getDownTime();
            hold.down(event.getX(),event.getY(),SystemClock.uptimeMillis(),listener.canHold());
            if(hold.armed())postDelayed(trigger,MapHold.HOLD_MS);
        }else if(consumed){
            if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)consumed=false;
            return true;
        }else if(action==MotionEvent.ACTION_MOVE){
            for(int i=0;i<event.getHistorySize()&&hold.armed();i++)
                hold.move(event.getHistoricalX(0,i),event.getHistoricalY(0,i),event.getPointerCount());
            hold.move(event.getX(),event.getY(),event.getPointerCount());
            if(!hold.armed())removeCallbacks(trigger);
        }else if(action==MotionEvent.ACTION_POINTER_DOWN||action==MotionEvent.ACTION_POINTER_UP||
                 action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){
            cancelPending();
        }
        boolean delivered=super.dispatchTouchEvent(event);
        if(action==MotionEvent.ACTION_DOWN&&!delivered)cancelPending();
        return delivered;
    }
    @Override protected void onDetachedFromWindow(){cancelPending();super.onDetachedFromWindow();}
}
