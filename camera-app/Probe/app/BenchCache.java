// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.util.Locale;

/** B1: reads that each wait for the one before, all over a piece of memory that grows. */
final class BenchCache extends Measure {
 private static final int[] KB={4,8,12,16,24,32,48,64,128,256,512,1024,2048,4096};
 private static final int SIZE=4<<20,READS=100000;
 BenchCache(){super("B1","Size and speed of the caches",'M',25);}
 String decides(){return "How much of a table and of a row fits into the fast memory, so which loops can be better at all.";}
 void measure(Kit k)throws Throwable{
    long block=memory(k,SIZE+4096),p=Bench.page(block);
    try{
       // 32 bytes is one line of the cache. The second step reaches a new page each time, so it shows the page lists too.
       for(int step:new int[]{32,4096+32}){
          Times t=new Times(KB.length);
          for(int round=0;round<Times.ROUNDS;round++)for(int i=0;i<KB.length;i++){
             int j=Times.order(round,i,KB.length);if(KB[j]*1024/step<2)continue;
             pace(k);t.add(j,good(Bench.chase(p,SIZE,KB[j]*1024,step,READS),"Reading"));
          }
          StringBuilder s=new StringBuilder("Step "+step+", ns for each KB:");
          for(int i=0;i<KB.length;i++)if(t.has(i)){
             k.put("step "+step+", "+KB[i]+" KB",t.each(i,READS));
             s.append(String.format(Locale.US," %d=%.0f",KB[i],(double)t.median(i)/READS));
          }
          k.note(s.toString());
       }
    }finally{PackedLut.drop(block);}
 }
}
