package pt.ignispyro.drive;
class MarkerAdapterCheck {
    static int checks;
    static void yes(boolean actual){checks++;if(!actual)throw new AssertionError(checks);}
    static class View {static final int INVISIBLE=4,VISIBLE=0;}
    static class ImageView {
        enum ScaleType{CENTER,FIT_CENTER}
        int visibility=View.INVISIBLE,icon=-1,updates; ScaleType scale;float x,y,rotation;
        void setVisibility(int a){visibility=a;} void setScaleType(ScaleType v){scale=v;}
        void setImageResource(int v){icon=v;updates++;} void setImageDrawable(int v){icon=v;updates++;}
        void setTranslationX(float v){x=v;} void setTranslationY(float v){y=v;}
        void setRotation(float v){rotation=v;}
    }
    static class Stage {int getWidth(){return 380;}int getHeight(){return 600;}}
    static class R {static class drawable {static final int drive_network_dot=14;}}
    static class SystemClock {static long now=2000;static long elapsedRealtime(){return now;}}
    static class LatLng {double lat,lon;LatLng(double a,double b){lat=a;lon=b;}}
    static class PointF {float x,y;PointF(float x,float y){this.x=x;this.y=y;}}
    static class Projection {
        LatLng target;boolean off;
        PointF toScreenLocation(LatLng p){target=p;return off?new PointF(-100,0):new PointF(182,350);}
    }
    static class CameraPos {double bearing=20;}
    static class FakeMap {Projection projection=new Projection();Projection getProjection(){return projection;}CameraPos getCameraPosition(){return new CameraPos();}}
    static final int APPROX_MARKER=-2;
    final ApproxPosition approximate=new ApproxPosition();
    final ImageView vehicleOverlay=new ImageView(); final FakeMap map=new FakeMap(); final Stage mapStage=new Stage();
    boolean tracking=true,visible=true,location=true;
    boolean navigationVisible(){return visible;} boolean locationOn(){return location;}
    int dp(int d){return d;}
    int vehicleDrawable(int n){return 200+n;}
    int vehicle=0,overlayVehicle=-1;Progress.Point fix;double freeHeading=90;    private void updateVehicleMarker(){
        if(vehicleOverlay==null)return;
        if(map==null||!tracking||!navigationVisible()||mapStage.getWidth()==0){
            vehicleOverlay.setVisibility(View.INVISIBLE);return;
        }
        ApproxPosition.Sample coarse=fix==null&&locationOn()?approximate.best(SystemClock.elapsedRealtime()):null;
        if(fix==null&&coarse==null){vehicleOverlay.setVisibility(View.INVISIBLE);return;}
        double lat=coarse!=null?coarse.lat:fix.lat,lon=coarse!=null?coarse.lon:fix.lon;
        PointF p=map.getProjection().toScreenLocation(new LatLng(lat,lon));
        if(!Float.isFinite(p.x)||!Float.isFinite(p.y)||p.x<0||p.y<0||
            p.x>mapStage.getWidth()||p.y>mapStage.getHeight()){
            vehicleOverlay.setVisibility(View.INVISIBLE);return;
        }
        int displayed=coarse!=null?APPROX_MARKER:vehicle;
        if(overlayVehicle!=displayed){
            if(displayed==APPROX_MARKER){
                vehicleOverlay.setScaleType(ImageView.ScaleType.CENTER);
                vehicleOverlay.setImageResource(R.drawable.drive_network_dot);
            }else{
                vehicleOverlay.setScaleType(ImageView.ScaleType.FIT_CENTER);
                vehicleOverlay.setImageDrawable(vehicleDrawable(vehicle));
            }
            overlayVehicle=displayed;
        }
        vehicleOverlay.setTranslationX(p.x-dp(29));
        vehicleOverlay.setTranslationY(p.y-dp(29));
        vehicleOverlay.setRotation(coarse!=null||Double.isNaN(freeHeading)?0f:
            (float)(freeHeading-map.getCameraPosition().bearing));
        vehicleOverlay.setVisibility(View.VISIBLE);
    }
    public static void main(String[] args){
        MarkerAdapterCheck t=new MarkerAdapterCheck();ImageView v=t.vehicleOverlay;
        t.updateVehicleMarker();yes(v.visibility==4&&v.updates==0);
        yes(t.approximate.accept(40.28,-7.5,10,1500,2000,ApproxPosition.NETWORK));
        t.updateVehicleMarker();yes(v.icon==14&&v.scale==ImageView.ScaleType.CENTER&&v.rotation==0&&v.visibility==0&&v.updates==1);
        yes(t.map.projection.target.lat==40.28&&t.map.projection.target.lon==-7.5&&v.x==153&&v.y==321);
        yes(t.approximate.accept(40.29,-7.6,6,1700,2000,ApproxPosition.FUSED));
        t.updateVehicleMarker();yes(v.icon==14&&v.updates==1);
        t.fix=new Progress.Point(-7.48,40.31);t.updateVehicleMarker();
        yes(v.icon==200&&v.scale==ImageView.ScaleType.FIT_CENTER&&v.rotation==70&&v.visibility==0&&v.updates==2);
        yes(t.map.projection.target.lat==40.31&&t.map.projection.target.lon==-7.48);
        t.vehicle=1;t.updateVehicleMarker();yes(v.icon==201&&v.updates==3);
        t.vehicle=3;t.updateVehicleMarker();yes(v.icon==203&&v.updates==4);
        t.fix=null;t.updateVehicleMarker();yes(v.icon==14&&v.scale==ImageView.ScaleType.CENTER&&v.rotation==0&&v.updates==5);
        t.map.projection.off=true;t.updateVehicleMarker();yes(v.visibility==4);
        t.map.projection.off=false;t.location=false;t.updateVehicleMarker();yes(v.visibility==4);
        t.location=true;SystemClock.now=33200;t.updateVehicleMarker();yes(v.visibility==4&&v.updates==5);
        t.fix=new Progress.Point(-7.47,40.32);t.visible=false;t.updateVehicleMarker();yes(v.visibility==4);
        t.visible=true;t.tracking=false;t.updateVehicleMarker();yes(v.visibility==4);
        System.out.println("Single GPS/approximation marker adapter: "+checks+" checks passed");
    }
}