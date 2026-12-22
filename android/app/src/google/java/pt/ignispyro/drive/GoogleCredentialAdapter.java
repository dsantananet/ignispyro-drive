package pt.ignispyro.drive;

import android.app.Activity;
import android.os.CancellationSignal;
import androidx.credentials.ClearCredentialStateRequest;
import androidx.credentials.Credential;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.CustomCredential;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.exceptions.ClearCredentialException;
import androidx.credentials.exceptions.GetCredentialException;
import androidx.credentials.exceptions.GetCredentialCancellationException;
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;


/** Credential Manager button flow only, after a deliberate user action and a Drive nonce. */
final class GoogleCredentialAdapter {
    interface Callback{
        void obtained(String firstPartyExchangeOnly,AccountProfile profile);
        void unavailable(boolean cancelled,String code);
    }
    private final Activity activity;
    private final CredentialManager manager;
    private final java.util.concurrent.Executor main=new android.os.Handler(android.os.Looper.getMainLooper())::post;
    GoogleCredentialAdapter(Activity activity){
        this.activity=activity;manager=CredentialManager.create(activity);
    }
    static boolean configured(){return GoogleAccountPolicy.clientId(BuildConfig.DRIVE_GOOGLE_WEB_CLIENT_ID);}
    CancellationSignal obtain(String challengeNonce,Callback listener){
        CancellationSignal signal=new CancellationSignal();
        if(!configured()||!GoogleAccountPolicy.challengeValue(challengeNonce)||activity.isFinishing()||activity.isDestroyed()){
            listener.unavailable(false,GoogleQaDiagnostic.credential("startup"));return signal;
        }
        GetSignInWithGoogleOption onlyGoogle=new GetSignInWithGoogleOption.Builder(BuildConfig.DRIVE_GOOGLE_WEB_CLIENT_ID)
            .setNonce(challengeNonce).build();
        GetCredentialRequest request=new GetCredentialRequest.Builder().addCredentialOption(onlyGoogle).build();
        manager.getCredentialAsync(activity,request,signal,main,
            new CredentialManagerCallback<GetCredentialResponse,GetCredentialException>(){
                @Override public void onResult(GetCredentialResponse response){
                    if(signal.isCanceled()||activity.isFinishing()||activity.isDestroyed())return;
                    Credential credential=response.getCredential();
                    if(!(credential instanceof CustomCredential)||
                        !GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL.equals(credential.getType())){
                        listener.unavailable(false,GoogleQaDiagnostic.credential("unexpected_type"));return;
                    }
                    final String idToken;
                    final GoogleIdTokenCredential account;
                    try { account=GoogleIdTokenCredential.createFrom(credential.getData()); idToken=account.getIdToken(); }
                    catch(Exception unused){listener.unavailable(false,GoogleQaDiagnostic.credential("parse"));return;}
                    if(!GoogleAccountPolicy.idTokenShape(idToken)){listener.unavailable(false,GoogleQaDiagnostic.credential("shape"));return;}
                    listener.obtained(idToken,new AccountProfile(account.getDisplayName(),account.getId()));
                }
                @Override public void onError(GetCredentialException error){
                    if(!signal.isCanceled())listener.unavailable(error instanceof GetCredentialCancellationException,GoogleQaDiagnostic.credential(error.getClass().getSimpleName()));
                }
            });
        return signal;
    }
    void clear(Runnable finished){
        manager.clearCredentialStateAsync(new ClearCredentialStateRequest(),null,main,
            new CredentialManagerCallback<Void,ClearCredentialException>(){
                @Override public void onResult(Void unused){finished.run();}
                @Override public void onError(ClearCredentialException unused){finished.run();}
            });
    }
}
