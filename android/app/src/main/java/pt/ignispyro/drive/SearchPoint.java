package pt.ignispyro.drive;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class SearchPoint {
    private static final String DOT="[+-]?(?:\\d{1,3}(?:\\.\\d{1,10})?|\\.\\d{1,10})";
    private static final String DEC="[+-]?(?:\\d{1,3}(?:[.,]\\d{1,10})?|[.,]\\d{1,10})";
    private static final Pattern SEPARATED=Pattern.compile("^("+DEC+")\\s*;\\s*("+DEC+")$");
    private static final Pattern COMMA_OR_SPACE=Pattern.compile("^("+DOT+")(?:\\s*,\\s*|\\s+)("+DOT+")$");
    final double lat,lon;
    private SearchPoint(double lat,double lon){this.lat=lat;this.lon=lon;}
    static SearchPoint of(double lat,double lon){
        return RouteService.inIberia(lon,lat)?new SearchPoint(lat,lon):null;
    }
    static SearchPoint coordinates(String value) {
        if(value==null||value.length()>96)return null;
        Matcher m=SEPARATED.matcher(value.trim());
        if(!m.matches()){
            m=COMMA_OR_SPACE.matcher(value.trim());
            if(!m.matches())return null;
        }
        return of(Double.parseDouble(m.group(1).replace(',','.')),Double.parseDouble(m.group(2).replace(',','.')));
    }
    static boolean looksLikeCoordinates(String value){
        return value!=null&&value.length()<=96&&(SEPARATED.matcher(value.trim()).matches()||
            COMMA_OR_SPACE.matcher(value.trim()).matches());
    }
    String formatted(){return String.format(Locale.ROOT,"%.6f, %.6f",lat,lon);}
}
