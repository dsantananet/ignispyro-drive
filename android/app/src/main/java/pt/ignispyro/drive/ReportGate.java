package pt.ignispyro.drive;

final class ReportGate {
    enum Motion {PARKED,MOVING,UNKNOWN}
    private static boolean finite(double value){return !Double.isInfinite(value)&&!Double.isNaN(value);}
    static boolean recent(long measured,long now){
        return measured>0&&measured<=now&&now-measured<=8000;
    }
    static boolean usable(double accuracy,long measured,long now){
        return recent(measured,now)&&accuracy>0&&accuracy<=30;
    }
    static Motion motion(double speed,double speedAccuracy,long measured,long now){
        if(!recent(measured,now)||!finite(speed)||speed<0)return Motion.UNKNOWN;
        if(speed>=2.0)return Motion.MOVING;
        if(speed<=0.6&&finite(speedAccuracy)&&speedAccuracy>=0&&speedAccuracy<=1.2)return Motion.PARKED;
        return Motion.UNKNOWN;
    }
    static boolean canSend(Motion motion,boolean parked,boolean passenger){
        return motion==Motion.PARKED||(motion==Motion.MOVING?passenger:parked);
    }
}
