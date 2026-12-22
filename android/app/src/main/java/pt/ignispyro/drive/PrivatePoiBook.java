package pt.ignispyro.drive;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONObject;

/** Separate local dataset. No link to account favourites, routes or telemetry. */
final class PrivatePoiBook {
    static final int LIMIT=50;
    static final String[] CATEGORIES={"restaurant","hospital","school","pharmacy","other"};
    static final class Place {
        final String id,name,category,photo;
        final double lat,lon;
        Place(String id,String name,String category,double lat,double lon,String photo){
            this.id=id;this.name=name;this.category=category;this.lat=lat;this.lon=lon;this.photo=photo;
        }
    }
    private final LinkedHashMap<String,Place> items=new LinkedHashMap<>();
    static String id(){return UUID.randomUUID().toString();}
    static boolean safeId(String id){return id!=null&&id.matches("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}");}
    static boolean safePhoto(String name){return name!=null&&name.endsWith(".jpg")&&safeId(name.substring(0,name.length()-4));}
    static final int PHOTOS=3;
    static List<String> photos(String value){
        List<String> out=new ArrayList<>();
        if(value!=null)for(String name:value.split("\\|",-1))if(safePhoto(name)&&!out.contains(name)&&out.size()<PHOTOS)out.add(name);
        return out;
    }
    static String photosEncoded(List<String> names){return names.isEmpty()?null:android.text.TextUtils.join("|",names);}
    static String clean(String name){return name==null?"":name.replaceAll("[\\p{Cntrl}\\p{Cf}]","").trim();}
    static int category(String category){for(int i=0;i<CATEGORIES.length;i++)if(CATEGORIES[i].equals(category))return i;return -1;}
    Place get(String id){return items.get(id);}
    List<Place> all(){return new ArrayList<>(items.values());}
    boolean put(String id,String name,String category,double lat,double lon,String photo){
        String value=clean(name);
        if(!safeId(id)||value.isEmpty()||value.codePointCount(0,value.length())>72||category(category)<0||
            SearchPoint.of(lat,lon)==null||(photo!=null&&!photo.equals(photosEncoded(photos(photo))))||
            (items.size()>=LIMIT&&!items.containsKey(id)))return false;
        items.put(id,new Place(id,value,category,lat,lon,photo));return true;
    }
    void remove(String id){items.remove(id);}
    String encode(){
        JSONArray data=new JSONArray();
        for(Place item:items.values())try{
            JSONObject row=new JSONObject();
            row.put("id",item.id);row.put("name",item.name);row.put("category",item.category);
            row.put("lat",item.lat);row.put("lon",item.lon);
            if(item.photo!=null)row.put("photo",item.photo);
            data.put(row);
        }catch(Exception invalid){throw new IllegalStateException("Invalid POI",invalid);}
        return data.toString();
    }
    static PrivatePoiBook decode(String raw){
        PrivatePoiBook book=new PrivatePoiBook();
        if(raw==null||raw.length()>80000)return book;
        try{
            JSONArray rows=new JSONArray(raw);
            for(int i=0;i<rows.length()&&book.items.size()<LIMIT;i++)try{
                JSONObject row=rows.getJSONObject(i);
                String id=row.getString("id");
                if(book.get(id)==null)book.put(id,row.getString("name"),row.getString("category"),
                    row.getDouble("lat"),row.getDouble("lon"),row.has("photo")?row.getString("photo"):null);
            }catch(Exception invalid){/* Skip corrupt local entry. */}
        }catch(Exception invalid){/* Do not crash on corrupt preferences. */}
        return book;
    }
}