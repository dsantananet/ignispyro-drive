package pt.ignispyro.drive;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

/** Only an allowlisted style ID crosses the wire; the token is an existing Drive session. */
final class AvatarSyncService {
    static final int NONE=-1;
    private static final String[] IDS={"compass","flame","mountain","driver","fox","night"};
    private AvatarSyncService(){}
    static String id(int value){if(value<0||value>=IDS.length)throw new IllegalArgumentException("Invalid avatar style");return IDS[value];}
    static int style(String id){for(int i=0;i<IDS.length;i++)if(IDS[i].equals(id))return i;return NONE;}
    static String encode(int selected)throws Exception{return new JSONObject().put("avatar",id(selected)).toString();}
    static int read(String base,String accessToken)throws Exception{return request(base,accessToken,null);}
    static int write(String base,String accessToken,int selected)throws Exception{
        int stored=request(base,accessToken,encode(selected));
        if(stored!=selected)throw new IOException("Avatar response not accepted");
        return stored;
    }
    static int parse(String response)throws Exception{
        JSONObject obj=new JSONObject(response);
        if(obj.length()!=1||!obj.has("avatar"))throw new IOException("Invalid avatar response");
        Object avatar=obj.opt("avatar");
        if(avatar==JSONObject.NULL)return NONE;
        if(!(avatar instanceof String)||style((String)avatar)==NONE)throw new IOException("Unknown avatar");
        return style((String)avatar);
    }
    private static int request(String base,String token,String body)throws Exception{
        if(!GoogleAccountPolicy.firstParty(base)||token==null||token.length()>8192||
                !token.matches("[A-Za-z0-9._~+/\\-]+=*"))throw new IOException("Avatar session unavailable");
        HttpURLConnection conn=(HttpURLConnection)new URL(base.replaceAll("/+$","")+"/api/profile/avatar").openConnection();
        conn.setConnectTimeout(5000);conn.setReadTimeout(6000);conn.setInstanceFollowRedirects(false);
        conn.setRequestMethod(body==null?"GET":"PUT");conn.setUseCaches(false);
        conn.setRequestProperty("Authorization","Bearer "+token);
        conn.setRequestProperty("Accept","application/json");
        try{
            if(body!=null){
                byte[] payload=body.getBytes(StandardCharsets.UTF_8);
                conn.setDoOutput(true);conn.setRequestProperty("Content-Type","application/json");
                conn.setFixedLengthStreamingMode(payload.length);
                try(OutputStream out=conn.getOutputStream()){out.write(payload);}
            }
            if(conn.getResponseCode()!=200)throw new IOException("Avatar sync unavailable");
            try(InputStream in=conn.getInputStream();ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
                byte[] chunk=new byte[128];
                for(int n;(n=in.read(chunk))!=-1;){
                    if(bytes.size()+n>1024)throw new IOException("Avatar response too large");
                    bytes.write(chunk,0,n);
                }
                return parse(new String(bytes.toByteArray(),StandardCharsets.UTF_8));
            }
        }finally{conn.disconnect();}
    }
}