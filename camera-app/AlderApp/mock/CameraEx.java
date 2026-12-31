// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package com.sony.scalar.hardware;
import android.hardware.Camera;
import android.util.Pair;
import java.util.*;
import com.sony.scalar.meta.Histogram;
public class CameraEx {
 static boolean disabled(){
   return new java.io.File(android.os.Environment.getExternalStorageDirectory(),"A7PROBE/NOLOOK").exists();
 }
 public class ParametersModifier {
  public boolean getOVFPreviewMode(){return new java.io.File(android.os.Environment.getExternalStorageDirectory(),"A7PROBE/PLAINVIEW").exists();}
  private final Camera.Parameters p;ParametersModifier(Camera.Parameters p){this.p=p;}
  public Pair<Integer,Integer> getShutterSpeed(){return new Pair<Integer,Integer>(1,SPEEDS[speed]);}
  public int getAperture(){return STOPS[stop];}
  public int getISOSensitivity(){return Integer.parseInt(p.get("iso-sensitivity"));}
  public void setISOSensitivity(int v){p.set("iso-sensitivity",v);}
  public List<Integer> getSupportedISOSensitivities(){return Arrays.asList(0,100,125,160,200,250,320,400,500,640,800,1000,1250,1600,3200,6400,12800,25600);}
  public List<String> getSupportedAutoFocusModes(){return Arrays.asList("af-s","af-c");}
  public List<String> getSupportedFocusAreaModes(){return Arrays.asList("wide","local","center","flex-spot");}
  public Pair<Integer,Integer> getFocusPoint(){return new Pair<Integer,Integer>(p.getInt("fx"),p.getInt("fy"));}
  public void setFocusPoint(int x,int y){p.set("fx",x);p.set("fy",y);}
  public List<String> getSupportedMeteringModes(){return Arrays.asList("multi","center-weighted","center-spot");}
 public int getColorTemperatureForWhiteBalance(){return n("wt",6000);}
  public int getLightBalanceForWhiteBalance(){return n("wl",0);}
  public int getColorCompensationForWhiteBalance(){return n("wc",0);}
  private int n(String k,int d){return p.get(k)==null?d:p.getInt(k);}
  public void setColorTemperatureForWhiteBalance(int v){if(v<2500||v>9900)throw new IllegalArgumentException();p.set("wt",v);}
  public void setLightBalanceForWhiteBalance(int v){p.set("wl",v);}
  public void setColorCompensationForWhiteBalance(int v){p.set("wc",v);}
  public String getDriveMode(){return p.get("drive-mode");}
  public void setDriveMode(String v){p.set("drive-mode",v);}
  public int getSelfTimer(){return p.getInt("self-timer");}
  public void setSelfTimer(int v){p.set("self-timer",v);}
  public String getHDRMode(){return p.get("hdr-mode");}
  public void setHDRMode(String v){p.set("hdr-mode",v);}
  public boolean getMultiShootNRMode(){return "true".equals(p.get("multi-nr"));}
  public void setMultiShootNRMode(boolean v){p.set("multi-nr",""+v);}
  public String getAutoFocusMode(){return p.get("auto-focus-mode");}
  public String getFocusAreaMode(){return p.get("focus-area-mode");}
  public String getMeteringMode(){return p.get("metering-mode");}
  public void setAutoFocusMode(String v){p.set("auto-focus-mode",v);}
  public void setFocusAreaMode(String v){p.set("focus-area-mode",v);}
  public void setMeteringMode(String v){p.set("metering-mode",v);}
   public boolean isRGBMatrixSupported(){return !disabled();}
   public boolean isExtendedGammaTableSupported(){return !disabled();}
   public int[] getRGBMatrix(){if(once("LOSEMATRIX"))basis=new int[]{1024,0,0,0,1024,0,0,0,1024};return basis;}
   public void setRGBMatrix(int[] x){if(x[0]==0&&new java.io.File(android.os.Environment.getExternalStorageDirectory(),"A7PROBE/NOSWAP").exists())throw new IllegalArgumentException("matrix refused");basis=x.clone();}
   public java.util.List<String> getSupportedColorDepthTypes(){return java.util.Arrays.asList("red","green","blue","cyan","magenta","yellow");}
   int get(String n){Integer v=depth.get(n);return v==null?0:v;}
   void put(String n,int v){if(Math.abs(v)>7)throw new IllegalArgumentException();depth.put(n,v);}
   public int getColorDepth(String n){return get(n);}
   public int getMinColorDepth(String n){return -7;}
   public int getMaxColorDepth(String n){return n.equals("magenta")?-7:7;}
   public void setColorDepth(String n,int v){put(n,v);}
   public int getSaturation(){return get("saturation");}
   public int getMinSaturation(){return -3;}
   public int getMaxSaturation(){return 3;}
   public void setSaturation(int v){put("saturation",v);}
 }
 public static class GammaTable extends DeviceBuffer{
   {data=new byte[2048];base=0x20000000;}
   public int getSize(){return data.length;}
   public void setPictureEffectGammaForceOff(boolean b){}
   public void release(){if(shown==this)System.out.println("MOCK look memory given back while in use");super.release();}
   public int write(java.io.InputStream in)throws Exception{return in.read(data);}
   public int read(byte[] b){if(shown==this&&once("WILD"))java.util.Arrays.fill(data,100,900,(byte)7);System.arraycopy(data,0,b,0,data.length);return data.length;}
 }
 /** A flag file that works one time. */
 static boolean once(String flag){return new java.io.File(android.os.Environment.getExternalStorageDirectory(),"A7PROBE/"+flag).delete();}
 static boolean flag(String n){return new java.io.File(android.os.Environment.getExternalStorageDirectory(),"A7PROBE/"+n).exists();}
 static boolean lookOn(){return shown!=null;}
 final java.util.HashMap<String,Integer> depth=new java.util.HashMap<String,Integer>();
 int[] basis={1024,0,0,0,1024,0,0,0,1024};
 public GammaTable createGammaTable(){return new GammaTable();}
 public GammaTable getExtendedGammaTable(){if(once("LOSECURVE"))shown=null;return shown;}
 /** The live view goes on reading the table, so it may only be given back once another one is set. */
 private static GammaTable shown;
 public void setExtendedGammaTable(GammaTable t){shown=t;System.out.println("MOCK gamma "+(t==null?"off":"on first="+(t.data[0]&255)));}
 
 public ParametersModifier createParametersModifier(Camera.Parameters p){return new ParametersModifier(p);}
 public interface RecordingMediaChangeCallback {void onRecordingMediaChange(CameraEx x);}
 static String media="external";
 public void setRecordingMedia(final String m,final RecordingMediaChangeCallback cb){
    android.util.Log.i("MOCK","media "+m);media=m;
    if(!new java.io.File(android.os.Environment.getExternalStorageDirectory(),"A7PROBE/NOANSWER").exists())new android.os.Handler(looper).postDelayed(new Runnable(){public void run(){cb.onRecordingMediaChange(CameraEx.this);}},60);
 }
 android.os.Looper looper=android.os.Looper.myLooper();
 int taken;Camera c=Camera.open(0);CameraSequence s;
 // Few pictures a second in the live view, so the simulated processor has time for the photos.
 {Camera.Parameters p=c.getParameters();p.setPreviewFrameRate(3);c.setParameters(p);}
 public static class OpenOptions {
   public void setInheritSetting(boolean x){}
   public void setRecordingMode(int x){}
   public void setTargetMedia(String m){}
 }
 public static CameraEx open(int i,OpenOptions opt){
    if(new java.io.File(android.os.Environment.getExternalStorageDirectory(),"A7PROBE/SLOWCAM").exists())android.os.SystemClock.sleep(3000);
    Hooks.pause("open");
    android.util.Log.i("MOCK","camera opened");return live=new CameraEx();
 }
 public Camera getNormalCamera(){return c;}
 public interface ShutterListener {void onShutter(int code, CameraEx camera);}
 ShutterListener listener;
 public void setShutterListener(ShutterListener l){listener=l;}
 public void burstableTakePicture(){
   if(s==null||s.locked||s.listener==null)throw new IllegalStateException("Sequence not armed");
   final java.io.File base=android.os.Environment.getExternalStorageDirectory();
   if(new java.io.File(base,"A7PROBE/TIMEOUT").exists())return;
   final boolean cancelled=new java.io.File(base,"A7PROBE/CANCEL").exists()||Hooks.bad("shot refused"),none=!cancelled&&Hooks.bad("photo missing");
   s.locked=true;synchronized(CameraSequence.class){s.owed+=s.promised;if(cancelled||none)s.excused+=s.promised;}
   final int code=cancelled?1:0,n=++taken;final CameraSequence q=s;final CameraSequence.ShutterSequenceCallback cb=s.listener;
   final android.os.Handler h=new android.os.Handler(looper);
   // As on the a7 (0.50): the shutter waits while the place for undeveloped photos is taken.
   h.post(new Runnable(){public void run(){if(CameraSequence.open!=null){if(!waits)android.util.Log.i("MOCK","shutter waits");waits=true;h.postDelayed(this,2);return;}waits=false;fire(h,code,cancelled||none,n,base,q,cb);}});
 }
 private boolean waits;
 private void fire(android.os.Handler h,final int code,boolean none,int n,java.io.File base,final CameraSequence q,final CameraSequence.ShutterSequenceCallback cb){
   h.postDelayed(new Runnable(){public void run(){android.util.Log.i("MOCK","shutter "+(lookOn()?"WITH the look in the live view":"plain")+" wb="+c.getParameters().getWhiteBalance()+" "+c.getParameters().get("wt"));if(listener!=null)listener.onShutter(code,CameraEx.this);}},Hooks.time("shutter",30));
   if(n>1&&new java.io.File(base,"A7PROBE/ONERAW").exists()){q.excuse();none=true;}
   if(!none)h.postDelayed(new Runnable(){public void run(){if(CameraSequence.open!=null)android.util.Log.e("MOCK","FATAL place for undeveloped photos still taken");cb.onShutterSequence(new CameraSequence.RawData(),q);}},Hooks.time("arrive",300));
 }
 public void cancelTakePicture(){}
 /** What makes the a7 refuse: several photos for one press. Known for continuous shooting, assumed for the rest. */
 boolean several(){Camera.Parameters p=c.getParameters();return !"single".equals(p.get("drive-mode"))||p.getInt("self-timer")!=0||!"off".equals(p.get("hdr-mode"))||"true".equals(p.get("multi-nr"));}
 public void release(){Camera.Parameters p=c.getParameters();android.util.Log.i("MOCK","own settings left drive="+p.get("drive-mode")+" timer="+p.get("self-timer")+" hdr="+p.get("hdr-mode")+" nr="+p.get("multi-nr")+" wb="+p.getWhiteBalance());c.release();live=null;}
 public interface ShutterSpeedChangeListener {void onShutterSpeedChange(ShutterSpeedInfo i,CameraEx c);}
 public interface ApertureChangeListener {void onApertureChange(ApertureInfo i,CameraEx c);}
 public interface AutoISOSensitivityListener {void onChanged(int v,CameraEx c);}
 public interface SettingChangedListener {void onChanged(int[] types,Camera.Parameters p,CameraEx c);}
 public interface ProgramLineRangeOverListener {void onAERange(boolean a,boolean b,boolean d,CameraEx c);void onEVRange(int ev,CameraEx c);void onMeteringRange(boolean b,CameraEx c);}
 public interface PreviewAnalizeListener {void onAnalizedData(AnalizedData d,CameraEx c);}
 public static class ShutterSpeedInfo {public int currentShutterSpeed_n,currentShutterSpeed_d;}
 public static class ApertureInfo {public int currentAperture;}
 public static class AnalizedData {public Histogram hist;}
 static final int[] SPEEDS={30,60,80,100,125,160,200,250,320,400,500,640,800,1000,2000,4000,8000},STOPS={180,200,220,250,280,320,350,400,450,500,560,800,1100,1600,2200};
 static int speed=7,stop=4;
 public static int calls;
 private static int limit(int v,int[] in){return Math.max(0,Math.min(in.length-1,v));}
 public void adjustShutterSpeed(int by){calls++;speed=limit(speed+by,SPEEDS);ShutterSpeedInfo i=new ShutterSpeedInfo();i.currentShutterSpeed_n=1;i.currentShutterSpeed_d=SPEEDS[speed];shutter.onShutterSpeedChange(i,this);}
 public void adjustAperture(int by){calls++;stop=limit(stop+by,STOPS);ApertureInfo i=new ApertureInfo();i.currentAperture=STOPS[stop];aperture.onApertureChange(i,this);}
 public void adjustProgramLine(int by){adjustShutterSpeed(by);adjustAperture(-by);}
 public Camera.Parameters createEmptyParameters(){Camera.Parameters p=c.getParameters();for(String k:new String[]{"dummy"})p.remove(k);return p;}
 public void scene(String mode){Camera.Parameters p=c.getParameters();p.set("scene-mode",mode);c.setParameters(p);}
 {
  Camera.Parameters p=c.getParameters();
  String[] set={"drive-mode",flag("DRIVE")?"burst":"single","self-timer",flag("TIMER")?"10":"0","hdr-mode",flag("HDR")?"auto":"off","multi-nr",flag("NR")?"true":"false","fx","0","fy","0","scene-mode","manual-exposure","iso-sensitivity","640","auto-focus-mode","af-s","focus-area-mode","wide","metering-mode","multi",
   "whitebalance","auto","whitebalance-values","auto,daylight,shade,cloudy-daylight,incandescent,warm-fluorescent,fluorescent-coolwhite,fluorescent-daywhite,fluorescent-daylight,flash,color-temp","focus-mode",flag("AUTOFOCUS")?"auto":"manual","focus-mode-values","auto,dmf,manual",
   "exposure-compensation","0","min-exposure-compensation","-15","max-exposure-compensation","15","exposure-compensation-step","0.3333333"};
  for(int i=0;i<set.length;i+=2)p.set(set[i],set[i+1]);
  c.setParameters(p);
 }
 public static CameraEx live;
 public ShutterSpeedChangeListener shutter;public ApertureChangeListener aperture;public AutoISOSensitivityListener iso;
 public SettingChangedListener setting;public ProgramLineRangeOverListener ev;public PreviewAnalizeListener graph;
 public void setShutterSpeedChangeListener(ShutterSpeedChangeListener l){shutter=l;}
 public void setApertureChangeListener(ApertureChangeListener l){aperture=l;}
 public void setAutoISOSensitivityListener(AutoISOSensitivityListener l){iso=l;}
 public void setSettingChangedListener(SettingChangedListener l){setting=l;}
 public void setProgramLineRangeOverListener(ProgramLineRangeOverListener l){ev=l;}
 public void setPreviewAnalizeListener(PreviewAnalizeListener l){graph=l;}
}
