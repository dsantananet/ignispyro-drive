package pt.ignispyro.drive;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.cert.Certificate;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

public final class FavoriteSyncWireCheck {
    private static int status=200,checks;
    private static String wire="{\"revision\":0,\"slots\":[]}";
    private static Stub call;
    private static final String BASE="https://drive-qa.ignispyro.pt";
    private static final String TOKEN="fixture-token.not-an-account";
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
        public InputStream getErrorStream(){return getInputStream();}
        public OutputStream getOutputStream(){return sent;}
    }
    public static void main(String[] args)throws Exception{
        URL.setURLStreamHandlerFactory(s->"https".equals(s)?new URLStreamHandler(){
            protected URLConnection openConnection(URL u){return call=new Stub(u);}
        }:null);
        try{FavoriteSyncService.read(BASE,TOKEN,false);throw new AssertionError("request without opt-in");}
        catch(FavoriteSyncService.Failure e){test(e.status==412&&call==null,"offline by default");}
        try{FavoriteSyncService.read("https://other.example",TOKEN,true);throw new AssertionError("token sent to foreign origin");}
        catch(FavoriteSyncService.Failure e){test(e.status==503&&call==null,"official origin only");}
        try{FavoriteSyncService.read(BASE,"bad\r\nAuthorization: x",true);throw new AssertionError("invalid auth accepted");}
        catch(FavoriteSyncService.Failure e){test(e.status==401&&call==null,"invalid token not sent");}
        var empty=FavoriteSyncService.read(BASE,TOKEN,true);
        test(empty.revision==0&&empty.book().places().isEmpty(),"empty valid cloud book");
        test(call.getURL().toString().equals(BASE+"/api/favorites")&&call.getRequestMethod().equals("GET")&&call.sent.size()==0,"no account selector");
        test(call.getRequestProperty("Authorization").equals("Bearer "+TOKEN)&&!call.getInstanceFollowRedirects()&&call.disconnected&&call.getRequestProperty("Origin")==null,"bearer limited to native QA origin");
        FavoriteBook local=new FavoriteBook(); local.put(0,"Fixture claimed home",-8.1,39.2);
        try{FavoriteSyncService.write(BASE,TOKEN,0,local,false);throw new AssertionError("implicit uploads");}
        catch(FavoriteSyncService.Failure e){test(e.status==412,"no write without explicit consent");}
        wire="{\"revision\":1,\"slots\":[{\"slot\":0,\"name\":\"Fixture claimed home\",\"lon\":-8.1,\"lat\":39.2}]}";
        var saved=FavoriteSyncService.write(BASE,TOKEN,0,local,true);
        JSONObject request=new JSONObject(call.sent.toString("UTF-8"));
        test(call.getRequestMethod().equals("PUT")&&request.length()==3&&request.optBoolean("consent")&&request.getLong("revision")==0,"CAS + explicit consent, no account");
        test(request.getJSONArray("slots").getJSONObject(0).length()==4,"only favorite fields");
        test(saved.book().get(0).name.equals("Fixture claimed home")&&saved.revision==1,"server response, not assumed commit");
        status=409;wire="{\"error\":\"revision_conflict\",\"revision\":2,\"slots\":[]}";
        try{FavoriteSyncService.write(BASE,TOKEN,1,local,true);throw new AssertionError("conflict overwrote");}
        catch(FavoriteSyncService.Failure e){test(e.status==409&&e.current!=null&&e.current.revision==2,"review conflict, no automatic retry");}
        test(local.get(0)!=null,"never remove local on cloud conflict");
        try{FavoriteSyncService.deleteCloud(BASE,TOKEN,2,false);throw new AssertionError("implicit delete");}
        catch(FavoriteSyncService.Failure e){test(e.status==412,"no deletion without explicit confirmation");}
        status=200;wire="{\"revision\":3,\"slots\":[]}";
        var deleted=FavoriteSyncService.deleteCloud(BASE,TOKEN,2,true);
        test(deleted.revision==3&&deleted.book().places().isEmpty()&&local.get(0)!=null,"cloud deletion leaves local intact");
        request=new JSONObject(call.sent.toString("UTF-8"));
        test(call.getRequestMethod().equals("DELETE")&&request.length()==1&&request.getLong("revision")==2,"delete CAS only");
        for(int code:new int[]{401,403,404,429,302}){
            status=code;
            try{FavoriteSyncService.read(BASE,TOKEN,true);throw new AssertionError("failed status treated as success");}
            catch(FavoriteSyncService.Failure e){test(e.status==code&&call.disconnected,"HTTP "+code);}
        }
        try{
            FavoriteSyncService.parse(new JSONObject("{\"revision\":0,\"slots\":[{\"slot\":0,\"name\":\"P\",\"lon\":\"-8.1\",\"lat\":39.2}]}"));
            throw new AssertionError("coordinate string accepted");
        }catch(FavoriteSyncService.Failure e){test(e.status==502,"invalid response fails closed");}
        System.out.println("Favourite sync transport privacy and CAS: "+checks+" checks passed");
    }
}
