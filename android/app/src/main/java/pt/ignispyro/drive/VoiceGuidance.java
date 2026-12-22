package pt.ignispyro.drive;

import java.util.List;

/** Local speech policy. All distances are already projected along the active route. */
final class VoiceGuidance {
    static final String PT="pt-PT", EN="en-GB";
    static boolean knownLocale(String language){return PT.equals(language)||EN.equals(language);}
    static final class Cue {
        final int step,phase; final long time; final String text;
        Cue(int step,int phase,long time,String text){this.step=step;this.phase=phase;this.time=time;this.text=text;}
    }
    private int spokenStep=-1,phase;
    private double lastAlong=Double.NaN;
    private long lastFix,lastSpoken=-20_000;
    void reset(){spokenStep=-1;phase=0;lastSpoken=-20_000;pause();}
    void pause(){lastAlong=Double.NaN;lastFix=0;}
    Cue next(List<String> labels,int step,double along,double remaining,double accuracy,double speed,
             double bearing,double routeBearing,long stamp,long now,String language,boolean active){
        if(!active||!knownLocale(language)||step<0||step>=labels.size()||stamp<=0||stamp>now||
            now-stamp>4000||!(accuracy>0&&accuracy<=25)||!Double.isFinite(along)||!Double.isFinite(remaining)){
            pause();return null;
        }
        if(stamp<=lastFix)return null;
        double delta=along-lastAlong;
        boolean progress=lastFix>0&&stamp-lastFix<=6000&&delta>=Math.max(2,accuracy/4)&&delta<=100;
        lastAlong=along;lastFix=stamp;
        if(!progress||step<spokenStep||remaining<0||now-lastSpoken<4500||labels.get(step).isEmpty())return null;
        if(Double.isFinite(bearing)&&Double.isFinite(routeBearing)&&
            Math.abs(((bearing-routeBearing+540)%360)-180)>75)return null;
        double speedScale=Double.isFinite(speed)?Math.min(38,Math.max(3,speed)):12;
        double immediate=Math.min(65,Math.max(27,speedScale*2.7));
        double early=Math.min(320,Math.max(110,speedScale*10));
        int nextPhase=remaining<=immediate?2:remaining>=immediate+35&&remaining<=early?1:0;
        if(nextPhase==0||(step==spokenStep&&nextPhase<=phase))return null;
        String action=labels.get(step);
        if(nextPhase==1){
            long meters=Math.round(remaining/10)*10;
            action=(EN.equals(language)?"In "+meters+" metres, ":"Daqui a "+meters+" metros, ")+action;
        }
        return new Cue(step,nextPhase,now,action);
    }
    void spoken(Cue cue){spokenStep=cue.step;phase=cue.phase;lastSpoken=cue.time;}

    static String fallback(String language,String type,String direction,int exit){
        boolean en=EN.equals(language);
        switch(type){
            case "depart": case "arrive": return "";
            case "roundabout":case "rotary":case "roundabout turn":
                if(exit>0&&exit<=12)return en?"At the roundabout, take exit number "+exit+".":"Na rotunda, usa a saída número "+exit+".";
                return en?"Enter the roundabout.":"Entra na rotunda.";
            case "exit roundabout":case "exit rotary":return en?"Exit the roundabout.":"Sai da rotunda.";
            case "off ramp":return en?"Take the exit.":"Usa a saída.";
            case "on ramp":return en?"Take the slip road.":"Entra na via de acesso.";
            case "merge":return side(en,direction,"Merge","Entra na via");
            case "fork":return side(en,direction,"Keep","Mantém-te");
            case "turn":case "continue":case "end of road":case "new name":
                switch(direction){
                    case "left":case "sharp left":return en?"Turn left.":"Vira à esquerda.";
                    case "right":case "sharp right":return en?"Turn right.":"Vira à direita.";
                    case "slight left":return en?"Bear left.":"Segue ligeiramente à esquerda.";
                    case "slight right":return en?"Bear right.":"Segue ligeiramente à direita.";
                    case "uturn":return en?"Make a U-turn.":"Inverte o sentido.";
                    case "straight":return en?"Continue straight.":"Segue em frente.";
                }
        }
        return "";
    }
    private static String side(boolean en,String direction,String verb,String pt){
        if(direction.endsWith("left"))return en?verb+" left.":pt+" à esquerda.";
        if(direction.endsWith("right"))return en?verb+" right.":pt+" à direita.";
        return "";
    }
    static String speech(String language,String trustedLanguage,String provider,String type,String direction,int exit){
        if("depart".equals(type)||"arrive".equals(type)||!knownLocale(language))return "";
        return language.equals(trustedLanguage)&&!provider.isEmpty()?provider:fallback(language,type,direction,exit);
    }
}