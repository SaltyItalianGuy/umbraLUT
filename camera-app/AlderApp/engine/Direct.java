// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.alder.intercept;
import java.nio.*;
import java.util.*;

/** Direct access to memory of the image chip, through Sony's own function for it (direct.c). Only for a picture or buffer that Sony's
    software gave to this app, and never beyond its size. It must be closed before that picture is saved or given back. */
final class Direct {
 static {System.loadLibrary("strip");}
 static native long map(int address,int bytes)throws java.io.IOException;
 static native long pretend(long p,int bytes)throws java.io.IOException;
 static native void unmap(long p);
 /** todo: 1 read, 2 look, 4 write. way: 0 in place, 1 a row at a time, 2 a row at a time in bursts. time: read, look and write in ns. */
 static native boolean rows(long p,int at,int stride,long q,int out,int outStride,int width,int rows,long lut,int row,int kind,int todo,int way,boolean seven,long[] time);
 static native boolean take(long p,int at,int stride,int width,int rows,ByteBuffer into,int to);
 static final int W=BufferTest.W,H=PackedLut.H,LINE=BufferTest.LINE,STEP=2*BufferTest.STRIDE;
 private long p;final int bytes;final long openNs;
 /** address: exactly as Sony reports it. */
 Direct(Object memory,int address,int bytes,boolean simulated)throws Exception{
    this.bytes=bytes;long t=System.nanoTime();
    if(simulated){java.lang.reflect.Method m=Shooter.cls(Shooter.HW+"DSP").getMethod("pretend",Shooter.cls(Shooter.HW+"DeviceMemory"));p=pretend((Long)m.invoke(null,memory),bytes);}
    else p=map(address,bytes);
    openNs=System.nanoTime()-t;
 }
 synchronized void close(){long x=p;p=0;if(x!=0)unmap(x);}
 ByteBuffer rows(int row,int rows,int off,int step,ByteBuffer b)throws Exception{
    if(!take(p,off+row*step,step,LINE,rows,b,0))throw new java.io.IOException("Direct read refused");return b;
 }
 /** The look on rows of line bytes in normal memory. */
 static native boolean tint(long map,ByteBuffer data,int count,int line,int row,int kind,boolean seven);
 /** Writes the lists of the steps behind the table. Returns the kind of the look, or 0 when the steps are out of order. */
 static native int lists(long p,byte[] steps);
 /** Bytes for a table with its lists. */
 static native int size();
 /** The look on whole rows of a photo. Every row is copied out in bursts, coloured, and copied back. */
 /** The result may go into another picture. Its first row starts at byte off, and its rows are step bytes apart. */
 void look(Direct to,int off,int step,int row,int rows,long lut,int kind,boolean fast,long[] time)throws Exception{
    if(!rows(p,row*STEP,STEP,to.p,off+row*step,step,LINE,rows,lut,row,kind,7,2,fast,time))throw new java.io.IOException("Direct rows refused");
 }
 /** The fast code must agree with the plain code on every byte before it is trusted. Asked once for each kind of table. */
 private static final HashMap<Integer,Boolean> agreed=new HashMap<Integer,Boolean>();
 static synchronized boolean fast(long lut,int kind)throws Exception{
    Boolean known=agreed.get(kind);if(known!=null)return known;boolean ok=false;
    if(PackedLut.armv7()){
       int n=8*LINE;byte[] a=new byte[n],b=new byte[n];new Random(5).nextBytes(a);ByteBuffer x=ByteBuffer.allocateDirect(n);
       x.put(a);if(!tint(lut,x,n,LINE,3,kind,false))throw new java.io.IOException("LUT check failed");x.clear();x.get(b);
       long m=PackedLut.reserve(n+64),q=0;if(m==0)throw new java.io.IOException("No memory for the LUT check");
       try{
          long at=(m+63)&~63L;PackedLut.wrap(at,n).put(a);q=pretend(at,n);
          if(!rows(q,0,LINE,q,0,LINE,LINE,8,lut,3,kind,7,2,true,new long[3]))throw new java.io.IOException("Direct rows refused");
          PackedLut.wrap(at,n).get(a);
       }finally{if(q!=0)unmap(q);PackedLut.drop(m);}
       ok=Arrays.equals(a,b);
    }
    agreed.put(kind,ok);return ok;
 }
 static native boolean fetch(long p,int at,int bytes,ByteBuffer into,int to,boolean seven);
 private static final int STRETCH=128*6048;
 /** Bytes into normal memory, by this thread and one more. far hears how many whole rows of the undeveloped photo have arrived without a gap. */
 void fetch(final int at,final int bytes,final ByteBuffer into,final int to,Pieces.Far far,int before)throws Exception{
    final int n=(bytes+STRETCH-1)/STRETCH;final boolean[] there=new boolean[n];final Throwable[] bad=new Throwable[1];
    final java.util.concurrent.atomic.AtomicInteger next=new java.util.concurrent.atomic.AtomicInteger();
    Thread two=new Thread("AlderFetch"){public void run(){PackedLut.cores(6);try{while(part(next,n,at,bytes,into,to,there)>=0)if(bad[0]!=null)return;}catch(Throwable e){bad[0]=e;}}};
    two.start();int k=0;
    try{while(part(next,n,at,bytes,into,to,there)>=0&&bad[0]==null)k=tell(there,k,bytes,before,far);}finally{two.join();}
    if(bad[0]!=null)throw new java.io.IOException(Trace.why(bad[0]));tell(there,k,bytes,before,far);
 }
 private static int tell(boolean[] there,int k,int bytes,int before,Pieces.Far far){
    int o=k;synchronized(there){while(k<there.length&&there[k])k++;}
    if(far!=null&&k>o)far.rows((before+Math.min(bytes,k*STRETCH))/6048);return k;
 }
 private int part(java.util.concurrent.atomic.AtomicInteger next,int n,int at,int bytes,ByteBuffer into,int to,boolean[] there)throws Exception{
    int i=next.getAndIncrement();if(i>=n)return -1;int from=i*STRETCH;
    if(!fetch(p,at+from,Math.min(STRETCH,bytes-from),into,to+from,PackedLut.seven))throw new java.io.IOException("Direct read refused");
    synchronized(there){there[i]=true;}return i;
 }
}
