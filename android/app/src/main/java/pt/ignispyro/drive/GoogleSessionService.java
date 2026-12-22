package pt.ignispyro.drive;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

/** Auth exchange for a verified first-party origin. Never persists or logs a Google ID token. */
final class GoogleSessionService {
    static final class Error extends IOException {
        private static final long serialVersionUID=1L;
        final int status;
        final String reason;
        Error(int code){this(code,"");}
        Error(int code,String reason){super("Drive sign-in not completed");status=code;this.reason=reason;}
    }
    static final class Challenge {
        final String id,nonce;
        final long expiry;
        private Challenge(String id,String nonce,long expiry){this.id=id;this.nonce=nonce;this.expiry=expiry;}
        boolean usable(long now){return now>0&&expiry>now;}
    }
    static final class Session {
        final String token;
        final long expiry;
        private Session(String token,long expiry){this.token=token;this.expiry=expiry;}
        boolean usable(long now){return now>0&&expiry>now&&expiry-now<=1860;}
        byte[] privateEnvelope()throws Exception{
            return new JSONObject().put("accessToken",token).put("expiresAt",expiry).toString().getBytes(StandardCharsets.UTF_8);
        }
        static Session fromVault(byte[] bytes,long now)throws Exception{
            if(bytes==null||bytes.length==0||bytes.length>4096)throw new Error(401);
            JSONObject json=new JSONObject(new String(bytes,StandardCharsets.UTF_8));
            return buildSession(json,now);
        }
    }
    private GoogleSessionService(){}
    private static Session buildSession(JSONObject json,long now)throws Exception{
        Object token=json.opt("accessToken");long expires=expiry(json,now,1860);
        if(!(token instanceof String)||!GoogleAccountPolicy.driveToken((String)token))throw new Error(502);
        return new Session((String)token,expires);
    }
    static Challenge challenge(String base,String clientId,long now)throws Exception{
        if(!GoogleAccountPolicy.clientId(clientId))throw new Error(404);
        JSONObject result=call(base,"POST","challenge",new JSONObject().put("client","android"),null,201);
        Object id=result.opt("challengeId"),nonce=result.opt("nonce");long expires=expiry(result,now,900);
        if(!(id instanceof String)||!(nonce instanceof String)||!GoogleAccountPolicy.challengeValue((String)id)||
            !GoogleAccountPolicy.challengeValue((String)nonce))throw new Error(502);
        return new Challenge((String)id,(String)nonce,expires);
    }
    static Session exchange(String base,Challenge challenge,String googleIdToken,long now)throws Exception{
        if(challenge==null||!challenge.usable(now)||!GoogleAccountPolicy.idTokenShape(googleIdToken))throw new Error(400);
        JSONObject result=call(base,"POST","session",new JSONObject().put("client","android")
            .put("challengeId",challenge.id).put("idToken",googleIdToken),null,201);
        if(!Boolean.TRUE.equals(result.opt("authenticated"))||!"Bearer".equals(result.optString("tokenType")))throw new Error(502,"session_schema");
        try{return buildSession(result,now);}catch(Error invalid){throw new Error(502,"session_schema");}
    }
    static boolean status(String base,Session session,long now)throws Exception{
        if(session==null||!session.usable(now))return false;
        return Boolean.TRUE.equals(call(base,"GET","status",null,session.token,200).opt("authenticated"));
    }
    static void revoke(String base,Session session)throws Exception{
        if(session==null)return;
        if(!Boolean.TRUE.equals(call(base,"POST","logout",null,session.token,200).opt("signedOut")))throw new Error(502);
    }
    private static long expiry(JSONObject data,long now,long max)throws Exception{
        Object field=data.opt("expiresAt");
        if(!(field instanceof Number)||now<=0)throw new Error(502);
        Number value=(Number)field;long time=value.longValue();
        if(value.doubleValue()!=time||time<=now||time-now>max)throw new Error(502);
        return time;
    }
    private static String safeReason(HttpURLConnection conn){
        try(InputStream in=conn.getErrorStream();ByteArrayOutputStream data=new ByteArrayOutputStream()){
            if(in==null)return "";
            byte[] buf=new byte[128];
            for(int count;(count=in.read(buf))!=-1;){
                if(data.size()+count>512)return "";
                data.write(buf,0,count);
            }
            String label=new JSONObject(new String(data.toByteArray(),StandardCharsets.UTF_8)).optString("error");
            switch(label){
                case "not_available":case "origin":case "client":case "invalid_request":case "rate_limit":
                case "challenge_expired":case "invalid_google_credential":case "unavailable":return label;
                default:return "";
            }
        }catch(Exception ignored){return "";}
    }
    private static JSONObject call(String base,String verb,String path,JSONObject body,String token,int expected)throws Exception{
        if(!GoogleAccountPolicy.firstParty(base))throw new Error(503);
        if(token!=null&&!GoogleAccountPolicy.driveToken(token))throw new Error(401);
        String origin=base.replaceAll("/+$","");
        HttpURLConnection conn=(HttpURLConnection)new URL(origin+"/api/auth/google/"+path).openConnection();
        conn.setConnectTimeout(5000);conn.setReadTimeout(6000);conn.setInstanceFollowRedirects(false);
        conn.setRequestMethod(verb);conn.setUseCaches(false);
        conn.setRequestProperty("Accept","application/json");
        if(token!=null)conn.setRequestProperty("Authorization","Bearer "+token);
        try{
            if(body!=null){
                byte[] bytes=body.toString().getBytes(StandardCharsets.UTF_8);
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type","application/json; charset=utf-8");
                conn.setFixedLengthStreamingMode(bytes.length);
                try(OutputStream out=conn.getOutputStream()){out.write(bytes);}
                finally{java.util.Arrays.fill(bytes,(byte)0);}
            }
            int code=conn.getResponseCode();
            if(code!=expected)throw new Error(code, safeReason(conn));
            try(InputStream input=conn.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                int size=0;byte[] chunk=new byte[512];
                for(int n;(n=input.read(chunk))!=-1;){
                    size+=n;if(size>4096)throw new Error(502);
                    out.write(chunk,0,n);
                }
                try{return new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));}
                catch(org.json.JSONException unused){throw new Error(502);}
            }
        }finally{conn.disconnect();}
    }
}
