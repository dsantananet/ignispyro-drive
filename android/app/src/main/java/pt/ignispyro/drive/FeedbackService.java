package pt.ignispyro.drive;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.UUID;
import org.json.JSONObject;

/** Explicit anonymous evaluation; never includes GPS or a persistent identifier. */
final class FeedbackService {
    static final String[] KEYS={"interface","gps","navigation","alerts","overall"};
    static final int TEXT_LIMIT=500;
    static final class Error extends IOException {
        private static final long serialVersionUID=1L;
        final int status;
        Error(int code){super("Feedback not accepted");status=code;}
    }
    static final class Payload {
        final Integer[] ratings;
        final String suggestion,version,id;
        Payload(Integer[] ratings,String suggestion,String version,String id){
            this.ratings=ratings.clone();this.suggestion=suggestion;this.version=version;this.id=id;
        }
        JSONObject json()throws Exception{
            JSONObject scores=new JSONObject();
            for(int i=0;i<KEYS.length;i++)scores.put(KEYS[i],ratings[i]==null?JSONObject.NULL:ratings[i]);
            return new JSONObject().put("ratings",scores).put("suggestion",suggestion).put("client","android")
                .put("version",version).put("submissionId",id);
        }
    }
    static final class Draft {
        private Payload last;
        Payload prepare(Integer[] ratings,String raw, String version) {
            if(ratings==null||ratings.length!=KEYS.length||ratings[0]==null||ratings[4]==null)return null;
            for(Integer value:ratings)if(value!=null&&(value<1||value>5))return null;
            if(version==null||!version.matches("[0-9][0-9A-Za-z.\\-]{0,31}"))return null;
            if(raw!=null&&raw.codePointCount(0,raw.length())>TEXT_LIMIT)return null;
            String value=IncidentCatalog.cleanText(raw,TEXT_LIMIT*2);
            if(value.codePointCount(0,value.length())>TEXT_LIMIT)return null;
            if(last!=null&&Arrays.equals(last.ratings,ratings)&&last.suggestion.equals(value)&&last.version.equals(version))return last;
            return last=new Payload(ratings,value,version,UUID.randomUUID().toString());
        }
    }
    private FeedbackService(){}
    static boolean allowed(boolean parked,boolean passenger,ReportGate.Motion motion){
        return passenger||(parked&&motion!=ReportGate.Motion.MOVING);
    }
    static void send(String base,Payload payload)throws Exception{
        if(!RouteService.isValidBase(base)||payload==null)throw new Error(503);
        String origin=base.replaceAll("/+$","");
        HttpURLConnection conn=(HttpURLConnection)new URL(origin+"/api/feedback").openConnection();
        conn.setConnectTimeout(6000);conn.setReadTimeout(7000);
        conn.setInstanceFollowRedirects(false);conn.setRequestMethod("POST");conn.setDoOutput(true);conn.setUseCaches(false);
        conn.setRequestProperty("Accept","application/json");
        conn.setRequestProperty("Content-Type","application/json; charset=utf-8");
        conn.setRequestProperty("Origin",origin);
        byte[] body=payload.json().toString().getBytes(StandardCharsets.UTF_8);
        conn.setFixedLengthStreamingMode(body.length);
        try{
            try(OutputStream out=conn.getOutputStream()){out.write(body);}
            int code=conn.getResponseCode();
            if(code!=200&&code!=201)throw new Error(code);
            try(InputStream input=conn.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] chunk=new byte[512];int length=0;
                for(int n;(n=input.read(chunk))!=-1;){
                    length+=n;if(length>4096)throw new Error(502);
                    out.write(chunk,0,n);
                }
                JSONObject acknowledgement=new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));
                if(!"accepted".equals(acknowledgement.optString("status")))throw new Error(502);
            }
        }finally{conn.disconnect();}
    }
}
