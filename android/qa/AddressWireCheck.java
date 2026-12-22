package pt.ignispyro.drive;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.cert.Certificate;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

public final class AddressWireCheck {
    private static int status=200,checks;
    private static String wire;
    private static Stub call;
    private static void test(boolean yes,String name){if(!yes)throw new AssertionError(name);checks++;}
    static final class Stub extends HttpsURLConnection {
        final ByteArrayOutputStream sent=new ByteArrayOutputStream();
        boolean disconnected;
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
        URL.setURLStreamHandlerFactory(s->"https".equals(s)?new URLStreamHandler(){
            protected URLConnection openConnection(URL u){return call=new Stub(u);}
        }:null);
        wire="{\"provider\":\"osm\",\"results\":[{\"label\":\"Rua Fictícia\\u202e\",\"lon\":-7.1,\"lat\":39.7},{\"label\":\"Rua Fictícia\",\"lon\":-7.1,\"lat\":39.7},{\"label\":\"Fora\",\"lon\":2,\"lat\":48},{\"label\":\"Sem geometria\"}]}";
        var hits=AddressService.fetch("https://test.example","Rua Fictícia",true);
        test(hits.size()==1&&hits.get(0).label.equals("Rua Fictícia"),"normalize provider text, filter outside and duplicates");
        test(hits.get(0).point.lat==39.7&&hits.get(0).point.lon==-7.1,"route latitude and longitude ordering");
        JSONObject sent=new JSONObject(call.sent.toString("UTF-8"));
        test(sent.length()==3&&sent.has("query")&&sent.getBoolean("publicSearch")&&sent.getString("language").equals("en-GB"),"only query, language and explicit public consent sent");
        test(call.getURL().toString().equals("https://test.example/api/geocode")&&"POST".equals(call.getRequestMethod()),"first-party HTTPS POST without query string");
        test("https://test.example".equals(call.getRequestProperty("Origin"))&&!call.getInstanceFollowRedirects()&&call.disconnected,"origin, no redirect, cleanup");
        final Stub prior=call;
        try{AddressService.fetch("https://test.example","39.7,-7.1",false);throw new AssertionError("coordinates sent");}
        catch(AddressService.Error e){test(e.status==400&&call==prior,"coordinates stay on the phone");}
        wire="{\"provider\":\"osm\",\"results\":[]}";test(AddressService.fetch("https://test.example","Rua Fictícia",false).isEmpty(),"empty valid result");
        test(new JSONObject(call.sent.toString("UTF-8")).getString("language").equals("pt-PT"),"PT language");
        status=429;try{AddressService.fetch("https://test.example","xyl Fixture",false);throw new AssertionError("limit swallowed");}
        catch(AddressService.Error e){test(e.status==429&&call.disconnected,"quota handled");}
        status=503;try{AddressService.fetch("https://test.example","xyl Fixture",false);throw new AssertionError("unavailable swallowed");}
        catch(AddressService.Error e){test(e.status==503&&call.disconnected,"unavailable handled");}
        status=200;
        for(String privateLooking:new String[]{"Rua Fictícia 7","fixture@example.org","https://example.org","Avenida ٥"}){
            final Stub before=call;
            try{AddressService.fetch("https://test.example",privateLooking,false);throw new AssertionError("private-looking search sent");}
            catch(AddressService.Error e){test(e.status==400&&call==before,"no network for private-looking input");}
        }
        wire="{\"provider\":\"tomtom\",\"results\":[]}";
        try{AddressService.fetch("https://test.example","Rua Fictícia",false);throw new AssertionError("wrong provider used");}
        catch(AddressService.Error e){test(e.status==502,"wrong provider rejected to keep consent specific");}
        status=200;wire=" ".repeat(33000);
        try{AddressService.fetch("https://test.example","xyl Fixture",false);throw new AssertionError("oversized response accepted");}
        catch(AddressService.Error e){test(e.status==502&&call.disconnected,"response size bound");}
        System.out.println("Address search mock HTTPS and privacy: "+checks+" checks passed");
    }
}
