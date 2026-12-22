package pt.ignispyro.drive;
public final class ApproxLocationCheck {
    static int checks;
    static void yes(boolean actual){checks++;if(!actual)throw new AssertionError(checks);}
    static class MapFake implements FollowCamera.Surface{
        int moves; FollowCamera.Frame frame;
        public double zoom(){return 10;} public double bearing(){return 0;}
        public int width(){return 380;} public int height(){return 600;}
        public void move(FollowCamera.Frame frame){this.frame=frame;moves++;}
    }
    public static void main(String[] args){
        ApproxPosition a=new ApproxPosition();
        yes(a.best(1000)==null);
        yes(!a.accept(99,-7.5,120,1000,1000,ApproxPosition.NETWORK));
        yes(!a.accept(40.28,-7.5,120,1,31001,ApproxPosition.NETWORK));
        yes(!a.accept(40.28,-7.5,120,2000,1999,ApproxPosition.NETWORK));
        yes(!a.accept(40.28,-7.5,Double.NaN,1000,1000,ApproxPosition.NETWORK));
        yes(!a.accept(40.28,-7.5,120,1000,1000,0));
        yes(a.accept(40.28,-7.5,230,2000,2000,ApproxPosition.NETWORK));
        yes(a.best(2000).source==ApproxPosition.NETWORK&&a.best(2000).radius==230.0);
        yes(a.accept(40.29,-7.52,180,2100,2100,ApproxPosition.FUSED));
        yes(a.best(2110).source==ApproxPosition.FUSED);
        yes(a.accept(40.281,-7.501,90,12000,12000,ApproxPosition.NETWORK));
        yes(a.best(12000).source==ApproxPosition.NETWORK);
        yes(!a.accept(40.28,-7.5,15,11000,12000,ApproxPosition.NETWORK));
        double near=a.best(12000).zoom();
        yes(near<=15.7&&near>13);
        yes(a.accept(40.28,-7.5,3500,42000,42000,ApproxPosition.NETWORK));
        yes(a.best(42000).zoom()<near-2);
        yes(a.best(42000).atBearing(0)[1]>40.28);
        yes(a.best(42000).atBearing(Math.PI/2)[0]>-7.5);
        yes(a.best(72000)==null);
        yes(a.accept(40.28,-7.5,20,72100,72200,ApproxPosition.FUSED));
        yes(a.best(72200).radius==60);
        yes(a.accept(40.29,-7.54,200,72110,72200,ApproxPosition.NETWORK));
        a.remove(ApproxPosition.FUSED);yes(a.best(72200).source==ApproxPosition.NETWORK);
        FollowCamera camera=new FollowCamera();camera.start();
        MapFake map=new MapFake();
        yes(!camera.apply(map,72200,false,false)&&map.moves==0); // cached network never reaches precise camera
        yes(!FreeGps.precise(a.best(72200).radius,a.best(72200).stamp,72200));
        camera.fix(40.282,-7.502,92,72400,72500);
        yes(camera.apply(map,72500,false,false)&&map.frame.zoom==FollowCamera.STREET_ZOOM&&map.frame.lon==-7.502);
        camera.lost();yes(!camera.apply(map,73000,false,false)&&a.best(73000)!=null);
        camera.recenter();yes(!camera.apply(map,73000,false,false)); // no fictitious street-level fix
        yes(a.best(73000).age(73000)==890);
        a.clear();yes(a.best(73000)==null);
        System.out.println("Approximate sources, uncertainty, stale and GNSS transition: "+checks+" checks passed");
    }
}