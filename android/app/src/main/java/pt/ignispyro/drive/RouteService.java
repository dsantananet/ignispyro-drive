package pt.ignispyro.drive;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.IOException;
import java.io.OutputStream;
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
    static final class Unavailable extends IOException {
        private static final long serialVersionUID=1L;
        final int status;
        Unavailable(int status){ super("HTTP "+status); this.status=status; }
    }
    static final class Result {
        final String geometry;
        final double distance,duration;
        final boolean liveTraffic;
        final List<String> steps,portugueseSpeech,englishSpeech;
        final List<Progress.Point> path, maneuvers;
        Result(String g,double distance,double duration,List<String> steps,List<Progress.Point> path,List<Progress.Point> maneuvers,
               List<String> portugueseSpeech,List<String> englishSpeech,boolean liveTraffic) {
            geometry=g; this.distance=distance; this.duration=duration;this.liveTraffic=liveTraffic;
            this.steps=Collections.unmodifiableList(steps);
            this.portugueseSpeech=Collections.unmodifiableList(portugueseSpeech);
            this.englishSpeech=Collections.unmodifiableList(englishSpeech);
            this.path=Collections.unmodifiableList(path); this.maneuvers=Collections.unmodifiableList(maneuvers);
        }
    }
    static boolean isValidBase(String base) {
        try {
            URI uri = URI.create(base);
            return "https".equals(uri.getScheme()) && uri.getHost()!=null &&
                uri.getUserInfo()==null && uri.getQuery()==null && uri.getFragment()==null &&
                (uri.getPath().isEmpty() || "/".equals(uri.getPath()));
        } catch (RuntimeException error) { return false; }
    }
    static boolean inIberia(double lon,double lat) {
        return lon>=-10 && lon<=4 && lat>=35.8 && lat<=44;
    }
    static Result fetch(String base,double lon1,double lat1,double lon2,double lat2) throws Exception {
        return fetch(base,lon1,lat1,lon2,lat2,VoiceGuidance.PT);
    }
    static Result fetch(String base,double lon1,double lat1,double lon2,double lat2,String language) throws Exception {
        return fetch(base,lon1,lat1,lon2,lat2,language,null);
    }
    static final class CancelRoute {
        private volatile boolean cancelled;
        private volatile HttpsURLConnection http;
        boolean cancelled(){return cancelled;}
        void bind(HttpsURLConnection connection) throws IOException {
            http=connection;
            if(cancelled){connection.disconnect();throw new IOException("Route cancelled");}
        }
        void cancel(){cancelled=true;HttpsURLConnection c=http;if(c!=null)c.disconnect();}
    }
    static Result fetch(String base,double lon1,double lat1,double lon2,double lat2,String language,
                        CancelRoute cancel) throws Exception {
        if(!VoiceGuidance.knownLocale(language))throw new IOException("Invalid language");
        if (!isValidBase(base) || !inIberia(lon1,lat1) || !inIberia(lon2,lat2)) throw new IOException("Invalid route request");
        String origin=base.replaceAll("/+$","");
        byte[] body=String.format(Locale.ROOT,"{\"start\":[%.6f,%.6f],\"end\":[%.6f,%.6f],\"language\":\"%s\"}",
            lon1,lat1,lon2,lat2,language).getBytes(StandardCharsets.UTF_8);
        HttpsURLConnection http=(HttpsURLConnection)new URL(origin+"/api/route").openConnection();
        http.setConnectTimeout(6000); http.setReadTimeout(13000);
        http.setInstanceFollowRedirects(false);
        http.setRequestMethod("POST");
        http.setRequestProperty("Origin",origin);
        http.setRequestProperty("Content-Type","application/json");
        http.setRequestProperty("Accept","application/json");
        http.setUseCaches(false);
        http.setDoOutput(true);
        http.setFixedLengthStreamingMode(body.length);
        try {
            if(cancel!=null)cancel.bind(http);
            try (OutputStream out=http.getOutputStream()) { out.write(body); }
            int status = http.getResponseCode();
            if (status!=200 && status!=422) throw new Unavailable(status);
            InputStream response = status==200 ? http.getInputStream() : http.getErrorStream();
            if (response==null) throw new IOException("Empty response");
            try (InputStream input=response; ByteArrayOutputStream output=new ByteArrayOutputStream()) {
                byte[] buffer=new byte[8192];
                for(int n;(n=input.read(buffer))!=-1;) {
                    if(output.size()+n>8_000_000) throw new IOException("Response too large");
                    output.write(buffer,0,n);
                }
                JSONObject data=new JSONObject(new String(output.toByteArray(),StandardCharsets.UTF_8));
                if(status==422){
                    if("Sem itinerário".equals(data.optString("error"))) throw new NoRoute();
                    throw new Unavailable(status);
                }
                return parse(data);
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
        List<String> steps=new ArrayList<>(),portugueseSpeech=new ArrayList<>(),englishSpeech=new ArrayList<>();
        String trustedLanguage=data.optString("guidanceLanguage");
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
                String provided=plainInstruction(entry.opt("instruction"));
                int exit=maneuver.optInt("exit");
                portugueseSpeech.add(VoiceGuidance.speech(VoiceGuidance.PT,trustedLanguage,provided,type,mod,exit));
                englishSpeech.add(VoiceGuidance.speech(VoiceGuidance.EN,trustedLanguage,provided,type,mod,exit));
                String action=provided.isEmpty()?label(type,mod,exit):provided;
                steps.add(String.format(Locale.ROOT,"%d. %s%s%s",steps.size()+1,action,
                    street.isEmpty()||!provided.isEmpty()?"":" · "+street,
                    entry.optDouble("distance",0)>0?" · "+Math.round(entry.optDouble("distance"))+" m":""));
            }
        }
        return new Result(geometry.toString(),distance,duration,steps,path,maneuvers,portugueseSpeech,englishSpeech,
            "tomtom".equals(data.optString("provider"))&&data.optBoolean("liveTraffic",false));
    }
    private static String plainInstruction(Object raw) {
        if(!(raw instanceof String))return "";
        String value=(String)raw;
        if(value.length()>1000||value.indexOf('<')>=0||value.indexOf('>')>=0)return "";
        StringBuilder text=new StringBuilder();
        for(int i=0, count=0;i<value.length()&&count<200;){
            int cp=value.codePointAt(i); i+=Character.charCount(cp);
            if(Character.isWhitespace(cp)||Character.isSpaceChar(cp)){
                if(text.length()>0&&text.charAt(text.length()-1)!=' '){text.append(' '); count++;}
            }else if(!Character.isISOControl(cp)&&Character.getType(cp)!=Character.FORMAT){
                text.appendCodePoint(cp); count++;
            }
        }
        return text.toString().trim();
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
            case "merge": return direction.contains("left")?"Entra na via à esquerda":direction.contains("right")?"Entra na via à direita":"Entra na via";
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
