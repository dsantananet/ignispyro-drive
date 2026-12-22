package pt.ignispyro.drive;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.cert.Certificate;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

final class SnapshotFiresCheck {
    private static volatile String body;
    private static URL last;
    private static volatile int responseCode;
    private static JSONObject source(String sat,String status){
        return new JSONObject().put("satellite",sat).put("provider","NASA FIRMS").put("status",status).put("truncated",false);
    }
    private static JSONObject point(String sat,String at,double power,boolean confirmed){
        return new JSONObject().put("type","Feature")
            .put("geometry",new JSONObject().put("type","Point").put("coordinates",new JSONArray().put(-8.1).put(40.2)))
            .put("properties",new JSONObject().put("kind","satellite_thermal_detection").put("provider","NASA FIRMS")
                .put("satellite",sat).put("confidence","high").put("observedAt",at).put("frpMW",power)
                .put("confirmedIgnition",confirmed));
    }
    private static void require(boolean valid,String message){if(!valid)throw new AssertionError(message);}
    public static void main(String[] args)throws Exception{
        long now=java.time.Instant.parse("2026-12-22T11:00:00Z").toEpochMilli();
        JSONObject seed=new JSONObject().put("type","FeatureCollection").put("checkedAt","2026-12-22T10:55:00.000Z")
            .put("status","available").put("sources",new JSONArray().put(source("NOAA-20","available")).put(source("NOAA-21","available")))
            .put("features",new JSONArray().put(point("NOAA-20","2026-12-22T09:00:00Z",17.42,false))
                .put(point("NOAA-20","2026-12-21T10:40:00Z",18,false))
                .put(point("NOAA-20","2026-12-22T09:00:00Z",18,true))
                .put(point("NOAA-19","2026-12-22T09:00:00Z",18,false)));
        SnapshotFires.Result first=SnapshotFires.parse(seed,now);
        require(first.state==SnapshotFires.State.FRESH&&first.features.size()==1,"fresh, reject old or misclassified points");
        require("NOAA-20".equals(first.features.get(0).getStringProperty("platform"))&&
            first.features.get(0).getNumberProperty("mw").doubleValue()==17.42&&
            "2026-12-22 09:00:00".equals(first.features.get(0).getStringProperty("dateUtc")),"display accuracy");
        JSONObject noPoints=new JSONObject(seed.toString()).put("features",new JSONArray());
        require(SnapshotFires.parse(noPoints,now).state==SnapshotFires.State.FRESH,"fresh empty");
        JSONObject partial=new JSONObject(seed.toString()).put("sources",new JSONArray().put(source("NOAA-20","stale")).put(source("NOAA-21","available")));
        SnapshotFires.Result p=SnapshotFires.parse(partial,now);
        require(p.state==SnapshotFires.State.PARTIAL&&p.features.isEmpty(),"partial omits expired sensor");
        require(SnapshotFires.parse(seed,now+31*60000).state==SnapshotFires.State.UNAVAILABLE,"stale snapshot");
        require(SnapshotFires.parse(new JSONObject().put("status","unavailable"),now).state==SnapshotFires.State.UNAVAILABLE,"degraded response");
        URL.setURLStreamHandlerFactory(protocol->"https".equals(protocol)?new URLStreamHandler(){
            @Override protected URLConnection openConnection(URL u){last=u;return new HttpsURLConnection(u){
                @Override public int getResponseCode(){return SnapshotFiresCheck.responseCode;}
                @Override public InputStream getInputStream(){return new ByteArrayInputStream(body.getBytes(StandardCharsets.UTF_8));}
                @Override public void connect(){}
                @Override public void disconnect(){}
                @Override public boolean usingProxy(){return false;}
                @Override public String getCipherSuite(){return "unused";}
                @Override public Certificate[] getLocalCertificates(){return null;}
                @Override public Certificate[] getServerCertificates(){return null;}
            };}
        }:null);
        for(int code:new int[]{429,503}){
            responseCode=code;
            require(SnapshotFires.fetch("https://test.example").state==SnapshotFires.State.UNAVAILABLE,"HTTP "+code);
            require("/api/fires/satellite".equals(last.getPath())&&last.getQuery()==null,"no position in request");
        }
        System.out.println("FRP mock: source availability/freshness, 24-hour gating, honest labels, MW, timestamps and coordinate-free GET passed.");
    }
}
