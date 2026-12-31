// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.io.*;
import java.util.*;
import java.util.zip.CRC32;
import java.nio.*;
import java.security.*;
import java.lang.reflect.*;

/** Times image-chip copies OUT of one new frame with growing buffers.
    The frame is only ever a source, so the photo itself is never changed. */
class BufferTest {
 static final int W=6000,LINE=W*2,STRIDE=6064,IMAGE=50331648,OFFSET=1024,STATUS=256,GUARD=256,FIRST=1600,RUNS=3;
 static final int[] ROWS={8,1,32,88,176,352};
 static final String HASH="7BDAC16C80CB2B64DFA321EA70947025EA62B20D5629028EB9A34D6C99B46DB3";
 static void require(boolean ok,String msg)throws IOException{if(!ok)throw new IOException(msg);}
 static int size(int rows){return OFFSET+rows*LINE+GUARD;}
 static String path(String dir)throws Exception{
    File f=new File(dir,"libumbracopy.so");
    require(f.isFile()&&f.length()==1540,"Copy program missing");
    MessageDigest hash=MessageDigest.getInstance("SHA-256");
    InputStream in=new FileInputStream(f);
    try{byte[] b=new byte[512];int n;while((n=in.read(b))>0)hash.update(b,0,n);}finally{in.close();}
    StringBuilder hex=new StringBuilder();
    for(byte b:hash.digest())hex.append(String.format(Locale.US,"%02X",b&255));
    require(HASH.equals(hex.toString()),"Copy program checksum");
    String p="/android"+f.getPath();
    require(p.length()<=95,"Copy program path length");
    return p;
 }
 final Class<?> d,mem,buf;
 final Trace log;
 Object image;
 Object dsp,boot,area;
 byte[] pool,setup;
 int imageBase;
 long writeNs,execNs,readNs;
 BufferTest(Object image,Trace log)throws Exception{
    this.image=image;this.log=log;
    d=Shooter.cls(Shooter.HW+"DSP");mem=Shooter.cls(Shooter.HW+"DeviceMemory");buf=Shooter.cls(Shooter.HW+"DeviceBuffer");
 }
 void note(String s){if(log!=null)log.mark("BUF "+s);}
 int prop(Object a,String k)throws Exception{return (Integer)d.getMethod("getPropertyAsInt",mem,String.class).invoke(dsp,a,k);}
 int addr(Object a,int bytes)throws Exception{
    int v=prop(a,"memory-address")&0x3fffffff;
    require(v!=0&&(v&7)==0&&v<=0x40000000-bytes,"Invalid address");
    return v;
 }
 void io(Object a,String method,byte[] b)throws Exception{
    int r=(Integer)buf.getMethod(method,byte[].class).invoke(a,(Object)b);
    require(r==0||r==b.length,"Short "+method);
 }
 void open(String dir,Object camera)throws Exception{
    if(dsp==null)dsp=d.getMethod("createProcessor",String.class).invoke(null,"sony-di-dsp");
    require(dsp!=null&&mem.isInstance(image),"Frame type");
    String[] keys={"image-canvas-width","image-canvas-height","image-target-width","image-target-height","image-target-x-offset","image-target-y-offset","image-data-offset","memory-size"};
    int[] expected={STRIDE,4000,W,4000,0,0,0,IMAGE};
    for(int i=0;i<keys.length;i++)require(prop(image,keys[i])==expected[i],"Layout changed "+keys[i]);
    imageBase=addr(image,IMAGE);
    String file=path(dir);
    note("Layout OK. Loading copy program "+file);
    d.getMethod("setProgram",String.class).invoke(dsp,file);
    int id=(Integer)d.getMethod("getPropertyAsInt",String.class).invoke(dsp,"program-descriptor");
    require(id!=-1,"Missing descriptor");
    setup=ByteBuffer.allocate(2048).order(ByteOrder.LITTLE_ENDIAN).putInt(id).array();
 }
 void table(Object camera)throws Exception{
    boot=Shooter.call(camera,"createGammaTable");
    require(boot!=null&&buf.isInstance(boot)&&(Integer)buf.getMethod("getSize").invoke(boot)==2048,"Startup table");
 }
 static boolean apart(int a,int an,int b,int bn){return a+an<=b||b+bn<=a;}
 /** False when the camera refuses this size. */
 boolean alloc(int bytes,Object camera)throws Exception{
    note("Request bytes="+bytes);
    long t=System.nanoTime();
    try{area=d.getMethod("createBuffer",Integer.TYPE).invoke(dsp,bytes);}
    catch(InvocationTargetException e){note("Refused bytes="+bytes+" "+Trace.why(e));return false;}
    long took=System.nanoTime()-t;
    if(area==null){note("Refused bytes="+bytes+" null after ms "+took/1000000);return false;}
    require(buf.isInstance(area)&&area!=image,"Buffer type");
    require((Integer)buf.getMethod("getSize").invoke(area)==bytes,"Buffer size");
    // Same order as the full-frame test that ran on the camera: tiles first, then the table.
    if(boot==null)table(camera);
    int a=addr(area,bytes),b=addr(boot,2048);
    require(apart(a,bytes,imageBase,IMAGE)&&apart(b,2048,imageBase,IMAGE)&&apart(a,bytes,b,2048),"Overlapping allocations");
    note("Granted bytes="+bytes+" ms "+took/1000000);
    pool=new byte[bytes];
    return true;
 }
 void drop(){
    pool=null;
    if(area!=null)try{Shooter.call(area,"release");}catch(Throwable e){note("Release "+Trace.why(e));}
    area=null;
 }
 void copyOut(int row,int rows)throws Exception{
    require(row>=0&&row+rows<=4000&&size(rows)==pool.length,"Invalid rows");
    int base=addr(area,pool.length);
    Arrays.fill(pool,(byte)0);
    ByteBuffer.wrap(pool).order(ByteOrder.LITTLE_ENDIAN).putInt(imageBase+2*row*STRIDE).putInt(base+OFFSET).putInt(W).putInt(rows).putInt(0).putInt(STRIDE).putInt(W).putInt(base+STATUS);
    pool[STATUS]=-1;
    long t=System.nanoTime();io(area,"write",pool);writeNs+=System.nanoTime()-t;
    io(boot,"write",setup);
    Method arg=d.getMethod("setArg",Integer.TYPE,mem);
    Object[] args={boot,area,image,area,area};
    for(int i=0;i<5;i++)arg.invoke(dsp,i,args[i]);
    t=System.nanoTime();
    require(Boolean.TRUE.equals(d.getMethod("execute").invoke(dsp)),"Copy failed");
    execNs+=System.nanoTime()-t;
    t=System.nanoTime();io(area,"read",pool);readNs+=System.nanoTime()-t;
    require(pool[STATUS]==0,"Copy status "+(pool[STATUS]&255));
    for(int i=pool.length-GUARD;i<pool.length;i++)require(pool[i]==0,"Guard changed");
 }
 byte[] rows(int from,int count){byte[] b=new byte[count*LINE];System.arraycopy(pool,OFFSET+from*LINE,b,0,b.length);return b;}
 long sum(){CRC32 c=new CRC32();c.update(pool,OFFSET,pool.length-OFFSET-GUARD);return c.getValue();}
 static String ms(long ns){return String.format(Locale.US,"%.2f",ns/1e6);}
 String run(Object camera,Shooter ui)throws Exception{
    Map<Integer,byte[]> want=new HashMap<Integer,byte[]>();
    int best=0;
    for(int rows:ROWS){
       if(ui!=null&&(ui.stopped||ui.removed)){note("Cancelled");break;}
       int bytes=size(rows);
       if(!alloc(bytes,camera))break;
       try{
          if(rows==8){
             // Known-good 8-row copies give the expected first and last rows of every larger copy.
             for(int r:ROWS){int at=FIRST+Math.max(0,r-8);if(!want.containsKey(at)){copyOut(at,8);want.put(at,rows(0,8));}}
             byte[] a=want.get(FIRST);int lo=255,hi=0;
             for(byte v:a){lo=Math.min(lo,v&255);hi=Math.max(hi,v&255);}
             require(hi-lo>4,"No distinct pixels");
          }
          writeNs=execNs=readNs=0;
          long check=0;
          for(int i=0;i<RUNS;i++){
             copyOut(FIRST,rows);
             long c=sum();require(i==0||c==check,"Copies differ");check=c;
          }
          int n=Math.min(8,rows);
          byte[] head=want.get(FIRST);
          byte[] got=rows(0,n);
          for(int i=0;i<got.length;i++)require(got[i]==head[i],"First rows differ");
          if(rows>=8)require(Arrays.equals(rows(rows-8,8),want.get(FIRST+rows-8)),"Last rows differ");
          best=Math.max(best,rows);
          note("RESULT rows="+rows+" bytes="+bytes+" runs="+RUNS+" avg ms write="+ms(writeNs/RUNS)+" copy="+ms(execNs/RUNS)+" read="+ms(readNs/RUNS)+" verified=true");
          if(ui!=null)ui.phase("Copy test","Up to "+rows+" rows per copy");
       }finally{drop();}
    }
    note("Largest verified rows="+best+" bytes="+(best==0?0:size(best)));
    return best+" rows verified";
 }
 void close(){
    drop();
    if(dsp!=null)try{Shooter.call(dsp,"clearProgram");}catch(Throwable e){note("Clear "+Trace.why(e));}
    if(boot!=null)try{Shooter.call(boot,"release");}catch(Throwable e){note("Release "+Trace.why(e));}
    if(dsp!=null)try{Shooter.call(dsp,"release");}catch(Throwable e){note("Release "+Trace.why(e));}
 }
 /** Any failure is logged and reported, and the untouched photo is still saved. */
 static String check(Object image,String dir,Object camera,Trace log,Shooter ui){
    BufferTest t=null;
    try{t=new BufferTest(image,log);t.open(dir,camera);return t.run(camera,ui);}
    catch(Throwable e){if(log!=null)log.mark("BUF stopped "+Trace.why(e));return "Stopped, see report";}
    finally{if(t!=null)t.close();}
 }
}
