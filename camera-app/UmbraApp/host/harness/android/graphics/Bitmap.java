// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package android.graphics;
import java.io.*;
/** Only its size counts. As a JPEG it is a header with that size and a few kB of nothing. */
public class Bitmap {
 public enum Config{ARGB_8888}
 public enum CompressFormat{JPEG}
 private int w,h;
 public static Bitmap createBitmap(int w,int h,Config c){Bitmap b=new Bitmap();b.w=w;b.h=h;return b;}
 public void eraseColor(int c){}
 public void recycle(){}
 public boolean compress(CompressFormat f,int quality,OutputStream to){
    byte[] rest=new byte[4000];java.util.Arrays.fill(rest,(byte)0x55);
    try{to.write(new byte[]{-1,-40,-1,-64,0,8,8,(byte)(h>>8),(byte)h,(byte)(w>>8),(byte)w,1,-1,-38,0,2});to.write(rest);to.write(new byte[]{-1,-39});return true;}
    catch(IOException e){return false;}
 }
}
