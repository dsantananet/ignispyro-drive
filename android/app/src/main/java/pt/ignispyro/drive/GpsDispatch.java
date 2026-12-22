package pt.ignispyro.drive;

final class GpsDispatch {
    static final int ORIGIN=1, ROUTE=2, REPORT=3, FREE=4;
    enum Action {NONE,ORIGIN,ROUTE,REPORT,FREE}
    static Action select(int action,boolean tracking,boolean selecting,boolean originMissing,
                         boolean reportSelected,boolean routeReady){
        if(tracking)return Action.NONE;
        switch(action){
            case ORIGIN: return selecting&&originMissing?Action.ORIGIN:Action.NONE;
            case ROUTE: return routeReady&&!selecting?Action.ROUTE:Action.NONE;
            case REPORT: return reportSelected&&!selecting?Action.REPORT:Action.NONE;
            case FREE: return !selecting?Action.FREE:Action.NONE;
            default: return Action.NONE;
        }
    }
}
