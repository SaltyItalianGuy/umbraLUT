// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.io.*;
import java.nio.ByteBuffer;

/** Files of any bytes for the tests of the card, UPROBE/BENCHnn.TMP. They are all there until close(), so that the system's memory cannot
    hold the first one any more when it is read. */
final class CardFiles {
 /** The largest step. */
 static final int BLOCK=4<<20;
 private final Kit k;private final long block;private final ByteBuffer from;private int made;
 /** bytes: how much the test will write in all. */
 CardFiles(Kit k,int bytes)throws Exception{
    this.k=k;
    // Files that a run left behind which did not end by itself.
    for(int i=0;i<100;i++)file(i).delete();
    long room=k.folder.getUsableSpace()>>20;k.need(room>2*(bytes>>20),"The card has only "+room+" MB left");
    block=Measure.memory(k,BLOCK);from=PackedLut.wrap(block,BLOCK);
    try{for(int at=0;at<BLOCK;at+=BLOCK/2)Measure.good(Bench.strip(block+at,BLOCK-at,8192,256,3,1+at),"Bytes to write");}catch(Fail e){PackedLut.drop(block);throw e;}
 }
 File file(int i){return new File(k.folder,"BENCH"+i/10+i%10+".TMP");}
 synchronized File next(){return file(made++);}
 /** Writes a new file and gives the ns of writing and of making sure that it is on the card. */
 long[] write(File f,int bytes,int step)throws Exception{
    long t=System.nanoTime(),end;int h=good(PackedLut.begin(f.getPath()),"make");
    try{
       for(int at=0;at<bytes;at+=step){if(k.stopped())throw new Stopped();good(PackedLut.add(h,from,0,Math.min(step,bytes-at)),"write");k.beat();}
       end=System.nanoTime();
    }catch(Exception e){PackedLut.end(h);throw e;}
    good(PackedLut.end(h),"finish");k.beat();return new long[]{end-t,System.nanoTime()-end};
 }
 private static int good(int r,String what)throws IOException{if(r<0)throw new IOException("Could not "+what+" a file on the card, error "+-r);return r;}
 /** Reads a file to its end. In ns. The bytes that were written before are gone from the memory then. */
 long read(File f)throws Exception{
    long t=System.nanoTime();FileInputStream in=new FileInputStream(f);
    try{for(;;){if(k.stopped())throw new Stopped();from.clear();from.limit(1<<20);if(in.getChannel().read(from)<0)break;k.beat();}}finally{in.close();}
    return System.nanoTime()-t;
 }
 /** No thread writes any more. */
 void close(){for(int i=0;i<made;i++)file(i).delete();PackedLut.drop(block);}
}
