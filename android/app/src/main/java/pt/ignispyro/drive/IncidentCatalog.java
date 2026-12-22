package pt.ignispyro.drive;

import java.util.Locale;

final class IncidentCatalog {
    private IncidentCatalog() {}
    static final String[] TOM = {"unknown","accident","fog","dangerousConditions","rain","ice","jam","laneClosed","roadClosed","roadWorks","wind","flooding","brokenDownVehicle"};
    static final String[] COMMUNITY = {"accident","jam","slow","shoulder_vehicle","hazard","closure"};
    private static final String[] T_PT={"Incidente sem tipo indicado","Acidente","Nevoeiro","Perigo na via","Chuva","Gelo","Congestionamento","Via fechada","Estrada cortada","Obras","Vento","Inundação","Veículo avariado"};
    private static final String[] T_EN={"Unspecified incident","Collision","Fog","Dangerous road conditions","Rain","Ice","Congestion","Lane closed","Road closed","Roadworks","Wind","Flooding","Broken-down vehicle"};
    private static final String[] C_PT={"Acidente","Congestionamento","Trânsito lento","Veículo na berma","Obstáculo","Estrada cortada"};
    private static final String[] C_EN={"Collision","Congestion","Slow traffic","Vehicle on the shoulder","Obstacle","Road closed"};
    // Same palette as the web map. Marker shape and glyph still encode source and type.
    static int background(String kind){
        if(kind==null)return 0xff475569;
        return switch(kind){
            case "accident" -> 0xffB42318;
            case "slow" -> 0xff806014;
            case "jam" -> 0xffA4420A;
            case "closure","roadClosed","laneClosed" -> 0xff17212B;
            case "roadWorks" -> 0xffA94E15;
            case "hazard","dangerousConditions" -> 0xff765300;
            case "fog","rain","ice","wind","flooding" -> 0xff17588B;
            case "shoulder_vehicle","brokenDownVehicle" -> 0xff4C478F;
            default -> 0xff475569;
        };
    }

    static String label(String type,boolean community,boolean english){
        String[] keys=community?COMMUNITY:TOM;
        String[] labels=community?(english?C_EN:C_PT):(english?T_EN:T_PT);
        for(int i=0;i<keys.length;i++) if(keys[i].equals(type)) return labels[i];
        return english?"Unspecified incident":"Incidente sem tipo indicado";
    }
    static String cleanText(String s,int max){
        if(s==null)return "";
        StringBuilder out=new StringBuilder();boolean space=false;
        for(int i=0;i<s.length()&&out.length()<max;){
            int c=s.codePointAt(i);i+=Character.charCount(c);
            if(Character.isWhitespace(c)||Character.isSpaceChar(c)){space=out.length()>0;continue;}
            if(Character.isISOControl(c)||Character.getType(c)==Character.FORMAT||
                Character.getType(c)==Character.SURROGATE)continue;
            int need=Character.charCount(c)+(space?1:0);
            if(out.length()+need>max)break;
            if(space)out.append(' ');space=false;out.appendCodePoint(c);
        }
        return out.toString();
    }
    static String iconExpression(boolean community){
        String tag=community?"type":"icon_category_0",prefix=community?"community-icon-":"tomtom-icon-";
        StringBuilder s=new StringBuilder("[\"match\",[\"to-string\",[\"get\",\""+tag+"\"]]");
        for(String kind:community?COMMUNITY:TOM)s.append(",\"").append(kind).append("\",\"").append(prefix).append(kind).append("\"");
        return s.append(",\"").append(prefix).append("unknown\"]").toString();
    }
    static Long timestamp(String v){
        if(v==null||!v.matches("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(\\.\\d{1,9})?(Z|[+-]\\d{2}:\\d{2})"))return null;
        java.text.SimpleDateFormat sdf=new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ",Locale.ROOT);
        sdf.setLenient(false);
        try{
            String normalized=v.replaceFirst("\\.\\d+(?=[Z+-])","").replaceFirst("Z$","+0000").replaceFirst("([+-]\\d{2}):(\\d{2})$","$1$2");
            return sdf.parse(normalized).getTime();
        }catch(java.text.ParseException ignored){return null;}
    }
    static String minutes(int seconds,boolean english){
        if(seconds<=0||seconds>86400)return "";
        return String.format(Locale.ROOT,"%d min",Math.max(1,(seconds+59)/60));
    }
}
