// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package com.sony.scalar.hardware;
import com.sony.scalar.graphics.OptimizedImage;
public class CameraSequence {
 public void storeImage(OptimizedImage img,boolean own)throws Exception{
   if(img==null||!img.isValid())throw new IllegalArgumentException();
   area();DSP.areas.saving(true);
   try{store(img,own);}finally{DSP.areas.saving(false);}
 }
 private static java.io.File flag(String n){return new java.io.File(android.os.Environment.getExternalStorageDirectory(),"A7PROBE/"+n);}
 private static void hang()throws InterruptedException{for(;;)Thread.sleep(1000);}
 private static void area()throws InterruptedException{if(DSP.areas.free()==0){android.util.Log.e("MOCK","FATAL no free area for the save, waiting for ever");hang();}}
 private void store(OptimizedImage img,boolean own)throws Exception{
   RawData r=(RawData)img.from;turn(r);
   Thread.sleep(flag("LONGSAVE").exists()?2200:flag("SLOWSAVE").exists()?900:Hooks.time("save",0));
   if(flag("HANG").exists()||Hooks.bad("save hangs"))hang();
   if(CameraEx.once("FAILSAVE")||Hooks.bad("save fails")){excuse();android.util.Log.i("MOCK","save fails once");throw new IllegalStateException("save refused");}
   if(img.px!=null){if(img.w<17&&flag("SMALLSAVE").exists()){excuse();throw new IllegalStateException("too small");}android.util.Log.i("MOCK","small picture black="+(img.px[1]==-128||img.px[0]==-128));}
   if(calls>1&&flag("NOSECOND").exists()){excuse();throw new IllegalStateException("second save refused");}
   if(flag("NOSAVE").exists()){excuse();return;}
   if(CameraEx.media.equals("virtual")){saved();android.util.Log.i("MOCK","temporary save");if(own)img.release();return;}
   java.io.File dir=new java.io.File(android.os.Environment.getExternalStorageDirectory(),"DCIM/999TESTS");dir.mkdirs();
   java.io.File f=com.sony.scalar.graphics.JpegExporter.next(dir);
   if(img.keep&&!flag("NORAW").exists()&&!Hooks.bad("ARW missing")){java.io.FileOutputStream w=new java.io.FileOutputStream(new java.io.File(dir,f.getName().replace(".JPG",".ARW")));w.write(new byte[]{73,73,42,0,8,0,0,0});byte[] full=new byte[100000];java.util.Arrays.fill(full,(byte)7);w.write(full);w.close();}
   com.sony.scalar.graphics.JpegExporter j=new com.sony.scalar.graphics.JpegExporter();
   java.io.InputStream in=j.encode(img,null);
   java.io.FileOutputStream out=new java.io.FileOutputStream(f);
   // A comment says which photo this is, so two photos are never the same file.
   int n=saved();String say=Hooks.now==null?"":Hooks.now.saved(img,r.id);byte[] note=new byte[64];byte[] t=("save="+n+" raw="+r.id+" "+say).getBytes("US-ASCII");System.arraycopy(t,0,note,0,Math.min(t.length,note.length));
   in.read();in.read();out.write(new byte[]{-1,-40,-1,-2,0,(byte)(2+note.length)});out.write(note);if(Hooks.now!=null)out.write(Hooks.now.notes(n));
   int late=flag("LATEJPEG").exists()?6000:Hooks.time("JPEG",0);
   if(late>0)late(in,out,late,Hooks.bad("JPEG cut off"));
   else{byte[] b=new byte[4096];int k;while((k=in.read(b))>0)out.write(b,0,k);out.close();in.close();}
   if(own)img.release();
 }
 /** Photos that still have a promised save, by their number. The a7 froze 2 of 2 times when a later one was saved before them. */
 private static final java.util.TreeMap<Integer,RawData> waiting=new java.util.TreeMap<Integer,RawData>();
 private void turn(RawData r){
   synchronized(CameraSequence.class){
     calls++;
     if(!waiting.isEmpty()&&waiting.firstKey()<r.id)android.util.Log.e("MOCK","FATAL save of photo "+r.id+" while photo "+waiting.firstKey()+" still has one to come");
     if(r.promise--<=0)android.util.Log.e("MOCK","FATAL save without a promise of its own shot");
     if(r.promise<=0)waiting.remove(r.id);
     if(owed<=0){android.util.Log.e("MOCK","FATAL more saves than promised");throw new IllegalStateException("too many saves");}
   }
 }
 /** Counted when it is certain that there will be a file. */
 private int saved(){synchronized(CameraSequence.class){owed--;return ++stored;}}
 /** A promise that the simulated camera itself made impossible to keep. */
 void excuse(){synchronized(CameraSequence.class){excused++;}}
 /** ASSUMED: saves the RAW file alone. Never tried on the a7. */
 public void storeImage(RawData raw,boolean own)throws Exception{
   if(flag("NOALONE").exists())throw new IllegalStateException("RAW alone refused");
   area();turn(raw);raw.used=true;
   java.io.File dir=new java.io.File(android.os.Environment.getExternalStorageDirectory(),"DCIM/999TESTS");dir.mkdirs();
   arw(new java.io.File(dir,String.format("_DSR%04d.ARW",saved())));
   if(own)raw.release();
 }
 /** Files still being written from the place for undeveloped photos. The shutter waits for them. */
 static volatile int busy;
 private static void arw(final java.io.File f)throws Exception{
   synchronized(CameraSequence.class){busy++;}
   final java.io.FileOutputStream out=new java.io.FileOutputStream(f);
   final boolean slow=flag("SLOWRAW").exists();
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
 /** The JPEG is finished some time after the save came back, or never. */
 private static void late(final java.io.InputStream in,final java.io.FileOutputStream out,final int ms,final boolean never)throws Exception{
   java.io.ByteArrayOutputStream all=new java.io.ByteArrayOutputStream();byte[] b=new byte[4096];int n;while((n=in.read(b))>0)all.write(b,0,n);in.close();
   final byte[] j=all.toByteArray();final int part=Math.min(1000,j.length/2);out.write(j,0,part);out.flush();
   Thread t=new Thread(){public void run(){try{Thread.sleep(ms);if(!never)out.write(j,part,j.length-part);out.close();}catch(Exception e){android.util.Log.e("MOCK","late JPEG "+e);}}};
   t.setDaemon(true);t.start();
 }
 /** Developed photos not saved yet. */
 public static int held;
 int calls,stored,promised,owed,excused;
 boolean locked=true;
 public void setReleaseLock(boolean x){locked=x;}
 public static class Options {
    boolean map;
    public void setOption(String k,String x){map=k.equals("MEMORY_MAP_FILE")&&(x.equals("/android/system/etc/memmap/libILDCSC_MUSASHI8Gb24m_PictureEffectPlus_00_02.so")||x.replace('\\','/').endsWith("/libumbramap.so")&&new java.io.File(x.substring(8)).length()==5160);}
    int exposure,record;boolean auto;
    public void setOption(String k,int x){if(k.equals("EXPOSURE_COUNT"))exposure=x;if(k.equals("RECORD_COUNT"))record=x;}
    public void setOption(String k,boolean x){if(k.equals("AUTO_RELEASE_LOCK_ENABLED"))auto=x;}
 }
 public void setShutterSequenceCallback(ShutterSequenceCallback cb,Options o){
    if(MemoryMapConfig.policy==1&&MemoryMapConfig.flag("BLOCKED").exists()||owner.several()||!o.map||o.exposure>1||o.record<0||o.record>5||!o.auto)throw new RuntimeException("setShutterSequenceCallbackMode failed");
    listener=cb;promised=o.record;
    // ASSUMED, not known for the a7: a promise made after the shot counts for the photo still held.
    synchronized(CameraSequence.class){if(open!=null&&o.record>open.promise&&!flag("NOLATE").exists()){owed+=o.record-open.promise;open.promise=o.record;waiting.put(open.id,open);}}
 }
 ShutterSequenceCallback listener;
 public interface ShutterSequenceCallback {void onShutterSequence(RawData r,CameraSequence seq);}
 public static CameraSequence open(CameraEx ex){ex.s=last=new CameraSequence();last.owner=ex;if(open!=null)android.util.Log.e("MOCK","FATAL photo left from the last run");open=null;held=0;synchronized(CameraSequence.class){waiting.clear();}if(DSP.areas.free()<3)android.util.Log.e("MOCK","FATAL memory left from the last run");DSP.areas=new Areas();return ex.s;}
 static CameraSequence last;private CameraEx owner;
 public void setShutterSequenceCallback(ShutterSequenceCallback c){listener=c;}
 public void release(){synchronized(CameraSequence.class){android.util.Log.i("MOCK","saves "+stored+" still owed "+owed+" of which impossible "+excused);if(owed!=excused)android.util.Log.e("MOCK","FATAL promised saves left out: "+(owed-excused));}}
 public static class Info{public int validSizeX=640,validSizeY=480,canvasSizeX=6048,canvasSizeY=4024;public long unitDataOffset=0;}
 /** One place for undeveloped photos, as on the a7. */
 static final int ROOM=25165824;static java.nio.ByteBuffer place=DSP.memory(ROOM);static volatile RawData open;static int count;
 /** Made once: byte by byte this took over a minute on a slow PC, and the photo came too late. */
 private static final byte[] PATTERN=new byte[1<<20];static{for(int i=0;i<4096;i++)PATTERN[i]=(byte)(i*31+(i>>9));for(int n=4096;n<PATTERN.length;n*=2)System.arraycopy(PATTERN,0,PATTERN,n,n);}
 public static class RawData extends DeviceMemory{
   final int id=++count;boolean gone,used;int promise=last==null?0:last.promised;
   {base=0x8000000;if(busy>0)android.util.Log.e("MOCK","FATAL photo arrives while a RAW file is written");open=this;
    synchronized(CameraSequence.class){if(promise>0)waiting.put(id,this);}
    if(Hooks.now!=null)Hooks.now.fill(place.duplicate(),id);
    else{byte[] b=PATTERN;java.nio.ByteBuffer p=place.duplicate();for(int k=0;k<24;k++){b[0]=(byte)k;b[1]=(byte)id;p.put(b);}}}
   public boolean isValid(){return !gone;}
   public void release(){if(gone)throw new IllegalStateException("raw released twice");if(!used&&promise>0)android.util.Log.e("MOCK","FATAL promised save lost with photo "+id);if(!used)synchronized(CameraSequence.class){waiting.remove(id);}gone=true;open=null;}
   public Info getRawDataInfo(){return new Info();}
 }
 public static class DefaultDevelopFilter {
   RawData input;boolean keep;
   public boolean isRawFileStoreEnabled(){return keep;}
   public void setRawFileStoreEnabled(boolean x){keep=x;}
   public boolean isSupported(){return true;}
   boolean own;public void setSource(RawData raw,boolean own){input=raw;this.own=own;}
   private int area=-1;
   public boolean execute(){
      Hooks.pause("develop");
      if(input==null||held>0&&flag("ONEIMAGE").exists()||Hooks.bad("develop fails"))return false;
      return (area=DSP.areas.take(50331648))>=0;
   }
   /** The number of the photo whose data lies in Sony's place. */
   private static int content(){byte[] b=new byte[2];int id=0;boolean ok=true;for(int k=0;k<24;k++){java.nio.ByteBuffer p=place.duplicate();p.clear();p.position(k<<20);p.get(b);if(k==0)id=b[1]&255;ok&=b[0]==k&&(b[1]&255)==id;}if(Hooks.now!=null)ok&=Hooks.now.whole(place.duplicate(),id);android.util.Log.i("MOCK","content of photo "+id+" complete="+ok);if(!ok)android.util.Log.e("MOCK","FATAL mixed undeveloped photo");return id;}
   public OptimizedImage getOutput(){
      int id=content();android.util.Log.i("MOCK","developed undeveloped photo "+input.id);input.used=true;if(own)input.release();
      synchronized(CameraSequence.class){held++;System.out.println("MOCK images held="+held);}
      OptimizedImage i=new OptimizedImage();i.shape();i.base=0x10000000+area/16*0x3000000;i.counted=true;i.keep=keep;i.from=input;
      final int a=area;area=-1;i.give=new Runnable(){public void run(){DSP.areas.give(a);}};if(Hooks.now!=null)Hooks.now.paint(i,id);return i;
   }
   /** Without an output the memory goes back here. */
   public void release(){DSP.areas.give(area);area=-1;}
 }
}
