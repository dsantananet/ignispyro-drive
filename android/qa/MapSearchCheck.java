package pt.ignispyro.drive;

import org.json.JSONArray;

public final class MapSearchCheck {
    private static int n;
    private static void test(boolean yes,String message){if(!yes)throw new AssertionError(message);n++;}
    public static void main(String[] args){
        MapHold h=new MapHold(9);
        h.down(20,25,100,true);
        test(!h.fire(3099,true),"must not fire after 2,999 ms");
        test(h.fire(3100,true),"fires at 3,000 ms");
        test(!h.fire(4000,true),"only one hold");
        test(h.x()==20&&h.y()==25,"retain original anchor");
        h.down(20,25,100,true);h.move(25,26,1);test(h.fire(3100,true),"minor jitter stays armed");
        h.down(20,25,100,true);h.move(32,26,1);h.move(20,25,1);test(!h.fire(3100,true),"pan permanently cancels hold");
        h.down(20,25,100,true);h.move(20,25,2);test(!h.fire(3100,true),"pinch cancels hold");
        h.down(20,25,100,true);h.cancel();test(!h.fire(3100,true),"up, interruption or lifecycle cancel");
        h.down(20,25,100,false);test(!h.fire(3100,true),"cannot arm when a report or navigation is active");
        h.down(20,25,100,true);test(!h.fire(3100,false),"recheck before firing, protects new report or navigation");
        h.down(20,25,100,true);h.down(1,2,2900,true);test(!h.fire(3100,true),"second down restarts timer");
        test(h.fire(5900,true)&&h.x()==1&&h.y()==2,"second hold keeps its own anchor");
        SearchPoint p=SearchPoint.coordinates("39.7000, -7.1000");
        test(p!=null&&p.lat==39.7&&p.lon==-7.1,"decimal comma separator");
        test("39.700000, -7.100000".equals(p.formatted()),"clipboard coordinate format");
        test(SearchPoint.coordinates("39,7000; -7,1000")!=null,"Portuguese decimal format");
        test(SearchPoint.coordinates("39.7 -7.1")!=null,"space format");
        test(SearchPoint.coordinates("-7.1, 39.7")==null,"don't silently swap input");
        test(SearchPoint.looksLikeCoordinates("48, 2")&&SearchPoint.coordinates("48, 2")==null,"reject out of region");
        test(!SearchPoint.looksLikeCoordinates("Rua Fictícia 7"),"street not mistaken for coords");
        test(SearchPoint.coordinates("NaN, -7")==null,"reject nonfinite");
        test(SearchPoint.of(Double.NaN, -7)==null,"reject nonfinite from map/server");
        var rows=new JSONArray("[[\"Árvore de Teste\",\"Arvore de Teste\",\"PT\",-7.1,39.7],[\"Árvore\",\"Arvore\",\"PT\",-7.1,39.7],[\"Árvore\",\"Arvore\",\"ES\",-2,41],[\"Árvore\",\"Arvore\",\"FR\",2,48],[\"Árvore\",\"Arvore\",\"ES\",-2,41]]");
        var matches=LocalitySearch.find(rows,"arvore");
        test(matches.size()==3,"first pass exact, filter outside Iberia, avoid duplicates");
        test(matches.get(0).label.equals("Árvore (PT)"),"accent folding and exact name first");
        test(matches.get(1).label.equals("Árvore (ES)"),"preserve country distinction");
        test(LocalitySearch.find(rows,"endereço sem dados 20").isEmpty(),"no fictitious results");
        System.out.println("Map hold, coordinates and offline matching: "+n+" checks passed");
    }
}
