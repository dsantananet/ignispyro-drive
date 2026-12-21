package pt.ignispyro.drive;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONArray;
import org.json.JSONObject;

final class RouteService {
    static final class NoRoute extends IOException { private static final long serialVersionUID=1L; }
    static final class Result {
        final String geometry;
        final double distance,duration;
        final List<String> steps;
        final List<Progress.Point> path, maneuvers;
        Result(String g,double distance,double duration,List<String> steps,List<Progress.Point> path,List<Progress.Point> maneuvers) {
            geometry=g; this.distance=distance; this.duration=duration;
            this.steps=Collections.unmodifiableList(steps);
            this.path=Collections.unmodifiableList(path); this.maneuvers=Collections.unmodifiableList(maneuvers);
        }
    }
    static boolean isValidBase(String base) {
        try {
            URI uri = URI.create(base);
            return "https".equals(uri.getScheme()) && uri.getHost()!=null &&
                uri.getUserInfo()==null && uri.getQuery()==null && uri.getFragment()==null;
        } catch (RuntimeException error) { return false; }
    }
    static boolean inIberia(double lon,double lat) {
        return lon>=-10 && lon<=4 && lat>=35.8 && lat<=44;
    }
    static Result fetch(String base,double lon1,double lat1,double lon2,double lat2) throws Exception {
        if (!isValidBase(base) || !inIberia(lon1,lat1) || !inIberia(lon2,lat2)) throw new IOException("Invalid route request");
        String path=String.format(Locale.ROOT,"/route/v1/driving/%.6f,%.6f;%.6f,%.6f?overview=full&geometries=geojson&steps=true",
            lon1,lat1,lon2,lat2);
        HttpsURLConnection http=(HttpsURLConnection)new URL(base.replaceAll("/+$","")+path).openConnection();
        http.setConnectTimeout(6000); http.setReadTimeout(9000);
        http.setInstanceFollowRedirects(false);
        http.setRequestProperty("Accept","application/json");
        try {
            int status = http.getResponseCode();
            if (status!=200 && status!=400) throw new IOException("HTTP " + status);
            InputStream response = status==200 ? http.getInputStream() : http.getErrorStream();
            if (response==null) throw new IOException("Empty response");
            try (InputStream input=response; ByteArrayOutputStream output=new ByteArrayOutputStream()) {
                byte[] buffer=new byte[8192];
                for(int n;(n=input.read(buffer))!=-1;) {
                    if(output.size()+n>8_000_000) throw new IOException("Response too large");
                    output.write(buffer,0,n);
                }
                return parse(new JSONObject(new String(output.toByteArray(),StandardCharsets.UTF_8)));
            }
        } finally { http.disconnect(); }
    }
    static Result parse(JSONObject data) throws Exception {
        String code = data.optString("code");
        if("NoRoute".equals(code)||"NoSegment".equals(code)) throw new NoRoute();
        if(!"Ok".equals(code)) throw new IOException("Route provider rejected request");
        JSONObject route=data.getJSONArray("routes").getJSONObject(0);
        JSONObject geometry=route.getJSONObject("geometry");
        JSONArray coords=geometry.getJSONArray("coordinates");
        if(!"LineString".equals(geometry.optString("type"))||coords.length()<2) throw new IOException("Invalid geometry");
        List<Progress.Point> path=new ArrayList<>();
        for(int i=0;i<coords.length();i++) {
            JSONArray coord=coords.getJSONArray(i);
            double lon=coord.getDouble(0),lat=coord.getDouble(1);
            if(!(lon>=-180&&lon<=180&&lat>=-90&&lat<=90)) throw new IOException("Invalid coordinate");
            path.add(new Progress.Point(lon,lat));
        }
        double distance=route.getDouble("distance"), duration=route.getDouble("duration");
        if(!Double.isFinite(distance)||!Double.isFinite(duration)||distance<0||duration<0)
            throw new IOException("Invalid totals");
        List<String> steps=new ArrayList<>();
        List<Progress.Point> maneuvers=new ArrayList<>();
        JSONArray legs=route.getJSONArray("legs");
        for(int i=0;i<legs.length();i++) {
            JSONArray entries=legs.getJSONObject(i).getJSONArray("steps");
            for(int j=0;j<entries.length();j++) {
                JSONObject entry=entries.getJSONObject(j);
                JSONObject maneuver=entry.getJSONObject("maneuver");
                JSONArray location=maneuver.optJSONArray("location");
                double lon=location==null?Double.NaN:location.optDouble(0,Double.NaN);
                double lat=location==null?Double.NaN:location.optDouble(1,Double.NaN);
                maneuvers.add(new Progress.Point(lon,lat));
                String type=maneuver.optString("type"), mod=maneuver.optString("modifier");
                String name=entry.optString("name").trim(), ref=entry.optString("ref").trim();
                String street=name.isEmpty()?ref:name;
                String action=label(type,mod,maneuver.optInt("exit"));
                steps.add(String.format(Locale.ROOT,"%d. %s%s%s",steps.size()+1,action,
                    street.isEmpty()?"":" · "+street,
                    entry.optDouble("distance",0)>0?" · "+Math.round(entry.optDouble("distance"))+" m":""));
            }
        }
        return new Result(geometry.toString(),distance,duration,steps,path,maneuvers);
    }
    private static String label(String type,String direction,int exit) {
        switch(type) {
            case "depart": return "Parte";
            case "arrive": return "Chega ao destino";
            case "roundabout": case "rotary": case "roundabout turn":
                return exit>0 ? "Na rotunda, usa a saída "+exit : "Entra na rotunda";
            case "exit roundabout": case "exit rotary": return "Sai da rotunda";
            case "off ramp": return "Usa a saída";
            case "on ramp": return "Entra na via de acesso";
            case "fork": return direction.contains("left")?"Mantém-te à esquerda":direction.contains("right")?"Mantém-te à direita":"Segue na bifurcação";
            default:
                switch(direction) {
                    case "left": case "sharp left": return "Vira à esquerda";
                    case "right": case "sharp right": return "Vira à direita";
                    case "slight left": return "Segue ligeiramente à esquerda";
                    case "slight right": return "Segue ligeiramente à direita";
                    case "uturn": return "Inverte o sentido";
                    default: return "Segue em frente";
                }
        }
    }
}
