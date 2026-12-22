package pt.ignispyro.drive;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import org.json.JSONArray;
import org.json.JSONObject;

/** Explicit address search using only the configured first-party HTTPS service. */
final class AddressService {
    static final class Error extends IOException {
        private static final long serialVersionUID=1L;
        final int status;
        Error(int code){super("Address lookup not available");status=code;}
    }
    private AddressService(){}
    static ArrayList<LocalitySearch.Hit> fetch(String base,String query,boolean english)throws Exception{
        if(!RouteService.isValidBase(base))throw new Error(503);
        String clean=IncidentCatalog.cleanText(query,120);
        if(!publicQuery(clean))throw new Error(400);
        String origin=base.replaceAll("/+$","");
        HttpURLConnection conn=(HttpURLConnection)new URL(origin+"/api/geocode").openConnection();
        conn.setConnectTimeout(6000);conn.setReadTimeout(6000);conn.setInstanceFollowRedirects(false);
        conn.setRequestMethod("POST");conn.setDoOutput(true);conn.setUseCaches(false);
        conn.setRequestProperty("Accept","application/json");
        conn.setRequestProperty("Content-Type","application/json; charset=utf-8");
        conn.setRequestProperty("Origin",origin);
        byte[] body=new JSONObject().put("query",clean).put("language",english?"en-GB":"pt-PT").put("publicSearch",true)
            .toString().getBytes(StandardCharsets.UTF_8);
        conn.setFixedLengthStreamingMode(body.length);
        try{
            try(OutputStream out=conn.getOutputStream()){out.write(body);}
            int status=conn.getResponseCode();
            if(status!=200)throw new Error(status);
            try(InputStream input=conn.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buf=new byte[512];int length=0;
                for(int n;(n=input.read(buf))!=-1;){
                    length+=n;if(length>32768)throw new Error(502);
                    out.write(buf,0,n);
                }
                return parse(new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8)));
            }
        }finally{conn.disconnect();}
    }
    static boolean publicQuery(String query){
        if(query==null||query.length()<3||query.length()>120||SearchPoint.looksLikeCoordinates(query))return false;
        String lower=query.toLowerCase(java.util.Locale.ROOT);
        if(lower.contains("@")||lower.contains("://")||lower.contains("www."))return false;
        for(int i=0;i<query.length();){
            int c=query.codePointAt(i);i+=Character.charCount(c);
            if(Character.isDigit(c))return false;
        }
        return true;
    }
    static ArrayList<LocalitySearch.Hit> parse(JSONObject json)throws Exception{
        if(!"osm".equals(json.optString("provider")))throw new Error(502);
        JSONArray rows=json.optJSONArray("results");
        if(rows==null)throw new Error(502);
        ArrayList<LocalitySearch.Hit> hits=new ArrayList<>();
        HashSet<String> seen=new HashSet<>();
        for(int i=0;i<rows.length()&&i<30&&hits.size()<10;i++){
            JSONObject row=rows.optJSONObject(i);if(row==null)continue;
            String label=IncidentCatalog.cleanText(row.optString("label",""),140);
            SearchPoint p=SearchPoint.of(row.optDouble("lat"),row.optDouble("lon"));
            if(p==null||label.isEmpty()||!seen.add(label+"\n"+p.formatted()))continue;
            hits.add(new LocalitySearch.Hit(label,p));
        }
        return hits;
    }
}
