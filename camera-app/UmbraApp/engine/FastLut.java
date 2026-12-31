// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.nio.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.CRC32;

/** Full LUT through the largest buffer the camera grants. This thread moves pixels, workers apply the LUT. */
class FastLut extends FullLut {
 static final int SLICE=80,SLOTS=6;
 static final int[] GRANTS={4000,2000,1000,352,176};
 final ByteBuffer table;
 long waitNs;
 FastLut(Object image,Trace log,ByteBuffer table)throws Exception{super(image,log,null);this.table=table;}
 static ByteBuffer table(int[] cache){
    ByteBuffer b=ByteBuffer.allocateDirect(cache.length*4).order(ByteOrder.nativeOrder());
    b.asIntBuffer().put(cache);return b;
 }
 boolean grant(int rows,Object camera)throws Exception{
    int bytes=size(rows);
    Object a;
    try{a=d.getMethod("createBuffer",Integer.TYPE).invoke(dsp,bytes);}
    catch(java.lang.reflect.InvocationTargetException e){note("Refused rows="+rows+" "+Trace.why(e));return false;}
    if(a==null){note("Refused rows="+rows);return false;}
    area=a;
    require(buf.isInstance(area)&&area!=image&&(Integer)buf.getMethod("getSize").invoke(area)==bytes,"Buffer size");
    if(boot==null)table(camera);
    base=addr(area,bytes);
    int b=addr(boot,2048);
    require(apart(base,bytes,imageBase,IMAGE)&&apart(b,2048,imageBase,IMAGE)&&apart(base,bytes,b,2048),"Overlapping allocations");
    note("Granted rows="+rows+" bytes="+bytes);
    return true;
 }
 void move(boolean out,int row,int rows)throws Exception{
    header(out,row,rows);
    writePart.invoke(area,head,OFFSET,0);
    execute(out);
    one[0]=-1;readPart.invoke(area,one,0,1,STATUS);status(one[0]);
 }
 static long crc(ByteBuffer b,byte[] tmp,int from){
    b.position(from);b.get(tmp);b.clear();
    CRC32 c=new CRC32();c.update(tmp,0,tmp.length);return c.getValue();
 }
 static final class Job implements Callable<Integer>{
    final ByteBuffer data,table;int bytes,row;
    Job(ByteBuffer d,ByteBuffer t){data=d;table=t;}
    public Integer call()throws Exception{
       if(!GoldLut.direct(data,0,bytes,table))throw new java.io.IOException("LUT failed");
       return 0;
    }
 }
 String grade(Object camera,Shooter ui)throws Exception{
    long start=System.nanoTime();
    int strip=0;
    for(int rows:GRANTS)if(grant(rows,camera)){strip=rows;break;}
    require(strip>0,"No buffer");
    bind=d.getMethod("setArg",Integer.TYPE,mem);
    execute=d.getMethod("execute");
    writePart=buf.getMethod("write",ByteBuffer.class,Integer.TYPE,Integer.TYPE);
    readPart=buf.getMethod("read",byte[].class,Integer.TYPE,Integer.TYPE,Integer.TYPE);
    java.lang.reflect.Method readDirect=buf.getMethod("read",ByteBuffer.class,Integer.TYPE,Integer.TYPE);
    int cores=Math.max(1,Runtime.getRuntime().availableProcessors());
    ExecutorService pool=Executors.newFixedThreadPool(cores);
    ArrayDeque<Job> free=new ArrayDeque<Job>(),busy=new ArrayDeque<Job>();
    ArrayDeque<Future<Integer>> results=new ArrayDeque<Future<Integer>>();
    byte[] tmp=new byte[8*LINE];
    long original=0;
    boolean changed=false;
    try{
       for(int i=0;i<SLOTS;i++)free.add(new Job(ByteBuffer.allocateDirect(SLICE*LINE),table));
       note("Setup ms "+ms(System.nanoTime()-start)+" workers="+cores);
       long begin=System.nanoTime();
       for(int top=0;top<H;top+=strip){
          require(ui==null||!(ui.stopped||ui.removed),"Cancelled before save");
          int rows=Math.min(strip,H-top),next=0;
          move(true,top,rows);
          while(next<rows||!busy.isEmpty()){
             if(next<rows&&!free.isEmpty()){
                Job j=free.remove();
                j.row=next;j.bytes=Math.min(SLICE,rows-next)*LINE;
                j.data.clear();
                long t=System.nanoTime();
                readDirect.invoke(area,j.data,j.bytes,OFFSET+next*LINE);
                readNs+=System.nanoTime()-t;j.data.clear();
                if(spot[1]>=top+next&&spot[1]+8<=top+next+j.bytes/LINE)original=crc(j.data,tmp,(spot[1]-top-next)*LINE);
                next+=j.bytes/LINE;
                results.add(pool.submit(j));busy.add(j);
                // Return finished slices early, but keep reading while slots are free.
                if(!results.peek().isDone())continue;
             }
             Job j=busy.remove();
             long t=System.nanoTime();
             try{results.remove().get();}catch(ExecutionException e){throw new java.io.IOException(Trace.why(e));}
             waitNs+=System.nanoTime()-t;
             j.data.clear();
             for(int k=0;k<3;k++)if(spot[k]>=top+j.row&&spot[k]+8<=top+j.row+j.bytes/LINE){
                long c=crc(j.data,tmp,(spot[k]-top-j.row)*LINE);
                if(k==1)changed=c!=original;
                marks[k]=c;
             }
             j.data.clear();
             t=System.nanoTime();
             writePart.invoke(area,j.data,j.bytes,OFFSET+j.row*LINE);
             writeNs+=System.nanoTime()-t;
             free.add(j);
          }
          move(false,top,rows);
          verify(top,rows,tmp);
       }
       long loop=System.nanoTime()-begin-checkNs;
       note("RESULT fast rows="+H+" strip="+strip+" ms="+ms(loop)+" copy="+ms(execNs)+" read="+ms(readNs)+" write="+ms(writeNs)+" waiting for LUT="+ms(waitNs));
       require(checked==3,"Checks incomplete");
       require(changed,"No change from LUT");
       note("Checked 3 places ms="+ms(checkNs));
       return "Graded in "+String.format(Locale.US,"%.1f",loop/1e9)+" s";
    }finally{
       pool.shutdown();
       // Buffers must not be freed while a worker still uses them.
       try{pool.awaitTermination(5,TimeUnit.SECONDS);}catch(InterruptedException e){Thread.currentThread().interrupt();}
    }
 }
 final long[] marks=new long[3];
 final int[] spot={0,1960,H-8};
 ByteBuffer blank;
 /** Reads three places back out of the frame itself, each right after its strip was written. */
 void verify(int top,int rows,byte[] tmp)throws Exception{
    long t=System.nanoTime(),x=execNs;
    if(blank==null)blank=ByteBuffer.allocateDirect(8*LINE);
    for(int k=0;k<3;k++)if(spot[k]>=top&&spot[k]+8<=top+rows){
       blank.clear();writePart.invoke(area,blank,8*LINE,OFFSET);
       move(true,spot[k],8);
       readPart.invoke(area,tmp,0,8*LINE,OFFSET);
       CRC32 c=new CRC32();c.update(tmp,0,tmp.length);
       require(c.getValue()==marks[k],"Readback differs at "+spot[k]);
       checked++;
    }
    execNs=x;checkNs+=System.nanoTime()-t;
 }
 int checked;
 static String fast(Object image,String dir,Object camera,Trace log,Shooter ui,ByteBuffer table)throws Exception{
    FastLut t=new FastLut(image,log,table);
    try{t.open(dir,camera);return t.grade(camera,ui);}
    finally{t.close();}
 }
}
