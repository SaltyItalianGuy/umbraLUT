// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.util.*;

/** B7: where the table lies in memory, and in which order. */
final class BenchTable extends Measure {
 BenchTable(){super("B7","Place and order of the table",'M',35,"B6");}
 String decides(){return "Whether the table should begin on a memory page, and lie in tiles of neighbouring colours.";}
 void measure(Kit k)throws Throwable{
    List<Way> best=Way.best(k.journal.read(),"B6"),l=new ArrayList<Way>();
    l.add(Way.TODAY);l.addAll(best);for(Way w:best)l.add(new Way(w.how|Bench.TILED,w.chunk));
    Loops m=new Loops(k,3);
    try{
       l=m.right(this,l);
       int n=l.size();long[] table=new long[2*n];String[] notes=new String[2*n];
       for(int i=0;i<n;i++)table[i]=m.table(l.get(i));
       // Once more with the table 8 bytes behind the start of a page. The app's table most likely lies like that.
       for(Way w:l.subList(0,n).toArray(new Way[n]))if(!w.tiled()){table[l.size()]=m.table(2);notes[l.size()]="8 bytes off";l.add(w);}
       m.keep(m.race(this,l,table,notes));
    }finally{m.close();}
 }
}
