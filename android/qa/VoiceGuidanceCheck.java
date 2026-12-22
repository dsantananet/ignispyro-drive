package pt.ignispyro.drive;
import java.util.List;

public class VoiceGuidanceCheck {
    static int checks;
    static void yes(boolean yes){checks++;if(!yes)throw new AssertionError(checks);}
    static VoiceGuidance.Cue at(VoiceGuidance v,int step,double along,double remaining,long ms,double bearing,boolean active){
        return v.next(List.of("","Take the second exit.","Turn right."),step,along,remaining,8,15,bearing,90,ms,ms,VoiceGuidance.EN,active);
    }
    public static void main(String[] args){
        VoiceGuidance v=new VoiceGuidance();
        yes(VoiceGuidance.speech("en-GB","pt-PT","Texto português","roundabout","right",2).contains("exit number 2"));
        yes(VoiceGuidance.speech("pt-PT","pt-PT","Texto português","roundabout","right",2).equals("Texto português"));
        yes(VoiceGuidance.speech("en-GB","","Vira à esquerda","unknown","left",0).isEmpty());
        yes(VoiceGuidance.speech("pt-PT","pt-PT","Chegaste","arrive","straight",0).isEmpty());
        yes(VoiceGuidance.speech("en-GB","en-GB","Turn right.","turn","right",0).equals("Turn right."));
        yes(at(v,1,5,145,1000,90,true)==null);
        VoiceGuidance.Cue early=at(v,1,20,130,2000,90,true);
        yes(early!=null&&early.phase==1&&early.text.startsWith("In 130 metres"));v.spoken(early);
        yes(at(v,1,35,115,3000,90,true)==null);
        yes(at(v,1,110,40,8000,270,true)==null);
        yes(at(v,1,106,44,9000,90,true)==null);
        VoiceGuidance.Cue near=at(v,1,123,27,10000,90,true);
        yes(near!=null&&near.phase==2);v.spoken(near);
        yes(at(v,1,130,20,15000,90,true)==null);
        yes(at(v,2,135,36,16000,90,false)==null);
        yes(at(v,2,149,22,17000,90,true)==null);
        yes(at(v,2,161,-1,18000,90,true)==null);
        yes(v.next(List.of("Turn left"),0,2,24,7,10,90,90,18000,23000,"en-GB",true)==null);
        yes(v.next(List.of("Turn left"),0,2,24,31,10,90,90,24000,24000,"en-GB",true)==null);
        Progress.Point a=new Progress.Point(-7.505,40.280),b=new Progress.Point(-7.503,40.280),
            c=new Progress.Point(-7.503,40.281),d=new Progress.Point(-7.501,40.281);
        Progress route=new Progress(List.of(a,b,c,d),List.of(a,b,c,d));
        yes(route.isUsable());
        yes(route.update(a,7,1000,1000)==0);
        yes(route.update(new Progress.Point(-7.5043,40.280),7,2500,2500)==1);
        yes(route.projectedAlong()>50&&route.distanceToStep(1)>100);
        yes(Math.abs(route.forwardBearing()-90)<5);
        yes(route.update(new Progress.Point(-7.504,40.283),7,4500,4500)==Progress.OFF_ROUTE);
        yes(route.update(c,7,5000,15001)==Progress.UNRELIABLE);
        Progress loop=new Progress(List.of(a,b,c,b,d),List.of(a,b,c,b,d));
        yes(loop.isUsable());
        yes(loop.update(a,8,1000,1000)==0);
        yes(loop.update(new Progress.Point(-7.5043,40.280),8,2600,2600)==1);
        yes(loop.projectedAlong()<100);
        System.out.println("Voice policy and projected route: "+checks+" checks passed");
    }
}