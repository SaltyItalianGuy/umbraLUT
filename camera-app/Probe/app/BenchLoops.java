// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.util.*;

/** B5: other ways to write today's loop, on whole rows and one core. */
final class BenchLoops extends Measure {
 private static final int[] HOW={Bench.SHORT,Bench.AHEAD_2,Bench.AHEAD_4,Bench.AHEAD_6,Bench.READY,Bench.READY|Bench.SHORT,
   Bench.READY|Bench.SHORT|Bench.AHEAD_2,Bench.READY|Bench.SHORT|Bench.AHEAD_4,Bench.READY|Bench.SHORT|Bench.AHEAD_6};
 BenchLoops(){super("B5","Faster loops on whole rows",'M',40,"B3");}
 String decides(){return "Whether shorter arithmetic, or asking for the table early, makes the look faster.";}
 void measure(Kit k)throws Throwable{
    List<Way> l=new ArrayList<Way>();l.add(Way.TODAY);for(int h:HOW)l.add(new Way(h,Way.WHOLE));
    Loops m=new Loops(k,1);
    try{l=m.right(this,l);long[] table=new long[l.size()];Arrays.fill(table,m.table(0));m.keep(m.race(this,l,table,new String[l.size()]));}finally{m.close();}
 }
}
