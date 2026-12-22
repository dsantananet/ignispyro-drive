package pt.ignispyro.drive;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Locale;
import org.json.JSONArray;

final class LocalitySearch {
    static final class Hit {
        final String label;final SearchPoint point;
        Hit(String label,SearchPoint point){this.label=label;this.point=point;}
    }
    private LocalitySearch(){}
    private static String basic(String value){
        return Normalizer.normalize(value,Normalizer.Form.NFD).replaceAll("\\p{M}+","")
            .toLowerCase(Locale.ROOT).trim();
    }
    static ArrayList<Hit> find(JSONArray rows,String query){
        ArrayList<Hit> hits=new ArrayList<>();
        String term=basic(query);if(term.length()<2)return hits;
        java.util.HashSet<String> labels=new java.util.HashSet<>();
        for(int pass=0;pass<2&&hits.size()<10;pass++)for(int i=0;i<rows.length()&&hits.size()<10;i++){
            JSONArray row=rows.optJSONArray(i);
            if(row==null||row.length()<5)continue;
            String name=row.optString(0),nativeName=row.optString(1),country=row.optString(2);
            if("PT".equals(country)&&"Lisbon".equals(name))name="Lisboa";
            if(!"PT".equals(country)&&!"ES".equals(country))continue;
            SearchPoint p=SearchPoint.of(row.optDouble(4),row.optDouble(3));if(p==null)continue;
            String first=basic(name),second=basic(nativeName);
            boolean exact=term.equals(first)||term.equals(second);
            if(pass==0?!exact:exact||(!first.contains(term)&&!second.contains(term)))continue;
            String label=name+" ("+country+")";
            if(labels.add(label))hits.add(new Hit(label,p));
        }
        return hits;
    }
}
