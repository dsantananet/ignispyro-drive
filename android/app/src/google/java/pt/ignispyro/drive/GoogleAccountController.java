package pt.ignispyro.drive;

import android.app.Activity;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Android auth controller (not connected to the public Drive activity). UI calls on main. */
final class GoogleAccountController implements AutoCloseable {
    interface Ui {
        void signedIn(long sessionEpoch);
        void localOnly(boolean cancelled);
        void signedOut(boolean remoteConfirmed);
    }
    private final GoogleCredentialAdapter credential;
    private final GoogleSessionVault vault;
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private final GoogleAccountPolicy.Epoch epoch=new GoogleAccountPolicy.Epoch();
    private volatile long active;
    private GoogleSessionService.Session session;
    private CancellationSignal picker;
    private volatile boolean closed;
    GoogleAccountController(Activity activity){
        credential=new GoogleCredentialAdapter(activity);vault=new GoogleSessionVault(activity);
    }
    private boolean current(long stamp){return !closed&&active==stamp;}
    private String origin(){return BuildConfig.DRIVE_GOOGLE_QA_ORIGIN;}
    private long now(){return System.currentTimeMillis()/1000;}
    private long invalidate(){
        epoch.newSession();active=epoch.current();session=null;
        if(picker!=null){picker.cancel();picker=null;}
        return active;
    }
    void signIn(Ui ui){
        if(closed||!GoogleCredentialAdapter.configured()||!GoogleAccountPolicy.firstParty(origin())){
            ui.localOnly(false);return;
        }
        var prior=session;
        long stamp=invalidate();
        io.execute(()->{
            try{
                if(!current(stamp))return;
                var displaced=prior!=null?prior:readSavedSession();
                vault.clear();
                if(displaced!=null)revokeDiscarded(displaced);
                if(!current(stamp))return;
                var challenge=GoogleSessionService.challenge(origin(),BuildConfig.DRIVE_GOOGLE_WEB_CLIENT_ID,now());
                main.post(()->{if(current(stamp))openPicker(challenge,stamp,ui);});
            }catch(Exception unused){main.post(()->{if(current(stamp))ui.localOnly(false);});}
        });
    }
    private void openPicker(GoogleSessionService.Challenge challenge,long stamp,Ui ui){
        if(!challenge.usable(now())){ui.localOnly(false);return;}
        picker=credential.obtain(challenge.nonce,new GoogleCredentialAdapter.Callback(){
            @Override public void unavailable(boolean cancelled){
                if(current(stamp))ui.localOnly(cancelled);
            }
            @Override public void obtained(String idToken){
                if(!current(stamp))return;
                io.execute(()->{
                    try{
                        var authenticated=GoogleSessionService.exchange(origin(),challenge,idToken,now());
                        if(!current(stamp)){revokeDiscarded(authenticated);return;}
                        byte[] sealed=authenticated.privateEnvelope();
                        try{vault.save(sealed);}finally{Arrays.fill(sealed,(byte)0);}
                        main.post(()->{if(current(stamp)){session=authenticated;ui.signedIn(stamp);}});
                    }catch(Exception unused){main.post(()->{if(current(stamp))ui.localOnly(false);});}
                });
            }
        });
    }
    /** Optional existing Drive session only, when the person explicitly opens the account action. */
    void restore(Ui ui){
        if(closed||!GoogleCredentialAdapter.configured()||!GoogleAccountPolicy.firstParty(origin())){
            ui.localOnly(false);return;
        }
        long stamp=invalidate();
        io.execute(()->{
            try{
                byte[] bytes=vault.load();
                if(bytes==null){main.post(()->{if(current(stamp))ui.localOnly(false);});return;}
                GoogleSessionService.Session cached;
                try{cached=GoogleSessionService.Session.fromVault(bytes,now());}
                finally{Arrays.fill(bytes,(byte)0);}
                if(!current(stamp))return;
                if(!GoogleSessionService.status(origin(),cached,now())){
                    vault.clear();main.post(()->{if(current(stamp))ui.localOnly(false);});return;
                }
                main.post(()->{if(current(stamp)){session=cached;ui.signedIn(stamp);}});
            }catch(Exception unused){main.post(()->{if(current(stamp))ui.localOnly(false);});}
        });
    }
    /** No sync key without explicit approval for this specific session. */
    GoogleSessionService.Session approvedSession(long stamp,boolean consent){
        if(!consent||!current(stamp)||session==null||!session.usable(now()))return null;
        return session;
    }
    void signOut(Ui ui){
        if(closed)return;
        var prior=session;
        long stamp=invalidate();
        io.execute(()->{
            boolean removed=false;
            GoogleSessionService.Session toRevoke=prior!=null?prior:readSavedSession();
            try{
                vault.clear();
                if(toRevoke!=null){GoogleSessionService.revoke(origin(),toRevoke);removed=true;}
            }catch(Exception unused){
                // Local session is no longer available; revocation may wait for server expiry.
            }
            boolean remoteConfirmed=removed;
            main.post(()->{if(current(stamp))credential.clear(()->{if(current(stamp))ui.signedOut(remoteConfirmed);});});
        });
    }
    private GoogleSessionService.Session readSavedSession(){
        byte[] bytes=null;
        try{
            bytes=vault.load();
            return bytes==null?null:GoogleSessionService.Session.fromVault(bytes,now());
        }catch(Exception unused){return null;}
        finally{if(bytes!=null)Arrays.fill(bytes,(byte)0);}
    }
    private void revokeDiscarded(GoogleSessionService.Session value){
        try{GoogleSessionService.revoke(origin(),value);}catch(Exception unused){}
    }
    @Override public void close(){
        closed=true;invalidate();io.shutdown();
    }
}
