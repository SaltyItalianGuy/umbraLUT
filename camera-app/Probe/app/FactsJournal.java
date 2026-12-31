// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.io.*;

/** F13: what one record of the journal costs, and what it would cost if the file stayed open. */
final class FactsJournal extends Test {
 private static final int COUNT=50;
 FactsJournal(){super("F13","Speed of the journal",'W',FACTS,0,15);}
 String decides(){return "How many steps of a test may write a record, and what to take off its times.";}
 void run(Kit k)throws Throwable{
    long[] ns=new long[COUNT];
    for(int i=0;i<COUNT;i++){long t=System.nanoTime();k.journal.put("STEP",id,"record "+(i+1)+" of "+COUNT);ns[i]=System.nanoTime()-t;k.check();}
    String closed=Facts.times(ns);
    File f=new File(k.folder,"SPEED.TMP");f.delete();if(!f.createNewFile())throw new IOException("No room for "+f.getName());
    try{
       RandomAccessFile o=new RandomAccessFile(f,"rw");
       try{
          byte[] b=new byte[Journal.SIZE];o.write(new byte[COUNT*b.length]);o.getFD().sync();
          for(int i=0;i<COUNT;i++){long t=System.nanoTime();o.seek(i*b.length);o.write(b);o.getFD().sync();ns[i]=System.nanoTime()-t;k.check();}
       }finally{o.close();}
    }finally{f.delete();}
    String open=Facts.times(ns);
    k.put("record",closed);k.put("file kept open",open);k.note("One record: "+closed);k.note("With the file kept open: "+open);
 }
}
