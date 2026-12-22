package pt.ignispyro.drive;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

/** Read-only request. No cookies, credentials, query, GPS, device attributes or installation. */
final class AndroidUpdateWire {
    private AndroidUpdateWire(){}
    static JSONObject fetch(String origin)throws Exception{
        if(!AndroidUpdateManifest.validOrigin(origin))throw new IOException("Invalid update origin");
        HttpURLConnection conn=(HttpURLConnection)new URL(origin+AndroidUpdateManifest.MANIFEST).openConnection();
        conn.setConnectTimeout(4000);conn.setReadTimeout(5000);
        conn.setRequestMethod("GET");conn.setInstanceFollowRedirects(false);conn.setUseCaches(false);
        conn.setRequestProperty("Accept","application/json");
        conn.setRequestProperty("Cache-Control","no-cache");
        conn.setRequestProperty("User-Agent","IGNISPYRO-Drive-Update");
        try{
            if(conn.getResponseCode()!=200)throw new IOException("Update metadata unavailable");
            try(InputStream in=conn.getInputStream();ByteArrayOutputStream data=new ByteArrayOutputStream()){
                byte[] chunk=new byte[512];int length=0;
                for(int n;(n=in.read(chunk))!=-1;){
                    length+=n;if(length>8192)throw new IOException("Update metadata exceeds limit");
                    data.write(chunk,0,n);
                }
                return new JSONObject(new String(data.toByteArray(),StandardCharsets.UTF_8));
            }
        }finally{conn.disconnect();}
    }
}
