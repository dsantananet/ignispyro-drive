package pt.ignispyro.drive;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.cert.Certificate;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;
final class FavoriteCommunityWireCheck {
    private static int status=200;
    private static String wire;
    private static Stub call;
    private static int checks;
    static void yes(boolean ok){checks++;if(!ok)throw new AssertionError(checks);}
    static final class Stub extends HttpsURLConnection {
        final ByteArrayOutputStream sent=new ByteArrayOutputStream();boolean disconnected;
        Stub(URL url){super(url);}
        public void connect(){}
        public void disconnect(){disconnected=true;}
        public boolean usingProxy(){return false;}
        public String getCipherSuite(){return "unused";}
        public Certificate[] getLocalCertificates(){return null;}
        public Certificate[] getServerCertificates(){return null;}
        public int getResponseCode(){return status;}
        public InputStream getInputStream(){return new ByteArrayInputStream(wire.getBytes(StandardCharsets.UTF_8));}
        public OutputStream getOutputStream(){return sent;}
    }
    public static void main(String[] args)throws Exception{
        URL.setURLStreamHandlerFactory(s -> "https".equals(s)?new URLStreamHandler(){
            protected URLConnection openConnection(URL u){return call=new Stub(u);}
        }:null);
        wire="{\"code\":\"Ok\",\"provider\":\"tomtom\",\"liveTraffic\":true,\"guidanceLanguage\":\"en-GB\",\"routes\":[{\"distance\":4000,\"duration\":420,\"geometry\":{\"type\":\"LineString\",\"coordinates\":[[-9.14,38.72],[-9.15,38.73]]},\"legs\":[{\"steps\":[{\"instruction\":\"Turn right.\",\"maneuver\":{\"location\":[-9.14,38.72],\"type\":\"turn\",\"modifier\":\"right\"}}]}]}]}";
        RouteService.CancelRoute stop=new RouteService.CancelRoute();
        RouteService.Result r=RouteService.fetch("https://test.example",-9.14,38.72,-9.15,38.73,"en-GB",stop);
        yes(r.liveTraffic&&r.duration==420&&r.englishSpeech.get(0).equals("Turn right."));
        JSONObject sent=new JSONObject(call.sent.toString("UTF-8"));
        yes(sent.length()==3&&sent.has("start")&&sent.has("end")&&sent.getString("language").equals("en-GB"));
        yes(!RouteService.parse(new JSONObject(wire).put("provider","osrm")).liveTraffic);
        stop.cancel();yes(stop.cancelled());
        try{RouteService.fetch("https://test.example",-9.14,38.72,-9.15,38.73,"pt-PT",stop);throw new AssertionError("uncancelled");}
        catch(IOException expected){yes(call.disconnected&&call.sent.size()==0);}
        status=429;try{RouteService.fetch("https://test.example",-9.14,38.72,-9.15,38.73,"pt-PT");throw new AssertionError("limit");}
        catch(RouteService.Unavailable expected){yes(expected.status==429);}
        long now=System.currentTimeMillis();
        JSONObject a=new JSONObject().put("id","slow_1").put("type","slow").put("lon",-9.125d).put("lat",38.72d)
            .put("status","unconfirmed").put("createdAt",now-1000).put("expiresAt",now+3599000);
        JSONObject b=new JSONObject(a.toString()).put("id","berma_1").put("type","shoulder_vehicle");
        JSONObject old=new JSONObject(a.toString()).put("id","old").put("createdAt",now-3600001).put("expiresAt",now-1);
        wire="{\"reports\":["+a+","+b+","+old+"]}";status=200;
        var list=CommunityService.fetch("https://test.example",-10,38,-8,39,now);
        yes(list.size()==2&&list.get(0).type.equals("slow")&&list.get(1).type.equals("shoulder_vehicle"));
        status=201;wire="{\"report\":"+b+"}";
        yes(CommunityService.submit("https://test.example","shoulder_vehicle",-9.125,38.72).id.equals("berma_1"));
        sent=new JSONObject(call.sent.toString("UTF-8"));
        yes(sent.has("consent")&&sent.getBoolean("consent")&&sent.length()==4&&sent.getString("type").equals("shoulder_vehicle"));
        yes(ReportGate.canSend(ReportGate.Motion.MOVING,false,true)&&!ReportGate.canSend(ReportGate.Motion.MOVING,true,false));
        System.out.println("Mock wire, traffic metadata, language, cancellation and community TTL: "+checks+" checks passed");
    }
}