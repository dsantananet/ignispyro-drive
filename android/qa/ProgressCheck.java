package pt.ignispyro.drive;

import java.util.List;

final class ProgressCheck {
    private static Progress.Point p(double lon) { return new Progress.Point(lon,40); }
    private static void eq(int got,int want){ if(got!=want)throw new AssertionError(got+" != "+want); }
    public static void main(String[] args) {
        var path=List.of(p(-7),p(-6.999),p(-6.998),p(-6.997));
        var state=new Progress(path,List.of(path.get(0),path.get(1),path.get(3)));
        if(!state.isUsable())throw new AssertionError("usable route");
        eq(state.update(p(-7),99,20000,21000),Progress.UNRELIABLE);
        eq(state.update(p(-7),11,10000,21000),Progress.UNRELIABLE);
        eq(state.update(p(-7),11,22000,21000),Progress.UNRELIABLE);
        eq(state.update(p(-6.997),11,20000,21000),Progress.OFF_ROUTE);
        eq(state.update(p(-7),11,20000,21000),0);
        eq(state.update(p(-7),11,20000,21000),Progress.UNRELIABLE);
        eq(state.update(p(-6.9996),11,23000,24000),1);
        eq(state.update(new Progress.Point(-6.999,40.002),11,25000,26000),Progress.OFF_ROUTE);
        eq(state.update(p(-6.9985),11,26000,27000),2);
        eq(state.update(p(-6.997),11,30000,31000),Progress.FINISHED);
        if(new Progress(path,List.of(p(-7),new Progress.Point(Double.NaN,40))).isUsable())
            throw new AssertionError("unusable missing step coordinates");
        if(new Progress(path,List.of(p(-7),new Progress.Point(-6.997,40.1))).isUsable())
            throw new AssertionError("unusable off-path steps");
        System.out.println("Progress: passed 13 guards/states");
    }
}
