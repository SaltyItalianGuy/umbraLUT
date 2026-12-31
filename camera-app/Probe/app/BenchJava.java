// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import android.graphics.Bitmap;
import android.os.Debug;
import java.lang.reflect.Method;
import java.util.*;

/** B13: the 24 MB that the Java part of an app gets, and what cleaning them up costs. */
final class BenchJava extends Measure {
 private static final int MB=1<<20,N=1000;
 BenchJava(){super("B13","Java memory",'M',20);}
 int cores(){return THREE;}
 String decides(){return "How many pictures the app may keep, and whether small waste in the live view matters.";}
 private static long used(){Runtime r=Runtime.getRuntime();return r.totalMemory()-r.freeMemory();}
 void measure(Kit k)throws Throwable{
    System.gc();k.put("limit","MB "+Runtime.getRuntime().maxMemory()/MB+", used kB "+used()/1024);
    ArrayList<Object> hold=new ArrayList<Object>();
    for(int mb:new int[]{1,6,12,18}){
       try{while(used()<(long)mb*MB)hold.add(new byte[MB]);}catch(OutOfMemoryError e){k.put("clean-up with "+mb+" MB","not possible, full at kB "+used()/1024);break;}
       Times t=new Times(1);
       for(int i=0;i<Times.ROUNDS;i++){pace(k);long at=System.nanoTime();System.gc();t.add(0,System.nanoTime()-at);}
       k.put("clean-up with "+mb+" MB",t.text(0)+", used kB "+used()/1024);k.note("Clean-up with "+mb+" MB: "+t.text(0));
    }
    hold.clear();System.gc();
    int empty=pictures(k,0);System.gc();int half=pictures(k,12);System.gc();
    k.put("pictures of 1 MB","alone "+empty+", beside 12 MB "+half);
    k.note(empty-half>=6?"Pictures count against the limit":"Pictures do not count, or the camera ran out of memory first");
    reflection(k);
 }
 /** How many pictures of 1 MB there is room for beside so many MB. At most 30, and only while the camera has enough left. */
 private int pictures(Kit k,int beside)throws Exception{
    ArrayList<Object> hold=new ArrayList<Object>();ArrayList<Bitmap> l=new ArrayList<Bitmap>();
    try{
       for(int i=0;i<beside;i++)hold.add(new byte[MB]);
       while(l.size()<30&&Spare.room()>2){pace(k);Bitmap b=Bitmap.createBitmap(512,512,Bitmap.Config.ARGB_8888);l.add(b);b.eraseColor(l.size());}
    }catch(OutOfMemoryError e){k.put("full","beside "+beside+" MB after pictures "+l.size());}
    finally{for(Bitmap b:l)b.recycle();}
    return l.size();
 }
 /** Looking a method up each time, as the live view does for Sony's classes, against keeping it. Only a class of Sony's is looked at, nothing is called. */
 private void reflection(Kit k)throws Exception{
    Method kept=String.class.getMethod("length");Times t=new Times(2);long[] bytes=new long[2];
    for(int round=0;round<Times.ROUNDS;round++)for(int i=0;i<2;i++){
       int j=Times.order(round,i,2);pace(k);
       Debug.startAllocCounting();Debug.resetThreadAllocSize();long at=System.nanoTime();
       for(int n=0;n<N;n++)if(j==0)Shooter.cls("com.sony.scalar.sysutil.ScalarProperties").getMethod("getString",String.class);else kept.invoke("look");
       t.add(j,System.nanoTime()-at);bytes[j]=Debug.getThreadAllocSize();Debug.stopAllocCounting();
    }
    for(int j=0;j<2;j++)k.put(j==0?"looking a method up":"calling a kept one",t.each(j,N)+", bytes "+bytes[j]/N);
    k.note("Looking a method up: "+t.each(0,N)+", "+bytes[0]/N+" bytes");
 }
}
