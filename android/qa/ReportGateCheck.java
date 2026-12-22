package pt.ignispyro.drive;

final class ReportGateCheck {
    private static void is(boolean rule,String detail){if(!rule)throw new AssertionError(detail);}
    public static void main(String[] args){
        long now=15000,valid=14000;
        is(ReportGate.usable(10,valid,now),"fresh GPS available");
        is(!ReportGate.usable(45,valid,now),"imprecise falls back to pin");
        is(!ReportGate.usable(8,4000,now),"expired falls back to pin");
        is(!ReportGate.usable(8,16000,now),"future rejected");
        is(ReportGate.motion(0.2,0.8,valid,now)==ReportGate.Motion.PARKED,"reliable stationary");
        is(ReportGate.motion(12,Double.NaN,valid,now)==ReportGate.Motion.MOVING,"motion conservative");
        is(ReportGate.motion(0.2,Double.NaN,valid,now)==ReportGate.Motion.UNKNOWN,"unknown uncertainty");
        is(ReportGate.motion(0.7,0.5,valid,now)==ReportGate.Motion.UNKNOWN,"ambiguous slow motion");
        is(ReportGate.motion(5,0.4,4000,now)==ReportGate.Motion.UNKNOWN,"expired motion unsafe");
        is(ReportGate.canSend(ReportGate.Motion.PARKED,false,false),"two-tap path after consent");
        is(!ReportGate.canSend(ReportGate.Motion.UNKNOWN,false,true),"unknown requires parked confirmation");
        is(ReportGate.canSend(ReportGate.Motion.UNKNOWN,true,false),"unknown with parked confirmation");
        is(!ReportGate.canSend(ReportGate.Motion.MOVING,true,false),"driver or false stopped claim blocked");
        is(ReportGate.canSend(ReportGate.Motion.MOVING,false,true),"passenger explicit");
        System.out.println("Community safety gates: 14 stationary/moving/passenger/freshness cases OK.");
    }
}
