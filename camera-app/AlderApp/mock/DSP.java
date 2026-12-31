// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package com.sony.scalar.hardware;
import java.nio.*;
/** Simulated copy engine. Frame pixels are computed, not stored, to fit the emulator's heap. */
public class DSP {
 public static int peak,live,limit=3000000,canvas=6064;
 public static int corruptRows=0;
 /** The chip refuses a second photo. */
 public static boolean single;
 final DeviceMemory[] args=new DeviceMemory[5];
 /** Repeating pixels that can be copied in blocks, so the emulator finishes in seconds. */
 static final boolean fast=new java.io.File("/system/build.prop").exists();
 static final byte[] tile=new byte[4096+12000];
 static{for(int i=0;i<tile.length;i++)tile[i]=(byte)((i&4095)*97+((i&4095)>>8));}
 public static byte pixel(int offset){if(fast)return tile[offset&4095];return slow(offset);}
 static byte slow(int offset){return (byte)(offset*97+(offset>>8)+(offset>>17));}
 public static DSP createProcessor(String s){if(fast&&new java.io.File(android.os.Environment.getExternalStorageDirectory(),"A7PROBE/NOLUT").exists())throw new IllegalStateException("no chip");return new DSP();}
 private boolean yuv;
 public void setProgram(String s){yuv=s.endsWith("libsonyyuv.so");}
 public void clearProgram(){}
 public void release(){}
 public int getPropertyAsInt(String key){return 73;}
 private static final java.util.List<String> LAYOUT=java.util.Arrays.asList("image-canvas-width","image-canvas-height","image-target-x-offset","image-target-y-offset","image-data-offset","memory-size");
 private static int[] frame(DeviceMemory m){return m instanceof com.sony.scalar.graphics.OptimizedImage?((com.sony.scalar.graphics.OptimizedImage)m).frame:null;}
 public int getPropertyAsInt(DeviceMemory m,String k){
    if(frame(m)!=null){
       if(k.equals("image-target-width"))return ((com.sony.scalar.graphics.OptimizedImage)m).w;if(k.equals("image-target-height"))return ((com.sony.scalar.graphics.OptimizedImage)m).h;
       return k.equals("memory-address")?m.base:frame(m)[LAYOUT.indexOf(k)];
    }
    if(m instanceof com.sony.scalar.graphics.OptimizedImage&&((com.sony.scalar.graphics.OptimizedImage)m).odd&&k.equals("image-canvas-width"))return 6016;
    if(m instanceof com.sony.scalar.graphics.OptimizedImage&&((com.sony.scalar.graphics.OptimizedImage)m).px!=null){
       com.sony.scalar.graphics.OptimizedImage o=(com.sony.scalar.graphics.OptimizedImage)m;
       if(k.equals("memory-size"))return o.px.length;if(k.endsWith("canvas-width"))return new java.io.File(android.os.Environment.getExternalStorageDirectory(),"A7PROBE/NOINK").exists()?-1:(o.w+31)&~31;if(k.endsWith("height"))return o.h;if(k.endsWith("width"))return o.w;
    }
    if(fast&&k.equals("image-canvas-width")&&CameraEx.once("NOSTART"))return 1;
    if(k.equals("memory-address"))return m.base;
    if(m instanceof CameraSequence.RawData&&k.equals("memory-size"))return 25165824;
    if(k.equals("memory-size"))return 50331648;
    if(k.endsWith("height"))return 4000;
    if(k.endsWith("width"))return k.contains("canvas")?canvas:6000;
    return 0;
 }
 public DeviceMemory createImage(int w,int h){return new DeviceMemory();}
 /** Memory outside the emulator's small heap. */
 static ByteBuffer memory(int size){long p=(Long)nativeCall("reserve",size);if(p==0)throw new IllegalStateException("memory");return (ByteBuffer)nativeCall("wrap",p,size);}
 /** Public, because the app calls it by reflection. A whole undeveloped photo, or a 3 MB piece of one. */
 public static class Undeveloped extends DeviceBuffer{
    private boolean gone;boolean piece;int slot;
    public void release(){if(gone)throw new IllegalStateException("released twice");gone=true;DSP.all.remove(this);DSP.areas.give(area);area=-1;if(piece)pieces&=~(1<<slot);else wholes&=~(1<<slot);nativeCall("drop",home);home=0;big=null;}
 }
 private static int wholes,pieces;
 public static int waiting(){return Integer.bitCount(wholes)+Integer.bitCount(pieces);}
 private static DeviceBuffer undeveloped(int size){
    boolean piece=size!=6048*4024;int used=piece?pieces:wholes,slot=0;while((used>>slot&1)!=0)slot++;
    boolean few=fast&&new java.io.File(android.os.Environment.getExternalStorageDirectory(),piece?"A7PROBE/NOPIECES":"A7PROBE/TWORAW").exists();
    if(slot>=(piece?few?5:16:few?1:4))return null;
    Undeveloped b=new Undeveloped();b.piece=piece;b.slot=slot;b.home=(Long)nativeCall("reserve",size);if(b.home==0)return null;
    b.big=(ByteBuffer)nativeCall("wrap",b.home,size);b.base=piece?0x38000000+slot*3145728:0x30000000+slot*25165824;
    if(piece)pieces|=1<<slot;else wholes|=1<<slot;return b;
 }
 /** Only in the emulator. The desktop tests set their own limits. */
 static Areas areas=new Areas();
 public static int takeArea(int bytes){return fast?areas.take(bytes):0;}
 public static void giveArea(int a){if(fast)areas.give(a);}
 public static int addressOf(int a){return a>=48?0x38000000+(a-48)*3145728+0x4000000:0x10000000+a/16*0x3000000+a%16*0x300000;}
 public DeviceBuffer createBuffer(int size)throws Exception{
    if(!fast){DeviceBuffer b=make(size);if(b!=null)all.add(b);return b;}
    int a=areas.take(size);
    if(a<0){android.util.Log.i("MOCK","buffer refused bytes="+size);Thread.sleep(5000);return null;}
    DeviceBuffer b=null;try{b=make(size);}finally{if(b==null)areas.give(a);}
    if(b!=null){b.area=a;if(b.pooled)b.base=addressOf(a);all.add(b);}return b;
 }
 private DeviceBuffer make(int size){
    if(size==6048*4024||size==3145728)return undeveloped(size);
    if(size==3001280){ // one of sixteen pieces of a photo
       DeviceBuffer b=new DeviceBuffer();b.base=0x28000000+(piecesMade++&31)*0x400000;
       if(fast){b.home=(Long)nativeCall("reserve",size);if(b.home==0)return null;b.big=(ByteBuffer)nativeCall("wrap",b.home,size);}else b.data=new byte[size];
       return b;
    }
    if(live>2||live>0&&(single||size!=48001280))return null;
    if(fast&&(size==48001280||size>48013000||size>1280+500*12000&&(size-1280-1200000)%6000000==0)){
       if(new java.io.File(android.os.Environment.getExternalStorageDirectory(),"A7PROBE/NOPARK").exists())return null;
       DeviceBuffer b=new DeviceBuffer();b.home=(Long)nativeCall("reserve",size);if(b.home==0)return null;
       b.big=(ByteBuffer)nativeCall("wrap",b.home,size);b.pooled=true;b.base=place();return b;
    }
    if(size>limit)return null;
    live++;peak=Math.max(peak,size);DeviceBuffer b=new DeviceBuffer();b.pooled=true;b.data=new byte[size];live--;b.base=place();return b;
 }
 private static int turn,piecesMade;
 private static int place(){live++;return 0x10000000+(turn++&3)*0x4000000;}
 static Object nativeCall(String name,Object... a){
    try{for(java.lang.reflect.Method m:Class.forName("cam.alder.intercept.PackedLut").getDeclaredMethods())if(m.getName().equals(name)&&m.getParameterTypes().length==a.length){m.setAccessible(true);return m.invoke(null,a);}}
    catch(Exception e){throw new IllegalStateException(e);}
    throw new IllegalStateException(name);
 }
 private static byte[] spare;
 /** Two arrays take turns, so a long run does not fill the small heap with new ones. */
 private static byte[] other(int n){byte[] s=spare!=null&&spare.length==n?spare:new byte[n];spare=strip;return s;}
 /** The same copy for a kept photo. */
 private boolean kept(DeviceBuffer k,boolean out){
    ByteBuffer p=k.big.duplicate();p.clear();p.order(ByteOrder.LITTLE_ENDIAN);
    int src=p.getInt()-args[2].base,dst=p.getInt()-args[3].base,w=p.getInt(),h=p.getInt();p.getInt();
    int a=p.getInt()*2,b=p.getInt()*2,status=p.getInt()-args[4].base;
    byte[] row=new byte[w*2],s=out?null:other(Math.min(h,500)*b);int skip=out?0:h-Math.min(h,500);
    for(int y=0;y<h;y++){
       if(out){
          int at=src+y*a,i=at-stripAt;
          if(strip!=null&&i>=0&&i+w*2<=strip.length&&i%(2*canvas)==0)System.arraycopy(strip,i,row,0,w*2);else System.arraycopy(tile,at&4095,row,0,w*2);
          p.position(dst+y*b);p.put(row);
       }else{p.position(src+y*a);p.get(row);if(y>=skip)System.arraycopy(row,0,s,(y-skip)*b,w*2);}
    }
    if(!out){
       if(dst==0)rowsWritten=0;
       if(b!=2*canvas||dst!=rowsWritten*2*canvas)throw new IllegalStateException("Rows out of order");
       strip=s;stripAt=dst+skip*b;rowsWritten+=h;
    }
    p.put(status,(byte)0);return true;
 }
 public void setArg(int i,DeviceMemory m){args[i]=m;}
 /** Real 48 MB frame on the desktop; null in the emulator, which keeps only the last written strip. */
 public static byte[] frame;
 static byte[] strip;static int stripAt;
 public static int rowsWritten;
 public static boolean failWrite;
 static byte get(int at){
    if(frame!=null)return frame[at];
    int i=at-stripAt;
    return strip!=null&&i>=0&&i<strip.length&&i%(2*canvas)<12000?strip[i]:pixel(at);
 }
 private static ByteBuffer raw(DeviceMemory m){
    ByteBuffer b=m instanceof CameraSequence.RawData?CameraSequence.place:((DeviceBuffer)m).big;
    if(m instanceof CameraSequence.RawData&&!m.isValid())throw new IllegalStateException("Copy with a photo that is gone");
    b=b.duplicate();b.clear();return b;
 }
 /** Whole rows of an undeveloped photo, checked against both ends of both memories. */
 private boolean undeveloped(){
    byte[] pool=((DeviceBuffer)args[1]).data;ByteBuffer from=raw(args[2]),to=raw(args[3]);
    ByteBuffer p=ByteBuffer.wrap(pool).order(ByteOrder.LITTLE_ENDIAN);
    int src=p.getInt()-args[2].base,dst=p.getInt()-args[3].base,w=p.getInt(),h=p.getInt(),n=w*h*2;
    if(((DeviceBuffer)args[0]).data[0]!=73||args[4]!=args[1]||p.getInt()!=0||p.getInt()!=w||p.getInt()!=w||w!=3024||h<1||src<0||dst<0||src+n>from.capacity()||dst+n>to.capacity())throw new IllegalStateException("Bad copy of an undeveloped photo");
    from.position(src);from.limit(src+n);to.position(dst);
    // Android 2.3 copies a whole put between two buffers through its small heap, so it goes in parts.
    if(!failWrite)for(int at=0;at<n;at+=262144){from.limit(Math.min(src+n,src+at+262144));from.position(src+at);to.position(dst+at);to.put(from);}
    pool[p.getInt()-args[4].base]=0;return true;
 }
 private static boolean kind(DeviceMemory m){return m instanceof CameraSequence.RawData||m instanceof Undeveloped;}
 static final java.util.List<DeviceBuffer> all=new java.util.concurrent.CopyOnWriteArrayList<DeviceBuffer>();
 /** On the desktop, a second photo with its own bytes. */
 public static DeviceMemory second;public static byte[] frame2;
 private static byte[] small(DeviceMemory m){return m instanceof com.sony.scalar.graphics.OptimizedImage?((com.sony.scalar.graphics.OptimizedImage)m).px:null;}
 private static int room(DeviceMemory m){return small(m)!=null?small(m).length:m instanceof com.sony.scalar.graphics.OptimizedImage?50331648:m instanceof CameraSequence.RawData?25165824:((DeviceBuffer)m).getSize();}
 /** In the emulator only the last 250 rows of the two photos written last are kept, the rest is computed. */
 private static final byte[][] tail=fast?new byte[2][250*12128]:null;private static final DeviceMemory[] tailOf=new DeviceMemory[2];private static int lastTail;
 private static int tail(DeviceMemory m){return tailOf[0]==m?0:tailOf[1]==m?1:-1;}
 private static final int TAIL=3750*12128;
 private static byte[] pixels(DeviceMemory m){return m==second?frame2:frame;}
 public static void forget(long p){nativeCall("drop",p);}
 /** Direct access: for a buffer its own memory, for a photo a real 48 MB in place of the computed one. */
 public static long pretend(DeviceMemory m){
    if(m instanceof DeviceBuffer)return ((DeviceBuffer)m).home;
    if(m.real==null&&frame(m)!=null){
       int n=frame(m)[5];m.realAt=(Long)nativeCall("reserve",n);if(m.realAt==0)throw new IllegalStateException("memory");ByteBuffer b=(ByteBuffer)nativeCall("wrap",m.realAt,n);
       for(int at=0;at<n;at+=4096)b.put(tile,0,Math.min(4096,n-at));m.real=b;
    }
    if(m.real==null){
       m.realAt=(Long)nativeCall("reserve",50331648);ByteBuffer b=(ByteBuffer)nativeCall("wrap",m.realAt,50331648);
       byte[] r=new byte[12000];for(int y=0;y<4000;y++){get(m,y*12128,r);b.clear();b.position(y*12128);b.put(r);}m.real=b;
    }
    return m.realAt;
 }
 private static void get(DeviceMemory m,int at,byte[] r){
    if(m.real!=null){ByteBuffer b=m.real.duplicate();b.clear();b.position(at);b.get(r);return;}
    if(small(m)!=null){System.arraycopy(small(m),at,r,0,r.length);return;}
    if(m instanceof com.sony.scalar.graphics.OptimizedImage){
       byte[] f=pixels(m);if(f!=null){System.arraycopy(f,at,r,0,r.length);return;}
       synchronized(tile){int t=tail(m);if(t>=0&&at>=TAIL){System.arraycopy(tail[t],at-TAIL,r,0,r.length);return;}}
       System.arraycopy(tile,at&4095,r,0,r.length);return;
    }
    ByteBuffer b=(m instanceof CameraSequence.RawData?CameraSequence.place:((DeviceBuffer)m).big!=null?((DeviceBuffer)m).big:ByteBuffer.wrap(((DeviceBuffer)m).data)).duplicate();b.clear();b.position(at);b.get(r);
 }
 private static void put(DeviceMemory m,int at,byte[] r){
    if(m.real!=null){ByteBuffer b=m.real.duplicate();b.clear();b.position(at);b.put(r);return;}
    if(small(m)!=null){System.arraycopy(r,0,small(m),at,r.length);return;}
    if(m instanceof com.sony.scalar.graphics.OptimizedImage){
       byte[] f=pixels(m);synchronized(tile){rowsWritten++;if(f!=null)System.arraycopy(r,0,f,at,r.length);else if(at>=TAIL){int t=tail(m);if(t<0){t=1-lastTail;tailOf[t]=m;}lastTail=t;System.arraycopy(r,0,tail[t],at-TAIL,r.length);}}return;
    }
    ByteBuffer b=(m instanceof CameraSequence.RawData?CameraSequence.place:((DeviceBuffer)m).big!=null?((DeviceBuffer)m).big:ByteBuffer.wrap(((DeviceBuffer)m).data)).duplicate();b.clear();b.position(at);b.put(r);
 }
 /** Copies with the settings in a 3 MB piece. On the a7, rows outside the named buffers land somewhere else. Here that stops the test. */
 private boolean named(){
    if(new java.io.File(android.os.Environment.getExternalStorageDirectory(),"A7PROBE/SLOWLOOK").exists())try{Thread.sleep(200);}catch(InterruptedException e){}
    if(new java.io.File(android.os.Environment.getExternalStorageDirectory(),"A7PROBE/BADPIECE").exists())return false;
    DeviceBuffer q=(DeviceBuffer)args[1];byte[] v=new byte[32];q.read(v,0,32,0);ByteBuffer p=ByteBuffer.wrap(v).order(ByteOrder.LITTLE_ENDIAN);
    DeviceMemory f=args[2],t=args[3];
    int src=p.getInt()-f.base,dst=p.getInt()-t.base,w=p.getInt()*2,h=p.getInt(),mode=p.getInt(),a=p.getInt()*2,b=p.getInt()*2,status=p.getInt();
    if(((DeviceBuffer)args[0]).data[0]!=73||args[4]!=args[1]||mode!=0||(src&7)!=0||(dst&7)!=0||status!=q.base+256)throw new IllegalStateException("Bad settings");
    if(!f.isValid()||!t.isValid())throw new IllegalStateException("Copy with a photo that is gone");
    if(src<0||dst<0||src+(h-1)*a+w>room(f)||dst+(h-1)*b+w>room(t)||f==q&&src<1024||t==q&&dst<1024){android.util.Log.e("MOCK","FATAL copy outside the named buffers");throw new IllegalStateException("Copy outside the named buffers");}
    if(failWrite&&t instanceof com.sony.scalar.graphics.OptimizedImage){q.write(ByteBuffer.wrap(new byte[]{3}),1,256);return true;}
    byte[] r=new byte[w];for(int y=0;y<h;y++){get(f,src+y*a,r);put(t,dst+y*b,r);}
    q.write(ByteBuffer.wrap(new byte[1]),1,256);return true;
 }
 public boolean execute(){
    if(args[1] instanceof Undeveloped&&((Undeveloped)args[1]).piece)return named();
    if(kind(args[2])||kind(args[3]))return undeveloped();
    boolean out=!(args[2] instanceof DeviceBuffer);
    if(((DeviceBuffer)args[1]).big!=null)return kept((DeviceBuffer)args[1],out);
    byte[] pool=((DeviceBuffer)args[1]).data;
    if(((DeviceBuffer)args[0]).data[0]!=73||args[4]!=args[1]||args[out?3:2]!=args[1]||args[3] instanceof DeviceBuffer!=out)throw new IllegalStateException("Bad arguments");
    ByteBuffer p=ByteBuffer.wrap(pool).order(ByteOrder.LITTLE_ENDIAN);
    int src=p.getInt()-args[2].base,dst=p.getInt()-args[3].base,w=p.getInt(),h=p.getInt();
    if(p.getInt()!=0||w!=6000)throw new IllegalStateException();
    int a=p.getInt()*2,b=p.getInt()*2,status=p.getInt()-args[4].base;
    if(corruptRows>0&&h>=corruptRows)h-=1;
    if(out&&fast&&frame==null)for(int y=0;y<h;y++){
       int at=src+y*a,i=at-stripAt;
       if(strip!=null&&i>=0&&i+w*2<=strip.length&&i%(2*canvas)==0)System.arraycopy(strip,i,pool,dst+y*b,w*2);
       else System.arraycopy(tile,at&4095,pool,dst+y*b,w*2);
    }
    else if(out)for(int y=0;y<h;y++)for(int x=0;x<w*2;x++)pool[dst+y*b+x]=second!=null&&args[2]==second?frame2[src+y*a+x]:get(src+y*a+x);
    else{
       if(failWrite){pool[status]=3;return true;}
       if(dst==0)rowsWritten=0; // a new photo, also after one that was given up
       if(b!=2*canvas||dst!=rowsWritten*2*canvas)throw new IllegalStateException("Rows out of order");
       byte[] f=second!=null&&args[3]==second?frame2:frame;
       if(f!=null)for(int y=0;y<h;y++)System.arraycopy(pool,src+y*a,f,dst+y*b,w*2);
       else{
          strip=null;byte[] s=new byte[h*b];
          for(int y=0;y<h;y++)System.arraycopy(pool,src+y*a,s,y*b,w*2);
          strip=s;stripAt=dst;
       }
       rowsWritten+=p.getInt(12);
    }
    pool[status]=0;return true;
 }
}
