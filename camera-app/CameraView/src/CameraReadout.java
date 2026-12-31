// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.alder.view;

import android.content.*;
import android.graphics.Rect;
import android.hardware.Camera;
import android.os.*;
import android.util.Pair;
import java.lang.reflect.*;

/**
 * Passes the camera's own readings to the view. It only listens and reads, it changes no setting.
 * Each reading is optional: one the camera lacks is logged and left out. Sony may call back on any thread.
 */
public final class CameraReadout {
 public interface Log {void line(String s);}
 static final String EX="com.sony.scalar.hardware.CameraEx",DM="com.sony.scalar.hardware.avio.DisplayManager";
 static final long GRAPH_MS=250,SCREEN_MS=2000;
 private static final int ISO_CHANGED=6;
 private final Context context;
 private final HudView hud;
 private final Log log;
 /** The thread that draws the readings, which is not the one that hears the buttons. */
 private final Handler ui;
 private final String[] wired=new String[6];
 private int wires;
 private Object ex,display;
 private Camera camera;
 private volatile boolean closed,held,autoIso;
 private volatile long graphAt;
 private boolean powered,graphSeen;
 private int logged;
 private final BroadcastReceiver power=new BroadcastReceiver(){public void onReceive(Context c,Intent i){
   int level=i.getIntExtra("level",-1),scale=i.getIntExtra("scale",100);
   note("Battery level="+level+" scale="+scale);
   hud.setBattery(level<0||scale<=0?-1:Math.min(100,level*100/scale));
 }};
 public CameraReadout(Context c,HudView hud,Log log){context=c;this.hud=hud;this.log=log;ui=hud.home();}

 /** Call after the camera opened, on the thread that opened it. */
 public void start(Object cameraEx,Camera normal){
   ex=cameraEx;camera=normal;
   ui.post(new Runnable(){public void run(){
     if(closed)return;
     try{context.registerReceiver(power,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));powered=true;}catch(RuntimeException e){note("Battery "+e);}
     screen.run();
   }});
   if(ex==null)return;
   first();
   listen("ShutterSpeedChangeListener",new Got(){public void got(String m,Object[] a)throws Exception{
     final int n=number(a[0],"currentShutterSpeed_n"),d=number(a[0],"currentShutterSpeed_d");
     note("Shutter "+n+"/"+d);time(n,d);
     ui.post(new Runnable(){public void run(){if(!closed)hud.setShutter(n,d);}});
   }});
   listen("ApertureChangeListener",new Got(){public void got(String m,Object[] a)throws Exception{
     final int v=number(a[0],"currentAperture");
     note("Aperture "+v);
     ui.post(new Runnable(){public void run(){if(!closed)hud.setAperture(v);}});
   }});
   listen("AutoISOSensitivityListener",new Got(){public void got(String m,Object[] a){
     note("Auto ISO "+a[0]);if(autoIso)iso((Integer)a[0],true);
   }});
   listen("SettingChangedListener",new Got(){public void got(String m,Object[] a)throws Exception{
     for(int type:(int[])a[0])if(type==ISO_CHANGED){
       int v=(Integer)get(modifier((Camera.Parameters)a[1]),"getISOSensitivity");
       note("ISO setting "+v);autoIso=v==0;iso(v,v==0);
     }
   }});
   listen("ProgramLineRangeOverListener",new Got(){public void got(String m,Object[] a){
     if("onAERange".equals(m)){note("AE range "+a[0]+" "+a[1]+" "+a[2]);return;}
     if(!"onEVRange".equals(m))return;
     raw=(Integer)a[0];meter(false);
   }});
   listen("PreviewAnalizeListener",new Got(){public void got(String m,Object[] a)throws Exception{
     long now=SystemClock.uptimeMillis();
     if(held||now-graphAt<GRAPH_MS||!hud.wantsHistogram())return;
     graphAt=now;
     if(hist==null)hist=a[0].getClass().getField("hist");
     Object h=hist.get(a[0]);if(h==null)return;
     if(light==null)light=h.getClass().getField("Y");
     short[] y=(short[])light.get(h);
     if(y==null)return;
     if(!graphSeen){graphSeen=true;note("Histogram bins="+y.length);}
     final short[] copy=y.clone();
     ui.post(new Runnable(){public void run(){if(!closed)hud.setHistogram(copy);}});
   }});
 }
 private volatile Field hist,light;
 private volatile int open;
 /** The shutter time in ms, or -1 for BULB. Any thread. */
 public int exposure(){return open;}
 private void time(int n,int d){open=n==65535?-1:n<=0||d<=0?0:(int)(1000L*n/d);}
 private volatile boolean automatic;
 private volatile Integer raw;
 private volatile int asked,sony;
 private long meterAt;
 private int meterLines,shownBar=Integer.MIN_VALUE;
 /** What the dial asks for, in thirds. The meter follows at once, before the camera has taken it over. */
 void asks(int thirds){if(thirds!=asked){asked=thirds;meter(true);}}
 /** automatic: the camera sets some of the exposure. set: Sony's own compensation now, in thirds. */
 void exposure(boolean automatic,int thirds,int set){
   boolean news=automatic!=this.automatic||thirds!=asked||set!=sony;
   this.automatic=automatic;asked=thirds;sony=set;
   if(news)meter(true);
 }
 /** One line per reading for the report, but not one for every flicker of the light. */
 private synchronized void meter(boolean always){
   Integer r=raw;
   if(r==null)return;
   final int bar=HudFormat.bar(r,asked,automatic);
   long now=SystemClock.uptimeMillis();
   if(meterLines<300&&(always||now-meterAt>=500)){
     meterLines++;meterAt=now;
     if(log!=null)log.line("Meter raw="+r+" dial="+asked+" sony="+sony+" shown="+bar+(automatic?" automatic":" manual"));
   }
   if(bar==shownBar)return;shownBar=bar;
   ui.post(new Runnable(){public void run(){if(!closed)hud.setMeter(bar);}});
 }
 /** After a wheel turn. AUTO keeps the value the camera picked until it reports another. */
 void iso(int setting){boolean auto=setting==0;if(!auto||!autoIso)iso(setting,auto);autoIso=auto;}
 /** Stops drawing and reading out the histogram while a photo is taken. Any thread. */
 public void hold(final boolean v){
   held=v;
   ui.post(new Runnable(){public void run(){if(!closed){hud.hold(v);if(!v)look(0);}}});
 }
 /** Call before the camera is released, on the thread that opened it. */
 public void close(){
   if(closed)return;
   closed=true;
   for(int i=0;i<wires;i++)try{wire(wired[i],null);}catch(Throwable e){note("Unhook "+wired[i]+" "+why(e));}
   wires=0;ex=null;camera=null;
   ui.post(new Runnable(){public void run(){
     ui.removeCallbacks(screen);ui.removeCallbacks(later);ui.removeCallbacks(settled);
     if(powered)try{context.unregisterReceiver(power);}catch(RuntimeException ignored){}
     powered=false;
     if(display!=null)for(String end:new String[]{"releaseDisplayStatusListener","releaseLayoutStatusListener","finish"})try{get(display,end);}catch(Throwable e){note("Display "+why(e));}
     display=null;hud.hold(false);
   }});
 }
 private void first(){
   try{
     Camera.Parameters now=camera.getParameters();
     try{
       int value=now.getExposureCompensation();float step=now.getExposureCompensationStep();
       note("Compensation "+value+" step="+step);
     }catch(Throwable e){note("Compensation "+why(e));}
     Object m=modifier(now);
     try{Camera.Size s=now.getPreviewSize();note("Preview size "+(s==null?null:s.width+"x"+s.height));note("Photo shape "+get(m,"getImageAspectRatio"));}
     catch(Throwable e){note("Photo shape "+why(e));}
     try{
       final Pair<?,?> s=(Pair<?,?>)get(m,"getShutterSpeed");note("First shutter "+s.first+"/"+s.second);time((Integer)s.first,(Integer)s.second);
       ui.post(new Runnable(){public void run(){if(!closed)hud.setShutter((Integer)s.first,(Integer)s.second);}});
     }catch(Throwable e){note("First shutter "+why(e));}
     try{
       final int v=(Integer)get(m,"getAperture");note("First aperture "+v);
       ui.post(new Runnable(){public void run(){if(!closed)hud.setAperture(v);}});
     }catch(Throwable e){note("First aperture "+why(e));}
     try{int v=(Integer)get(m,"getISOSensitivity");note("First ISO "+v);autoIso=v==0;iso(v,v==0);}
     catch(Throwable e){note("First ISO "+why(e));}
   }catch(Throwable e){note("First values "+why(e));}
 }
 private void iso(final int v,final boolean auto){ui.post(new Runnable(){public void run(){if(!closed)hud.setIso(v,auto);}});}
 /** Where the live picture sits. It moves when the eye goes from the screen to the finder. */
 private final Runnable screen=new Runnable(){public void run(){
   if(closed)return;
   if(!held)try{
     if(display==null){
       display=Class.forName(DM).newInstance();
       watch("DisplayEventListener","setDisplayStatusListener");watch("VideoLayoutStatusListener","setLayoutStatusListener");
     }
     Object r=get(display,"getDisplayedVideoRect");
     Object device=get(display,"getActiveDevice");
     Object info=display.getClass().getMethod("getDeviceInfo",String.class).invoke(display,device);
     float aspect=info==null?0:shape(number(info,"aspect"));
     Rect at=r==null?null:new Rect(number(r,"pxLeft"),number(r,"pxTop"),number(r,"pxRight"),number(r,"pxBottom"));
     String s="Picture "+at+" on "+device+" aspect="+aspect+" view="+hud.getWidth()+"x"+hud.getHeight();
     if(!s.equals(where)){where=s;note(s);}
     hud.setPicture(at,aspect);
   }catch(Throwable e){note("Picture place "+why(e));return;}
   ui.postDelayed(this,SCREEN_MS);
 }};
 private String where;
 private void look(int ms){ui.removeCallbacks(screen);ui.postDelayed(screen,ms);}
 private final Runnable settled=new Runnable(){public void run(){look(0);}};
 /** Sony reports the switch between screen and finder at once. The picture can settle a little later, so look twice. */
 private void watch(final String name,String setter){
   try{
     Class<?> type=Class.forName(DM+"$"+name);
     Object me=Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},new InvocationHandler(){
       public Object invoke(Object self,Method m,Object[] a){
         if(m.getDeclaringClass()==Object.class)return m.getName().equals("equals")?(Object)Boolean.valueOf(self==a[0]):m.getName().equals("hashCode")?(Object)Integer.valueOf(System.identityHashCode(self)):name;
         note("Display "+m.getName()+(a!=null&&a.length>0?" "+a[0]:""));
         ui.post(settled);ui.removeCallbacks(later);ui.postDelayed(later,400);
         return null;
       }
     });
     display.getClass().getMethod(setter,type).invoke(display,me);
   }catch(Throwable e){note("No "+name+" "+why(e));}
 }
 private final Runnable later=new Runnable(){public void run(){look(0);}};
 static float shape(int code){return code==1?1.5f:code==2?16/9f:code==3?4/3f:code==4?5/3f:code==5?11/9f:0;}

 private interface Got {void got(String method,Object[] args)throws Exception;}
 private void listen(final String name,final Got got){
   try{
     Class<?> type=Class.forName(EX+"$"+name);
     wire(name,Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},new InvocationHandler(){
       public Object invoke(Object me,Method m,Object[] a){
         if(m.getDeclaringClass()==Object.class)return m.getName().equals("equals")?(Object)Boolean.valueOf(me==a[0]):m.getName().equals("hashCode")?(Object)Integer.valueOf(System.identityHashCode(me)):name;
         if(!closed)try{got.got(m.getName(),a);}catch(Throwable e){note(name+" "+why(e));}
         return null;
       }
     }));
     wired[wires++]=name;
   }catch(Throwable e){note("No "+name+" "+why(e));}
 }
 private void wire(String name,Object listener)throws Exception{
   ex.getClass().getMethod("set"+name,Class.forName(EX+"$"+name)).invoke(ex,new Object[]{listener});
 }
 private Object modifier(Camera.Parameters v)throws Exception{return ex.getClass().getMethod("createParametersModifier",Camera.Parameters.class).invoke(ex,v);}
 private static Object get(Object o,String name)throws Exception{return o.getClass().getMethod(name).invoke(o);}
 private static int number(Object o,String field)throws Exception{return o.getClass().getField(field).getInt(o);}
 private static String why(Throwable e){while(e.getCause()!=null)e=e.getCause();return e.toString();}
 /** Enough lines to learn how this camera behaves, without filling the card. */
 private synchronized void note(String s){if(log!=null&&logged++<400)log.line(s);}
}
