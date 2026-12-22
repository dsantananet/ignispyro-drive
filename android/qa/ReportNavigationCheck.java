package pt.ignispyro.drive;
final class ReportNavigationCheck {
 void noChange(){if(!tracking||!voice||route!=1)throw new AssertionError();}
 boolean tracking=true,voice=true,foreground=true,posting,selectReportPin=true;
 final int route=1;
 Object fix=new Object();
 int moves,submits,warnings;
 final FollowCamera followCamera=new FollowCamera();
 static class Handler {void removeCallbacks(Runnable callback){}}
 final Handler gpsUi=new Handler();
 final Runnable expireReportPin=()->{};
 ReportGate.Motion motion=ReportGate.Motion.MOVING;
 ReportGate.Motion reportMotion(){return motion;}
 void applyFollowCamera(){moves++;}
 void showReportMessage(String ignored){warnings++;}
 void postReport(String type,double lon,double lat){submits++;}    private boolean cancelReportPin(){
        gpsUi.removeCallbacks(expireReportPin);
        if(!selectReportPin)return false;
        selectReportPin=false;
        if(tracking&&fix!=null){
            followCamera.recenter();
            applyFollowCamera();
        }
        return true;
    }    private void submitReportPoint(String type,double lon,double lat,boolean parked,boolean passenger){
        if(!foreground||posting||type==null)return;
        if(!CommunityService.covered(lon,lat)){showReportMessage("Ponto fora da zona de relatos.");return;}
        if(!ReportGate.canSend(reportMotion(),parked,passenger)){
            showReportMessage("A posição ou o movimento mudou. Volta a abrir Reportar quando for seguro.");return;
        }
        postReport(type,lon,lat);
    }
 public static void main(String[] args){
  ReportNavigationCheck t=new ReportNavigationCheck();t.followCamera.start();t.followCamera.gesture();
  if(!t.cancelReportPin()||t.selectReportPin||t.moves!=1||!t.followCamera.following())throw new AssertionError();
  t.noChange();t.submitReportPoint("slow",-7.5,40.28,true,false);
  if(t.submits!=0||t.warnings!=1)throw new AssertionError();
  t.noChange();t.submitReportPoint("slow",-7.5,40.28,false,true);
  if(t.submits!=1)throw new AssertionError();
  t.noChange();t.motion=ReportGate.Motion.PARKED;t.submitReportPoint("shoulder_vehicle",-7.5,40.28,false,false);
  if(t.submits!=2)throw new AssertionError();
  t.noChange();t.foreground=false;t.submitReportPoint("slow",-7.5,40.28,false,true);
  if(t.submits!=2||t.cancelReportPin())throw new AssertionError();
  System.out.println("Report sheet/pin gates, recenter, passenger check and navigation preserved.");
 }
}