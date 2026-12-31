// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
/** P4. Times of the look on a real photo, then the photo gets the look with the fastest loop. */
final class PhotoTime extends Photo {
 /** No photo waited longer for its save with one photo at a time, so the measuring ends after this. */
 private static final long MOST=12000;
 /** One core alone would need too long for all rows. */
 private static final int FEW=1000;
 private static final int THREADS=3,STRIP=Crew.JOB*Mapped.LINE;
 private Tint look;private PhotoWay best,today;private long scratch;
 PhotoTime(){super("P4","Time the look on a photo",'N',1,75,"Which loop umbraLUT gets, and whether one, two or three cores help.",
    "The photo waits up to 15 s for its save. That is new with one photo at a time.","P3");}
 void prepare(Kit k)throws Throwable{
    look=Tint.load(k);scratch=PackedLut.reserve(THREADS*STRIP);if(scratch==0)throw new java.io.IOException("No memory");
    if(look.kind==15&&look.fast){best=PhotoWay.best(k,look.table);if(best!=null)today=PhotoWay.open(k,PhotoWay.TODAY,0,look.table);}
    if(today==null)best=null;
 }
 void clean(){
    if(best!=null)best.close();if(today!=null)today.close();best=today=null;
    if(scratch!=0)PackedLut.drop(scratch);scratch=0;if(look!=null)look.close();look=null;
 }
 private void time(Kit k,long end,String name,int threads,Crew.Job job)throws Exception{
    if(Shooter.now()>=end||k.stopped()){k.put(name+" "+threads,"left out");return;}
    int rows=threads==1?FEW:Mapped.HIGH;long[] ns=new long[3];
    long t=Crew.run(k.log,threads,rows,Crew.JOB,job,ns);
    k.put(name+" "+threads,"rows="+rows+" ms="+Crew.ms(t)+(ns[0]==0?"":" read="+Crew.ms(ns[0])+" look="+Crew.ms(ns[1])+" write="+Crew.ms(ns[2])));
 }
 private Crew.Job loop(final Mapped m,final int todo){return new Crew.Job(){public void rows(int me,int from,int count,long[] n)throws Exception{m.pass(from,count,look,todo,look.fast,n);}};}
 /** Into normal memory, one place for each thread, or in place. */
 private Crew.Job loop(final PhotoWay w,final long p,final boolean place){return new Crew.Job(){public void rows(int me,int from,int count,long[] n)throws Exception{
    if(place)w.rows(p,BufferTest.IMAGE,from,count,p,BufferTest.IMAGE,from*Mapped.STEP,Mapped.STEP,from);else w.rows(p,BufferTest.IMAGE,from,count,scratch,THREADS*STRIP,me*STRIP,Mapped.LINE,from);
 }};}
 void shoot(final Kit k,Shot s)throws Throwable{
    s.photo("look "+look.name+" with "+(best==null?"today's loop":"way "+best),new Shot.Step(){public void run(Chip c)throws Throwable{
       long end=Shooter.now()+MOST;Mapped m=c.map();byte[][] first=PhotoMap.rows(m),want=PhotoMap.plain(look,first);
       k.step("measure");
       for(int n=THREADS;n>0;n--)time(k,end,"no write",n,loop(m,3));
       if(best!=null){
          long p=Bench.data(m.p,m.bytes);
          for(int n=THREADS;n>0;n--){time(k,end,"today to memory",n,loop(today,p,false));time(k,end,"way "+best+" to memory",n,loop(best,p,false));}
       }
       time(k,end,"copy only",THREADS,loop(m,5));
       PhotoMap.same("The rows before and after a copy",PhotoMap.rows(m),first);
       if(k.stopped())throw new Stopped();
       k.step("look");
       if(best==null)PhotoLook.colour(k,m,look);
       else k.put("look_ms",Crew.ms(Crew.run(k.log,THREADS,Mapped.HIGH,Crew.JOB,loop(best,Bench.data(m.p,m.bytes),true),null)));
       PhotoMap.same("The look and the plain code",PhotoMap.rows(m),want);
    }});
 }
}
