package pt.ignispyro.drive;
public class FollowCameraCheck {
    static int checks;
    static void yes(boolean condition){checks++;if(!condition)throw new AssertionError(checks);}
    static boolean near(double a,double b){return Math.abs(a-b)<.00001;}
    static class LatLng { final double lat,lon; LatLng(double lat,double lon){this.lat=lat;this.lon=lon;} }
    static class CameraPosition {
        LatLng target; double zoom,bearing;double[] padding;
        static class Builder {
            CameraPosition next=new CameraPosition();
            Builder(CameraPosition current){next.target=current.target;next.zoom=current.zoom;next.bearing=current.bearing;}
            Builder target(LatLng p){next.target=p;return this;}
            Builder zoom(double z){next.zoom=z;return this;}
            Builder bearing(double b){next.bearing=b;return this;}
            Builder padding(double[] p){next.padding=p;return this;}
            CameraPosition build(){return next;}
        }
    }
    static class CameraUpdateFactory {static CameraPosition newCameraPosition(CameraPosition p){return p;}}
    static class Clock {static long now=2000;}
    static class SystemClock {static long elapsedRealtime(){return Clock.now;}}
    static class FakeMap {
        CameraPosition current=new CameraPosition();int calls;
        CameraPosition getCameraPosition(){return current;}
        void moveCamera(CameraPosition p){current=p;calls++;}
    }
    static class Stage {int w=380,h=600;int getWidth(){return w;}int getHeight(){return h;}}
    FakeMap map=new FakeMap();Stage mapStage=new Stage();
    boolean visible=true,miniMap,selectReportPin;
    boolean navigationVisible(){return visible;}
    final FollowCamera followCamera=new FollowCamera();
    private final FollowCamera.Surface cameraSurface=new FollowCamera.Surface(){
        public double zoom(){return map.getCameraPosition().zoom;}
        public double bearing(){return map.getCameraPosition().bearing;}
        public int width(){return mapStage.getWidth();}
        public int height(){return mapStage.getHeight();}
        public void move(FollowCamera.Frame frame){
            CameraPosition next=new CameraPosition.Builder(map.getCameraPosition())
                .target(new LatLng(frame.lat,frame.lon)).zoom(frame.zoom)
                .bearing(frame.bearing).padding(frame.padding).build();
            map.moveCamera(CameraUpdateFactory.newCameraPosition(next));
        }
    };    private boolean applyFollowCamera(){
        return map!=null&&mapStage!=null&&navigationVisible()&&
            followCamera.apply(cameraSurface,SystemClock.elapsedRealtime(),miniMap,selectReportPin);
    }
    public static void main(String[] args) {
        FollowCameraCheck t=new FollowCameraCheck(); FakeMap map=t.map;
        FollowCamera f=t.followCamera;
        map.current.zoom=7.4;
        yes(!t.applyFollowCamera()&&map.calls==0);
        f.start();yes(!t.applyFollowCamera()&&map.calls==0);
        f.fix(40.2797,-7.5043,72,1000,2000);
        yes(t.applyFollowCamera()&&map.calls==1&&near(map.current.zoom,16.8));
        yes(near(map.current.target.lat,40.2797)&&near(map.current.target.lon,-7.5043)&&near(map.current.bearing,72));
        yes(near(map.current.padding[0],22.8)&&near(map.current.padding[1],156)&&near(map.current.padding[3],36));
        f.gesture();map.current.zoom=19.0;
        f.fix(40.28,-7.504,90,1500,2000);
        yes(!t.applyFollowCamera()&&map.calls==1&&near(map.current.zoom,19.0));
        f.recenter();
        yes(t.applyFollowCamera()&&map.calls==2&&near(map.current.zoom,16.8)&&near(map.current.target.lon,-7.504));
        map.current.zoom=18.0;
        yes(t.applyFollowCamera()&&near(map.current.zoom,18.0));
        t.selectReportPin=true;
        yes(!t.applyFollowCamera()&&map.calls==3);
        t.selectReportPin=false;t.miniMap=true;t.mapStage.w=240;t.mapStage.h=180;
        yes(t.applyFollowCamera()&&map.calls==4&&near(map.current.padding[1],23.4));
        t.visible=false;yes(!t.applyFollowCamera()&&map.calls==4);
        t.visible=true;
        f.fix(99,-7.6,0,1800,2000);yes(t.applyFollowCamera()&&near(map.current.target.lat,40.28));
        Clock.now=10000;yes(!t.applyFollowCamera()&&map.calls==5);
        Clock.now=11000;f.fix(40.282,-7.502,Double.NaN,10900,11000);
        yes(t.applyFollowCamera()&&near(map.current.target.lon,-7.502)&&near(map.current.bearing,90));
        f.lost();yes(!t.applyFollowCamera());
        f.stop();f.fix(40.28,-7.5,90,11000,11000);yes(!t.applyFollowCamera());
        f.start();f.fix(40.3,-7.4,0,11001,11001);Clock.now=11001;
        yes(t.applyFollowCamera()&&near(map.current.zoom,16.8));
        System.out.println("FollowCamera + MapLibre adapter: "+checks+" checks passed");
    }
}
