package pt.ignispyro.drive;

import java.util.ArrayList;
import org.maplibre.geojson.Feature;
import org.maplibre.geojson.FeatureCollection;
import org.maplibre.geojson.Point;

/** Snapshots only the data the in-memory map renderer needs; names stay in FavoriteBook. */
final class FavoriteMapData {
    static final String HOME="favorite-home", WORK="favorite-work", OTHER="favorite-star";
    private FavoriteMapData() {}
    static String icon(int slot){return slot==0?HOME:slot==1?WORK:OTHER;}
    static FeatureCollection collection(FavoriteBook favorites){
        ArrayList<Feature> pins=new ArrayList<>();
        for(FavoriteBook.Place place:favorites.places()){
            Feature p=Feature.fromGeometry(Point.fromLngLat(place.lon,place.lat));
            p.addNumberProperty("slot",place.slot);
            p.addStringProperty("icon",icon(place.slot));
            pins.add(p);
        }
        return FeatureCollection.fromFeatures(pins);
    }
}
