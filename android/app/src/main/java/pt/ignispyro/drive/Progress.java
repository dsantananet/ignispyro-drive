package pt.ignispyro.drive;

import java.util.List;

/** Ordered, conservative foreground waypoint tracking; never claims a new route. */
final class Progress {
    static final class Point {
        final double lon, lat;
        Point(double lon,double lat){this.lon=lon;this.lat=lat;}
        boolean valid(){return lon>=-180&&lon<=180&&lat>=-90&&lat<=90;}
    }
    static final int UNRELIABLE=-1, OFF_ROUTE=-2, FINISHED=-3;
    private static final double DEG_LAT=111195.0;
    private final List<Point> path, maneuvers;
    private final double[] cumulative, steps;
    private int next;
    private double along,lastProjected;
    private long lastTime;
    private boolean started,finished;
    Progress(List<Point> path,List<Point> maneuvers) {
        this.path=path; this.maneuvers=maneuvers;
        cumulative=new double[path.size()]; steps=new double[maneuvers.size()];
        for(int i=1;i<path.size();i++) cumulative[i]=cumulative[i-1]+distance(path.get(i-1),path.get(i));
        double from=0;
        for(int i=0;i<maneuvers.size();i++) {
            Point m=maneuvers.get(i);
            Projection pos=m.valid()?project(m,from,Double.POSITIVE_INFINITY):null;
            steps[i]=(pos==null||pos.offset>25)?Double.NaN:pos.along;
            if(Double.isFinite(steps[i])) from=steps[i];
        }
    }
    boolean isUsable(){
        if(path.size()<2||steps.length<2||cumulative[path.size()-1]<5)return false;
        for(double step:steps) if(!Double.isFinite(step)) return false;
        return true;
    }
    int update(Point point,double accuracy,long elapsedMillis,long nowMillis) {
        if(finished) return FINISHED;
        if(!isUsable() || !point.valid() || !(accuracy>0&&accuracy<=30) || elapsedMillis<=0 ||
            elapsedMillis<=lastTime || elapsedMillis>nowMillis || nowMillis-elapsedMillis>8000) return UNRELIABLE;
        double maxAdvance=started?Math.min(250,40*Math.max(1,(elapsedMillis-lastTime)/1000.0)+35):200;
        Projection pos=project(point,Math.max(0,along-20),along+maxAdvance);
        if(pos==null||pos.offset>Math.max(22,Math.min(45,accuracy+12))) return OFF_ROUTE;
        if(!started&&distance(point,path.get(0))>120) return OFF_ROUTE;
        lastTime=elapsedMillis;
        started=true;
        lastProjected=pos.along;
        along=Math.max(along,pos.along);
        double total=cumulative[path.size()-1];
        Point end=maneuvers.get(maneuvers.size()-1);
        // Keep the arrival step active until actually close to the destination.
        if(along>=total-15&&distance(point,end)<=Math.max(12,Math.min(22,accuracy))) {
            finished=true; return FINISHED;
        }
        while(next<steps.length-1 && along>steps[next]+8) next++;
        return next;
    }
    double projectedAlong(){return lastProjected;}
    double distanceToStep(int step){return step>=0&&step<steps.length?steps[step]-lastProjected:Double.NaN;}
    double forwardBearing(){
        if(!started||path.size()<2)return Double.NaN;
        int segment=1;
        while(segment<cumulative.length-1&&cumulative[segment]<=lastProjected+2)segment++;
        Point a=path.get(segment-1),b=path.get(segment);
        double east=(b.lon-a.lon)*Math.cos(Math.toRadians((a.lat+b.lat)/2)),north=b.lat-a.lat;
        return east==0&&north==0?Double.NaN:(Math.toDegrees(Math.atan2(east,north))+360)%360;
    }
    static double distance(Point a,Point b) {
        double x=(a.lon-b.lon)*DEG_LAT*Math.cos(Math.toRadians((a.lat+b.lat)/2));
        return Math.hypot(x,(a.lat-b.lat)*DEG_LAT);
    }
    private static final class Projection {
        final double along,offset;
        Projection(double along,double offset){this.along=along;this.offset=offset;}
    }
    private Projection project(Point point,double min,double max) {
        Projection best=null;
        double dx=DEG_LAT*Math.cos(Math.toRadians(point.lat));
        for(int i=1;i<path.size();i++){
            if(cumulative[i]<min || cumulative[i-1]>max) continue;
            Point a=path.get(i-1),b=path.get(i);
            double ax=(a.lon-point.lon)*dx, ay=(a.lat-point.lat)*DEG_LAT;
            double vx=(b.lon-a.lon)*dx, vy=(b.lat-a.lat)*DEG_LAT;
            double norm=vx*vx+vy*vy, length=cumulative[i]-cumulative[i-1];
            if(norm==0||length==0)continue;
            double low=Math.max(0,(min-cumulative[i-1])/length), high=Math.min(1,(max-cumulative[i-1])/length);
            double t=Math.min(high,Math.max(low,-(ax*vx+ay*vy)/norm));
            double away=Math.hypot(ax+t*vx,ay+t*vy), where=cumulative[i-1]+t*length;
            if(best==null||away+2<best.offset) best=new Projection(where,away);
        }
        return best;
    }
}
