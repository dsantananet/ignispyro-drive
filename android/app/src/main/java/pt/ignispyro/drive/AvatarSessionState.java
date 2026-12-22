package pt.ignispyro.drive;

/** Session-scoped rendering and latest-request wins; no storage or identity. */
final class AvatarSessionState {
    private long epoch,sequence;
    private int cloud=AvatarSyncService.NONE;
    synchronized void start(long e){epoch=e;sequence++;cloud=AvatarSyncService.NONE;}
    synchronized void clear(){start(0);}
    synchronized long next(long e){return e!=0&&e==epoch?++sequence:0;}
    synchronized boolean current(long e,long request){return e!=0&&e==epoch&&request!=0&&request==sequence;}
    synchronized boolean accept(long e,long request,int avatar){
        if(!current(e,request))return false;
        cloud=avatar;return true;
    }
    synchronized int visible(long e,int fallback){return e!=0&&e==epoch&&cloud!=AvatarSyncService.NONE?cloud:fallback;}
}