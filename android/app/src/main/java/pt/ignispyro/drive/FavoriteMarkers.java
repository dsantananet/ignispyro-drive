package pt.ignispyro.drive;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import org.maplibre.android.maps.Style;

/** Local-only marker sprites: no personal data leaves the controller. */
final class FavoriteMarkers {
    static final int WIDTH_DP=42, HEIGHT_DP=48, HIT_SLACK_DP=10;
    static final String POI="ignispyro-search-poi-pin";
    private FavoriteMarkers() {}
    static void images(Style style){
        style.addImage(FavoriteMapData.HOME,make(0));style.addImage(FavoriteMapData.WORK,make(1));style.addImage(FavoriteMapData.OTHER,make(2));
    }
    static Bitmap make(int slot){
        Bitmap bitmap=Bitmap.createBitmap(WIDTH_DP,HEIGHT_DP,Bitmap.Config.ARGB_8888);
        // MapLibre uses Bitmap density divided by 160 as sprite pixel ratio.
        bitmap.setDensity(android.util.DisplayMetrics.DENSITY_DEFAULT);
        Canvas c=new Canvas(bitmap);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        final float scale=HEIGHT_DP/40f;
        c.translate((WIDTH_DP-34f*scale)/2f,0f);
        c.scale(scale,scale);
        Path pin=new Path();
        pin.moveTo(17,38);pin.cubicTo(12,33,1.5f,25,1.5f,17);
        pin.cubicTo(1.5f,8,8,2,17,2);pin.cubicTo(26,2,32.5f,8,32.5f,17);
        pin.cubicTo(32.5f,25,22,33,17,38);pin.close();
        p.setColor(0xBE101827);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2.5f);c.drawPath(pin,p);
        p.setStyle(Paint.Style.FILL);p.setColor(slot==3?0xff172E46:(slot==4?0xff426241:0xff075985));c.drawPath(pin,p);
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2.2f);p.setColor(Color.WHITE);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
        c.drawPath(pin,p);
        if(slot==0){
            Path house=new Path();house.moveTo(9,17);house.lineTo(17,10);house.lineTo(25,17);
            house.moveTo(11,16);house.lineTo(11,23);house.lineTo(15,23);house.lineTo(15,19);house.lineTo(19,19);
            house.lineTo(19,23);house.lineTo(23,23);house.lineTo(23,16);c.drawPath(house,p);
        }else if(slot==1){
            c.drawRoundRect(9.5f,14.5f,24.5f,23,1.5f,1.5f,p);
            Path handle=new Path();handle.moveTo(14,14.5f);handle.lineTo(14,11);handle.lineTo(20,11);handle.lineTo(20,14.5f);c.drawPath(handle,p);
            c.drawLine(10,18.3f,24,18.3f,p);
        }else if(slot==4){
            c.drawRoundRect(9.5f,12f,24.5f,23f,2f,2f,p);
            c.drawCircle(17f,17.5f,3.8f,p);
            c.drawLine(13f,12f,15f,9f,p);
            c.drawLine(15f,9f,20f,9f,p);
        }else if(slot==3){
            c.drawCircle(17f,17f,6f,p);
            c.drawLine(17f,8f,17f,12f,p);
            c.drawLine(17f,22f,17f,26f,p);
            c.drawLine(8f,17f,12f,17f,p);
            c.drawLine(22f,17f,26f,17f,p);
        }else{
            Path star=new Path();
            for(int i=0;i<10;i++){
                double a=(i*36-90)*Math.PI/180;double r=i%2==0?8:3.5;
                float x=(float)(17+r*Math.cos(a)),y=(float)(17+r*Math.sin(a));
                if(i==0)star.moveTo(x,y);else star.lineTo(x,y);
            }
            star.close();c.drawPath(star,p);
        }
        return bitmap;
    }
}
