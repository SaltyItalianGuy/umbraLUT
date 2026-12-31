// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.util.Arrays;

/** P2. Direct access to a photo with the camera's own memory table, only reading. */
final class PhotoMap extends Photo {
 /** The first of eight rows, at three places of the photo. The last ones are the last of the photo. */
 static final int[] SPOTS={0,2000,3992};
 PhotoMap(){super("P2","Read the photo directly",'N',1,60,"Whether umbraLUT can work directly in the photo with one photo at a time. Now it only does with six.",
    "Opening the memory with this table is new. Then: battery out.","P1");}
 void shoot(final Kit k,Shot s)throws Throwable{
    s.photo("read directly",new Shot.Step(){public void run(Chip c)throws Throwable{
       final Mapped m=c.map();byte[][] own=rows(m);final boolean fast=PackedLut.armv7();long[] ns=new long[3];
       long t=Crew.run(k.log,3,Mapped.HIGH,Crew.JOB,new Crew.Job(){public void rows(int me,int from,int count,long[] n)throws Exception{m.pass(from,count,null,1,fast,n);}},ns);
       k.put("read_ms",Crew.ms(t));
       same("The chip's rows and ours",c.copies(SPOTS),own);
    }});
 }
 static byte[][] rows(Mapped m)throws Exception{byte[][] r=new byte[SPOTS.length][];for(int i=0;i<r.length;i++)r[i]=m.rows(SPOTS[i],8);return r;}
 static byte[][] plain(Tint look,byte[][] rows)throws Exception{byte[][] r=new byte[rows.length][];for(int i=0;i<r.length;i++)r[i]=look.plain(rows[i],SPOTS[i]);return r;}
 static void same(String what,byte[][] a,byte[][] b)throws Fail{
    for(int i=0;i<a.length;i++)if(!Arrays.equals(a[i],b[i])){
       int n=0;for(int x=0;x<a[i].length;x++)if(a[i][x]!=b[i][x])n++;
       throw new Fail(what+" differ from row "+SPOTS[i]+" on, bytes="+n+(Mapped.simulated()?". The simulation cannot show this":""));
    }
 }
}
