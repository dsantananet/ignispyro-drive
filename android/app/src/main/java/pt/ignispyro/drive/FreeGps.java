package pt.ignispyro.drive;

final class FreeGps {
    private long lastTime;
    private static boolean finite(double x){return !Double.isInfinite(x)&&!Double.isNaN(x);}
    static boolean precise(double accuracy,long stamp,long now){
        return accuracy>0&&accuracy<=35&&stamp>0&&stamp<=now&&now-stamp<=8000;
    }
    boolean accept(double lon,double lat,double accuracy,long stamp,long now){
        if(!finite(lon)||!finite(lat)||lon< -180||lon>180||lat< -90||lat>90||
            !precise(accuracy,stamp,now)||stamp<=lastTime)return false;
        lastTime=stamp;
        return true;
    }
    static double heading(double speed,double bearing,double uncertainty){
        return speed>=2.5&&finite(speed)&&bearing>=0&&bearing<360&&uncertainty>=0&&uncertainty<=35
            ? bearing : Double.NaN;
    }
    // Coarse 0.5-degree cells, centred on the grid, never on a precise GPS fix.
    static double[] communityArea(double lon,double lat){
        double west0=Math.floor(lon*2)/2, south0=Math.floor(lat*2)/2;
        return new double[]{Math.max(-32,west0-0.5),Math.max(27,south0-0.5),
            Math.min(5,west0+1),Math.min(45,south0+1)};
    }
    boolean alreadySeen(long stamp){return lastTime>0&&stamp<=lastTime;}
    void reset(){lastTime=0;}
}
