package pt.ignispyro.drive;

/** GPS-to-camera only. It never advances route instructions or invents a fix. */
final class FollowCamera {
    static final double STREET_ZOOM=16.8;
    static final long FIX_LIFETIME_MS=8500;
    interface Surface {
        double zoom();
        double bearing();
        int width();
        int height();
        void move(Frame frame);
    }
    static final class Frame {
        final double lat,lon,zoom,bearing;
        final double[] padding;
        Frame(double lat,double lon,double zoom,double bearing,double[] padding){
            this.lat=lat;this.lon=lon;this.zoom=zoom;this.bearing=bearing;this.padding=padding;
        }
    }
    private boolean running,following,resetZoom;
    private double lat,lon,heading=Double.NaN;
    private long fixStamp;
    private double manualZoom=Double.NaN;
    void start(){running=true;following=true;resetZoom=true;manualZoom=Double.NaN;lost();}
    void stop(){running=false;following=false;lost();}
    void gesture(){if(running)following=false;}
    boolean following(){return running&&following;}
    void recenter(){if(running){following=true;resetZoom=true;manualZoom=Double.NaN;}}
    void lost(){fixStamp=0;}
    void zoomChoice(double zoom){
        if(following()&&Double.isFinite(zoom))manualZoom=zoom;
    }
    double approximateZoom(double fallback){return Double.isFinite(manualZoom)?manualZoom:fallback;}
    static double stepZoom(double current,double min,double max,int direction){
        if(!Double.isFinite(current)||!Double.isFinite(min)||!Double.isFinite(max)||min>max)return current;
        if(direction==0)return current;
        return Math.max(min,Math.min(max,current+Math.signum(direction)));
    }
    void fix(double lat,double lon,double heading,long stamp,long now){
        if(!running||stamp<=fixStamp||stamp<=0||stamp>now||now-stamp>=FIX_LIFETIME_MS||
            !(lat>=-90&&lat<=90&&lon>=-180&&lon<=180))return;
        this.lat=lat;this.lon=lon;this.heading=heading;fixStamp=stamp;
    }
    boolean apply(Surface map,long now,boolean mini,boolean selectingPin){
        if(!following()||selectingPin||fixStamp<=0||now<fixStamp||now-fixStamp>=FIX_LIFETIME_MS)return false;
        int w=map.width(),h=map.height();
        if(w<=0||h<=0)return false;
        double side=Math.min(32,w*.06);
        double top=h*(mini?.13:.26),bottom=h*.06;
        double zoom=Double.isFinite(manualZoom)?manualZoom:(resetZoom?STREET_ZOOM:Math.max(STREET_ZOOM,map.zoom()));
        double facing=Double.isFinite(heading)?(heading%360+360)%360:map.bearing();
        map.move(new Frame(lat,lon,zoom,facing,new double[]{side,top,side,bottom}));
        resetZoom=false;
        return true;
    }
}