package pt.ignispyro.drive;

/** Network/fused samples are map-only, never a navigation or report fix. */
final class ApproxPosition {
    static final long TTL_MS=30_000L;
    static final int FUSED=1, NETWORK=2, WEAK_GNSS=3;
    static final class Sample {
        final double lat,lon,radius;
        final long stamp;
        final int source;
        Sample(double lat,double lon,double radius,long stamp,int source){
            this.lat=lat;this.lon=lon;this.radius=radius;this.stamp=stamp;this.source=source;
        }
        long age(long now){return now-stamp;}
        double zoom(){
            double latitude=Math.min(75,Math.abs(lat));
            double metersPerPixel=78271.5*Math.cos(Math.toRadians(latitude));
            return Math.max(8,Math.min(15.7,Math.log(72*metersPerPixel/radius)/Math.log(2)));
        }
        double[] atBearing(double rad){
            double angular=radius/6371008.8,a=Math.toRadians(lat),o=Math.toRadians(lon);
            double b=Math.asin(Math.sin(a)*Math.cos(angular)+Math.cos(a)*Math.sin(angular)*Math.cos(rad));
            double l=o+Math.atan2(Math.sin(rad)*Math.sin(angular)*Math.cos(a),
                Math.cos(angular)-Math.sin(a)*Math.sin(b));
            return new double[]{(Math.toDegrees(l)+540)%360-180,Math.toDegrees(b)};
        }
    }
    private final Sample[] candidates=new Sample[4];
    void remove(int source){if(source>=FUSED&&source<=WEAK_GNSS)candidates[source]=null;}
    void clear(){java.util.Arrays.fill(candidates,null);}
    boolean accept(double lat,double lon,double accuracy,long stamp,long now,int source){
        if(source<FUSED||source>WEAK_GNSS||stamp<=0||stamp>now||now-stamp>=TTL_MS||
            !(lat>=-85&&lat<=85&&lon>=-180&&lon<=180&&accuracy>0&&accuracy<=20000))return false;
        Sample old=candidates[source];
        if(old!=null&&stamp<=old.stamp)return false;
        candidates[source]=new Sample(lat,lon,Math.max(60,accuracy),stamp,source);
        return true;
    }
    Sample best(long now){
        Sample best=null;double score=Double.POSITIVE_INFINITY;
        for(Sample s:candidates){
            if(s==null||s.age(now)<0||s.age(now)>=TTL_MS)continue;
            double candidate=s.radius*(1+s.age(now)/12000.0)+(s.source==FUSED?0:8);
            if(candidate<score){best=s;score=candidate;}
        }
        return best;
    }
}