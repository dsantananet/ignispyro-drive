package pt.ignispyro.drive;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.cert.Certificate;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

final class CommunityCheck {
    private static int status;
    private static String body;
    private static Stub call;
    static final class Stub extends HttpsURLConnection {
        final ByteArrayOutputStream sent=new ByteArrayOutputStream();
        Stub(URL url){super(url);}
        public void connect(){}
        public void disconnect(){}
        public boolean usingProxy(){return false;}
        public String getCipherSuite(){return "unused";}
        public Certificate[] getLocalCertificates(){return null;}
        public Certificate[] getServerCertificates(){return null;}
        public int getResponseCode(){return status;}
        public InputStream getInputStream(){return new ByteArrayInputStream(body.getBytes(StandardCharsets.UTF_8));}
        public OutputStream getOutputStream(){return sent;}
    }
    public static void main(String[] args)throws Exception{
        URL.setURLStreamHandlerFactory(s -> "https".equals(s)?new URLStreamHandler(){
            protected URLConnection openConnection(URL u){return call=new Stub(u);}
        }:null);
        long now=System.currentTimeMillis();
        JSONObject good=new JSONObject().put("id","abc_123").put("type","accident").put("lon",-9.125d).put("lat",38.72d)
            .put("status","unconfirmed").put("createdAt",now-1000).put("expiresAt",now+3599000);
        JSONObject expired=new JSONObject(good.toString()).put("id","old").put("createdAt",now-4000000).put("expiresAt",now-400000);
        JSONObject iso=new JSONObject(good.toString()).put("id","iso").put("createdAt",java.time.Instant.ofEpochMilli(now-1000).toString())
            .put("expiresAt",java.time.Instant.ofEpochMilli(now+3599000).toString());
        status=200;
        body="{\"reports\":["+good+","+expired+","+iso+",{}]}";
        if(CommunityService.fetch("https://test.example",-10,38,-8,39,now).size()!=2||
            !"/api/community/reports".equals(call.getURL().getPath())||!call.getURL().getQuery().startsWith("bbox="))
            throw new AssertionError("GET filtering or contract");
        status=201;body="{\"report\":"+good+"}";
        if(!"abc_123".equals(CommunityService.submit("https://test.example","accident",-9.125,38.72).id))
            throw new AssertionError("POST response");
        JSONObject sent=new JSONObject(call.sent.toString("UTF-8"));
        if(!"POST".equals(call.getRequestMethod())||!"https://test.example".equals(call.getRequestProperty("Origin"))||
            !sent.getBoolean("consent")||sent.length()!=4||sent.getDouble("lon")!=-9.125)
            throw new AssertionError("POST contract, consent or PII");
        for(int code:new int[]{422,429,503}){
            status=code;
            try{CommunityService.submit("https://test.example","jam",-9.125,38.72);throw new AssertionError("HTTP "+code);}
            catch(CommunityService.ApiError error){if(error.status!=code)throw error;}
        }
        try{CommunityService.submit("https://test.example","unknown",-9.125,38.72);throw new AssertionError("Unsupported type");}
        catch(IOException expected){}
        System.out.println("Community mock: GET, POST consent, expiration, errors and payload passed.");
    }
}
