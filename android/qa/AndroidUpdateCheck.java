package pt.ignispyro.drive;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.cert.Certificate;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

public final class AndroidUpdateCheck {
    private static final long NOW=1_800_000_000_000L;
    private static final String INSTALLED="0.3.17-beta.1", NEWER="0.3.18-beta.1";
    private static final String DIGEST="a".repeat(64), OTHER="b".repeat(64);
    private static Stub call;
    private static int status=200,checks,calls;
    private static String wire;
    private static void test(boolean yes,String name){if(!yes)throw new AssertionError(name);checks++;}
    static final class Stub extends HttpsURLConnection {
        boolean disconnected;
        Stub(URL url){super(url);}
        public void connect(){}
        public void disconnect(){disconnected=true;}
        public boolean usingProxy(){return false;}
        public String getCipherSuite(){return "unused";}
        public Certificate[] getLocalCertificates(){return null;}
        public Certificate[] getServerCertificates(){return null;}
        public int getResponseCode(){return status;}
        public InputStream getInputStream(){return new ByteArrayInputStream(wire.getBytes(StandardCharsets.UTF_8));}
    }
    private static JSONObject row(String version,int code)throws Exception {
        return new JSONObject().put("schema",1).put("packageName",AndroidUpdateManifest.APP).put("channel",AndroidUpdateManifest.CHANNEL)
            .put("versionName",version).put("versionCode",code).put("apkUrl",AndroidUpdateManifest.exactUrl(version))
            .put("signerSha256",AndroidUpdateManifest.CERT).put("sha256",DIGEST).put("publishedAt","2026-12-22T18:00:00Z");
    }
    private static AndroidUpdateManifest parse(JSONObject json){
        return AndroidUpdateManifest.parse(json,22,INSTALLED,22,INSTALLED,null,NOW);
    }
    public static void main(String[] args)throws Exception{
        URL.setURLStreamHandlerFactory(s->"https".equals(s)?new URLStreamHandler(){
            protected URLConnection openConnection(URL u){calls++;return call=new Stub(u);}
        }:null);
        var newer=parse(row(NEWER,23));
        test(newer!=null&&newer.newerThan(22,INSTALLED)&&newer.digest.equals(DIGEST),"valid exact release");
        var same=parse(row(INSTALLED,22));
        test(same!=null&&!same.newerThan(22,INSTALLED),"no repeated prompt for installed");
        test(parse(row("0.3.16-beta.1",21))==null,"no rollback below highest observed");
        test(parse(row("0.3.18-beta.1",22))==null,"same code with different version rejected");
        test(parse(row("0.3.16-beta.1",23))==null,"greater code cannot disguise older semantic version");
        test(parse(row("0.3.17-beta.1",23))==null,"greater code cannot reuse installed version");
        test(parse(row("0.3.17-beta.2",23))!=null,"next beta accepted");
        test(parse(row("0.3.17",23))!=null,"stable newer than same-series beta");
        test(parse(row(NEWER,23).put("schema",2))==null,"unknown schema");
        test(parse(row(NEWER,23).put("packageName","pt.fake.drive"))==null,"fake package");
        test(parse(row(NEWER,23).put("channel","play"))==null,"wrong channel");
        test(parse(row(NEWER,23).put("sha256","bad"))==null,"bad file digest format");
        test(parse(row(NEWER,23).put("signerSha256",OTHER))==null,"fake signing fingerprint");
        test(parse(row(NEWER,23).put("publishedAt","2040-01-01T00:00:00Z"))==null,"future publisher");
        test(parse(row(NEWER,23).put("publishedAt","x"))==null,"malformed publisher timestamp");
        test(parse(row(NEWER,23).put("versionCode",23.5))==null,"fractional code");
        test(parse(row(NEWER,23).put("versionCode","23"))==null,"string code not accepted");
        for(String url:new String[]{"http://github.com/dsantananet/ignispyro-drive/releases/download/v0.3.18-beta.1/IGNISPYRO-Drive-0.3.18-beta.1.apk",
            "https://github.com.attacker.invalid/dsantananet/ignispyro-drive/releases/download/v0.3.18-beta.1/IGNISPYRO-Drive-0.3.18-beta.1.apk",
            newer.url+"?redirect=https://example.invalid",newer.url+"#fake","https://github.com/other/ignispyro-drive/releases/download/v0.3.18-beta.1/IGNISPYRO-Drive-0.3.18-beta.1.apk",
            newer.url.replace("v0.3.18-beta.1","v0.3.17-beta.1")}){
            test(parse(row(NEWER,23).put("apkUrl",url))==null,"wrong release URL "+url);
        }
        test(AndroidUpdateManifest.parse(row(NEWER,23).put("sha256",OTHER),22,INSTALLED,23,NEWER,DIGEST,NOW)==null,"no replacement under old release identity");
        test(AndroidUpdateManifest.parse(row(INSTALLED,22),22,INSTALLED,23,NEWER,DIGEST,NOW)==null,"no stale metadata below verified release");
        test(AndroidUpdateManifest.fresh(NOW-1,NOW,AndroidUpdateManifest.AUTO_TTL_MS),"fresh cache eligible");
        test(!AndroidUpdateManifest.fresh(NOW-AndroidUpdateManifest.CACHE_TTL_MS,NOW,AndroidUpdateManifest.CACHE_TTL_MS),"expired cache");
        test(!AndroidUpdateManifest.fresh(NOW+1,NOW,AndroidUpdateManifest.CACHE_TTL_MS),"cache future clock not used");
        wire=row(NEWER,23).toString();
        test(parse(AndroidUpdateWire.fetch(AndroidUpdateManifest.ORIGIN))!=null,"wire uses published metadata");
        test(call.getURL().toString().equals(AndroidUpdateManifest.ORIGIN+AndroidUpdateManifest.MANIFEST)&&
            call.getRequestMethod().equals("GET")&&call.getURL().getQuery()==null&&call.getRequestProperty("Authorization")==null&&
            !call.getInstanceFollowRedirects()&&call.disconnected,"own HTTPS GET with no query/credentials or redirects");
        final int before=calls;
        try{AndroidUpdateWire.fetch("https://lookalike.invalid");throw new AssertionError("unapproved origin");}
        catch(IOException e){test(calls==before,"no network to other origin");}
        for(int code:new int[]{301,404,429,503}){
            status=code;
            try{AndroidUpdateWire.fetch(AndroidUpdateManifest.ORIGIN);throw new AssertionError("failure accepted");}
            catch(IOException e){test(call.disconnected,"offline/redirect HTTP "+code);}
        }
        status=200;wire="x".repeat(8193);
        try{AndroidUpdateWire.fetch(AndroidUpdateManifest.ORIGIN);throw new AssertionError("large payload accepted");}
        catch(IOException e){test(call.disconnected,"bounded payload");}
        System.out.println("Android update manifest, trust, anti-rollback, cache and wire: "+checks+" checks passed");
    }
}
