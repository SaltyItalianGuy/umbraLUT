// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.io.File;
import java.util.*;

/** B10: how fast the card is, and how long the last step of a file takes. */
final class BenchCard extends Measure {
 private static final int BYTES=25<<20;
 private static final int[] STEPS={64<<10,512<<10,1<<20,3<<20,4<<20};
 BenchCard(){super("B10","Speed of the card",'W',40);}
 int cores(){return THREE;}
 String decides(){return "How RAW files should be written, and how long a photo's save has to wait for one. Writes 275 MB and removes them again.";}
 private static String speed(long bytes,long ns){return String.format(Locale.US,"%.1f MB/s",bytes/1.048576/(ns/1000.0));}
 void measure(final Kit k)throws Throwable{
    final CardFiles c=new CardFiles(k,11*BYTES);
    try{
       // Results go into the log at the end, because the log writes to the same card.
       List<String> l=new ArrayList<String>();File first=null;long most=0;
       for(int round=0;round<2;round++)for(int i=0;i<STEPS.length;i++){
          int step=STEPS[round==0?i:STEPS.length-1-i];pace(k);
          File f=c.next();if(first==null)first=f;long[] t=c.write(f,BYTES,step);most=Math.max(most,t[1]);
          l.add("steps of "+(step>>10)+" KB="+speed(BYTES,t[0]+t[1])+", write ms "+t[0]/1000000+", finish ms "+t[1]/1000000);
       }
       pace(k);final Throwable[] bad=new Throwable[1];
       Thread two=new Thread("ProbeCard"){public void run(){try{Bench.cores(THREE);c.write(c.next(),BYTES/2,1<<20);}catch(Throwable e){bad[0]=e;}}};
       long t=System.nanoTime();two.start();
       try{c.write(c.next(),BYTES/2,1<<20);}finally{two.join();}
       t=System.nanoTime()-t;if(bad[0]!=null)throw bad[0];
       l.add("two files at once="+speed(BYTES,t));
       pace(k);long cold=c.read(first),warm=c.read(first);
       l.add("read="+speed(BYTES,cold)+", once more "+speed(BYTES,warm));
       for(String s:l){int e=s.indexOf('=');k.put(s.substring(0,e),s.substring(e+1));k.note(s.substring(0,e)+": "+s.substring(e+1));}
       k.put("longest finish","ms "+most/1000000);
    }finally{c.close();}
 }
}
