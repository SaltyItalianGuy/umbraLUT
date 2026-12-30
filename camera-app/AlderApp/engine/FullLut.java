// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.alder.intercept;
import java.nio.*;
import java.util.*;
import java.util.zip.CRC32;
import java.lang.reflect.*;

/** Applies the full LUT to one new frame before Sony's JPEG encoder, in the largest strips the camera grants. */
class FullLut extends BufferTest {
 static final int H=4000;
 static final int[] TRY={352,176,88,8};
 final int[] cache;
 boolean partial;
 Method writePart,readPart,bind,execute;
 final byte[] one=new byte[1];
 final ByteBuffer head=ByteBuffer.allocateDirect(OFFSET).order(ByteOrder.nativeOrder());
 long lutNs,checkNs;
 FullLut(Object image,Trace log,int[] cache)throws Exception{super(image,log);this.cache=cache;}
 void note(String s){if(log!=null)log.mark("LUT "+s);}
 int base;
 /** Where in the copy buffer the next chip copy reads or writes, in rows. */
 int tileRow;
 void header(boolean out,int row,int rows){
    head.clear();
    int frame=imageBase+2*row*STRIDE,tile=base+OFFSET+tileRow*LINE;
    head.putInt(out?frame:tile).putInt(out?tile:frame).putInt(W).putInt(rows).putInt(0).putInt(out?STRIDE:W).putInt(out?W:STRIDE).putInt(base+STATUS);
    while(head.position()<OFFSET)head.put((byte)0);
    head.put(STATUS,(byte)-1);
    head.rewind();
 }
 void toPool(){head.get(pool,0,OFFSET);head.rewind();}
 void execute(boolean out)throws Exception{
    io(boot,"write",setup);
    Object[] args={boot,area,out?image:area,out?area:image,area};
    for(int i=0;i<5;i++)bind.invoke(dsp,i,args[i]);
    long t=System.nanoTime();
    require(Boolean.TRUE.equals(execute.invoke(dsp)),"Copy failed");
    execNs+=System.nanoTime()-t;
 }
 void status(int v)throws Exception{require(v==0,"Copy status "+(v&255));}
 void pull(int row,int rows)throws Exception{
    header(true,row,rows);
    long t=System.nanoTime();
    if(partial)writePart.invoke(area,head,OFFSET,0);
    else{toPool();io(area,"write",pool);}
    writeNs+=System.nanoTime()-t;
    execute(true);
    t=System.nanoTime();io(area,"read",pool);readNs+=System.nanoTime()-t;
    status(pool[STATUS]);
    for(int i=pool.length-GUARD;i<pool.length;i++)require(pool[i]==0,"Guard changed");
 }
 void push(int row,int rows)throws Exception{
    header(false,row,rows);toPool();
    long t=System.nanoTime();io(area,"write",pool);writeNs+=System.nanoTime()-t;
    execute(false);
    t=System.nanoTime();
    if(partial){one[0]=-1;readPart.invoke(area,one,0,1,STATUS);status(one[0]);}
    else{io(area,"read",pool);status(pool[STATUS]);}
    readNs+=System.nanoTime()-t;
 }
 /** Small header writes and one-byte status reads save two whole-buffer transfers per strip.
     Used only if they behave exactly like whole-buffer transfers here. */
 static byte pattern(int i){return (byte)(i*31+(i>>9));}
 void partialTest(){
    try{
       writePart=buf.getMethod("write",ByteBuffer.class,Integer.TYPE,Integer.TYPE);
       readPart=buf.getMethod("read",byte[].class,Integer.TYPE,Integer.TYPE,Integer.TYPE);
       for(int i=0;i<pool.length;i++)pool[i]=pattern(i);
       pool[STATUS]=77;
       io(area,"write",pool);
       header(true,0,8);
       writePart.invoke(area,head,OFFSET,0);
       one[0]=5;readPart.invoke(area,one,0,1,STATUS);
       boolean read=one[0]==-1;
       io(area,"read",pool);
       head.rewind();
       boolean same=read;
       for(int i=0;i<pool.length&&same;i++)same=pool[i]==(i<OFFSET?head.get(i):pattern(i));
       partial=same;
    }catch(Throwable e){partial=false;note("Partial transfer "+Trace.why(e));}
    Arrays.fill(pool,(byte)0);
    try{io(area,"write",pool);}catch(Exception e){throw new IllegalStateException(e);}
    note("Partial transfers verified="+partial);
 }
 /** Wipes the buffer, so rows a copy missed cannot look right by accident. */
 void clear()throws Exception{Arrays.fill(pool,(byte)0);io(area,"write",pool);}
 void device(){
    note("Heap limit MB="+(Runtime.getRuntime().maxMemory()>>20)+" cores="+Runtime.getRuntime().availableProcessors());
    try{
       java.io.BufferedReader r=new java.io.BufferedReader(new java.io.FileReader("/proc/cpuinfo"));
       try{String s;while((s=r.readLine())!=null)if(s.startsWith("Processor")||s.startsWith("Features")||s.startsWith("CPU arch"))note(s);}finally{r.close();}
    }catch(Exception e){note("cpuinfo "+Trace.why(e));}
 }
 long crc(int rows){CRC32 c=new CRC32();c.update(pool,OFFSET,rows*LINE);return c.getValue();}
 String grade(Object camera,Shooter ui)throws Exception{
    long start=System.nanoTime();
    device();
    int strip=0;
    for(int rows:TRY)if(alloc(size(rows),camera)){strip=rows;break;}
    require(strip>0,"No buffer");
    base=addr(area,pool.length);
    bind=d.getMethod("setArg",Integer.TYPE,mem);
    execute=d.getMethod("execute");
    partialTest();
    // Two reads of the same strip must agree before anything is written.
    pull(0,8);long a=crc(8);pull(0,8);require(a==crc(8),"Unstable frame");
    note("Setup ms "+ms(System.nanoTime()-start));
    writeNs=execNs=readNs=lutNs=checkNs=0;
    long begin=System.nanoTime();
    int strips=0,checks=0;
    boolean changed=false;
    for(int row=0;row<H;row+=strip){
       require(ui==null||!(ui.stopped||ui.removed),"Cancelled before save");
       int rows=Math.min(strip,H-row);
       boolean check=row==0||row+rows==H;
       long before=0;
       long t=System.nanoTime();
       if(check){clear();checkNs+=System.nanoTime()-t;}
       pull(row,rows);
       t=System.nanoTime();
       if(check){before=crc(rows);checkNs+=System.nanoTime()-t;}
       t=System.nanoTime();
       require(GoldLut.slice(pool,OFFSET,rows*LINE,cache),"LUT failed");
       lutNs+=System.nanoTime()-t;
       long want=0;
       if(check){t=System.nanoTime();want=crc(rows);changed|=want!=before;checkNs+=System.nanoTime()-t;}
       push(row,rows);
       if(check){
          long w=writeNs,x=execNs,r=readNs;
          t=System.nanoTime();
          clear();pull(row,rows);require(crc(rows)==want,"Readback differs at "+row);
          checkNs+=System.nanoTime()-t;
          writeNs=w;execNs=x;readNs=r;checks++;
       }
       strips++;
    }
    long loop=System.nanoTime()-begin;
    require(changed,"No change from LUT");
    note("RESULT rows="+H+" strip="+strip+" strips="+strips+" checked="+checks+" loop ms="+ms(loop)+" write="+ms(writeNs)+" copy="+ms(execNs)+" read="+ms(readNs)+" LUT="+ms(lutNs)+" check="+ms(checkNs)+" without checks="+ms(loop-checkNs));
    return "Graded in "+String.format(Locale.US,"%.1f",loop/1e9)+" s";
 }
 /** Throws on any failure, so a partly graded frame is never saved. */
 static String apply(Object image,String dir,Object camera,Trace log,Shooter ui,int[] cache)throws Exception{
    FullLut t=new FullLut(image,log,cache);
    try{t.open(dir,camera);return t.grade(camera,ui);}
    finally{t.close();}
 }
}
