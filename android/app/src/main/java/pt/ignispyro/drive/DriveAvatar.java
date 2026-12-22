package pt.ignispyro.drive;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;

/** Six original IGNISPYRO badges. No user photos, network or identity data. */
final class DriveAvatar {
    static final int COUNT=6;
    private static final String[] PT={"Bússola","Pinga-Lume","Serra","Piloto","Raposa","Rota noturna"};
    private static final String[] EN={"Compass","Fire Sprite","Mountain","Driver","Fox","Night Route"};
    private static final int[] TOP={0xff137b76,0xffff9a43,0xff376cb4,0xff2a705e,0xff274660,0xff332d72};
    private static final int[] BASE={0xff092c52,0xff8e2042,0xff182940,0xff0a2b36,0xff12283b,0xff141e3b};
    private DriveAvatar(){}
    static int choice(int value){return value>=0&&value<COUNT?value:0;}
    static String label(int value,boolean en){return (en?EN:PT)[choice(value)];}
    static Bitmap draw(int size,int value,boolean signedIn){
        int kind=choice(value);size=Math.max(16,size);
        Bitmap bmp=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(bmp);c.scale(size/64f,size/64f);
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(7,4,50,59,TOP[kind],BASE[kind],Shader.TileMode.CLAMP));
        c.drawCircle(32,32,29,p);p.setShader(null);
        ring(c,p,32,32,28,2,0xffecf6ff);
        circle(c,p,32,39,19,0x21121c2c);
        switch(kind){
            case 0:
                ring(c,p,32,31,17,2,0xffb7fff0);
                line(c,p,32,13,32,17,2,0xffffffff);line(c,p,46,31,49,31,2,0xffffffff);
                line(c,p,32,45,32,49,2,0xffffffff);line(c,p,15,31,18,31,2,0xffffffff);
                polygon(c,p,0xffffc265,43,20,36,36,26,43,28,27);
                polygon(c,p,0xffffffff,43,20,33,32,26,43,28,27);
                circle(c,p,33,32,2.4f,0xff10263e);break;
            case 1:
                Path flame=new Path();flame.moveTo(32,11);flame.cubicTo(32,23,52,24,49,38);
                flame.cubicTo(46,54,18,54,16,39);flame.cubicTo(14,32,17,25,24,21);flame.cubicTo(23,28,25,30,27,30);flame.cubicTo(29,23,31,18,32,11);flame.close();
                p.setColor(0xff631f40);c.save();c.translate(0,2);c.drawPath(flame,p);c.restore();
                p.setShader(new LinearGradient(25,15,36,49,0xffffe490,0xffff8339,Shader.TileMode.CLAMP));c.drawPath(flame,p);p.setShader(null);
                polygon(c,p,0xfffff1ae,24,41,31,27,36,33,41,40,36,47,29,48);
                circle(c,p,29,37,1.7f,0xff562f40);circle(c,p,37,37,1.7f,0xff562f40);break;
            case 2:
                circle(c,p,43,18,6,0xffffd988);
                polygon(c,p,0xff73aeca,11,45,23,24,36,45);polygon(c,p,0xff456495,22,47,37,15,54,48);
                polygon(c,p,0xffeef8ff,27,36,37,15,46,35,39,32,35,35,32,33);
                polygon(c,p,0xff50bba7,11,46,22,42,30,45,40,39,52,46,48,50,16,50);break;
            case 3:
                circle(c,p,32,31,20,0xff173348);
                line(c,p,32,16,32,45,21,0xff345369);line(c,p,32,16,32,22,2,0xffebfbf7);line(c,p,32,41,32,47,2,0xffebfbf7);
                rect(c,p,20,23,25,40,2,0xff0f202d);rect(c,p,39,23,44,40,2,0xff0f202d);
                rect(c,p,23,17,41,45,7,0xffffbc65);
                rect(c,p,25,24,39,31,2,0xff103d57);rect(c,p,27,34,37,40,2,0xff527b90);
                rect(c,p,24,18,29,22,1,0xfffff3c7);rect(c,p,35,18,40,22,1,0xfffff3c7);break;
            case 4:
                polygon(c,p,0xffeb8448,15,16,29,22,36,22,49,15,50,35,40,46,32,51,24,46,14,35);
                polygon(c,p,0xff985042,17,19,25,25,18,29);polygon(c,p,0xff985042,47,19,39,25,47,29);
                polygon(c,p,0xffffe8d2,16,34,25,35,32,41,39,35,48,34,40,46,32,51,24,46);
                circle(c,p,23,33,2,0xff16283a);circle(c,p,41,33,2,0xff16283a);
                polygon(c,p,0xff182b41,28,41,36,41,32,46);break;
            default:
                circle(c,p,43,20,8,0xfffce5a2);circle(c,p,47,17,7,0xff332d72);
                circle(c,p,21,19,1.6f,0xffe6cfff);circle(c,p,31,25,1.4f,0xfff0e2ff);
                circle(c,p,17,31,1.2f,0xfff0e2ff);
                p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeWidth(6);p.setColor(0xff71dbcd);
                Path route=new Path();route.moveTo(15,43);route.cubicTo(22,33,26,46,33,39);route.cubicTo(37,34,40,33,48,37);c.drawPath(route,p);
                p.setStyle(Paint.Style.FILL);circle(c,p,15,43,3.8f,0xffeefcff);circle(c,p,48,37,3.8f,0xffedfaff);break;
        }
        if(signedIn){
            circle(c,p,51,51,9.7f,0xffffffff);circle(c,p,51,51,7.8f,0xff087647);
            line(c,p,47.5f,51f,50.2f,53.8f,1.8f,0xffffffff);line(c,p,50.2f,53.8f,54.8f,48.6f,1.8f,0xffffffff);
        }
        return bmp;
    }
    private static void circle(Canvas c,Paint p,float x,float y,float r,int color){p.setColor(color);c.drawCircle(x,y,r,p);}
    private static void ring(Canvas c,Paint p,float x,float y,float r,float w,int color){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(w);circle(c,p,x,y,r,color);p.setStyle(Paint.Style.FILL);}
    private static void rect(Canvas c,Paint p,float x,float y,float r,float b,float rr,int color){p.setColor(color);c.drawRoundRect(x,y,r,b,rr,rr,p);}
    private static void line(Canvas c,Paint p,float x,float y,float xx,float yy,float w,int color){p.setColor(color);p.setStrokeWidth(w);p.setStrokeCap(Paint.Cap.ROUND);c.drawLine(x,y,xx,yy,p);}
    private static void polygon(Canvas c,Paint p,int color,float... xy){
        Path path=new Path();path.moveTo(xy[0],xy[1]);for(int i=2;i<xy.length;i+=2)path.lineTo(xy[i],xy[i+1]);path.close();
        p.setColor(color);c.drawPath(path,p);
    }
}