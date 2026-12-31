// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.io.*;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Stands in for the C code on the PC, with the same limits (CalProbe/direct.c, strip.c). harness.ps1 puts a call to File_name() in place
    of every native method. Memory gets made-up addresses, so every use outside of it, or after it was given back, is seen.
    A look does not calculate colours: it adds a number to every byte. That shows a missing, double, mixed or wrong look. */
final class HostNative {
 /** Stands for /proc. */
 static String PROC;
 static void broken(String s){HostRun.broken("I1","native "+s);throw new IllegalStateException(s);}
 private static final class Block{long p;int bytes;ByteBuffer b;/** What the look in it adds, or 0. */volatile int adds;String by;}
 private static final TreeMap<Long,Block> blocks=new TreeMap<Long,Block>();private static long next=0x10000;
 private static synchronized Block find(long p,long n,String who){
    Map.Entry<Long,Block> e=blocks.floorEntry(p);if(e==null||n<0||p+n>e.getKey()+e.getValue().bytes)broken(who+" uses memory that is not there, bytes="+n);return e.getValue();
 }
 /** What was never given back, except the rows that the app keeps on purpose and the place for undeveloped photos, which is the camera's. */
 static synchronized String left(){StringBuilder s=new StringBuilder();for(Block b:blocks.values())if(!b.by.contains("PackedLut.ready")&&b.bytes!=25165824)s.append(" ").append(b.bytes).append(b.by);return s.toString();}
 private static final byte[] JUNK=new byte[1<<16];static{Arrays.fill(JUNK,(byte)0xa5);}
 private static void junk(ByteBuffer b){b=b.duplicate();b.clear();while(b.hasRemaining())b.put(JUNK,0,Math.min(JUNK.length,b.remaining()));}

 static long PackedLut_reserve(int bytes){
    Block b=new Block();b.bytes=bytes;try{b.b=ByteBuffer.allocateDirect(bytes);}catch(OutOfMemoryError e){throw new IllegalStateException("The PC has too little memory for the harness");}
    if(bytes<40000000)junk(b.b);StringBuilder s=new StringBuilder();
    for(StackTraceElement x:new Throwable().getStackTrace())if(x.getClassName().startsWith("cam.umbra")&&!x.getMethodName().contains("reserve")&&!x.getClassName().endsWith("HostNative")&&s.length()<80)s.append(" ").append(x.getClassName().substring(20)).append(".").append(x.getMethodName());
    b.by=s.toString();synchronized(HostNative.class){b.p=next;next+=(bytes+0x1ffffL)&~0xffffL;blocks.put(b.p,b);}return b.p;
 }
 static long PackedLut_room(int bytes){return PackedLut_reserve(bytes);}
 static void PackedLut_drop(long p){Block b;synchronized(HostNative.class){b=blocks.remove(p);}if(b==null)broken("gives back memory that is not there");if(b.bytes<40000000)junk(b.b);}
 static ByteBuffer PackedLut_wrap(long p,int bytes){Block b=find(p,bytes,"wrap");return part(b.b,(int)(p-b.p),bytes).slice();}
 private static ByteBuffer part(ByteBuffer b,int at,int n){ByteBuffer x=b.duplicate();x.clear();if(at<0||n<0||at+n>x.capacity())broken("rows outside the memory");x.limit(at+n);x.position(at);return x;}

 private static final Map<Integer,FileChannel> files=new HashMap<Integer,FileChannel>();private static final AtomicInteger file=new AtomicInteger(2);
 static int PackedLut_begin(String path){
    if(HostRun.plan.fails("RAW not opened"))return -5;
    try{int f=file.incrementAndGet();FileChannel c=FileChannel.open(Paths.get(path),StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE);synchronized(files){files.put(f,c);}return f;}
    catch(FileAlreadyExistsException e){return -17;}catch(IOException e){return -5;}
 }
 static int PackedLut_add(int f,ByteBuffer from,int at,int bytes){
    if(at<0||bytes<0||at+bytes>from.capacity())return -22;
    android.os.SystemClock.sleep((long)HostRun.plan.ms("card")*bytes>>20);
    if(HostRun.plan.fails("RAW thread dies"))throw new IllegalStateException("a failure made by the harness");
    if(HostRun.plan.fails("card error"))return -5;if(HostRun.plan.fails("card full"))return -28;
    FileChannel c;synchronized(files){c=files.get(f);}if(c==null)return -9;
    try{ByteBuffer x=part(from,at,bytes);while(x.hasRemaining())c.write(x);return bytes;}catch(IOException e){return -5;}
 }
 static int PackedLut_end(int f){
    FileChannel c;synchronized(files){c=files.remove(f);}if(c==null)return -9;
    try{c.close();}catch(IOException e){return -5;}return HostRun.plan.fails("RAW not closed")?-5:0;
 }
 private static final ThreadLocal<Integer> MASK=new ThreadLocal<Integer>(){protected Integer initialValue(){return 15;}};
 static int PackedLut_cores(int mask){if(mask!=0)MASK.set(mask);return MASK.get();}
 static int PackedLut_cpu(){return 1;}
 static long PackedLut_names(String folder){String[] l=new File(folder).list();if(l==null)return -1;long all=1;for(String s:l){long h=1469598103934665603L;for(char c:s.toCharArray())h=(h^c)*1099511628211L;all+=h^h>>>29;}return all&Long.MAX_VALUE;}

 private static final class Window{Block b;int at,bytes;}
 private static final HashMap<Long,Window> windows=new HashMap<Long,Window>();private static long window=1;
 static long Direct_map(int address,int bytes){broken("the app wants the memory of a real camera");return 0;}
 /** On the camera only map() can be refused, so the app's own check with a small piece works then too. */
 static synchronized long Direct_pretend(long p,int bytes)throws IOException{if(HostRun.closed&&bytes>2000000)throw new IOException("refused");Window w=new Window();w.b=find(p,bytes,"direct access");w.at=(int)(p-w.b.p);w.bytes=bytes;windows.put(++window,w);return window;}
 static synchronized void Direct_unmap(long p){if(windows.remove(p)==null)broken("closes direct access twice");}
 private static synchronized Window window(long p){Window w=windows.get(p);if(w==null)broken("direct access after it was closed");if(blocks.get(w.b.p)!=w.b)broken("direct access to a picture that was given back");return w;}
 private static boolean inside(int bytes,int at,int stride,int width,int rows){return at>=0&&at%8==0&&width>0&&width<=12288&&width%8==0&&stride>=width&&stride%8==0&&rows>0&&at+(long)stride*(rows-1)+width<=bytes;}
 private static int adds(long lut,int need){Block b=find(lut,need,"look");if(b.adds==0)broken("a look without its lists");return b.adds;}
 private static void add(byte[] r,int n,int by){for(int i=0;i<n;i++)r[i]+=by;}
 static boolean Direct_rows(long p,int at,int stride,long q,int out,int outStride,int width,int rows,long lut,int row,int kind,int todo,int way,boolean seven,long[] time){
    Window a=window(p),b=window(q);
    if(!inside(a.bytes,at,stride,width,rows)||!inside(b.bytes,out,outStride,width,rows)||kind<0||kind>18||way<0||way>2||way==0&&(q!=p||out!=at||todo!=7)||(todo&2)!=0&&lut==0)return false;
    if((todo&2)!=0&&rows>8&&HostRun.plan.fails("look fails"))return false;
    int by=(todo&2)==0?0:adds(lut,Direct_size());long t=System.nanoTime();byte[] r=new byte[width];ByteBuffer from=a.b.b.duplicate(),to=b.b.b.duplicate();from.clear();to.clear();
    for(int y=0;y<rows;y++){
       if((todo&1)!=0){from.position(a.at+at+y*stride);from.get(r);}
       add(r,width,by);
       if((todo&4)!=0){to.position(b.at+out+y*outStride);to.put(r);}
    }
    if(by!=0&&rows>8)HostRun.plan.look(width*rows);
    time[1]+=System.nanoTime()-t;return true;
 }
 static boolean Direct_take(long p,int at,int stride,int width,int rows,ByteBuffer into,int to){
    Window a=window(p);if(!inside(a.bytes,at,stride,width,rows)||to<0||to+width*rows>into.capacity())return false;
    ByteBuffer x=part(into,to,width*rows);for(int y=0;y<rows;y++)x.put(part(a.b.b,a.at+at+y*stride,width));return true;
 }
 static boolean Direct_fetch(long p,int at,int bytes,ByteBuffer into,int to,boolean seven){
    Window a=window(p);if(at<0||bytes<=0||at+bytes>a.bytes||to<0||to+bytes>into.capacity())return false;
    android.os.SystemClock.sleep((long)HostRun.plan.ms("read")*bytes/24337152);part(into,to,bytes).put(part(a.b.b,a.at+at,bytes));return true;
 }
 static boolean Direct_tint(long map,ByteBuffer data,int count,int line,int row,int kind,boolean seven){
    if(count<=0||line<=0||count%line!=0||count>data.capacity()||kind<0||kind>18||count>8*line&&HostRun.plan.fails("look fails"))return false;
    tint(data,0,count,adds(map,Direct_size()));if(count>8*line)HostRun.plan.look(count);return true;
 }
 private static void tint(ByteBuffer d,int at,int n,int by){byte[] r=new byte[n];part(d,at,n).get(r);add(r,n,by);part(d,at,n).put(r);}
 static int Direct_lists(long p,byte[] steps){
    Block b=find(p,Direct_size(),"lists");java.util.zip.CRC32 c=new java.util.zip.CRC32();c.update(part(b.b,(int)(p-b.p),LookFile.TABLE));
    Integer n=HostRun.tables.get(c.getValue());if(n==null)return 0;b.adds=n;
    for(int i=0;i<128;i++)if((steps[128+i]&255)!=2*i)return 18;return 15;
 }
 static int Direct_size(){return (524288+768)*4;}

 static int RawLook_size(){return 524288*4+3*2048*2;}
 static boolean RawLook_lists(long p,short[] places){Block b=find(p,RawLook_size(),"RAW lists");b.adds=b.b.get((int)(p-b.p));return places.length==256;}
 private static boolean pair(int row,int rows){return row>=0&&rows>0&&(row&1)==0&&(rows&1)==0&&row+rows<=RawLook.ROWS;}
 static boolean RawLook_run(long p,ByteBuffer data,int at,int row,int rows,boolean seven){
    if(!pair(row,rows)||(at&3)!=0||at<0||at+(row+rows)*6048>data.capacity()||HostRun.plan.fails("look fails"))return false;
    tint(data,at+row*6048,rows*6048,adds(p,RawLook_size()));HostRun.plan.look(rows*12000);return true;
 }
 /** A row of a DNG is longer. Its end gets the start of the row again. */
 static boolean RawLook_pack(long p,ByteBuffer data,int at,int row,int rows,ByteBuffer out,int to,boolean seven){
    if(!pair(row,rows)||(at&3)!=0||at<0||at+(row+rows)*6048>data.capacity()||to<0||to+rows*Dng.ROW>out.capacity()||HostRun.plan.fails("look fails"))return false;
    int by=adds(p,RawLook_size());byte[] r=new byte[Dng.ROW];
    for(int y=0;y<rows;y++){part(data,at+(row+y)*6048,6048).get(r,0,6048);System.arraycopy(r,0,r,6048,Dng.ROW-6048);add(r,Dng.ROW,by);part(out,to+y*Dng.ROW,Dng.ROW).put(r);}
    HostRun.plan.look(rows*12000);return true;
 }
 static boolean GoldLut_transform(byte[] data,int[] table){return unused();}
 static boolean GoldLut_build(int[] lut,int[] cache){return unused();}
 static boolean GoldLut_fast(byte[] data,int[] cache){return unused();}
 static boolean GoldLut_slice(byte[] data,int from,int count,int[] cache){return unused();}
 static boolean GoldLut_direct(ByteBuffer data,int from,int count,ByteBuffer table){return unused();}
 private static boolean unused(){broken("a way of the first versions is still in use");return false;}
}
