package pt.ignispyro.drive;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.IOException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONArray;
import org.json.JSONObject;

final class CommunityService {
    static final class ApiError extends IOException {
        private static final long serialVersionUID=1L;
        final int status;
        ApiError(int code){super("HTTP "+code);status=code;}
    }
    static final class Report {
        final String id,type;
        final double lon,lat;
        final long created,expires;
        Report(String id,String t,double lon,double lat,long at,long end){
            this.id=id;type=t;this.lon=lon;this.lat=lat;created=at;expires=end;
        }
    }
    static boolean kind(String type){
        return "accident".equals(type)||"closure".equals(type)||"hazard".equals(type)||"jam".equals(type)
            ||"slow".equals(type)||"shoulder_vehicle".equals(type);
    }
    static boolean covered(double lon,double lat){
        return lon>=-32&&lon<=5&&lat>=27&&lat<=45;
    }
    static List<Report> fetch(String base,double w,double s,double e,double n,long now) throws Exception {
        if(!(covered(w,s)&&covered(e,n)&&w<e&&s<n))throw new IOException("Invalid area");
        String bbox=String.format(Locale.ROOT,"%.5f,%.5f,%.5f,%.5f",w,s,e,n);
        return parseReports(request(base,"?bbox="+bbox,null),now);
    }
    static Report submit(String base,String type,double lon,double lat) throws Exception{
        if(!kind(type)||!covered(lon,lat))throw new IOException("Invalid report");
        JSONObject data=new JSONObject().put("type",type).put("lon",lon).put("lat",lat).put("consent",true);
        JSONObject result=request(base,"",data);
        Report report=parse(result.getJSONObject("report"),System.currentTimeMillis());
        if(report==null)throw new IOException("Invalid response");
        return report;
    }
    private static JSONObject request(String base,String query,JSONObject data) throws Exception{
        if(!RouteService.isValidBase(base))throw new IOException("Unconfigured");
        String origin=base.replaceAll("/+$","");
        HttpsURLConnection http=(HttpsURLConnection)new URL(origin+"/api/community/reports"+query).openConnection();
        http.setConnectTimeout(5000);http.setReadTimeout(7000);
        http.setInstanceFollowRedirects(false);http.setUseCaches(false);
        http.setRequestProperty("Accept","application/json");
        try {
            if(data!=null){
                http.setRequestMethod("POST");http.setDoOutput(true);
                http.setRequestProperty("Origin",origin);
                http.setRequestProperty("Content-Type","application/json");
                byte[] raw=data.toString().getBytes(StandardCharsets.UTF_8);
                http.setFixedLengthStreamingMode(raw.length);
                try(OutputStream out=http.getOutputStream()){out.write(raw);}
            }
            int code=http.getResponseCode();
            if(code!=200&&(data==null||code!=201))throw new ApiError(code);
            try(InputStream in=http.getInputStream(); ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buf=new byte[4096];
                for(int n;(n=in.read(buf))!=-1;){if(out.size()+n>131072)throw new IOException("Report response too large");out.write(buf,0,n);}
                return new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));
            }
        }finally{http.disconnect();}
    }
    static List<Report> parseReports(JSONObject data,long now)throws Exception{
        List<Report> result=new ArrayList<>();
        JSONArray reports=data.getJSONArray("reports");
        for(int i=0;i<reports.length()&&result.size()<150;i++){
            Report r=parse(reports.optJSONObject(i),now);
            if(r!=null)result.add(r);
        }
        return result;
    }
    private static Report parse(JSONObject row,long now){
        if(row==null||!"unconfirmed".equals(row.optString("status")))return null;
        String id=row.optString("id"), type=row.optString("type");
        double lon=row.optDouble("lon"),lat=row.optDouble("lat");
        long start=time(row.opt("createdAt")), end=time(row.opt("expiresAt"));
        if(!id.matches("[A-Za-z0-9_-]{1,90}")||!kind(type)||!covered(lon,lat)||start<=0||
            start>now+300000||end<=now||end<start||end-start>3660000)return null;
        return new Report(id,type,lon,lat,start,end);
    }
    private static long time(Object raw){
        if(raw instanceof Number)return ((Number)raw).longValue();
        if(!(raw instanceof String))return 0;
        String value=(String)raw;
        if(!value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}(\\.[0-9]{3})?Z"))return 0;
        try{
            SimpleDateFormat parser=new SimpleDateFormat(value.length()==24?"yyyy-MM-dd'T'HH:mm:ss.SSS'Z'":"yyyy-MM-dd'T'HH:mm:ss'Z'",Locale.ROOT);
            parser.setTimeZone(TimeZone.getTimeZone("UTC"));parser.setLenient(false);
            return parser.parse(value).getTime();
        }catch(Exception e){return 0;}
    }
}
