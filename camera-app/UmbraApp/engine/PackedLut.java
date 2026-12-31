// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.nio.*;
import java.util.*;
import java.util.zip.CRC32;

/** The look with its table of 64 x 64 x 128 steps, read, graded and written at the same time. */
class PackedLut extends FastLut {
 static {System.loadLibrary("strip");}
 static native void drop(long p);
 static native long reserve(int bytes);
 /** The same without touching it, so the app can take it a little at a time. */
 static native long room(int bytes);
 /** A new file, written straight from memory in several calls. All three return a negative error number. */
 static native int begin(String path);
 static native int add(int file,ByteBuffer from,int at,int bytes);
 static native int end(int file);
 /** One number for all names in a folder. The same names always give the same one. */
 static native long names(String folder);
 static native ByteBuffer wrap(long p,int bytes);
 static native int cores(int mask);
 /** The core this thread is on right now, or -1. */
 static native int cpu();
 /** Rows of work memory: three slots, so reading, the LUT and writing can overlap. */
 static final int[] USE={1500,1000,850,750,500};
 /** The most rows to take. With RAW the pieces' 750 are enough, which leaves 9 MB more for the photo. */
 static int most=1500;
 static final int SLOTS=3;
 private static ByteBuffer work;private static long address;
 /** Work memory in rows. Each trip to the copy buffer costs the a7 about 11 ms, whatever its size. */
 static int use;
 static boolean seven;
 static String choice="";
 /** How the steps of a table lie, see newsteps.h. Every table in memory is in here. */
 private static final HashMap<Long,Integer> kinds=new HashMap<Long,Integer>();
 static synchronized void keep(long p,int kind){kinds.put(p,kind);}
 static synchronized int kind(long p){Integer k=kinds.get(p);if(k==null)throw new IllegalStateException("Not a look");return k;}
 static synchronized void give(long p){kinds.remove(p);drop(p);}
 /** What must stay for the system, in kB. The a7 had about 63000 before and 52000 after such a table (Probe 0.59). */
 static volatile int spare=24000;
 /** For the simulation. */
 static volatile int roomForTest;
 /** Memory in kB that is free or that the system can give up. */
 static int room(){
    if(roomForTest>0)return roomForTest;
    int kb=0;
    try{
       java.io.BufferedReader r=new java.io.BufferedReader(new java.io.FileReader("/proc/meminfo"),1024);
       try{String s;while((s=r.readLine())!=null)if(s.startsWith("MemFree:")||s.startsWith("Cached:"))kb+=Integer.parseInt(s.replaceAll("[^0-9]",""));}finally{r.close();}
    }catch(Exception e){return 0;}
    return kb;
 }
 /** The look on whole rows. The table knows its kind. */
 static boolean tint(long p,ByteBuffer x,int bytes,int row)throws Exception{int k=kind(p);return Direct.tint(p,x,bytes,LINE,row,k,Direct.fast(p,k));}
 /** Once, before the shutter: takes the work memory for the life of the process, or until release(). */
 static synchronized void ready()throws Exception{
    if(work!=null)return;
    seven=armv7();choice=seven?"ARMv7 code":"plain code";
    for(int n:USE)if(n<=most){long w=reserve(n*LINE);if(w!=0){work=wrap(w,n*LINE);address=w;use=n;break;}}
    if(work==null)throw new java.io.IOException("No memory for photo rows");
 }
 /** Gives the work memory back, for an app that starts in another process. Only when the camera is closed, and not while a thread may still use it. */
 static synchronized void release(){
    if(work==null||Leftover.busy())return;long p=address;work=null;address=0;use=0;drop(p);
 }
 static boolean armv7(){
    try{
       java.io.BufferedReader r=new java.io.BufferedReader(new java.io.FileReader("/proc/cpuinfo"));
       try{String s;while((s=r.readLine())!=null)if(s.startsWith("CPU architecture")){
          String v=s.substring(s.indexOf(':')+1).trim();return v.startsWith("7")||v.startsWith("8");
       }}finally{r.close();}
    }catch(Exception ignored){}
    return false;
 }
 final long lut;
 java.lang.reflect.Method readDirect;
 PackedLut(Object image,Trace log,long lut)throws Exception{super(image,log,null);this.lut=lut;}
 int strip;
 void begin(Object camera)throws Exception{
    for(int rows:GRANTS)if(grant(rows,camera)){strip=rows;break;}
    require(strip>0,"No buffer");
    methods();
 }
 void methods()throws Exception{
    bind=d.getMethod("setArg",Integer.TYPE,mem);
    execute=d.getMethod("execute");
    writePart=buf.getMethod("write",ByteBuffer.class,Integer.TYPE,Integer.TYPE);
    readPart=buf.getMethod("read",byte[].class,Integer.TYPE,Integer.TYPE,Integer.TYPE);
    readDirect=buf.getMethod("read",ByteBuffer.class,Integer.TYPE,Integer.TYPE);
 }
 /** Where a photo row of the current strip sits in the copy buffer. */
 int place(int at){return OFFSET+at*LINE;}
 long original,waitNs,submitNs;
 boolean changed;
 int workers=1;
 final byte[] tmp=new byte[8*LINE];
 /** Threads that ask for the cores the calling thread is not using. In 0.31 they could ask for all four, and up to
     0.7 s per photo went missing outside the timed parts, as if a worker sometimes shared the caller's core. */
 static java.util.concurrent.ExecutorService pool(int n){home=cores(0);return pool(n,15&~home);}
 static java.util.concurrent.ExecutorService pool(int n,final int away){
    return java.util.concurrent.Executors.newFixedThreadPool(n,new java.util.concurrent.ThreadFactory(){public Thread newThread(final Runnable r){
       return new Thread(){public void run(){int m=away==0?cores(15):cores(away);if(away!=0&&m!=away)m=cores(15);mask=m;r.run();}};
    }});
 }
 static volatile int mask,home;
 static void end(java.util.concurrent.ExecutorService pool){
    pool.shutdown();
    // The next photo reuses this memory, so no worker may still be busy with it.
    boolean idle=false;try{idle=pool.awaitTermination(5,java.util.concurrent.TimeUnit.SECONDS);}catch(InterruptedException e){Thread.currentThread().interrupt();}
    if(!idle)Leftover.hold(pool);
 }
 /** All of the work memory. Only RAW-LUT uses it whole, where no look for finished photos runs. */
 static ByteBuffer all(){ByteBuffer b=work.duplicate();b.clear();return b;}
 static ByteBuffer part(int row,int rows){ByteBuffer b=work.duplicate();b.position(row*LINE);b.limit((row+rows)*LINE);return b.slice();}
 /** This thread moves pixels in and out of the copy buffer while the workers apply the LUT to other slices. */
 void flow(int top,int rows,int slice,int slots,java.util.concurrent.ExecutorService pool,boolean mark)throws Exception{
    ByteBuffer[] b=new ByteBuffer[slots];
    for(int i=0;i<slots;i++)b[i]=part(i*slice,slice);
    ArrayDeque<java.util.concurrent.Future<Long>> jobs=new ArrayDeque<java.util.concurrent.Future<Long>>();
    int count=(rows+slice-1)/slice,back=0;
    for(int i=0;i<count||back<count;){
       if(i<count&&i-back<slots&&(jobs.isEmpty()||!jobs.peek().isDone())){
          final int at=i*slice,n=Math.min(slice,rows-at),row=top+at;
          final ByteBuffer x=b[i%slots];
          x.clear();
          long t=System.nanoTime();
          read(x,n,at);
          readNs+=System.nanoTime()-t;
          if(mark&&spot[1]>=row&&spot[1]+8<=row+n){x.clear();original=crc(x,tmp,(spot[1]-row)*LINE);}
          x.clear();
          t=System.nanoTime();
          jobs.add(pool.submit(new java.util.concurrent.Callable<Long>(){public Long call()throws Exception{
             long s=System.nanoTime();
             if(!tint(lut,x,n*LINE,row))throw new java.io.IOException("LUT failed");
             return System.nanoTime()-s;
          }}));
          submitNs+=System.nanoTime()-t;
          i++;continue;
       }
       int at=back*slice,n=Math.min(slice,rows-at),row=top+at;
       ByteBuffer x=b[back%slots];
       long t=System.nanoTime();
       try{lutNs+=jobs.remove().get();}catch(java.util.concurrent.ExecutionException e){throw new java.io.IOException(Trace.why(e.getCause()));}
       waitNs+=System.nanoTime()-t;
       if(mark)for(int k=0;k<3;k++)if(spot[k]>=row&&spot[k]+8<=row+n){
          x.clear();marks[k]=crc(x,tmp,(spot[k]-row)*LINE);if(k==1)changed=marks[k]!=original;
       }
       x.clear();
       t=System.nanoTime();
       writePart.invoke(area,x,n*LINE,place(at));
       writeNs+=System.nanoTime()-t;
       back++;
    }
 }
 java.util.concurrent.ExecutorService second;
 /** Two threads read half a slice each. The a7 measured 0.76 s per photo that way, against 1.00 s with one. */
 private void read(ByteBuffer x,final int rows,final int at)throws Exception{
    final int half=rows/2;
    x.position(half*LINE);final ByteBuffer rest=x.slice();x.clear();
    java.util.concurrent.Future<Integer> other=second.submit(new java.util.concurrent.Callable<Integer>(){public Integer call()throws Exception{
       readDirect.invoke(area,rest,(rows-half)*LINE,place(at)+half*LINE);return 0;}});
    // The other half must be finished before its memory is used or given back, also after a failure here.
    try{readDirect.invoke(area,x,half*LINE,place(at));}
    finally{try{other.get();}catch(java.util.concurrent.ExecutionException e){throw new java.io.IOException(Trace.why(e.getCause()));}}
 }
 boolean stop(Shooter ui){return ui!=null&&(ui.stopped||ui.removed);}
 boolean quick;
 String grade(Object camera,Shooter ui)throws Exception{
    begin(camera);
    // Every chip copy reports its own status. Shooting also reads back the last rows, which a short copy
    // would miss. The tests read back three places.
    if(quick){spot[0]=spot[2]=-100;spot[1]=H-8;}
    int slice=use/SLOTS/4*4;
    java.util.concurrent.ExecutorService pool=pool(workers);second=pool(1);
    try{
       long start=System.nanoTime();
       for(int top=0;top<H;top+=strip){
          // Only before the first strip: after it, the photo would be saved with the look on its upper part.
          require(top>0||!stop(ui),"Cancelled before save");
          int rows=Math.min(strip,H-top);
          move(true,top,rows);
          flow(top,rows,slice,SLOTS,pool,true);
          move(false,top,rows);
          verify(top,rows,tmp);
       }
       long loop=System.nanoTime()-start-checkNs;
       note("RESULT two readers rows="+H+" strip="+strip+" slice="+slice+" ms="+ms(loop)+" copy="+ms(execNs)+" read="+ms(readNs)+" write="+ms(writeNs)+" LUT="+ms(lutNs)+" waiting for LUT="+ms(waitNs)+" handing over="+ms(submitNs)+" check="+ms(checkNs)+" own cores="+home+" worker cores="+mask+" "+choice+" kind="+kind(lut));
       require(checked==(quick?1:3),"Checks incomplete");
       // A black area can stay the same, so a real photo is never refused for this.
       if(quick&&!changed)note("Last rows unchanged by LUT");
       require(quick||changed,"No change from LUT");
       return "Graded in "+String.format(Locale.US,"%.1f",loop/1e9)+" s";
    }finally{end(second);end(pool);}
 }
 static void file(Trace log,String path,String prefix){
    try{
       java.io.BufferedReader r=new java.io.BufferedReader(new java.io.FileReader(path));
       try{String s;while((s=r.readLine())!=null)if(prefix==null||s.startsWith(prefix))log.line("TUNE "+path+" "+s);}finally{r.close();}
    }catch(Exception e){log.line("TUNE "+path+" unavailable");}
 }
 static String apply(Object image,String dir,Object camera,Trace log,Shooter ui,long lut,boolean quick)throws Exception{
    PackedLut t=new PackedLut(image,log,lut);t.quick=quick;
    try{t.open(dir,camera);return t.grade(camera,ui);}
    finally{t.close();}
 }
}
