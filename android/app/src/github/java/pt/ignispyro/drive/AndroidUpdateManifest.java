package pt.ignispyro.drive;

import java.net.URI;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONObject;

/** Validates only official release metadata. Android Package Installer verifies the APK signer. */
final class AndroidUpdateManifest {
    static final String APP="pt.ignispyro.drive";
    static final String CHANNEL="github-beta";
    static final String ORIGIN="https://drive.ignispyro.pt";
    static final String MANIFEST="/updates/android.json";
    static final String CERT="32d97b0a08836f388fecbd42dc69a3db22084115aeb6a218d9d1eda92f11e9d1";
    static final long AUTO_TTL_MS=6*60*60_000L, CACHE_TTL_MS=24*60*60_000L, RETRY_TTL_MS=15*60_000L;
    private static final Pattern VERSION=Pattern.compile("^(0|[1-9][0-9]{0,3})\\.(0|[1-9][0-9]{0,3})\\.(0|[1-9][0-9]{0,3})(?:-beta\\.([1-9][0-9]{0,3}))?$");
    private static final Pattern SHA=Pattern.compile("^[0-9a-f]{64}$",Pattern.CASE_INSENSITIVE);
    final String version,url,digest;
    final int code;
    final long publishedAt;
    private AndroidUpdateManifest(String version,int code,String url,String digest,long publishedAt){
        this.version=version;this.code=code;this.url=url;this.digest=digest;this.publishedAt=publishedAt;
    }
    static String exactUrl(String version){
        if(!VERSION.matcher(version).matches())return null;
        return "https://github.com/dsantananet/ignispyro-drive/releases/download/v"+version+"/IGNISPYRO-Drive-"+version+".apk";
    }
    static boolean validOrigin(String val){
        if(val==null)return false;
        try{
            URI uri=URI.create(val);
            return ORIGIN.equals(uri.toString());
        }catch(IllegalArgumentException ignored){return false;}
    }
    static boolean fresh(long checked,long now,long limit){return checked>0&&now>=checked&&now-checked<limit;}
    static int compare(String a,String b){
        Matcher left=VERSION.matcher(a),right=VERSION.matcher(b);
        if(!left.matches()||!right.matches())throw new IllegalArgumentException("Invalid Android version");
        for(int i=1;i<=3;i++){
            int cmp=Integer.compare(Integer.parseInt(left.group(i)),Integer.parseInt(right.group(i)));
            if(cmp!=0)return cmp;
        }
        String lb=left.group(4),rb=right.group(4);
        if(lb==null)return rb==null?0:1;
        if(rb==null)return -1;
        return Integer.compare(Integer.parseInt(lb),Integer.parseInt(rb));
    }
    boolean newerThan(int installedCode,String installed){
        return code>installedCode&&compare(version,installed)>0;
    }
    static AndroidUpdateManifest parse(JSONObject json,int installedCode,String installed,int highestCode,String highestVersion,String highestDigest,long now){
        if(json==null||!whole(json.opt("schema"),1,1)||!APP.equals(json.opt("packageName"))||!CHANNEL.equals(json.opt("channel")))return null;
        Object ver=json.opt("versionName"),apk=json.opt("apkUrl"),hash=json.opt("sha256"),cert=json.opt("signerSha256"),stamp=json.opt("publishedAt");
        if(!(ver instanceof String)||!(apk instanceof String)||!(hash instanceof String)||!(cert instanceof String)||!(stamp instanceof String)||
            !whole(json.opt("versionCode"),1,2_100_000_000L))return null;
        String version=(String)ver,url=(String)apk,digest=(String)hash;
        int code=((Number)json.opt("versionCode")).intValue();
        Long published=IncidentCatalog.timestamp((String)stamp);
        if(!url.equals(exactUrl(version))||!SHA.matcher(digest).matches()||!CERT.equalsIgnoreCase((String)cert)||
            published==null||published<1_577_836_800_000L||now<=0||published-now>5*60_000L)return null;
        try{
            int compared=compare(version,installed);
            if(code==installedCode&&compared!=0||code>installedCode&&compared<=0||code<installedCode&&compared>=0||code<highestCode)return null;
            if(highestCode>0&&highestVersion!=null&&!highestVersion.isEmpty()){
                int cmp=compare(version,highestVersion);
                if(code==highestCode&&(cmp!=0||highestDigest!=null&&!highestDigest.isEmpty()&&!digest.equalsIgnoreCase(highestDigest))||code>highestCode&&cmp<=0)return null;
            }
        }catch(IllegalArgumentException ignored){return null;}
        return new AndroidUpdateManifest(version,code,url,digest.toLowerCase(Locale.ROOT),published);
    }
    private static boolean whole(Object number,long lo,long hi){
        if(!(number instanceof Number))return false;
        Number n=(Number)number;long value=n.longValue();
        return value>=lo&&value<=hi&&n.doubleValue()==value;
    }
}
