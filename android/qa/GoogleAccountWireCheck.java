package pt.ignispyro.drive;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.cert.Certificate;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

public final class GoogleAccountWireCheck {
    private static int status=201,checks,calls;
    private static String wire;
    private static Stub call;
    private static final long NOW=1_800_000_000L;
    private static final String BASE="https://drive-qa.ignispyro.pt", GOOGLE_CLIENT_FIXTURE="123456789012-fictionalSampleClientAbcd.apps.googleusercontent.com";
    private static final String ONE="TokenOfFixtureAccountOneOnly_01",TWO="TokenOfFixtureAccountTwoOnly_02";
    private static final String NONCE="nonce_fixture_0123456789abcdefgh",ID="challenge_fixture_0123456789abcde";
    private static final String GOOGLE_TOKEN="fakeHeader.fakePayload.fakeSignature"; // No actual token.
    static void yes(boolean yes,String name){if(!yes)throw new AssertionError(name);checks++;}
    static final class Stub extends HttpsURLConnection {
        final ByteArrayOutputStream sent=new ByteArrayOutputStream();
        boolean disconnected;
        Stub(URL url){super(url);}
        public void connect(){}
        public void disconnect(){disconnected=true;}
        public boolean usingProxy(){return false;}
        public String getCipherSuite(){return "unused";}
        public Certificate[] getLocalCertificates(){return null;}
        public Certificate[] getServerCertificates(){return null;}
        public int getResponseCode(){return status;}
        public InputStream getErrorStream(){return getInputStream();}
        public InputStream getInputStream(){return new ByteArrayInputStream(wire.getBytes(StandardCharsets.UTF_8));}
        public OutputStream getOutputStream(){return sent;}
    }
    private static JSONObject request()throws Exception{return new JSONObject(call.sent.toString("UTF-8"));}
    private static String accepted(String token,long expiry)throws Exception{
        return new JSONObject().put("accessToken",token).put("tokenType","Bearer").put("authenticated",true).put("expiresAt",expiry).toString();
    }
    public static void main(String[] args)throws Exception{
        URL.setURLStreamHandlerFactory(s->"https".equals(s)?new URLStreamHandler(){
            protected URLConnection openConnection(URL u){calls++;return call=new Stub(u);}
        }:null);
        try{GoogleSessionService.challenge(BASE,"",NOW);throw new AssertionError("not fail closed");}
        catch(GoogleSessionService.Error e){yes(e.status==404&&calls==0,"no client ID, no login request");}
        try{GoogleSessionService.challenge("https://lookalike.example",GOOGLE_CLIENT_FIXTURE,NOW);throw new AssertionError("wrong host");}
        catch(GoogleSessionService.Error e){yes(e.status==503&&calls==0,"official origin only");}
        wire=new JSONObject().put("challengeId",ID).put("nonce",NONCE).put("expiresAt",NOW+300).toString();
        var challenge=GoogleSessionService.challenge(BASE,GOOGLE_CLIENT_FIXTURE,NOW);
        yes(NONCE.equals(challenge.nonce)&&challenge.usable(NOW)&&!challenge.usable(NOW+300),"server nonce and bounded deadline");
        yes(request().length()==1&&request().getString("client").equals("android")&&call.getURL().getPath().endsWith("/challenge"),"challenge carries client kind only");
        yes(!call.getInstanceFollowRedirects()&&call.disconnected,"no redirect or leaked connection");
        yes(call.getRequestProperty("Origin")==null,"native challenge does not set browser Origin");
        final int before=calls;
        try{GoogleSessionService.exchange(BASE,challenge,GOOGLE_TOKEN,NOW+301);throw new AssertionError("expired challenge sent");}
        catch(GoogleSessionService.Error e){yes(e.status==400&&calls==before,"no exchange after nonce expiry");}
        try{GoogleSessionService.exchange(BASE,challenge,"malformed",NOW);throw new AssertionError("malformed token sent");}
        catch(GoogleSessionService.Error e){yes(e.status==400&&calls==before,"shape guard, not authentication");}
        status=201;wire=accepted(ONE,NOW+1800);
        var a=GoogleSessionService.exchange(BASE,challenge,GOOGLE_TOKEN,NOW);
        JSONObject request=request();
        yes(request.length()==3&&request.getString("challengeId").equals(ID)&&request.getString("idToken").equals(GOOGLE_TOKEN)&&request.getString("client").equals("android"),"ID token sent only to exchange");
        yes(a.usable(NOW)&&!a.usable(NOW+1800)&&a.token.equals(ONE),"short real relying-party token required");
        yes(call.getRequestProperty("Origin")==null,"native session does not set browser Origin");
        status=200;
        try{GoogleSessionService.exchange(BASE,challenge,GOOGLE_TOKEN,NOW);throw new AssertionError("incorrect success");}
        catch(GoogleSessionService.Error e){yes(e.status==200&&GoogleQaDiagnostic.http("exchange",e).equals("exchange.http_200"),"only 201 session accepted and unanticipated 200 visible");}
        status=401;wire="{\"error\":\"invalid_google_credential\"}";
        try{GoogleSessionService.exchange(BASE,challenge,GOOGLE_TOKEN,NOW);throw new AssertionError("credential rejected");}
        catch(GoogleSessionService.Error e){yes(GoogleQaDiagnostic.http("exchange",e).equals("exchange.http_401.invalid_google_credential"),"allowlisted worker reason");}
        wire="{\"error\":\"raw unexpected provider payload\"}";
        try{GoogleSessionService.exchange(BASE,challenge,GOOGLE_TOKEN,NOW);throw new AssertionError("credential rejected");}
        catch(GoogleSessionService.Error e){yes(GoogleQaDiagnostic.http("exchange",e).equals("exchange.http_401"),"drop unknown reason");}
        yes(GoogleQaDiagnostic.credential("unexpected private text").equals("credential.other"),"drop unknown credential class");
        status=200;
        status=201;
        byte[] envelope=a.privateEnvelope();
        JSONObject privateData=new JSONObject(new String(envelope,StandardCharsets.UTF_8));
        yes(privateData.length()==2&&!privateData.has("idToken")&&!privateData.has("accountId")&&privateData.getString("accessToken").equals(ONE),"vault payload excludes Google token and account");
        var restored=GoogleSessionService.Session.fromVault(envelope,NOW);
        yes(restored.token.equals(ONE)&&restored.usable(NOW),"restore exact opaque Drive credential");
        try{GoogleSessionService.Session.fromVault(envelope,NOW+1800);throw new AssertionError("restored expired token");}
        catch(GoogleSessionService.Error e){yes(true,"reject expired stored token");}
        for(String invalid:new String[]{accepted(ONE,NOW+9999),accepted("bad\r\nheader",NOW+1800),
            accepted(ONE,NOW+1800).replace("\"Bearer\"","\"other\"")}){
            wire=invalid;
            try{GoogleSessionService.exchange(BASE,challenge,GOOGLE_TOKEN,NOW);throw new AssertionError("invalid session accepted");}
            catch(GoogleSessionService.Error e){yes(e.status==502&&GoogleQaDiagnostic.http("exchange",e).equals("exchange.http_502.session_schema"),"malformed acknowledgement rejected");}
        }
        wire=accepted(TWO,NOW+1800);
        var b=GoogleSessionService.exchange(BASE,challenge,GOOGLE_TOKEN,NOW);
        yes(!b.token.equals(restored.token),"second synthetic account session stays distinct");
        status=200;wire="{\"authenticated\":true}";
        yes(GoogleSessionService.status(BASE,b,NOW)&&call.sent.size()==0&&("Bearer "+TWO).equals(call.getRequestProperty("Authorization")),"status sends only own Drive bearer");
        int c=calls;
        yes(!GoogleSessionService.status(BASE,b,NOW+1800)&&calls==c,"no status call after client expiry");
        wire="{\"signedOut\":true}";
        GoogleSessionService.revoke(BASE,b);
        yes(call.getURL().getPath().endsWith("/logout")&&call.getRequestMethod().equals("POST")&&call.sent.size()==0&&
            ("Bearer "+TWO).equals(call.getRequestProperty("Authorization")),"logout only own Drive bearer");
        var epoch=new GoogleAccountPolicy.Epoch();
        long old=epoch.current();epoch.newSession();
        yes(!epoch.isCurrent(old)&&epoch.isCurrent(epoch.current()),"stale response cannot cross session change");
        for(int code:new int[]{401,403,404,429,503,302}){
            status=code;
            try{GoogleSessionService.challenge(BASE,GOOGLE_CLIENT_FIXTURE,NOW);throw new AssertionError("failed auth accepted");}
            catch(GoogleSessionService.Error e){yes(e.status==code&&call.disconnected,"reject failure "+code);}
        }
        yes(GoogleQaDiagnostic.http("exchange",new java.net.UnknownHostException("private host omitted")).equals("exchange.dns")," DNS label no raw exception");
        yes(GoogleQaDiagnostic.http("exchange",new javax.net.ssl.SSLException("private metadata omitted")).equals("exchange.tls")," TLS label no raw exception");
        yes(GoogleQaDiagnostic.http("exchange",new GoogleSessionService.Error(415)).equals("exchange.http_415"),"unexpected numeric statuses diagnosed");
        System.out.println("Google auth nonce, token boundaries, expiry, logout and mock HTTPS: "+checks+" checks passed");
    }
}
