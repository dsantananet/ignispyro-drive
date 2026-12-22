package pt.ignispyro.drive;

/** Single-pointer hold policy, independent of MapLibre or Android scheduling. */
final class MapHold {
    static final long HOLD_MS=3000;
    private final float slopSquared;
    private boolean armed;
    private long started;
    private float x,y;
    MapHold(float slop){slopSquared=slop*slop;}
    void down(float x,float y,long now,boolean enabled){
        this.x=x;this.y=y;started=now;armed=enabled;
    }
    void move(float x,float y,int fingers){
        float dx=this.x-x,dy=this.y-y;
        if(fingers!=1||dx*dx+dy*dy>slopSquared)cancel();
    }
    boolean fire(long now,boolean enabled){
        if(!armed||!enabled){cancel();return false;}
        if(now-started<HOLD_MS)return false;
        cancel();return true;
    }
    void cancel(){armed=false;}
    boolean armed(){return armed;}
    float x(){return x;}
    float y(){return y;}
}
