package pt.ignispyro.drive;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

final class PrivatePoiPhoto {
    static final int EDGE=800, MAX_INPUT=16*1024*1024, MAX_OUTPUT=192*1024;
    private PrivatePoiPhoto(){}
    static synchronized String write(InputStream in,File root)throws IOException{
        if(in==null)throw new IOException("No image");
        if(!root.isDirectory()&&!root.mkdirs())throw new IOException("No private storage");
        File[] files=root.listFiles();
        if(files==null)throw new IOException("Cannot check photo quota");
        long storedBytes=0;
        for(File f:files){
            if(PrivatePoiBook.safePhoto(f.getName()))storedBytes+=f.length();
            if(f.getName().matches("pick-[0-9]+\\.tmp")&&System.currentTimeMillis()-f.lastModified()>86_400_000L)f.delete();
        }
        if(storedBytes+MAX_OUTPUT>30L*1024*1024)throw new IOException("Private photo quota");
        File temp=File.createTempFile("pick-", ".tmp",root);
        File out=new File(root,PrivatePoiBook.id()+".jpg");
        boolean stored=false;
        try{
            try(FileOutputStream file=new FileOutputStream(temp)){
                byte[] buffer=new byte[16384];int total=0,n;
                while((n=in.read(buffer))!=-1){total+=n;if(total>MAX_INPUT)throw new IOException("Image too large");file.write(buffer,0,n);}
            }
            BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;
            BitmapFactory.decodeFile(temp.getPath(),opts);
            int w=opts.outWidth,h=opts.outHeight;
            if(w<=0||h<=0||w>30000||h>30000||(long)w*h>160_000_000L)throw new IOException("Image dimensions");
            opts.inJustDecodeBounds=false;opts.inSampleSize=1;
            while((Math.max(w,h)/opts.inSampleSize)>EDGE*2)opts.inSampleSize*=2;
            Bitmap image=BitmapFactory.decodeFile(temp.getPath(),opts);
            if(image==null)throw new IOException("Unreadable image");
            try{
                int edge=Math.max(image.getWidth(),image.getHeight());
                Bitmap scaled=edge<=EDGE?image:Bitmap.createScaledBitmap(image,
                    Math.max(1,Math.round((float)image.getWidth()*EDGE/edge)),Math.max(1,Math.round((float)image.getHeight()*EDGE/edge)),true);
                try{
                    ByteArrayOutputStream compressed=new ByteArrayOutputStream();
                    for(int quality=82;quality>=34;quality-=12){
                        compressed.reset();
                        if(!scaled.compress(Bitmap.CompressFormat.JPEG,quality,compressed))throw new IOException("Encode failed");
                        if(compressed.size()<=MAX_OUTPUT){
                            try(FileOutputStream file=new FileOutputStream(out)){compressed.writeTo(file);}
                            stored=true;return out.getName();
                        }
                    }
                    throw new IOException("Image still too large");
                }finally{if(scaled!=image)scaled.recycle();}
            }finally{image.recycle();}
        }finally{
            temp.delete();
            if(!stored)out.delete();
        }
    }
}