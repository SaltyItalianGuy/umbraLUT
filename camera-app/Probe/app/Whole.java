// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.concurrent.atomic.AtomicInteger;

/** The look on one finished picture of any size, only through direct access: no chip program, no image memory of its own. For one photo at a
    time. Everything that can be refused is refused before the first pixel changes. */
final class Whole {
 static final int JOB=32;
 /** What the threads do. begin() is called once in each of them. */
 static abstract class Work{void begin(){} abstract void rows(int y,int n)throws Exception;}
 /** One core stays free for the button. */
 static int crew(int cores){return Math.max(1,Math.min(3,cores-1));}
 /** Which cores they ask for: never core 0. 0 leaves it to the system, with one core. */
 static int mask(int cores){return cores<2?0:(1<<Math.min(cores,4))-2;}
 /** Every row from 0 to high-1 once, on up to crew threads. Comes back only when all of them have ended: one that is still running would
     write into memory that is given back. Returns how many worked. */
 static int share(final int high,int crew,final Work w)throws IOException{
    final AtomicInteger next=new AtomicInteger(),ready=new AtomicInteger();final Throwable[] bad=new Throwable[2];Thread[] t=new Thread[crew];int on=0;
    try{for(;on<crew;on++){
       Thread x=new Thread("UmbraWhole"){public void run(){
          // One that cannot begin has taken no rows, so the others do them all.
          try{w.begin();ready.incrementAndGet();}catch(Throwable e){synchronized(bad){bad[1]=e;}return;}
          try{for(int y;(y=next.getAndAdd(JOB))<high;)w.rows(y,Math.min(JOB,high-y));}catch(Throwable e){synchronized(bad){bad[0]=e;}}
       }};
       x.start();t[on]=x;
    }}catch(Throwable e){if(on==0)throw new IOException("No thread for the look, "+Trace.why(e));}
    boolean cut=false;
    for(int i=0;i<on;)try{t[i].join();i++;}catch(InterruptedException e){cut=true;}
    if(cut)Thread.currentThread().interrupt();
    if(ready.get()==0)bad[0]=bad[1];
    if(bad[0]!=null)throw new IOException(Trace.why(bad[0]));
    return ready.get();
 }
 /** Throws with the picture as it was, or with PARTLY in the text when some rows may have the look. */
 static String apply(Object image,final Trace log,final long lut)throws Exception{
    long t=System.nanoTime();final int kind=PackedLut.kind(lut);final boolean fast=Direct.fast(lut,kind);
    final int cores=Runtime.getRuntime().availableProcessors();final boolean[] touched=new boolean[1];
    Object dsp=Shooter.cls(Shooter.HW+"DSP").getMethod("createProcessor",String.class).invoke(null,"sony-di-dsp");
    if(dsp==null)throw new IOException("No image chip");
    Direct d=null;
    try{
       final Frame f=Frame.read(dsp,image);if(log!=null)log.mark("WHOLE "+f+" cores="+cores);
       f.check((Integer)Shooter.call(image,"getWidth"),(Integer)Shooter.call(image,"getHeight"));f.fits();
       final int line=(int)f.line(),step=(int)f.step(),first=(int)f.first(),n=Math.min(8,f.height),low=f.height-n;
       ByteBuffer want=ByteBuffer.allocateDirect(n*line),got=ByteBuffer.allocateDirect(n*line);
       if(!f.equals(Frame.read(dsp,image)))throw new IOException("Layout changed");
       d=new Direct(image,f.address,f.bytes(),Pieces.sim());final long p=d.p;
       if(!Direct.take(p,first+low*step,step,line,n,want,0)||!Direct.tint(lut,want,n*line,line,low,kind,fast))throw new IOException("Direct read refused");
       long start=System.nanoTime();final long[] all=new long[3];
       int crew=share(f.height,crew(cores),new Work(){
          void begin(){int m=mask(cores);if(m!=0&&PackedLut.cores(m)!=m)PackedLut.cores(15);}
          void rows(int y,int k)throws Exception{
             long[] ns=new long[3];int at=first+y*step;touched[0]=true;
             if(!Direct.rows(p,at,step,p,at,step,line,k,lut,y,kind,7,2,fast,ns))throw new IOException("Direct rows refused");
             synchronized(all){for(int i=0;i<3;i++)all[i]+=ns[i];}
             if(log!=null)log.beat();
          }
       });
       long end=System.nanoTime();
       if(!Direct.take(p,first+low*step,step,line,n,got,0)||!got.equals(want))throw new IOException("Last rows are wrong");
       String s="WHOLE rows="+f.height+" threads="+crew+" open ms="+BufferTest.ms(start-t)+" look ms="+BufferTest.ms(end-start)+" read="+BufferTest.ms(all[0])+" LUT="+BufferTest.ms(all[1])+" write="+BufferTest.ms(all[2])+" kind="+kind+" fast="+fast;
       if(log!=null)log.mark(s);return s;
    }catch(Exception e){if(touched[0])throw new IOException("PARTLY, "+Trace.why(e));throw e;}
    finally{
       if(d!=null)d.close();
       try{Shooter.call(dsp,"release");}catch(Throwable e){if(log!=null)log.line("WHOLE release "+Trace.why(e));}
    }
 }
}