package pt.ignispyro.drive;

import java.net.URLDecoder;
import java.net.URLEncoder;
import java.io.UnsupportedEncodingException;
import java.util.ArrayList;
import java.util.List;

/** Five local slots; the default labels are not saved places. No network I/O in this type. */
final class FavoriteBook {
    static final int CAPACITY=5;
    static final long COOLDOWN=120_000L, CACHE_TTL=30*60_000L;
    static final class Place {
        final int slot; final String name; final double lon,lat;
        Place(int slot,String name,double lon,double lat){
            this.slot=slot;this.name=name;this.lon=lon;this.lat=lat;
        }
    }
    private final Place[] slots=new Place[CAPACITY];
    static String slotLabel(int i){return i==0?"Casa":i==1?"Trabalho":"Local "+(i-1);}
    static String name(String raw){
        return raw==null?"":raw.replaceAll("[\\p{Cntrl}\\p{Cf}]","").trim();
    }
    private static boolean goodSlot(int slot){return slot>=0&&slot<CAPACITY;}
    Place get(int slot){return goodSlot(slot)?slots[slot]:null;}
    boolean put(int slot,String label,double lon,double lat){
        String n=name(label);
        if(!goodSlot(slot)||n.isEmpty()||n.codePointCount(0,n.length())>40||
            !(lon>=-10&&lon<=4&&lat>=35.8&&lat<=44))return false;
        slots[slot]=new Place(slot,n,lon,lat);return true;
    }
    boolean copyIntoFreeSlot(Place source,int slot){
        if(source==null||!goodSlot(slot)||get(slot)!=null)return false;
        for(Place existing:places())if(existing.name.equals(source.name)&&
            Double.compare(existing.lon,source.lon)==0&&Double.compare(existing.lat,source.lat)==0)return false;
        return put(slot,source.name,source.lon,source.lat);
    }
    void remove(int slot){if(goodSlot(slot))slots[slot]=null;}
    List<Place> places(){
        List<Place> entries=new ArrayList<>();
        for(Place place:slots)if(place!=null)entries.add(place);
        return entries;
    }
    static boolean canSend(long last,long now){
        return now>0&&(last==0|| (now>=last&&now-last>=COOLDOWN));
    }
    static boolean fresh(long stamp,long now){
        return stamp>0&&now>=stamp&&now-stamp<CACHE_TTL;
    }
    String encode(){
        StringBuilder out=new StringBuilder();
        try{
            for(Place place:places())out.append(place.slot).append('|').append(URLEncoder.encode(place.name,"UTF-8"))
                .append('|').append(place.lon).append('|').append(place.lat).append('\n');
        }catch(UnsupportedEncodingException impossible){throw new AssertionError(impossible);}
        return out.toString();
    }
    static FavoriteBook decode(String raw){
        FavoriteBook book=new FavoriteBook();
        if(raw==null||raw.length()>4000)return book;
        for(String row:raw.split("\\n")){
            String[] fields=row.split("\\|",-1);
            if(fields.length!=4)continue;
            try{
                int id=Integer.parseInt(fields[0]);
                if(book.get(id)==null)book.put(id,URLDecoder.decode(fields[1],"UTF-8"),
                    Double.parseDouble(fields[2]),Double.parseDouble(fields[3]));
            }catch(RuntimeException|UnsupportedEncodingException ignored){}
        }
        return book;
    }
}