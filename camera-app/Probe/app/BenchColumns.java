// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.util.*;

/** B6: columns of a job, one after another, instead of whole rows. */
final class BenchColumns extends Measure {
 private static final int[] CHUNKS={512,1024,1536,3072,6000,Way.WHOLE};
 BenchColumns(){super("B6","Columns instead of whole rows",'M',40,"B5");}
 String decides(){return "How wide the columns of the look should be, for today's loop and for the best of B5.";}
 void measure(Kit k)throws Throwable{
    // With narrow columns, working the pattern out anew for each would hide the rest, so the best one takes it from the list.
    List<Way> found=Way.best(k.journal.read(),"B5");k.need(!found.isEmpty(),"B5 left no result");int best=found.get(0).how|Bench.READY;
    List<Way> l=new ArrayList<Way>();l.add(Way.TODAY);
    for(int how:new int[]{0,best})for(int c:CHUNKS)if(how!=0||c!=Way.WHOLE&&Way.allowed(0,c))l.add(new Way(how,c));
    Loops m=new Loops(k,1);
    try{l=m.right(this,l);long[] table=new long[l.size()];Arrays.fill(table,m.table(0));m.keep(m.race(this,l,table,new String[l.size()]));}finally{m.close();}
 }
}
