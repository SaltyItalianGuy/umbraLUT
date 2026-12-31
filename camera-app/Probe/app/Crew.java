// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.util.concurrent.atomic.AtomicInteger;

/** Shares rows out to threads on cores 1 to 3, never core 0, as the look of umbraLUT does (engine/Pieces.java). */
final class Crew {
 /** Rows for one job, as in umbraLUT. */
 static final int JOB=32;
 private static final int CORES=14;
 /** ns: three times that the job may add to, for example read, look and write. */
 interface Job{void rows(int thread,int from,int count,long[] ns)throws Exception;}
 private Crew(){}
 /** Comes back when every thread has ended, also after an error, however long that takes: memory that they use must not be closed
     before. Gives the time in ns. sums may be null. */
 static long run(final Trace log,int threads,final int rows,final int size,final Job job,final long[] sums)throws Exception{
    final AtomicInteger next=new AtomicInteger();final Throwable[] bad=new Throwable[1];Thread[] all=new Thread[threads];long t=System.nanoTime();
    try{
       for(int i=0;i<threads;i++){
          final int me=i;
          Thread x=new Thread("ProbeCrew"){public void run(){
             long[] ns=new long[3];
             try{
                Pieces.calm();PackedLut.cores(CORES);
                for(int y;(y=next.getAndAdd(size))<rows&&bad[0]==null;){job.rows(me,y,Math.min(size,rows-y),ns);log.beat();}
             }catch(Throwable e){synchronized(bad){if(bad[0]==null)bad[0]=e;}}
             if(sums!=null)synchronized(sums){for(int n=0;n<3;n++)sums[n]+=ns[n];}
          }};
          x.start();all[i]=x;
       }
    }finally{for(Thread x:all)if(x!=null)join(x);}
    if(bad[0]!=null)throw new java.io.IOException(Trace.why(bad[0]));
    return System.nanoTime()-t;
 }
 private static void join(Thread t){for(;;)try{t.join();return;}catch(InterruptedException ignored){}}
 static String ms(long ns){return BufferTest.ms(ns);}
 /** The middle one of several times. */
 static long median(long[] v){long[] s=v.clone();java.util.Arrays.sort(s);return s[s.length/2];}
 static long worst(long[] v){long m=0;for(long x:v)m=Math.max(m,x);return m;}
}
