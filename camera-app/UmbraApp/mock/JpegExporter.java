// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package com.sony.scalar.graphics;
import java.io.*;
import android.graphics.*;
public class JpegExporter {
 public static class Options{public int quality;public static final int FINE=2;}
 public InputStream encode(OptimizedImage i,Options o){
   Bitmap b=Bitmap.createBitmap(i.frame!=null?640:i.getWidth(),i.frame!=null?480:i.getHeight(),Bitmap.Config.ARGB_8888);
   b.eraseColor(0xff027766);
   ByteArrayOutputStream buf=new ByteArrayOutputStream();
   b.compress(Bitmap.CompressFormat.JPEG,93,buf);b.recycle();
   byte[] j=buf.toByteArray();
   // A large photo gets its size only in the header, its pixels would not fit in the small heap.
   if(i.frame!=null)for(int k=2;k+8<j.length;k+=2+((j[k+2]&255)<<8|j[k+3]&255))if(j[k+1]==-64){j[k+5]=(byte)(i.h>>8);j[k+6]=(byte)i.h;j[k+7]=(byte)(i.w>>8);j[k+8]=(byte)i.w;break;}
   return new ByteArrayInputStream(j);
 }
 public static synchronized File next(File dir)throws IOException{
   for(int n=1;;n++){File f=new File(dir,String.format("_DSC%04d.JPG",n));if(f.createNewFile())return f;}
 }
 public void encode(OptimizedImage i,String media,Options o)throws IOException{
   File base=android.os.Environment.getExternalStorageDirectory();
   if(new File(base,"A7PROBE/NOENCODE").exists())throw new IOException("encode refused");
   InputStream in=encode(i,o);FileOutputStream out=new FileOutputStream(next(new File(base,"DCIM/999TESTS")));
   byte[] b=new byte[4096];int n;while((n=in.read(b))>0)out.write(b,0,n);out.close();
 }
 public void release(){}
}
