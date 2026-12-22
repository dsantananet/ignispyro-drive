package pt.ignispyro.drive;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.cert.Certificate;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

public final class FeedbackAndZoomCheck {
    private static int status=201,checks;
    private static String wire="{\"status\":\"accepted\"}";
    private static Stub call;
    static void yes(boolean yes,String name){if(!yes)throw new AssertionError(name);checks++;}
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
    static final class Camera implements FollowCamera.Surface {
        double zoom=9,bearing=21;
        FollowCamera.Frame frame;
        public double zoom(){return zoom;}
        public double bearing(){return bearing;}
        public int width(){return 400;}
        public int height(){return 600;}
        public void move(FollowCamera.Frame frame){this.frame=frame;zoom=frame.zoom;}
    }
    static void testCamera(){
        FollowCamera cam=new FollowCamera();Camera surface=new Camera();
        yes(FollowCamera.stepZoom(9.2,0,20,1)==10.2,"normal zoom in");
        yes(FollowCamera.stepZoom(19.9,0,20,1)==20,"max clamp");
        yes(FollowCamera.stepZoom(0.7,0,20,-1)==0,"min clamp");
        yes(FollowCamera.stepZoom(9,0,20,0)==9,"no direction");
        cam.start();
        cam.zoomChoice(15);
        yes(!cam.apply(surface,1000,false,false)&&surface.frame==null,"manual zoom does not create GPS fix");
        yes(cam.approximateZoom(12)==15,"user zoom also retained in approximate view");
        cam.fix(39.2,-7.2,64,1000,1001);
        yes(cam.apply(surface,1100,false,false)&&surface.frame.zoom==15&&surface.frame.lat==39.2,"explicit zoom survives first GPS fix");
        cam.zoomChoice(FollowCamera.stepZoom(surface.zoom,0,20,-1));
        cam.fix(39.3,-7.2,64,1200,1201);
        yes(cam.apply(surface,1300,false,false)&&surface.frame.zoom==14&&surface.frame.lat==39.3,"zoom out persists without disabling follow");
        cam.recenter();
        yes(cam.apply(surface,1300,false,false)&&surface.frame.zoom==FollowCamera.STREET_ZOOM,"recenter returns to street zoom");
        cam.zoomChoice(11);
        yes(!cam.apply(surface,1300,false,true),"report pin guard remains");
        cam.lost();
        yes(!cam.apply(surface,1300,false,false)&&cam.approximateZoom(12)==11,"loss doesn't invent fix");
        cam.stop();cam.start();yes(cam.approximateZoom(12)==12,"zoom choice cleared on new session");
    }
    public static void main(String[] args)throws Exception{
        URL.setURLStreamHandlerFactory(s->"https".equals(s)?new URLStreamHandler(){
            protected URLConnection openConnection(URL u){return call=new Stub(u);}
        }:null);
        FeedbackService.Draft draft=new FeedbackService.Draft();
        Integer[] ratings={4,null,2,null,5};
        var a=draft.prepare(ratings,"  Sugestão fictícia\n sem dados pessoais. ","0.3.17-beta.1");
        yes(a!=null&&a.id.matches("[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}"),"valid sparse choice and ephemeral UUID");
        yes(a.id.equals(draft.prepare(ratings,"Sugestão fictícia sem dados pessoais.","0.3.17-beta.1").id),"same content retry dedup");
        yes(!a.id.equals(draft.prepare(ratings,"Outra sugestão.","0.3.17-beta.1").id),"editing creates new identifier");
        yes(draft.prepare(new Integer[]{null,null,null,null,4},"","0.3.17-beta.1")==null,"interface required");
        yes(draft.prepare(new Integer[]{4,null,null,null,null},"","0.3.17-beta.1")==null,"overall required");
        yes(draft.prepare(new Integer[]{4,0,null,null,4},"","0.3.17-beta.1")==null,"range");
        yes(draft.prepare(ratings,"a".repeat(501),"0.3.17-beta.1")==null,"suggestion upper bound");
        yes(draft.prepare(ratings,"😀".repeat(500),"0.3.17-beta.1")!=null,"Unicode code points");
        for(ReportGate.Motion m:ReportGate.Motion.values()){
            yes(!FeedbackService.allowed(false,false,m),"explicit override required");
            yes(FeedbackService.allowed(false,true,m),"explicit passenger accepted without GPS requirement");
            yes(FeedbackService.allowed(true,false,m)==(m!=ReportGate.Motion.MOVING),"moving park claim rejected");
        }
        FeedbackService.send("https://test.example",a);
        yes(call.getURL().toString().equals("https://test.example/api/feedback")&&"POST".equals(call.getRequestMethod()),"explicit POST official path");
        yes(call.disconnected&&!call.getInstanceFollowRedirects()&&"https://test.example".equals(call.getRequestProperty("Origin")),"cleanup and no redirects");
        JSONObject sent=new JSONObject(call.sent.toString("UTF-8"));
        yes(sent.length()==5&&sent.has("client")&&sent.has("ratings")&&sent.has("version")&&sent.has("submissionId")&&sent.has("suggestion"),"strict data minimisation");
        JSONObject vals=sent.getJSONObject("ratings");
        yes(vals.length()==5&&vals.isNull("gps")&&vals.isNull("alerts")&&vals.getInt("overall")==5,"all five exact keys and sparse 1-to-5");
        status=200;wire="{\"status\":\"accepted\",\"duplicate\":true}";FeedbackService.send("https://test.example",a);
        yes(a.id.equals(new JSONObject(call.sent.toString("UTF-8")).getString("submissionId")),"accepted duplicate retry uses original UUID");
        for(int code:new int[]{400,429,503,302}){
            status=code;
            try{FeedbackService.send("https://test.example",a);throw new AssertionError("incorrect success");}
            catch(FeedbackService.Error e){yes(e.status==code&&call.disconnected,"recognise failure "+code);}
        }
        status=200;wire="{\"status\":\"wrong\"}";
        try{FeedbackService.send("https://test.example",a);throw new AssertionError("unconfirmed accepted");}
        catch(FeedbackService.Error e){yes(e.status==502,"ack must confirm accepted");}
        testCamera();
        System.out.println("Feedback safety, UUID retries, mock HTTPS and camera zoom: "+checks+" checks passed");
    }
}
