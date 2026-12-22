package pt.ignispyro.drive;
final class FreeGpsCheck {
    private static void requires(boolean x,String name){if(!x)throw new AssertionError(name);}
    public static void main(String[] args){
        FreeGps gps=new FreeGps();
        requires(!gps.accept(-8,40,36,1000,1000),"imprecise");
        requires(!gps.accept(-8,40,8,1000,9100),"stale");
        requires(!gps.accept(-8,40,8,1100,1000),"future");
        requires(!gps.accept(-8,Double.NaN,8,1100,1100),"invalid coordinate");
        requires(gps.accept(-8,40,8,1100,1100),"first accurate fix");
        requires(!gps.accept(-8,40,8,1100,1200),"duplicate");
        requires(!gps.accept(-8,40,8,1090,1200),"out of order");
        requires(Double.isNaN(FreeGps.heading(0,30,3)),"stationary");
        requires(Double.isNaN(FreeGps.heading(10,30,55)),"noisy bearing");
        requires(Double.isNaN(FreeGps.heading(10,30,Double.NaN)),"unknown uncertainty");
        requires(FreeGps.heading(12,180,4)==180,"moving heading");
        gps.reset();
        requires(gps.accept(-8,40,8,1100,1100),"new session");
        requires(java.util.Arrays.equals(FreeGps.communityArea(-8.1,40.1),FreeGps.communityArea(-8.4,40.2)),"location privacy grid");
        double[] limit=FreeGps.communityArea(-32,27);
        requires(limit[0]==-32&&limit[1]==27&&limit[2]>-32&&limit[3]>27,"community bounds");
        System.out.println("FreeGps: 14 freshness, accuracy, bearing and privacy checks passed.");
    }
}
