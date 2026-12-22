package pt.ignispyro.drive;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import org.maplibre.android.maps.Style;

final class IncidentIcons {
    private static final String TOM="tomtom-icon-", COMMUNITY="community-icon-";
    private IncidentIcons() {}
    static void add(Style s,boolean community) {
        String prefix=community?COMMUNITY:TOM;
        for(String kind:community?IncidentCatalog.COMMUNITY:IncidentCatalog.TOM)
            s.addImage(prefix+kind,make(kind,community));
        if(community)s.addImage(prefix+"unknown",make("unknown",true));
    }
    static Bitmap make(String kind,boolean community) {
        Bitmap image=Bitmap.createBitmap(32,32,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(image); Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xba0d1722);
        if(community)c.drawRoundRect(0.7f,0.7f,31.3f,31.3f,8,8,p);else c.drawCircle(16,16,15.3f,p);
        p.setColor(Color.WHITE);
        if(community)c.drawRoundRect(2,2,30,30,7,7,p);else c.drawCircle(16,16,14,p);
        p.setColor(IncidentCatalog.background(kind));
        if(community)c.drawRoundRect(4,4,28,28,5,5,p);else c.drawCircle(16,16,12,p);
        p.setColor(Color.WHITE);p.setStrokeWidth(1.8f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
        p.setStyle(Paint.Style.STROKE);
        switch(kind){
            case "accident":
                line(c,p,16,8,17,13,22,11,20,16,23,19,18,19,16,24,14,19,9,20,12,16,10,12,15,13,16,8); break;
            case "jam":
                for(int y=10;y<=22;y+=6){c.drawLine(13,y,22,y,p);c.drawLine(10,y,10.3f,y,p);}break;
            case "slow":
                c.drawArc(9,9,23,23,180,180,false,p);line(c,p,11,19,16,19,14,15);c.drawLine(20,19,22,19,p);break;
            case "shoulder_vehicle":
                c.drawRoundRect(9,12,16,21,2,2,p);c.drawLine(10,15,15,15,p);c.drawLine(20,9,20,23,p);break;
            case "brokenDownVehicle":
                c.drawRoundRect(9,13,23,21,2,2,p);line(c,p,11,13,13,10,19,10,21,13);
                c.drawLine(11,21,11,23,p);c.drawLine(21,21,21,23,p);c.drawLine(13,17,19,17,p);break;
            case "closure":case "roadClosed":
                c.drawCircle(16,16,7,p);c.drawLine(12,16,20,16,p);break;
            case "laneClosed":
                line(c,p,11,23,11,10);line(c,p,21,23,21,17,16,11);c.drawLine(16,21,16,19,p);break;
            case "roadWorks":
                line(c,p,9,20,11,12,21,12,23,20,9,20);c.drawLine(14,19,18,13,p);c.drawLine(10,20,10,23,p);c.drawLine(22,20,22,23,p);break;
            case "hazard":case "dangerousConditions":
                line(c,p,16,9,23,22,9,22,16,9);c.drawLine(16,14,16,17,p);c.drawPoint(16,19.5f,p);break;
            case "fog":
                c.drawLine(10,12,20,12,p);c.drawLine(9,16,23,16,p);c.drawLine(12,20,21,20,p);break;
            case "rain":
                line(c,p,9,15,16,10,23,15);for(int x=12;x<=22;x+=5)c.drawLine(x,17,x-2,21,p);break;
            case "ice":
                c.drawLine(16,9,16,23,p);c.drawLine(10,12.5f,22,19.5f,p);c.drawLine(10,19.5f,22,12.5f,p);break;
            case "wind":
                line(c,p,9,13,19,13,21,10);line(c,p,9,17,23,17);line(c,p,10,21,18,21,20,23);break;
            case "flooding":
                for(int y=13;y<=21;y+=4)line(c,p,8,y,11,y-1.6f,15,y,19,y-1.6f,23,y);break;
            default:
                p.setStyle(Paint.Style.FILL);p.setTypeface(Typeface.DEFAULT_BOLD);p.setTextAlign(Paint.Align.CENTER);p.setTextSize(17);c.drawText("?",16,22,p);
        }
        return image;
    }
    private static void line(Canvas c,Paint p,float... a){
        Path path=new Path();path.moveTo(a[0],a[1]);for(int i=2;i<a.length;i+=2)path.lineTo(a[i],a[i+1]);c.drawPath(path,p);
    }
}
