package pt.ignispyro.drive;
public final class ApproxPermissionCheck {
 static final int GPS_FREE=1,GPS_REPORT=2,GPS_ORIGIN=3,GPS_FOLLOW=4;
 boolean foreground=true,tracking,coarse,fine;int starts;
 static class Manifest {static class permission {static final String ACCESS_COARSE_LOCATION="coarse";}}
 static class PackageManager {static final int PERMISSION_GRANTED=0;}
 int checkSelfPermission(String ignored){return coarse||fine?0:-1;}
 boolean hasApproximatePermission(){return fine||coarse;}
 boolean hasPrecisePermission(){return fine;}
 void startFree(){starts++;}
 void setCommunityMessage(String text){}
 static class Status {String text;void setText(String next){text=next;}}
 final Status routingStatus=new Status();
 static class Flow{int calls;int lastAction; boolean lastPrecise;void begin(int a,boolean f,boolean precise,Object host){calls++;lastAction=a;lastPrecise=precise;}}
 final Flow gpsPermission=new Flow(); final Object gpsHost=new Object();    private void requestGps(int action){
        if(action==GPS_FREE&&foreground&&!tracking&&hasApproximatePermission()&&!hasPrecisePermission()){
            startFree();return;
        }
        gpsPermission.begin(action,foreground,hasPrecisePermission(),gpsHost);
    }    private void gpsDenied(int action){
        if(action==GPS_FREE&&foreground&&hasApproximatePermission()){startFree();return;}
        if(action==GPS_REPORT)setCommunityMessage("GPS sem permissão. Reporta com um ponto no mapa.");
        else if(checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED)
            routingStatus.setText("Só tens localização aproximada. Ativa «Usar localização precisa» nas permissões do Android para navegar.");
        else routingStatus.setText(action==GPS_FREE?"Condução livre requer localização precisa durante a utilização.":
            action==GPS_ORIGIN?"GPS sem permissão. Toca na partida no mapa.":
            "Autoriza a localização precisa durante a utilização para navegar.");
    }
 static void eq(boolean p){if(!p)throw new AssertionError();}
 public static void main(String[] args){
  ApproxPermissionCheck x=new ApproxPermissionCheck();
  x.requestGps(GPS_FREE);eq(x.starts==0&&x.gpsPermission.calls==1);
  x.gpsDenied(GPS_FREE);eq(x.starts==0&&x.routingStatus.text!=null);
  x.coarse=true;x.gpsDenied(GPS_FREE);eq(x.starts==1);
  x.requestGps(GPS_FREE);eq(x.starts==2&&x.gpsPermission.calls==1);
  x.requestGps(GPS_FOLLOW);eq(x.starts==2&&x.gpsPermission.lastAction==GPS_FOLLOW&&!x.gpsPermission.lastPrecise);
  x.requestGps(GPS_ORIGIN);eq(x.starts==2&&x.gpsPermission.lastAction==GPS_ORIGIN);
  x.foreground=false;x.gpsDenied(GPS_FREE);eq(x.starts==2);
  x.foreground=true;x.fine=true;x.requestGps(GPS_FREE);eq(x.starts==2&&x.gpsPermission.lastPrecise);
  System.out.println("Actual permission dispatcher, coarse-only and denied paths: 8 checks passed");
 }
}