package pt.ignispyro.drive;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import org.maplibre.android.maps.Style;

/** Local-only marker sprites: no personal data leaves the controller. */
final class FavoriteMarkers {
    private FavoriteMarkers() {}
    static void images(Style style){
        style.addImage(FavoriteMapData.HOME,make(0));style.addImage(FavoriteMapData.WORK,make(1));style.addImage(FavoriteMapData.OTHER,make(2));
    }
    static Bitmap make(int slot){
        Bitmap bitmap=Bitmap.createBitmap(34,40,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(bitmap);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Path pin=new Path();
        pin.moveTo(17,38);pin.cubicTo(12,33,1.5f,25,1.5f,17);
        pin.cubicTo(1.5f,8,8,2,17,2);pin.cubicTo(26,2,32.5f,8,32.5f,17);
        pin.cubicTo(32.5f,25,22,33,17,38);pin.close();
        p.setColor(0xBE101827);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2.5f);c.drawPath(pin,p);
        p.setStyle(Paint.Style.FILL);p.setColor(0xff075985);c.drawPath(pin,p);
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.8f);p.setColor(Color.WHITE);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
        c.drawPath(pin,p);
        if(slot==0){
            Path house=new Path();house.moveTo(9,17);house.lineTo(17,10);house.lineTo(25,17);
            house.moveTo(11,16);house.lineTo(11,23);house.lineTo(15,23);house.lineTo(15,19);house.lineTo(19,19);
            house.lineTo(19,23);house.lineTo(23,23);house.lineTo(23,16);c.drawPath(house,p);
        }else if(slot==1){
            c.drawRoundRect(9.5f,14.5f,24.5f,23,1.5f,1.5f,p);
            Path handle=new Path();handle.moveTo(14,14.5f);handle.lineTo(14,11);handle.lineTo(20,11);handle.lineTo(20,14.5f);c.drawPath(handle,p);
            c.drawLine(10,18.3f,24,18.3f,p);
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
