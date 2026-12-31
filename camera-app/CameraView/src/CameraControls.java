// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.alder.view;

import android.hardware.Camera;
import android.os.*;
import java.lang.reflect.*;
import java.util.*;

/**
 * Turns the camera's wheels into exposure changes, and holds the quick settings.
 *
 * Turns are only counted when they arrive. The camera's own thread then makes one change for all of
 * them together. busy(true) keeps that change back during a capture, busy(false) makes it, so no turn
 * is lost and none gets in the way of a photo.
 */
public final class CameraControls {
 private static final String INPUT="com.sony.scalar.sysutil.ScalarInput",SETTINGS="com.sony.scalar.sysutil.didep.Settings";
 private static final int EV_DIAL=620,POLL_MS=1000;
 private final HudView hud;
 private final CameraReadout readout;
 private final Handler worker,ui=new Handler(Looper.getMainLooper());
 private final CameraReadout.Log log;
 private Object ex;
 private Camera camera;
 private volatile int mode,iso,evDial;
 private volatile boolean swapped,closed,busy;
 private volatile Integer dial;
 /** Compensation from a wheel. Like Sony, it counts only while the dial stands at 0. In thirds, as all compensation here. */
 private volatile int soft;
 private int asked(){Integer d=dial;return d!=null&&d!=0?d:soft;}
 private int[] isos=new int[0];
 // Counted on the screen's thread, taken on the camera's. Guarded by turns.
 private final int[] turns=new int[6];
 private int spotX,spotY;private boolean spotOn,spotMiddle;
 private boolean refresh;
 private int logged;
 private Runnable changed;

 private static final class Setting {
   final String name;String[] keys={};int at=-1;boolean asked;
   Setting(String n){name=n;}
 }
 private static final int WB=0,FOCUS=1,AREA=2,METERING=3;
 private final Setting[] settings={new Setting("White balance"),new Setting("Focus mode"),new Setting("Focus area"),new Setting("Metering")};

 public CameraControls(HudView hud,CameraReadout readout,Handler cameraThread,CameraReadout.Log log){this.hud=hud;this.readout=readout;worker=cameraThread;this.log=log;}
 /** Call on the camera's thread once live view runs. */
 public void start(Object cameraEx,Camera normal){
   ex=cameraEx;camera=normal;
   try{
     Class<?> s=Class.forName(SETTINGS);
     int setup=(Integer)s.getMethod("getDialSetting").invoke(null);
     evDial=(Integer)s.getMethod("getDialExposureCompensation").invoke(null);
     // Main is the front dial. 1 is Sony's default: aperture in front, shutter speed at the back.
     swapped=setup==0;
     note("Dial Setup="+setup+" Dial Ev Comp="+evDial);
     note("Custom keys "+Arrays.toString((int[])s.getMethod("getKeyFunction",int[].class).invoke(null,(Object)new int[]{521,532,533,622,623,659,232})));
   }catch(Throwable e){note("Dial setup unknown, using Sony's default / "+why(e));}
   try{
     List<?> all=(List<?>)get(modifier(camera.getParameters()),"getSupportedISOSensitivities");
     TreeSet<Integer> sorted=new TreeSet<Integer>();sorted.add(0);
     for(Object v:all)sorted.add((Integer)v);
     int[] list=new int[sorted.size()];int i=0;for(int v:sorted)list[i++]=v;
     isos=list;note("ISO values "+Arrays.toString(list));
   }catch(Throwable e){note("ISO values "+why(e));}
   dial=position();
   if(dial==null||dial==0)try{soft=thirds(camera.getParameters());}catch(Throwable e){note("Compensation "+why(e));}
   note("Compensation dial "+dial);
   options();spotSize();read();
   ui.postDelayed(poll,POLL_MS);
 }
 /** Call before the camera is released, on its thread. The values stay as they are, like on the camera itself. */
 public void close(){
   closed=true;ui.removeCallbacks(poll);worker.removeCallbacks(work);
   if(camera!=null)try{
     // In M it was held at 0. Leave Sony's own value where the dial stands.
     if(dial!=null&&mode==Wheels.M)setCompensation(camera.getParameters(),asked());
     Camera.Parameters p=camera.getParameters();Object m=modifier(p);
     note("Leaving at "+p.getSceneMode()+" shutter="+pair(m)+" aperture="+get(m,"getAperture")+" iso="+get(m,"getISOSensitivity")+" compensation="+p.getExposureCompensation());
   }catch(Throwable e){note("Leaving "+why(e));}
   ex=null;camera=null;
 }
 /** True from the shutter press until the camera can take settings again. Any thread. */
 public void busy(boolean v){busy=v;if(!v){dialTurned();kick();}}
 private final Set<Integer> codes=new HashSet<Integer>();
 /** Each button once for the report, with the codes this camera really sends. */
 void seen(int scan,int key){if(codes.size()<60&&codes.add(scan*1000+key))note("Key scan="+scan+" code="+key);}
 /** From the key handler. */
 public void turn(int wheel,int by){
   int action=Wheels.action(mode,wheel,swapped,evDial);
   if(action==Wheels.NONE)return;
   synchronized(turns){turns[action]+=by;}
   kick();
 }
 /** Sony changes the exposure mode by itself. This only looks at the result, twice, as the values follow a little later. */
 public void modeTurned(){again(150);again(500);}
 /** The meter moves at once. The camera's own compensation follows on its thread, after a photo if one is being taken. */
 public void dialTurned(){moved();}
 private boolean moved(){
   Integer now=position();
   if(now==null||now.equals(dial))return false;
   if(dial!=null)soft=0;
   dial=now;note("Compensation dial "+now);readout.asks(asked());again(0);return true;
 }
 private void again(int ms){
   worker.postDelayed(new Runnable(){public void run(){synchronized(turns){refresh=true;}kick();}},ms);
 }
 private void kick(){if(!closed&&!busy){worker.removeCallbacks(work);worker.post(work);}}
 private final Runnable poll=new Runnable(){public void run(){if(closed)return;if(!busy)dialTurned();ui.postDelayed(this,POLL_MS);}};

 private final Runnable work=new Runnable(){public void run(){
   if(closed||busy||camera==null)return;
   int[] take;boolean look,spot,middle;int right,down;
   synchronized(turns){spot=spotOn;middle=spotMiddle;right=spotX;down=spotY;spotOn=spotMiddle=false;spotX=spotY=0;take=turns.clone();Arrays.fill(turns,0);look=refresh;refresh=false;}
   long t=SystemClock.elapsedRealtime();
   boolean did=false;
   if(take[Wheels.SHUTTER]!=0)did|=move("ShutterSpeed",take[Wheels.SHUTTER]);
   if(take[Wheels.APERTURE]!=0)did|=move("Aperture",take[Wheels.APERTURE]);
   if(take[Wheels.SHIFT]!=0)did|=call("adjustProgramLine",take[Wheels.SHIFT]);
   if(take[Wheels.ISO]!=0)did|=isoStep(take[Wheels.ISO]);
   if(take[Wheels.COMPENSATION]!=0)did|=compensate(take[Wheels.COMPENSATION]);
   for(int i=0;i<settings.length;i++){
     Setting s=settings[i];String want=null;
     synchronized(settings){if(s.asked){s.asked=false;want=s.keys[s.at];}}
     if(want!=null){write(i,want);did=look=true;}
   }
   if(spot)try{moveSpot(right,down,middle);did=look=true;}catch(Throwable e){note("Focus spot "+why(e));}
   if(look||take[Wheels.ISO]!=0||take[Wheels.COMPENSATION]!=0)read();
   if(did)note("Change took ms="+(SystemClock.elapsedRealtime()-t)+" turns="+Arrays.toString(take));
 }};
 private boolean move(String what,int by){
   if(call("adjust"+what,by))return true;
   String one=(by>0?"increment":"decrement")+what;
   for(int i=Math.abs(by);i>0;i--)try{get(ex,one);}catch(Throwable e){note(one+" "+why(e));return false;}
   return true;
 }
 private boolean call(String name,int by){
   try{ex.getClass().getMethod(name,Integer.TYPE).invoke(ex,by);return true;}
   catch(Throwable e){note(name+" "+why(e));return false;}
 }
 private boolean isoStep(int by){
   int next=Wheels.step(isos,iso,by);
   if(next==iso)return false;
   try{
     Camera.Parameters p=empty();Object m=modifier(p);
     m.getClass().getMethod("setISOSensitivity",Integer.TYPE).invoke(m,next);
     camera.setParameters(p);return true;
   }catch(Throwable e){note("ISO "+next+" "+why(e));return false;}
 }
 /** A wheel set to compensation. As on the camera, the real dial wins unless it stands at 0. */
 private boolean compensate(int by){
   if(dial!=null&&dial!=0)return false;
   try{
     Camera.Parameters now=camera.getParameters();
     float step=now.getExposureCompensationStep();
     int v=Math.round(thirds(now)/3f/step)+by;
     v=Math.max(now.getMinExposureCompensation(),Math.min(now.getMaxExposureCompensation(),v));
     soft=Math.round(v*step*3);
     return setCompensation(now,soft);
   }catch(Throwable e){note("Compensation "+why(e));return false;}
 }
 private static int thirds(Camera.Parameters p){return Math.round(p.getExposureCompensation()*p.getExposureCompensationStep()*3);}
 private boolean setCompensation(Camera.Parameters now,int thirds)throws Exception{
   int v=Math.round(thirds/3f/now.getExposureCompensationStep());
   v=Math.max(now.getMinExposureCompensation(),Math.min(now.getMaxExposureCompensation(),v));
   if(v==now.getExposureCompensation())return false;
   Camera.Parameters p=empty();p.setExposureCompensation(v);camera.setParameters(p);return true;
 }
 private void read(){
   try{
     moved();
     Camera.Parameters now=camera.getParameters();Object m=modifier(now);
     String scene=now.getSceneMode();int was=mode;mode=Wheels.mode(scene);
     if(was!=mode)note("Exposure mode "+scene);
     iso=(Integer)get(m,"getISOSensitivity");readout.iso(iso);
     // In M with a fixed ISO there is nothing to compensate. Sony's value stays at 0 there, so the meter gives plain
     // metering and the dial is taken off once, by the view.
     boolean automatic=mode!=Wheels.M||iso==0;
     int want=automatic?asked():0;
     if(dial!=null&&mode!=Wheels.OTHER&&setCompensation(now,want)){note("Compensation set to "+want);now=camera.getParameters();m=modifier(now);}
     readout.exposure(automatic,dial==null?thirds(now):asked(),thirds(now));
     // In A and S the camera moves the other value too, and says so through its listeners.
     current(now,m);
   }catch(Throwable e){note("Read back "+why(e));}
 }

 // The quick settings.
 private void options(){
   try{
     Camera.Parameters p=camera.getParameters();Object m=modifier(p);
     List<String> focus=new ArrayList<String>();
     List<?> auto=list(m,"getSupportedAutoFocusModes");
     for(Object a:auto)if(!"movie".equals(a))focus.add((String)a);
     List<String> main=p.getSupportedFocusModes();
     if(main!=null)for(String f:main)if(f.equals("dmf")||f.equals("manual"))focus.add(f);
     fill(WB,p.getSupportedWhiteBalance());fill(FOCUS,focus);
     fill(AREA,list(m,"getSupportedFocusAreaModes"));fill(METERING,list(m,"getSupportedMeteringModes"));
   }catch(Throwable e){note("Settings "+why(e));}
 }
 private List<?> list(Object m,String name){
   try{List<?> l=(List<?>)get(m,name);if(l!=null)return l;}catch(Throwable e){note(name+" "+why(e));}
   return new ArrayList<Object>();
 }
 private void fill(int which,List<?> keys){
   String[] k=keys==null?new String[0]:keys.toArray(new String[0]);
   synchronized(settings){settings[which].keys=k;}
   note(settings[which].name+" "+Arrays.toString(k));
 }
 private void current(Camera.Parameters p,Object m){
   String focus=p.getFocusMode();
   if(!"dmf".equals(focus)&&!"manual".equals(focus))focus=text(m,"getAutoFocusMode");
   readSpot(m);
   String[] now={p.getWhiteBalance(),focus,text(m,"getFocusAreaMode"),text(m,"getMeteringMode")};
   synchronized(settings){
     for(int i=0;i<now.length;i++)if(!settings[i].asked)settings[i].at=Arrays.asList(settings[i].keys).indexOf(now[i]);
   }
   if(changed!=null)ui.post(changed);
 }
 /** Nothing to focus before a photo. */
 public boolean manual(){synchronized(settings){Setting s=settings[FOCUS];return s.at>=0&&s.at<s.keys.length&&"manual".equals(s.keys[s.at]);}}
 private String text(Object m,String name){try{return (String)get(m,name);}catch(Throwable e){return null;}}
 private void write(int which,String key){
   try{
     Camera.Parameters p=empty();Object m=modifier(p);
     if(which==WB)p.setWhiteBalance(key);
     else if(which==AREA)put(m,"setFocusAreaMode",key);
     else if(which==METERING)put(m,"setMeteringMode",key);
     else if(key.startsWith("af-")){p.setFocusMode("auto");put(m,"setAutoFocusMode",key);}
     else p.setFocusMode(key);
     camera.setParameters(p);note(settings[which].name+" set to "+key);
   }catch(Throwable e){note(settings[which].name+" "+key+" "+why(e));}
 }
 /** Where the flexible focus spot is, from -1000 to 1000 across and down the picture, as Sony counts. */
 private volatile int atX,atY;
 /** How far it may go, and its size. Sony's own numbers replace these when the camera tells them. */
 private int farX=800,farY=750,wide=130,tall=190;
 private static final int STEP_X=80,STEP_Y=120;
 private static final String SPOT="flex-spot";
 /** Moves the spot, and changes the focus area to it first when needed. From the screen's thread. */
 public void spot(int right,int down){synchronized(turns){spotX+=right;spotY+=down;spotOn=true;}kick();}
 public void spotMiddle(){synchronized(turns){spotX=spotY=0;spotMiddle=spotOn=true;}kick();}
 /** True while the focus area is the flexible spot. */
 public boolean onSpot(){synchronized(settings){Setting s=settings[AREA];return s.at>=0&&s.at<s.keys.length&&SPOT.equals(s.keys[s.at]);}}
 private void moveSpot(int right,int down,boolean middle)throws Exception{
   if(!SPOT.equals(text(modifier(camera.getParameters()),"getFocusAreaMode")))write(AREA,SPOT);
   int x=middle?0:limit(atX+right*STEP_X,farX),y=middle?0:limit(atY+down*STEP_Y,farY);
   Camera.Parameters p=empty();Object m=modifier(p);
   m.getClass().getMethod("setFocusPoint",Integer.TYPE,Integer.TYPE).invoke(m,x,y);
   camera.setParameters(p);atX=x;atY=y;
   note("Focus spot asked "+x+","+y);
 }
 private static int limit(int v,int far){return Math.max(-far,Math.min(far,v));}
 private void readSpot(Object m){
   final boolean on=SPOT.equals(text(m,"getFocusAreaMode"));
   if(on)try{
     android.util.Pair<?,?> at=(android.util.Pair<?,?>)get(m,"getFocusPoint");
     int x=(Integer)at.first,y=(Integer)at.second;
     if(x!=atX||y!=atY)note("Focus spot is "+x+","+y);
     atX=x;atY=y;
   }catch(Throwable e){note("Focus spot "+why(e));}
   ui.post(new Runnable(){public void run(){if(!closed)hud.setSpot(on,atX,atY,wide,tall);}});
 }
 /** Sony lists the area the spot can move in and the size of its frame. Only read, and only used when it makes sense. */
 private void spotSize(){
   try{
     Object[] all=(Object[])ex.getClass().getMethod("getFocusAreaInfos",Integer.TYPE).invoke(ex,0);
     if(all!=null)for(Object a:all){
       String mode=(String)a.getClass().getField("focusAreaMode").get(a);
       if(!SPOT.equals(mode))continue;
       Object[] r=(Object[])a.getClass().getField("rectInfos").get(a);
       for(int i=0;i<r.length&&i<6;i++)note("Focus spot info "+i+" "+rect(r[i]));
       if(r.length<3)return;
       android.graphics.Rect area=rect(r[1]),size=rect(r[2]);
       int w=size.width(),h=size.height();
       if(w<20||w>600||h<20||h>800||area.width()<=w||area.height()<=h||area.width()>2000||area.height()>2000)return;
       wide=w;tall=h;farX=(area.width()-w)/2;farY=(area.height()-h)/2;return;
     }
   }catch(Throwable e){note("Focus spot size "+why(e));}
 }
 private static android.graphics.Rect rect(Object info)throws Exception{return (android.graphics.Rect)info.getClass().getField("rect").get(info);}
 public int count(){return settings.length;}
 public String name(int row){return settings[row].name;}
 public String value(int row){synchronized(settings){Setting s=settings[row];return s.keys.length==0?"Not available":s.at<0?"--":Labels.of(s.keys[s.at]);}}
 public boolean lit(int row){return settings[row].keys.length>0;}
 public boolean changes(int row){return settings[row].keys.length>1;}
 public void change(int row,int by){
   synchronized(settings){
     Setting s=settings[row];int n=s.keys.length;
     if(n==0)return;
     s.at=s.at<0?0:((s.at+by)%n+n)%n;s.asked=true;
   }
   kick();
 }
 public void onChange(Runnable r){changed=r;}

 /** Looked up once, the dial is asked every second. */
 private volatile Method ask;private volatile Field valid,status;
 private Integer position(){
   try{
     if(ask==null)ask=Class.forName(INPUT).getMethod("getKeyStatus",Integer.TYPE);
     Object s=ask.invoke(null,EV_DIAL);if(s==null)return null;
     if(valid==null)valid=s.getClass().getField("valid");if(status==null)status=s.getClass().getField("status");
     return valid.getInt(s)!=1?null:Wheels.dialPosition(status.getInt(s));
   }catch(Throwable e){return null;}
 }
 private String pair(Object m)throws Exception{android.util.Pair<?,?> p=(android.util.Pair<?,?>)get(m,"getShutterSpeed");return p.first+"/"+p.second;}
 private Camera.Parameters empty()throws Exception{return (Camera.Parameters)get(ex,"createEmptyParameters");}
 private Object modifier(Camera.Parameters p)throws Exception{return ex.getClass().getMethod("createParametersModifier",Camera.Parameters.class).invoke(ex,p);}
 private static void put(Object m,String name,String v)throws Exception{m.getClass().getMethod(name,String.class).invoke(m,v);}
 private static Object get(Object o,String name)throws Exception{return o.getClass().getMethod(name).invoke(o);}
 private static String why(Throwable e){while(e.getCause()!=null)e=e.getCause();return e.toString();}
 private synchronized void note(String s){if(log!=null&&logged++<600)log.line(s);}
}
