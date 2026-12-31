// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
/** P3. The whole look directly in the photo, with today's loop, and read back by the image chip. */
final class PhotoLook extends Photo {
 private Tint look;
 PhotoLook(){super("P3","Look directly in the photo",'N',1,60,"Whether the look for one photo at a time can take about 1 s instead of 2.",
    "Writing into the photo with this table is new. Then: battery out.","P2");}
 void prepare(Kit k)throws Throwable{look=Tint.load(k);}
 void clean(){if(look!=null)look.close();look=null;}
 void shoot(final Kit k,Shot s)throws Throwable{
    s.photo("look "+look.name,new Shot.Step(){public void run(Chip c)throws Throwable{
       Mapped m=c.map();byte[][] want=PhotoMap.plain(look,PhotoMap.rows(m));
       if(k.stopped())throw new Stopped();
       k.step("look");colour(k,m,look);
       PhotoMap.same("The look and the plain code",PhotoMap.rows(m),want);
       PhotoMap.same("The chip's rows and the look",c.copies(PhotoMap.SPOTS),want);
    }});
 }
 /** As umbraLUT does it: three threads, 32 rows at a time, in place. */
 static void colour(Kit k,final Mapped m,final Tint look)throws Exception{
    long[] ns=new long[3];
    long t=Crew.run(k.log,3,Mapped.HIGH,Crew.JOB,new Crew.Job(){public void rows(int me,int from,int count,long[] n)throws Exception{m.pass(from,count,look,7,look.fast,n);}},ns);
    k.put("look_ms",Crew.ms(t)+" read="+Crew.ms(ns[0])+" look="+Crew.ms(ns[1])+" write="+Crew.ms(ns[2]));
 }
}
