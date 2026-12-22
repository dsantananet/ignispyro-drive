package pt.ignispyro.drive;

import java.util.HashSet;
import java.util.Set;

public final class IncidentCatalogCheck {
    private static int n;
    private static void check(boolean yes,String why){
        if(!yes)throw new AssertionError(why);n++;
    }
    public static void main(String[] args){
        for(boolean community:new boolean[]{false,true}){
            String[] keys=community?IncidentCatalog.COMMUNITY:IncidentCatalog.TOM;
            Set<String> pt=new HashSet<>(),en=new HashSet<>();
            String expr=IncidentCatalog.iconExpression(community);
            String prefix=community?"community-icon-":"tomtom-icon-";
            for(String key:keys){
                check(pt.add(IncidentCatalog.label(key,community,false)),key+" duplicate PT");
                check(en.add(IncidentCatalog.label(key,community,true)),key+" duplicate EN");
                check(expr.contains("\""+key+"\",\""+prefix+key+"\""),key+" missing icon");
            }
        }
        check(IncidentCatalog.label("slow",true,false).equals("Trânsito lento"),"slow PT");
        check(IncidentCatalog.label("shoulder_vehicle",true,true).equals("Vehicle on the shoulder"),"shoulder EN");
        check(IncidentCatalog.label("roadWorks",false,false).equals("Obras"),"works PT");
        check(IncidentCatalog.label("unexpected",false,true).equals("Unspecified incident"),"fallback label");
        check(IncidentCatalog.cleanText("  Queda\n de\u202E árvore  ",200).equals("Queda de árvore"),"clean plain text");
        check(IncidentCatalog.cleanText("abcd😀",5).equals("abcd"),"whole Unicode");
        check(IncidentCatalog.cleanText("x".repeat(361),360).length()==360,"description bound");
        check(IncidentCatalog.timestamp(null)==null,"null timestamp");
        check(IncidentCatalog.timestamp("")==null,"missing timestamp");
        check(IncidentCatalog.timestamp("2026-02-31T12:05:11Z")==null,"invalid date");
        check(IncidentCatalog.timestamp("2026-12-22T13:03:04.838Z").equals(IncidentCatalog.timestamp("2026-12-22T14:03:04+01:00")),"equivalent ISO offsets");
        check(IncidentCatalog.timestamp("2026-12-22T13:03:04junk")==null,"invalid suffix");
        check(IncidentCatalog.minutes(61,false).equals("2 min"),"round up delay");
        check(IncidentCatalog.minutes(0,false).isEmpty(),"missing delay");
        check(IncidentCatalog.minutes(Integer.MAX_VALUE,true).isEmpty(),"invalid delay");
        System.out.println("IncidentCatalog: "+n+" checks passed");
    }
}
