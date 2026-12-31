// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.util.*;

/** Applies a look inside the RAW itself, in Sony's own compressed form or for a DNG. Each group of red, two green and blue is looked up in
    a table of changes that Umbra Lab has made for one white balance and one look. The result is a RAW that looks like the JPEG with
    the look, and still has the highlights. */
final class RawLook {
 static final int ROWS=4024,A7=24337152,PART=24;
 static native int size();
 static native boolean lists(long p,short[] places);
 static native boolean run(long p,ByteBuffer data,int at,int row,int rows,boolean seven);
 static native boolean pack(long p,ByteBuffer data,int at,int row,int rows,ByteBuffer out,int to,boolean seven);
 private final Trace log;private long map;final boolean seven;
 /** The table that is loaded. */
 private LookFile.White now;private LookFile from;
 RawLook(Trace log)throws IOException{
    this.log=log;map=PackedLut.reserve(size());if(map==0)throw new IOException("No memory for the RAW look");seven=agree(map,log);
 }
 /** The fast code must give the same bytes as the plain code before it is trusted, as in Direct.fast(). Once, before the camera opens.
     map: may be overwritten, no table is loaded yet. */
 private static Boolean agreed;
 private static synchronized boolean agree(long map,Trace log){
    if(agreed!=null)return agreed;
    boolean ok=false;long t=System.nanoTime();
    if(PackedLut.armv7()){
       final int rows=8,n=rows*Dng.W,m=rows*Dng.ROW;Random r=new Random(5);byte[] part=new byte[65536],a=new byte[n];r.nextBytes(part);r.nextBytes(a);
       ByteBuffer b=PackedLut.wrap(map,32*part.length);for(int i=0;i<32;i++){int k=2044*i;b.put(part,k,part.length-k);b.put(part,0,k);}
       short[] at=new short[256];for(int i=0;i<64;i++)at[i]=at[192+i]=(short)(32*i);for(int i=0;i<128;i++)at[64+i]=(short)(16*i);
       // The largest and the smallest value of a block never have the same place in a real photo.
       for(int i=0;i<n;i+=16)if(((a[i+2]&255)>>6|(a[i+3]&3)<<2)==(a[i+3]>>2&15))a[i+3]^=4;
       ByteBuffer x=ByteBuffer.allocateDirect(n),y=ByteBuffer.allocateDirect(n),u=ByteBuffer.allocateDirect(m),v=ByteBuffer.allocateDirect(m);x.put(a);y.put(a);
       ok=lists(map,at)&&pack(map,x,0,0,rows,u,0,false)&&pack(map,y,0,0,rows,v,0,true)&&same(u,v)&&run(map,x,0,0,rows,false)&&run(map,y,0,0,rows,true)&&same(x,y);
    }
    log.mark("RAW look "+(ok?"ARMv7 code agrees":"plain code")+" ms="+(System.nanoTime()-t)/1000000);agreed=ok;return ok;
 }
 private static boolean same(ByteBuffer x,ByteBuffer y){byte[] a=new byte[x.capacity()],b=new byte[a.length];x.clear();y.clear();x.get(a);y.get(b);return Arrays.equals(a,b);}
 boolean has(LookFile f,LookFile.White w){return now==w&&from==f;}
 /** Loads the finished table, unless it is there already. Returns the time in ms. */
 long load(LookFile f,LookFile.White w)throws IOException{
    if(w==null)throw new IOException("No table for this white balance");if(has(f,w))return 0;
    long t=System.nanoTime();now=null;from=null;f.load(w,map);from=f;now=w;log.beat();return (System.nanoTime()-t)/1000000;
 }
 private interface Work{void part(int i)throws Exception;}
 /** Shares out n parts to threads, each allowed on the given cores. Returns the time in ms. */
 private static long share(final int threads,final int cores,final int n,final Work w)throws Exception{
    final java.util.concurrent.atomic.AtomicInteger next=new java.util.concurrent.atomic.AtomicInteger();final Throwable[] bad=new Throwable[1];
    Thread[] t=new Thread[threads];long s=System.nanoTime();
    for(int k=0;k<threads;k++){t[k]=new Thread("UmbraRawLook"){public void run(){
       try{android.os.Process.setThreadPriority(4);}catch(RuntimeException ignored){}PackedLut.cores(cores);
       try{for(int i;(i=next.getAndIncrement())<n&&bad[0]==null;)w.part(i);}catch(Throwable x){bad[0]=x;}}};t[k].start();}
    for(Thread x:t)x.join();
    if(bad[0]!=null)throw new IOException(Trace.why(bad[0]));return (System.nanoTime()-s)/1000000;
 }
 /** Cores for that many threads. Core 0 stays Sony's, core 3 hears the button. */
 static int cores(int threads){return threads==1?4:threads==2?6:14;}
 /** Applies the look and writes the file at the same time: the card gets every part as soon as the look is through with it. The front
     of the file, before the sensor's data, must be in place. turn: Sony's save goes first. Returns when the file is complete. */
 long bake(final ByteBuffer all,final int front,File to,ByteBuffer tail,int more,final int threads,Object turn,final Pause p)throws Exception{
    if(now==null)throw new IOException("No table");final int n=(ROWS+PART-1)/PART,row=A7/ROWS;final boolean[] ready=new boolean[n];final Throwable[] bad=new Throwable[1];final long[] took=new long[1];
    if(to.exists())throw new IOException(to.getName()+" is already there");
    Thread look=new Thread("UmbraRawBake"){public void run(){try{took[0]=share(threads,cores(threads),n,new Work(){public void part(int i)throws Exception{
       synchronized(ready){if(bad[0]!=null)throw new IOException("Stopped");}
       int r=i*PART;p.rows(Math.min(ROWS,r+PART));if(!RawLook.run(map,all,front,r,Math.min(PART,ROWS-r),seven))throw new IOException("Look refused");log.beat();
       synchronized(ready){ready[i]=true;ready.notifyAll();}}});p.looked();}catch(Throwable t){synchronized(ready){bad[0]=t;ready.notifyAll();}}}};
    int f=-1;boolean ok=false,made=false;
    try{
       synchronized(turn){f=RawOut.begin(to.getPath());}if(f<0)throw new IOException("Not opened, error "+-f);made=true;
       look.start();final int total=front+A7;
       for(int at=0,d=0;at<total;){
          int limit;
          synchronized(ready){
             while(d<n&&ready[d])d++;if(bad[0]!=null)throw new IOException(Trace.why(bad[0]));
             limit=d==n?total:(front+d*PART*row)&~4095;
             // Whole steps, as long as more is coming. Small ones would make the card slower.
             if(limit-at<STEP&&d<n){ready.wait(200);continue;}
          }
          int k=Math.min(STEP,limit-at),e;while(p.paused())Thread.sleep(5);
          synchronized(turn){e=RawOut.add(f,all,at,k);}if(e<0)throw new IOException("Not written, error "+-e);at+=k;log.beat();
       }
       if(more>0){int e;synchronized(turn){e=RawOut.add(f,tail,0,more);}if(e<0)throw new IOException("Not written, error "+-e);}
       int g=f;f=-1;int e;synchronized(turn){e=RawOut.end(g);}if(e<0)throw new IOException("Not finished, error "+-e);
       if(to.length()!=total+more)throw new IOException(to.getName()+" bytes="+to.length());ok=true;
    }finally{try{if(look.isAlive()){synchronized(ready){if(!ok&&bad[0]==null)bad[0]=new IOException("Stopped");}look.join();}}finally{if(f>=0)RawOut.end(f);if(!ok&&made)to.delete();}}
    return took[0];
 }
 /** How many pieces of a DNG are in memory at a time. */
 private static final int LOTS=3;
 /** No other try follows, so an error at the very end of a DNG keeps the file. Only the writing thread uses it. */
 boolean last;
 /** The memory it takes. */
 static final int EVEN=LOTS*(3<<20)+PART*Dng.ROW;
 /** The look as a DNG, cut into the same even pieces as the ARW, from the first byte of the file on. The memory is a ring of three
     pieces. A stretch of rows that runs over its end goes into the room behind it, and that part is then copied to the start. */
 long even(final ByteBuffer all,final int at,File to,final byte[] front,final ByteBuffer room,final int threads,Object turn,final Pause p)throws Exception{
    final int ring=LOTS*STEP,total=front.length+Dng.DATA,parts=(ROWS+PART-1)/PART;
    if(now==null)throw new IOException("No table");if(room.capacity()<EVEN)throw new IOException("Too little memory for a DNG");if(to.exists())throw new IOException(to.getName()+" is already there");
    final boolean[] ready=new boolean[parts];final int[] gone={0};final Throwable[] bad=new Throwable[1];final long[] took=new long[1],waited=new long[1];
    Thread look=new Thread("UmbraRawEven"){public void run(){try{took[0]=share(threads,cores(threads),parts,new Work(){public void part(int i)throws Exception{
       int r=i*PART,n=Math.min(PART,ROWS-r),from=front.length+r*Dng.ROW,end=from+n*Dng.ROW,pos=from%ring,over=pos+n*Dng.ROW-ring;
       synchronized(ready){long t=System.nanoTime();while(end-gone[0]>ring&&bad[0]==null)ready.wait(200);waited[0]+=System.nanoTime()-t;if(bad[0]!=null)throw new IOException("Stopped");}
       if(!pack(map,all,at,r,n,room,pos,seven))throw new IOException("Look refused");
       if(over>0){ByteBuffer a=room.duplicate(),b=room.duplicate();a.clear();a.limit(ring+over);a.position(ring);b.clear();b.put(a);}
       log.beat();synchronized(ready){ready[i]=true;ready.notifyAll();}}});p.looked();}catch(Throwable t){synchronized(ready){bad[0]=t;ready.notifyAll();}}}};
    int f=-1;boolean ok=false,made=false;
    try{
       ByteBuffer h=room.duplicate();h.clear();h.put(front);
       synchronized(turn){f=RawOut.begin(to.getPath());}if(f<0)throw new IOException("Not opened, error "+-f);made=true;look.start();
       for(int y=0,d=0;y<total;){
          int k=Math.min(STEP,total-y),e;
          synchronized(ready){for(;;){while(d<parts&&ready[d])d++;if(bad[0]!=null)throw new IOException(Trace.why(bad[0]));if(front.length+Math.min(ROWS,d*PART)*Dng.ROW>=y+k)break;ready.wait(200);}}
          while(p.paused())Thread.sleep(5);
          synchronized(turn){e=RawOut.add(f,room,y%ring,k);}if(e<0)throw new IOException("Not written, error "+-e);
          y+=k;log.beat();synchronized(ready){gone[0]=y;ready.notifyAll();}
       }
       if(last)made=false;int g=f,e;f=-1;synchronized(turn){e=RawOut.end(g);}if(e<0)throw new IOException("Not finished"+(last?", stays as "+to.getName():"")+", error "+-e);
       if(to.length()!=total)throw new IOException(to.getName()+" bytes="+to.length());ok=true;
    }finally{try{synchronized(ready){if(!ok&&bad[0]==null)bad[0]=new IOException("Stopped");ready.notifyAll();}if(look.isAlive())look.join();}finally{if(f>=0)RawOut.end(f);if(!ok&&made)to.delete();}}
    return took[0]-waited[0]/threads/1000000;
 }
 /** rows: waits until the photo is in memory up to this row. */
 interface Pause{boolean paused();void rows(int n)throws Exception;/** The look is on the whole photo. */void looked();}
 private static final int STEP=3<<20;
 void close(){if(map!=0)PackedLut.drop(map);map=0;now=null;}
}
