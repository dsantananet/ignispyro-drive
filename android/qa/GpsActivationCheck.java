package pt.ignispyro.drive;

final class GpsActivationCheck {
    static final class Screen implements GpsPermissionFlow.Host {
        boolean isTracking, selecting, waitingOrigin,hasReport,hasRoute,provider=true;
        int permissionRequests,denials,freeStarts,attempts;
        GpsDispatch.Action last=GpsDispatch.Action.NONE;
        public void request(){permissionRequests++;}
        public void denied(int action){denials++;}
        public void perform(int action){
            last=GpsDispatch.select(action,isTracking,selecting,waitingOrigin,hasReport,hasRoute);
            if(last==GpsDispatch.Action.FREE){attempts++;if(provider){freeStarts++;isTracking=true;}}
        }
    }
    static void same(boolean condition,String name){if(!condition)throw new AssertionError(name);}
    public static void main(String[] args){
        GpsPermissionFlow p=new GpsPermissionFlow();Screen s=new Screen();
        p.begin(GpsDispatch.FREE,true,true,s);
        same(s.freeStarts==1&&s.permissionRequests==0,"already granted dispatches FREE");
        s=new Screen();
        p.begin(GpsDispatch.FREE,true,false,s);
        same(s.permissionRequests==1&&s.freeStarts==0,"prompts first");
        p.result(false,true,s);same(s.freeStarts==0,"callback when paused defers");
        p.resume(true,true,s);same(s.freeStarts==1,"resumed permission starts free");
        p.result(true,true,s);p.resume(true,true,s);same(s.freeStarts==1,"dispatch once");
        s=new Screen();p.begin(GpsDispatch.FREE,true,false,s);p.resume(true,false,s);p.result(true,false,s);
        p.resume(true,true,s);same(s.denials==1&&s.freeStarts==0&&s.attempts==0,"denied never dispatches, including future resume");
        s=new Screen();p.begin(GpsDispatch.FREE,true,false,s);p.result(true,true,s);
        same(s.freeStarts==1,"callback after resume");
        s=new Screen();s.provider=false;p.begin(GpsDispatch.FREE,true,true,s);
        same(s.attempts==1&&s.freeStarts==0&&!s.isTracking,"disabled provider never starts tracking (fake provider)");
        s=new Screen();s.selecting=true;s.waitingOrigin=true;
        p.begin(GpsDispatch.FREE,true,true,s);same(s.last==GpsDispatch.Action.NONE,"free cannot interrupt selection");
        p.begin(GpsDispatch.ORIGIN,true,true,s);same(s.last==GpsDispatch.Action.ORIGIN,"origin still dispatched");
        s=new Screen();s.hasReport=true;p.begin(GpsDispatch.REPORT,true,true,s);
        same(s.last==GpsDispatch.Action.REPORT,"report still dispatched");
        s.hasRoute=true;p.begin(GpsDispatch.ROUTE,true,true,s);
        same(s.last==GpsDispatch.Action.ROUTE,"route still dispatched");
        s=new Screen();p.begin(GpsDispatch.FREE,true,false,s);p.cancel();p.result(true,true,s);
        same(s.freeStarts==0,"cancel does not resurrect");
        s=new Screen();p.begin(GpsDispatch.FREE,false,true,s);
        same(s.freeStarts==0&&s.permissionRequests==0,"background no request");
        System.out.println("GPS activation: 14 dispatcher/permission lifecycle cases passed.");
    }
}
