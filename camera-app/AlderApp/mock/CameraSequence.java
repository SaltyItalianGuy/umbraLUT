// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package com.sony.scalar.hardware;
import com.sony.scalar.graphics.OptimizedImage;
public class CameraSequence {
 public void storeImage(OptimizedImage img,boolean own)throws Exception{
   if(img==null||!img.isValid())throw new IllegalArgumentException();
   if(DSP.fast&&DSP.areas.free()==0){android.util.Log.e("MOCK","FATAL no free area for the save, waiting for ever");for(;;)Thread.sleep(1000);}
   java.io.File base=android.os.Environment.getExternalStorageDirectory();
   if(DSP.fast)Thread.sleep(new java.io.File(base,"A7PROBE/LONGSAVE").exists()?2200:new java.io.File(base,"A7PROBE/SLOWSAVE").exists()?900:0);
   if(CameraEx.once("FAILSAVE")){android.util.Log.i("MOCK","save fails once");throw new IllegalStateException("save refused");}
   if(img.px!=null){if(img.w<17&&new java.io.File(base,"A7PROBE/SMALLSAVE").exists())throw new IllegalStateException("too small");android.util.Log.i("MOCK","small picture black="+(img.px[1]==-128||img.px[0]==-128));}
   stored++;owed--;if(img.from!=null&&((RawData)img.from).promise--<=0)android.util.Log.e("MOCK","FATAL save without a promise of its own shot");
   if(owed<0){android.util.Log.e("MOCK","FATAL more saves than promised");throw new IllegalStateException("too many saves");}
   if(new java.io.File(base,"A7PROBE/HANG").exists())for(;;)Thread.sleep(1000);
   if(stored>1&&new java.io.File(base,"A7PROBE/NOSECOND").exists())throw new IllegalStateException("second save refused");

   if(new java.io.File(base,"A7PROBE/NOSAVE").exists())return;
   if(CameraEx.media.equals("virtual")){android.util.Log.i("MOCK","temporary save");if(own)img.release();return;}
   java.io.File dir=new java.io.File(base,"DCIM/999TESTS");dir.mkdirs();
   java.io.File f=com.sony.scalar.graphics.JpegExporter.next(dir);
   if(img.keep&&!new java.io.File(base,"A7PROBE/NORAW").exists()){java.io.FileOutputStream r=new java.io.FileOutputStream(new java.io.File(dir,f.getName().replace(".JPG",".ARW")));r.write(new byte[]{73,73,42,0,8,0,0,0});byte[] full=new byte[100000];java.util.Arrays.fill(full,(byte)7);r.write(full);r.close();}
   com.sony.scalar.graphics.JpegExporter j=new com.sony.scalar.graphics.JpegExporter();
   java.io.InputStream in=j.encode(img,null);
   java.io.FileOutputStream out=new java.io.FileOutputStream(f);
   /* A comment of its own length, because two photos are never the same file. */ in.read();in.read();out.write(new byte[]{-1,-40,-1,-2,0,(byte)(2+stored)});out.write(new byte[stored]);
   if(new java.io.File(base,"A7PROBE/LATEJPEG").exists())late(in,out);
   else{byte[] b=new byte[4096];int n;while((n=in.read(b))>0)out.write(b,0,n);out.close();in.close();}
   if(own)img.release();
 }
 /** ASSUMED: saves the RAW file alone. Never tried on the a7. */
 public void storeImage(RawData raw,boolean own)throws Exception{
   java.io.File base=android.os.Environment.getExternalStorageDirectory();
   if(new java.io.File(base,"A7PROBE/NOALONE").exists())throw new IllegalStateException("RAW alone refused");
   if(DSP.fast&&DSP.areas.free()==0){android.util.Log.e("MOCK","FATAL no free area for the save, waiting for ever");for(;;)Thread.sleep(1000);}
   stored++;owed--;raw.used=true;
   if(owed<0)android.util.Log.e("MOCK","FATAL more saves than promised");
   java.io.File dir=new java.io.File(base,"DCIM/999TESTS");dir.mkdirs();
   arw(new java.io.File(dir,"_DSR"+(System.nanoTime()/1000000%10000+10000+"").substring(1)+".ARW"));
   if(own)raw.release();
 }
 /** Files still being written from the place for undeveloped photos. The shutter waits for them. */
 static volatile int busy;
 private static void arw(final java.io.File f)throws Exception{
   busy++;
   final java.io.FileOutputStream out=new java.io.FileOutputStream(f);
   final boolean slow=new java.io.File(android.os.Environment.getExternalStorageDirectory(),"A7PROBE/SLOWRAW").exists();
   new Thread(){public void run(){
     try{
       java.nio.ByteBuffer h=java.nio.ByteBuffer.allocate(4096).order(java.nio.ByteOrder.LITTLE_ENDIAN);
       h.putShort((short)0x4949).putShort((short)42).putInt(8).putShort((short)1);tag(h,0x14a,100);
       h.position(100);h.putShort((short)2);tag(h,0x111,4096);tag(h,0x117,6048*4024);out.write(h.array());
       if(slow)Thread.sleep(6000);
       for(int at=0;at<6048*4024;){int n=Math.min(1<<20,6048*4024-at);java.nio.ByteBuffer p;synchronized(place){p=place.duplicate();}p.position(at);p.limit(at+n);while(p.hasRemaining())out.getChannel().write(p);at+=n;}
       out.write(new byte[8192]);out.close();
     }catch(Exception e){android.util.Log.e("MOCK","FATAL ARW "+e);}
     synchronized(CameraSequence.class){busy--;}
     android.util.Log.i("MOCK","RAW file written "+f.getName());
   }}.start();
 }
 private static void tag(java.nio.ByteBuffer h,int t,int v){h.putShort((short)t).putShort((short)4).putInt(1).putInt(v);}
 /** The JPEG is finished 6 s after the RAW file. */
 private static void late(final java.io.InputStream in,final java.io.FileOutputStream out)throws Exception{
   java.io.ByteArrayOutputStream all=new java.io.ByteArrayOutputStream();byte[] b=new byte[4096];int n;while((n=in.read(b))>0)all.write(b,0,n);in.close();
   final byte[] j=all.toByteArray();out.write(j,0,1000);out.flush();
   new Thread(){public void run(){try{Thread.sleep(6000);out.write(j,1000,j.length-1000);out.close();}catch(Exception e){android.util.Log.e("MOCK","FATAL late JPEG "+e);}}}.start();
 }
 /** Developed photos not saved yet. */
 public static int held;
 int stored,promised,owed;
 boolean locked=true;
 public void setReleaseLock(boolean x){locked=x;}
 public static class Options {
    boolean map;
    public void setOption(String k,String x){map=k.equals("MEMORY_MAP_FILE")&&(x.equals("/android/system/etc/memmap/libILDCSC_MUSASHI8Gb24m_PictureEffectPlus_00_02.so")||x.endsWith("/libumbramap.so")&&new java.io.File(x.substring(8)).length()==5160);}
    int exposure,record;boolean auto;
    public void setOption(String k,int x){if(k.equals("EXPOSURE_COUNT"))exposure=x;if(k.equals("RECORD_COUNT"))record=x;}
    public void setOption(String k,boolean x){if(k.equals("AUTO_RELEASE_LOCK_ENABLED"))auto=x;}
 }
 public void setShutterSequenceCallback(ShutterSequenceCallback cb,Options o){
    if(MemoryMapConfig.policy==1&&MemoryMapConfig.flag("BLOCKED").exists()||owner.several()||!o.map||o.exposure>1||o.record<0||o.record>5||!o.auto)throw new RuntimeException("setShutterSequenceCallbackMode failed");
    listener=cb;promised=o.record;
    // ASSUMED, not known for the a7: a promise made after the shot counts for the photo still held.
    if(open!=null&&o.record>open.promise&&!new java.io.File(android.os.Environment.getExternalStorageDirectory(),"A7PROBE/NOLATE").exists()){owed+=o.record-open.promise;open.promise=o.record;}
 }
 ShutterSequenceCallback listener;
 public interface ShutterSequenceCallback {void onShutterSequence(RawData r,CameraSequence seq);}
 public static CameraSequence open(CameraEx ex){ex.s=last=new CameraSequence();last.owner=ex;if(open!=null)android.util.Log.e("MOCK","FATAL photo left from the last run");open=null;held=0;if(DSP.fast&&DSP.areas.free()<3)android.util.Log.e("MOCK","FATAL memory left from the last run");DSP.areas=new Areas();return ex.s;}
 static CameraSequence last;private CameraEx owner;
 public void setShutterSequenceCallback(ShutterSequenceCallback c){listener=c;}
 public void release(){android.util.Log.i("MOCK","saves "+stored+" still owed "+owed);}
 public static class Info{public int validSizeX=640,validSizeY=480,canvasSizeX=6048,canvasSizeY=4024;public long unitDataOffset=0;}
 /** One place for undeveloped photos, as on the a7. */
 static final int ROOM=25165824;static java.nio.ByteBuffer place=DSP.memory(ROOM);static volatile RawData open;static int count;
 /** Made once: byte by byte this took over a minute on a slow PC, and the photo came too late. */
 private static final byte[] PATTERN=new byte[1<<20];static{for(int i=0;i<4096;i++)PATTERN[i]=(byte)(i*31+(i>>9));for(int n=4096;n<PATTERN.length;n*=2)System.arraycopy(PATTERN,0,PATTERN,n,n);}
 public static class RawData extends DeviceMemory{
   final int id=++count;boolean gone,used;int promise=last==null?0:last.promised;
   {base=0x8000000;if(busy>0)android.util.Log.e("MOCK","FATAL photo arrives while a RAW file is written");open=this;
    byte[] b=PATTERN;
    java.nio.ByteBuffer p=place.duplicate();for(int k=0;k<24;k++){b[0]=(byte)k;b[1]=(byte)id;p.put(b);}}
   public boolean isValid(){return !gone;}
   public void release(){if(gone)throw new IllegalStateException("raw released twice");if(!used&&promise>0)android.util.Log.e("MOCK","FATAL promised save lost with photo "+id);gone=true;open=null;}
   public Info getRawDataInfo(){return new Info();}
 }
 public static class DefaultDevelopFilter {
   RawData input;boolean keep;
   public boolean isRawFileStoreEnabled(){return keep;}
   public void setRawFileStoreEnabled(boolean x){keep=x;}
   public boolean isSupported(){return true;}
   boolean own;public void setSource(RawData raw,boolean own){input=raw;this.own=own;}
   private int area=-1;public boolean execute(){if(DSP.fast&&(area=DSP.areas.take(50331648))<0)return false;return input!=null&&!(held>0&&new java.io.File(android.os.Environment.getExternalStorageDirectory(),"A7PROBE/ONEIMAGE").exists());}
   private static void content(){byte[] b=new byte[2];int id=0;boolean ok=true;for(int k=0;k<24;k++){java.nio.ByteBuffer p=place.duplicate();p.clear();p.position(k<<20);p.get(b);if(k==0)id=b[1];ok&=b[0]==k&&b[1]==id;}android.util.Log.i("MOCK","content of photo "+id+" complete="+ok);if(!ok)android.util.Log.e("MOCK","FATAL mixed undeveloped photo");}
   public OptimizedImage getOutput(){content();android.util.Log.i("MOCK","developed undeveloped photo "+input.id);input.used=true;if(own)input.release();synchronized(CameraSequence.class){held++;System.out.println("MOCK images held="+held);}OptimizedImage i=new OptimizedImage();i.shape();if(area>=0)i.base=0x10000000+area/16*0x3000000;i.counted=true;i.keep=keep;i.from=input;final int a=area;i.give=new Runnable(){public void run(){DSP.areas.give(a);}};return i;}
   public void release(){}
 }
}
