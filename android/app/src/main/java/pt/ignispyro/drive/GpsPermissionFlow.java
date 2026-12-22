package pt.ignispyro.drive;

/** One-shot permission action shared by user click, Android callback and Activity resumed state. */
final class GpsPermissionFlow {
    interface Host {
        void request();
        void perform(int action);
        void denied(int action);
    }
    private int pending;
    void begin(int action,boolean foreground,boolean preciseGranted,Host host){
        if(!foreground||pending!=0)return;
        pending=action;
        if(preciseGranted)resume(foreground,true,host);
        else host.request();
    }
    void resume(boolean foreground,boolean preciseGranted,Host host){
        if(!foreground||!preciseGranted||pending==0)return;
        int action=pending;
        pending=0;
        host.perform(action);
    }
    void result(boolean foreground,boolean preciseGranted,Host host){
        if(pending==0)return;
        if(preciseGranted)resume(foreground,true,host);
        else {
            int action=pending;
            pending=0;
            host.denied(action);
        }
    }
    void cancel(){pending=0;}
}
