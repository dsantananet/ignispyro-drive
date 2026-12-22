package pt.ignispyro.drive;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONObject;

/** GitHub distribution only. Background reads a small manifest; never fetches or installs APKs. */
final class UpdateFeature implements AutoCloseable {
    private static final long MANUAL_COOLDOWN_MS=60_000L;
    private final Activity activity;
    private final UpdateHost host;
    private final SharedPreferences cache;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private Boolean officialSignature;
    private boolean running,interested;
    private volatile boolean closed;
    private long checked,attempted;
    private int highestCode;
    private String highestVersion,highestDigest;
    private AndroidUpdateManifest known;
    UpdateFeature(Activity activity,UpdateHost host){
        this.activity=activity;this.host=host;
        cache=activity.getSharedPreferences("drive.github.update.metadata.v1",Context.MODE_PRIVATE);
        checked=cache.getLong("checked",0);attempted=cache.getLong("attempted",0);
        highestCode=cache.getInt("highestCode",0);highestVersion=cache.getString("highestVersion","");
        highestDigest=cache.getString("highestDigest","");
        if(AndroidUpdateManifest.fresh(checked,System.currentTimeMillis(),AndroidUpdateManifest.CACHE_TTL_MS)){
            try{known=parse(new JSONObject(cache.getString("manifest","")),System.currentTimeMillis());}catch(Exception ignored){}
        }
    }
    static boolean available(){return true;}
    private String tr(String pt,String eng){return "en".equals(Locale.getDefault().getLanguage())?eng:pt;}
    private boolean installedOfficially(){
        if(officialSignature!=null)return officialSignature;
        if(!AndroidUpdateManifest.APP.equals(activity.getPackageName()))return officialSignature=false;
        try{
            PackageManager manager=activity.getPackageManager();
            Signature[] signatures;
            if(Build.VERSION.SDK_INT>=28){
                PackageInfo info=manager.getPackageInfo(activity.getPackageName(),PackageManager.GET_SIGNING_CERTIFICATES);
                signatures=info.signingInfo==null?null:info.signingInfo.getApkContentsSigners();
            }else{
                PackageInfo info=manager.getPackageInfo(activity.getPackageName(),PackageManager.GET_SIGNATURES);
                signatures=info.signatures;
            }
            if(signatures==null||signatures.length!=1)return officialSignature=false;
            byte[] fingerprint=MessageDigest.getInstance("SHA-256").digest(signatures[0].toByteArray());
            StringBuilder hex=new StringBuilder(64);
            for(byte b:fingerprint){int bytes=b&0xff;hex.append(Character.forDigit(bytes>>>4,16)).append(Character.forDigit(bytes&15,16));}
            return officialSignature=AndroidUpdateManifest.CERT.contentEquals(hex);
        }catch(Exception unused){return officialSignature=false;}
    }
    private AndroidUpdateManifest parse(JSONObject json,long now){
        return AndroidUpdateManifest.parse(json,BuildConfig.VERSION_CODE,BuildConfig.VERSION_NAME,highestCode,highestVersion,highestDigest,now);
    }
    private boolean cachedNewer(long now){
        return known!=null&&AndroidUpdateManifest.fresh(checked,now,AndroidUpdateManifest.CACHE_TTL_MS)&&
            known.newerThan(BuildConfig.VERSION_CODE,BuildConfig.VERSION_NAME);
    }
    void resume(){
        if(closed||!host.foregroundForUpdates()||!installedOfficially())return;
        long now=System.currentTimeMillis();
        host.updateIndication(cachedNewer(now));
        if(!AndroidUpdateManifest.fresh(checked,now,AndroidUpdateManifest.AUTO_TTL_MS)&&
            !AndroidUpdateManifest.fresh(attempted,now,AndroidUpdateManifest.RETRY_TTL_MS))request();
    }
    void manual(){
        if(closed||!host.foregroundForUpdates())return;
        if(!host.safeForUpdateDialog()){
            host.updateMessage(tr("Verifica atualizações quando estiveres parado.","Check for updates when parked."));return;
        }
        if(!installedOfficially()){
            host.updateMessage(tr("Esta instalação não tem a assinatura oficial.","This installation is not officially signed."));return;
        }
        long now=System.currentTimeMillis();
        if(cachedNewer(now)&&AndroidUpdateManifest.fresh(checked,now,AndroidUpdateManifest.AUTO_TTL_MS)){showNewer(known,false);return;}
        if(!running&&AndroidUpdateManifest.fresh(attempted,now,MANUAL_COOLDOWN_MS)){
            if(cachedNewer(now))showNewer(known,true);
            else if(known!=null&&AndroidUpdateManifest.fresh(checked,now,AndroidUpdateManifest.AUTO_TTL_MS))
                host.updateMessage(tr("Já tens a versão verificada mais recente.","You already have the latest verified version."));
            else host.updateMessage(tr("Ainda não foi possível verificar. Tenta novamente daqui a pouco.","Unable to check yet. Try again shortly."));
            return;
        }
        interested=true;
        host.updateMessage(tr("A verificar atualização…","Checking for an update…"));
        request();
    }
    private void request(){
        if(running||closed)return;
        long stamp=System.currentTimeMillis();
        attempted=stamp;
        cache.edit().putLong("attempted",stamp).apply();
        running=true;
        io.execute(()->{
            try {
                JSONObject incoming=AndroidUpdateWire.fetch(AndroidUpdateManifest.ORIGIN);
                main.post(()->complete(incoming));
            }catch(Exception unused){main.post(()->complete(null));}
        });
    }
    private void complete(JSONObject json){
        if(closed)return;
        long now=System.currentTimeMillis();
        AndroidUpdateManifest received=parse(json,now);
        running=false;
        final boolean manual=interested;interested=false;
        if(received!=null){
            checked=now;known=received;
            if(known.code>=highestCode){highestCode=known.code;highestVersion=known.version;highestDigest=known.digest;}
            cache.edit().putString("manifest",json.toString()).putLong("checked",checked).putInt("highestCode",highestCode)
                .putString("highestVersion",highestVersion).putString("highestDigest",highestDigest).apply();
        }
        if(!host.foregroundForUpdates())return;
        boolean newUpdate=cachedNewer(now);
        host.updateIndication(newUpdate);
        if(!manual||!host.safeForUpdateDialog())return;
        if(newUpdate){showNewer(known,received==null);return;}
        if(received==null)host.updateMessage(tr("Não foi possível verificar. A navegação continua normalmente.","Unable to check for updates. Navigation is unaffected."));
        else host.updateMessage(tr("Já tens a versão verificada mais recente.","You already have the latest verified version."));
    }
    private void showNewer(AndroidUpdateManifest manifest,boolean cached){
        if(!host.safeForUpdateDialog()||manifest==null||!cachedNewer(System.currentTimeMillis()))return;
        String note=tr("O GitHub abre no navegador. Confirma a atualização no Android. Não há instalação automática.",
            "GitHub opens in your browser. Confirm the update in Android. Nothing is installed automatically.");
        if(cached)note+="\n"+tr("Informação da última verificação.","Information from the last successful check.");
        new AlertDialog.Builder(activity).setTitle(tr("Atualização ","Update ")+manifest.version).setMessage(note)
            .setPositiveButton(tr("Abrir APK no GitHub","Open APK on GitHub"),(d,w)->{
                if(!host.safeForUpdateDialog()||!cachedNewer(System.currentTimeMillis())||
                    known.code!=manifest.code||!known.digest.equals(manifest.digest)||!manifest.url.equals(AndroidUpdateManifest.exactUrl(manifest.version)))return;
                try{activity.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(manifest.url)));}
                catch(android.content.ActivityNotFoundException unused){host.updateMessage(tr("Não foi possível abrir o navegador.","Could not open the browser."));}
            })
            .setNeutralButton(tr("Copiar SHA-256","Copy SHA-256"),(d,w)->{
                ClipboardManager clipboard=(ClipboardManager)activity.getSystemService(Context.CLIPBOARD_SERVICE);
                if(clipboard!=null){clipboard.setPrimaryClip(ClipData.newPlainText("SHA-256",manifest.digest));}
            }).setNegativeButton(tr("Agora não","Not now"),null).show();
    }
    @Override public void close(){closed=true;io.shutdownNow();}
}
