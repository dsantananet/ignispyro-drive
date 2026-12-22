package pt.ignispyro.drive;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.cert.Certificate;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

final class CloudRouteCheck {
    private static volatile int responseCode;
    private static volatile String response;
    private static Fake last;
    private static final class Fake extends HttpsURLConnection {
        final ByteArrayOutputStream body = new ByteArrayOutputStream();
        Fake(URL u){super(u);}
        @Override public int getResponseCode(){return CloudRouteCheck.responseCode;}
        @Override public OutputStream getOutputStream(){return body;}
        @Override public InputStream getInputStream(){return new ByteArrayInputStream(response.getBytes(StandardCharsets.UTF_8));}
        @Override public InputStream getErrorStream(){return getInputStream();}
        @Override public void connect(){}
        @Override public void disconnect(){}
        @Override public boolean usingProxy(){return false;}
        @Override public String getCipherSuite(){return "unused";}
        @Override public Certificate[] getLocalCertificates(){return null;}
        @Override public Certificate[] getServerCertificates(){return null;}
    }
    private static RouteService.Result fetch(int status,String body) throws Exception {
        responseCode=status;
        response=body;
        return RouteService.fetch("https://drive.example/",-9.14,38.72,-3.70,40.41);
    }
    public static void main(String[] args) throws Exception {
        URL.setURLStreamHandlerFactory(s -> !"https".equals(s)?null:new URLStreamHandler(){
            @Override protected URLConnection openConnection(URL u){return last=new Fake(u);}
        });
        String sample="{\"code\":\"Ok\",\"routes\":[{\"distance\":610000,\"duration\":21000,\"geometry\":{\"type\":\"LineString\",\"coordinates\":[[-9.14,38.72],[-3.70,40.41]]},\"legs\":[{\"steps\":[{\"maneuver\":{\"type\":\"depart\",\"location\":[-9.14,38.72]}}]}]}]}";
        JSONObject fixtures=new JSONObject(sample);
        JSONObject merge=fixtures.getJSONArray("routes").getJSONObject(0).getJSONArray("legs")
            .getJSONObject(0).getJSONArray("steps").getJSONObject(0);
        merge.getJSONObject("maneuver").put("type","merge").put("modifier","left");
        merge.put("instruction","  Entra na via mais à esquerda.  ");
        if(!"1. Entra na via mais à esquerda.".equals(RouteService.parse(fixtures).steps.get(0)))throw new AssertionError("PT instructions");
        merge.put("instruction","<b>Instrução com HTML</b>");
        if(!"1. Entra na via à esquerda".equals(RouteService.parse(fixtures).steps.get(0)))throw new AssertionError("non-plain fallback");
        merge.put("instruction","x".repeat(220));
        if(RouteService.parse(fixtures).steps.get(0).length()!=203)throw new AssertionError("length bound");
        if(fetch(200,sample).distance!=610000)throw new AssertionError("distance");
        if(!"/api/route".equals(last.getURL().getPath()) || !"POST".equals(last.getRequestMethod()) ||
            !"https://drive.example".equals(last.getRequestProperty("Origin")) ||
            !"application/json".equals(last.getRequestProperty("Content-Type")) || last.getInstanceFollowRedirects())throw new AssertionError("HTTP contract");
        JSONObject sent=new JSONObject(last.body.toString("UTF-8"));
        if(sent.getJSONArray("start").getDouble(0)!=-9.14 || sent.getJSONArray("end").getDouble(1)!=40.41)
            throw new AssertionError("coordinate order");
        try{fetch(422,"{\"error\":\"Sem itinerário\"}");throw new AssertionError("NoRoute");}
        catch(RouteService.NoRoute expected){}
        for(int code:new int[]{301,403,429,503}){
            try{fetch(code,"{}");throw new AssertionError("HTTP "+code);}
            catch(RouteService.Unavailable expected){if(expected.status!=code)throw new AssertionError("status");}
        }
        if(RouteService.isValidBase("https://drive.example/path")||RouteService.isValidBase("http://drive.example"))
            throw new AssertionError("invalid origin");
        System.out.println("CloudRoute: request, response, privacy, and failure cases passed");
    }
}
