package pt.ignispyro.drive;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Unwired transport for an eventual first-party auth flow. Never derives an account ID or logs a
 * token or a place. Callers must explicitly enable sync and obtain a scoped token through the
 * production identity provider before any call. No automatic retry.
 */
final class FavoriteSyncService {
    static final class Snapshot {
        final long revision;
        private final String encoded;
        Snapshot(long revision,FavoriteBook book){
            if(!validRevision(revision)||book==null)throw new IllegalArgumentException("Invalid snapshot");
            this.revision=revision;encoded=book.encode();
        }
        FavoriteBook book(){return FavoriteBook.decode(encoded);}
    }
    static final class Failure extends IOException {
        private static final long serialVersionUID=1L;
        final int status;
        final Snapshot current;
        Failure(int status){this(status,null);}
        Failure(int status,Snapshot current){super("Favourite sync request not accepted");this.status=status;this.current=current;}
    }
    private FavoriteSyncService(){}
    private static boolean validRevision(long token){
        return token>=0&&token<=9_007_199_254_740_991L;
    }
    static Snapshot read(String base,String accessToken,boolean enabled)throws Exception{
        return request("GET",base,accessToken,enabled,null);
    }
    static Snapshot write(String base,String accessToken,long revision,FavoriteBook book,boolean consent)throws Exception{
        if(!consent)throw new Failure(412);
        if(!validRevision(revision)||book==null)throw new Failure(400);
        return request("PUT",base,accessToken,true,new JSONObject().put("revision",revision)
            .put("slots",exportSlots(book)).put("consent",true));
    }
    static Snapshot deleteCloud(String base,String accessToken,long revision,boolean confirmed)throws Exception{
        if(!confirmed)throw new Failure(412);
        if(!validRevision(revision))throw new Failure(400);
        return request("DELETE",base,accessToken,true,new JSONObject().put("revision",revision));
    }
    private static JSONArray exportSlots(FavoriteBook book)throws Exception{
        JSONArray slots=new JSONArray();
        for(FavoriteBook.Place place:book.places())
            slots.put(new JSONObject().put("slot",place.slot).put("name",place.name).put("lon",place.lon).put("lat",place.lat));
        return slots;
    }
    private static Snapshot request(String method,String base,String token,boolean allowed,JSONObject data)throws Exception{
        if(!allowed)throw new Failure(412);
        if(!RouteService.isValidBase(base)||!"https://drive-qa.ignispyro.pt".equals(base.replaceAll("/+$","")))
            throw new Failure(503);
        if(token==null||token.length()>8192||!token.matches("[A-Za-z0-9._~+/\\-]+=*"))throw new Failure(401);
        String origin=base.replaceAll("/+$","");
        HttpURLConnection conn=(HttpURLConnection)new URL(origin+"/api/favorites").openConnection();
        conn.setConnectTimeout(5000);conn.setReadTimeout(6000);conn.setInstanceFollowRedirects(false);
        conn.setRequestMethod(method);conn.setUseCaches(false);
        conn.setRequestProperty("Authorization","Bearer "+token);
        conn.setRequestProperty("Accept","application/json");
        conn.setRequestProperty("Origin",origin);
        try{
            if(data!=null){
                byte[] payload=data.toString().getBytes(StandardCharsets.UTF_8);
                conn.setDoOutput(true);conn.setRequestProperty("Content-Type","application/json; charset=utf-8");
                conn.setFixedLengthStreamingMode(payload.length);
                try(OutputStream out=conn.getOutputStream()){out.write(payload);}
            }
            int status=conn.getResponseCode();
            if(status==409){
                try(InputStream input=conn.getErrorStream()){
                    if(input==null)throw new Failure(409);
                    JSONObject conflict=readJson(input);
                    throw new Failure(409,parse(conflict));
                }
            }
            if(status!=200)throw new Failure(status);
            try(InputStream input=conn.getInputStream()){return parse(readJson(input));}
        }finally{conn.disconnect();}
    }
    private static JSONObject readJson(InputStream input)throws Exception{
        try(ByteArrayOutputStream out=new ByteArrayOutputStream()){
            int length=0;byte[] chunk=new byte[512];
            for(int n;(n=input.read(chunk))!=-1;){
                length+=n;if(length>8192)throw new Failure(502);
                out.write(chunk,0,n);
            }
            try{return new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));}
            catch(org.json.JSONException e){throw new Failure(502);}
        }
    }
    static Snapshot parse(JSONObject data)throws Exception{
        Object revision=data.opt("revision"); JSONArray slots=data.optJSONArray("slots");
        if(!(revision instanceof Number)||slots==null||slots.length()>FavoriteBook.CAPACITY)throw new Failure(502);
        long version=((Number)revision).longValue();
        if(!validRevision(version)||((Number)revision).doubleValue()!=version)throw new Failure(502);
        FavoriteBook book=new FavoriteBook();
        for(int i=0;i<slots.length();i++){
            JSONObject row=slots.optJSONObject(i);
            if(row==null)throw new Failure(502);
            Object slot=row.opt("slot"),name=row.opt("name"),lon=row.opt("lon"),lat=row.opt("lat");
            if(!(slot instanceof Number)||!(name instanceof String)||!(lon instanceof Number)||!(lat instanceof Number))throw new Failure(502);
            double j=((Number)slot).doubleValue();
            if(j<0||j>=FavoriteBook.CAPACITY||j!=Math.floor(j)||book.get((int)j)!=null||!name.equals(FavoriteBook.name((String)name))||
                !book.put((int)j,(String)name,((Number)lon).doubleValue(),((Number)lat).doubleValue()))throw new Failure(502);
        }
        return new Snapshot(version,book);
    }
}
