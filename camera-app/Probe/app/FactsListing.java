// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import android.os.Debug;
import java.io.File;

/** F14: what it costs to list the photos. */
final class FactsListing extends Test {
 FactsListing(){super("F14","Listing the photos",'R',FACTS,0,5);}
 String decides(){return "Whether umbraLUT may look for new photos while it shoots.";}
 void run(Kit k)throws Throwable{
    File dir=Facts.newest(k.card.root);k.need(dir!=null,"No photos on the card");
    long[] ns=new long[10];int files=0,bytes=0;
    for(int i=0;i<ns.length;i++){
       Debug.startAllocCounting();
       try{int before=Debug.getThreadAllocSize();long t=System.nanoTime();String[] l=dir.list();ns[i]=System.nanoTime()-t;bytes=Debug.getThreadAllocSize()-before;files=l==null?0:l.length;}
       finally{Debug.stopAllocCounting();}
       k.check();
    }
    String s=Facts.times(ns);k.put("list",s+" first ms="+ns[0]/1000000+" files="+files+" garbage bytes="+bytes);
    k.note(files+" files: "+s);k.note("Garbage each time: "+bytes+" bytes");
 }
}
