package pt.ignispyro.drive;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONArray;
import org.json.JSONObject;
import org.maplibre.geojson.Feature;
import org.maplibre.geojson.Point;

final class OfficialFires {
    static final class Result {
        final String state, checkedAt;
        final List<Feature> features;
        Result(String s,String date,List<Feature> points){state=s;checkedAt=date;features=points;}
    }
    static Result unavailable(){return new Result("unavailable","",new ArrayList<>());}
    static Result fetch(String base)throws Exception{
        if(!RouteService.isValidBase(base))return unavailable();
        HttpsURLConnection http=(HttpsURLConnection)new URL(base.replaceAll("/+$","")+"/api/fires/official").openConnection();
        http.setConnectTimeout(5000);http.setReadTimeout(8000);http.setInstanceFollowRedirects(false);http.setUseCaches(false);
        http.setRequestProperty("Accept","application/geo+json, application/json");
        try{
            if(http.getResponseCode()!=200)return unavailable();
            try(InputStream input=http.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buf=new byte[4096];for(int n;(n=input.read(buf))!=-1;){
                    if(out.size()+n>1000000)return unavailable();out.write(buf,0,n);
                }
                return parse(new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8)),System.currentTimeMillis());
            }
        }finally{http.disconnect();}
    }
    static Result parse(JSONObject data,long now){
        String status=data.optString("status"), checked=data.optString("checkedAt");
        if(!"FeatureCollection".equals(data.optString("type"))||!"Fogos.pt".equals(data.optString("attribution"))||
            !("available".equals(status)||"partial".equals(status)))return unavailable();
        long stamp=SnapshotFires.parseTime(checked);
        if(stamp<=0||stamp>now+5*60_000L||now-stamp>3*60_000L)return unavailable();
        JSONArray input=data.optJSONArray("features");
        if(input==null)return unavailable();
        List<Feature> output=new ArrayList<>();
        for(int i=0;i<Math.min(800,input.length());i++){
            JSONObject row=input.optJSONObject(i);
            if(row==null||!"Feature".equals(row.optString("type")))continue;
            JSONObject p=row.optJSONObject("properties"),g=row.optJSONObject("geometry");
            if(p==null||g==null||!"reported_rural_fire".equals(p.optString("kind"))||
                !"reported_incident_location".equals(p.optString("locationType"))||!"Point".equals(g.optString("type")))continue;
            JSONArray xy=g.optJSONArray("coordinates");
            if(xy==null||xy.length()!=2)continue;
            double lon=xy.optDouble(0),lat=xy.optDouble(1);
            if(!(lon>=-32&&lon<=5&&lat>=27&&lat<=45))continue;
            Feature f=Feature.fromGeometry(Point.fromLngLat(lon,lat));
            String label=p.optString("statusLabel","").replaceAll("[\\p{Cntrl}\\p{Cf}]","");
            f.addStringProperty("statusLabel",label.length()>90?label.substring(0,90):label);
            String at=p.optString("updatedAt");
            if(SnapshotFires.parseTime(at)>0)f.addStringProperty("utc",at.substring(0,19).replace('T',' '));
            output.add(f);
        }
        return new Result(input.length()>800?"partial":status,checked.substring(0,19).replace('T',' '),output);
    }
}
