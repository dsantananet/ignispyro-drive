package pt.ignispyro.drive;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONArray;
import org.json.JSONObject;
import org.maplibre.geojson.Feature;
import org.maplibre.geojson.Point;

final class SnapshotFires {
    private static final long MIN=60000, DAY=24*60*MIN;
    private static final int CAP=2500;
    enum State {FRESH,PARTIAL,UNAVAILABLE}
    static final class Result {
        final State state;
        final List<Feature> features;
        Result(State state,List<Feature> features){this.state=state;this.features=features;}
    }
    static Result unavailable(){return new Result(State.UNAVAILABLE,new ArrayList<>());}
    static Result fetch(String base)throws Exception{
        if(!RouteService.isValidBase(base))throw new IOException("Invalid FRP origin");
        HttpsURLConnection http=(HttpsURLConnection)new URL(base.replaceAll("/+$","")+
            "/api/fires/satellite").openConnection();
        http.setConnectTimeout(5000);http.setReadTimeout(8000);http.setUseCaches(false);
        http.setInstanceFollowRedirects(false);
        http.setRequestProperty("Accept","application/geo+json, application/json");
        try{
            if(http.getResponseCode()!=200)return unavailable();
            try(InputStream input=http.getInputStream(); ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buffer=new byte[4096];
                for(int n;(n=input.read(buffer))!=-1;){
                    if(out.size()+n>2500000)throw new IOException("FRP snapshot too large");
                    out.write(buffer,0,n);
                }
                return parse(new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8)),System.currentTimeMillis());
            }
        }finally{http.disconnect();}
    }
    static Result parse(JSONObject data,long now){
        String status=data.optString("status");
        if(!"FeatureCollection".equals(data.optString("type"))||
            !("available".equals(status)||"partial".equals(status)))return unavailable();
        long checked=parseTime(data.optString("checkedAt"));
        if(checked<=0||checked>now+5*MIN||now-checked>30*MIN)return unavailable();
        JSONArray sources=data.optJSONArray("sources"),input=data.optJSONArray("features");
        if(sources==null||input==null)return unavailable();
        Set<String> ready=new HashSet<>();
        boolean partial="partial".equals(status)||data.optBoolean("truncated")||input.length()>CAP;
        for(int i=0;i<sources.length();i++){
            JSONObject src=sources.optJSONObject(i);
            if(src==null||!"NASA FIRMS".equals(src.optString("provider")))continue;
            String name=src.optString("satellite");
            if(!allowed(name))continue;
            if("available".equals(src.optString("status")))ready.add(name);
            else partial=true;
            partial|=src.optBoolean("truncated");
        }
        if(ready.isEmpty())return unavailable();
        partial|=ready.size()<2;
        List<Feature> features=new ArrayList<>();
        for(int i=0;i<input.length()&&i<CAP;i++){
            JSONObject row=input.optJSONObject(i);
            if(row==null||!"Feature".equals(row.optString("type")))continue;
            JSONObject geo=row.optJSONObject("geometry"),p=row.optJSONObject("properties");
            if(geo==null||p==null||!"Point".equals(geo.optString("type"))||
                !"satellite_thermal_detection".equals(p.optString("kind"))||
                !"NASA FIRMS".equals(p.optString("provider"))||
                !Boolean.FALSE.equals(p.opt("confirmedIgnition")))continue;
            String satellite=p.optString("satellite"), confidence=p.optString("confidence");
            if(!ready.contains(satellite)||!("nominal".equals(confidence)||"high".equals(confidence)))continue;
            JSONArray xy=geo.optJSONArray("coordinates");
            if(xy==null||xy.length()!=2)continue;
            double lon=xy.optDouble(0),lat=xy.optDouble(1),power=p.optDouble("frpMW");
            if(!(lon>=-32&&lon<=5&&lat>=27&&lat<=45)||!(power>=0)||Double.isInfinite(power))continue;
            String date=p.optString("observedAt");
            long observation=parseTime(date);
            if(observation<=0||observation>now+5*MIN||now-observation>DAY)continue;
            Feature feature=Feature.fromGeometry(Point.fromLngLat(lon,lat));
            feature.addStringProperty("platform",satellite);
            feature.addNumberProperty("mw",power);
            feature.addNumberProperty("observation",observation);
            // The input is validated ISO UTC. Display an unambiguous UTC timestamp, without the trailing Z.
            feature.addStringProperty("dateUtc",date.substring(0,19).replace('T',' '));
            features.add(feature);
        }
        return new Result(partial?State.PARTIAL:State.FRESH,features);
    }
    private static boolean allowed(String name){return "NOAA-20".equals(name)||"NOAA-21".equals(name);}
    static long parseTime(String value){
        if(!value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}(\\.[0-9]{3})?Z"))return 0;
        try{
            SimpleDateFormat parser=new SimpleDateFormat(value.length()==24?"yyyy-MM-dd'T'HH:mm:ss.SSS'Z'":"yyyy-MM-dd'T'HH:mm:ss'Z'",Locale.ROOT);
            parser.setTimeZone(TimeZone.getTimeZone("UTC"));parser.setLenient(false);
            return parser.parse(value).getTime();
        }catch(Exception e){return 0;}
    }
}
