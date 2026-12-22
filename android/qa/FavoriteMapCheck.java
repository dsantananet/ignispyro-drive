package pt.ignispyro.drive;

import java.util.HashSet;
import org.maplibre.geojson.Feature;
import org.maplibre.geojson.FeatureCollection;
import org.maplibre.geojson.Point;

public final class FavoriteMapCheck {
    private static int n;
    private static void check(boolean yes,String why){
        if(!yes)throw new AssertionError(why);n++;
    }
    private static Feature bySlot(FeatureCollection items,int slot){
        for(Feature f:items.features())if(f.getNumberProperty("slot").intValue()==slot)return f;
        return null;
    }
    private static double channel(int v){
        double x=v/255.0;
        return x<0.04045?x/12.92:Math.pow((x+.055)/1.055,2.4);
    }
    private static double whiteContrast(int c){
        double lum=.2126*channel(c>>16&255)+.7152*channel(c>>8&255)+.0722*channel(c&255);
        return 1.05/(lum+.05);
    }
    public static void main(String[] args){
        FavoriteBook b=FavoriteBook.decode(null);
        check(FavoriteMapData.collection(b).features().isEmpty(),"empty placeholders must not create markers");
        check(b.put(0,"Fixture Private House",-8.1,39.2),"choose home");
        check(b.put(1,"Fixture work",-8.3,39.2),"choose work");
        check(b.put(4,"Fixture site",-8.3,39.5),"choose other");
        b=FavoriteBook.decode(b.encode());
        FeatureCollection data=FavoriteMapData.collection(b);
        check(data.features().size()==3,"render markers after restart");
        check(bySlot(data,0).getStringProperty("icon").equals("favorite-home"),"home glyph");
        check(bySlot(data,1).getStringProperty("icon").equals("favorite-work"),"work glyph");
        check(bySlot(data,4).getStringProperty("icon").equals("favorite-star"),"other glyph");
        check(((Point)bySlot(data,0).geometry()).longitude()==-8.1,"home anchored correctly");
        check(!data.toJson().contains("Fixture"),"private names must not enter the renderer data");
        check(b.put(0,"Fixture renamed",-9.5,38.1),"home changed");
        data=FavoriteMapData.collection(b);
        check(((Point)bySlot(data,0).geometry()).longitude()==-9.5,"change immediately repositions marker");
        b.remove(0);
        check(bySlot(FavoriteMapData.collection(b),0)==null,"deletion immediately removes marker");
        check(bySlot(FavoriteMapData.collection(FavoriteBook.decode(b.encode())),0)==null,"deletion persists");
        HashSet<Integer> colors=new HashSet<>();
        for(String kind:new String[]{"accident","slow","jam","closure","roadWorks","dangerousConditions","rain","brokenDownVehicle","unknown"}){
            int c=IncidentCatalog.background(kind);
            check(colors.add(c),"major groups need distinct colors: "+kind);
            check(whiteContrast(c)>=4.5,"white glyph contrast: "+kind);
        }
        check(IncidentCatalog.background("flooding")==IncidentCatalog.background("rain"),"weather grouping");
        check(IncidentCatalog.background("hazard")==IncidentCatalog.background("dangerousConditions"),"origin-independent obstacle color");
        check(IncidentCatalog.background("roadClosed")==IncidentCatalog.background("closure"),"origin-independent closure color");
        System.out.println("Favorite map persistence, geometry, icon and incident contrast: "+n+" checks passed");
    }
}
