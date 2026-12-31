// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;

import java.io.*;
import android.hardware.Camera;
import android.os.*;
import android.view.SurfaceHolder;
import java.lang.reflect.*;
import java.util.ArrayList;

/**
 * One opening of the camera: takes photos, gives them their look and saves them. The way of shooting is fixed for one opening,
 * Main opens the camera again to change it. Six quick photos fit in every one: JPEG and RAW + JPEG in the order of Five, RAW-LUT in that
 * of Solo. Several threads, so that nothing stands in the way of the button:
 * - the screen's thread hears the button and only notes the press,
 * - the camera's thread takes and develops photos and starts looks, a press always comes first,
 * - UmbraSave ends a look and saves a photo, beside the next press, the next developing and the next look,
 * - UmbraEvents receives what the camera reports, and does nothing else.
 * RawOut writes the RAW files (Probe 0.80). It needs 25 MB of normal memory. When the camera has too little of that, Sony writes both
 * files, one photo at a time on the camera's thread alone.
 *
 * Learned on the a7, never do otherwise:
 * - Every promised save must be made, and none that was not promised. The number is fixed when the shot is asked for.
 * - One whole area of 48 MB must be free before and during a save.
 * - Waiting photos need Light Graffiti's layout and the sharing mode. One at a time uses the on-board layout.
 * - Colours in the live view get into a JPEG for good when they are on at the shutter, see Preview.
 */
final class Shooter {
 static final String HW="com.sony.scalar.hardware.", G="com.sony.scalar.graphics.";
 static final String EX=HW+"CameraEx",SEQ=HW+"CameraSequence",RAW=SEQ+"$RawData",
   DEV=SEQ+"$DefaultDevelopFilter",IMAGE=G+"OptimizedImage";
 /** What can be chosen in the settings list. Fixed for one opening of the camera. */
 static final class Plan {
    boolean raw;
    /** With raw: only the RAW, with the look inside (Solo). */
    boolean lut;
    boolean same(Plan p){return raw==p.raw&&(raw&&lut)==(p.raw&&p.lut);}
    Plan copy(){Plan p=new Plan();p.raw=raw;p.lut=lut;return p;}
    public String toString(){return (raw?lut?"RAW-LUT":"RAW+JPEG":"JPEG");}
 }
 final Main screen;final Handler h;final Trace log;final Plan plan;final Looks looks;
 final Object access=new Object();
 private OwnSettings own;
 /** ready: the interfaces are there. armed: live view, photos can be taken. leave: finish the photos, then close.
     stopped: close now. done: closing or closed. again: open the camera again afterwards. */
 volatile boolean ready,armed,leave,stopped,removed,done,cleaned,fired,again,failed,stuck;
 volatile String title="Starting",subtitle="",stage="Start";
 volatile boolean half;volatile long halfAt;
 volatile int shots,waiting;
 volatile boolean working;
 CardCheck checkCard;
 private Sd.Session sd;
 private Object ex,sequence,callback,shutterListener;
 Camera cam;
 private Class<?> cb;
 private Method nativeShot;
 /** One photo at a time with the camera's own memory layout: for RAW when memory is short, and when the camera refuses the shared layout. */
 private boolean one;
 /** Writes the RAW files, or null. */
 volatile RawOut raw;
 boolean single(){return one;}
 boolean simulated(){return screen.simulated();}
 private String shortOf;
 private boolean pending,registered,sharing;
 /** The camera could not be given back. Only switching it off and on helps then. */
 volatile boolean releaseFailed;
 private int width,height;
 private static String map,body;
 private Watch watch;

 Shooter(Main screen,Handler h,Trace log,Looks looks,Plan plan){this.screen=screen;this.h=h;this.log=log;this.looks=looks;this.plan=plan;}
 static Class<?> cls(String name)throws ClassNotFoundException{return Class.forName(name,false,Shooter.class.getClassLoader());}
 static Object call(Object o,String name)throws Exception{return o.getClass().getMethod(name).invoke(o);}
 static long now(){return SystemClock.elapsedRealtime();}
 void phase(String s,String note){title=s;subtitle=note;screen.changed();}
 private void step(String s){stage=s;log.mark("BEGIN "+s);}

 // Opening.
 void check(Sd.Session card){
    sd=card;
    try{
       step("Reading Sony's interfaces");
       Class<?> camera=cls(EX),seq=cls(SEQ);
       nativeShot=camera.getMethod("burstableTakePicture");
       cb=cls(SEQ+"$ShutterSequenceCallback");
       seq.getMethod("storeImage",cls(IMAGE),Boolean.TYPE);
       if(sd.root==null||removed){fail("No card","Put in a card that has been used in the camera, then open the app again.");return;}
       if(map==null)map=SonyMap.detect(log,body=model());
       if(map==null||!map.contains("_PictureEffectPlus_00_")){fail("Not this camera","The app only knows the Sony a7 (ILCE-7).");return;}
       count();
       ready=true;
    }catch(Throwable t){log.line(Trace.why(t));fail("Not available",stage+" / "+Trace.why(t));}
 }
 /** The photos that are already there. Counted while the camera opens, and known before the first photo can be taken. */
 private Thread counter;private Throwable uncounted;
 private void count(){
    final File root=sd.root;
    counter=new Thread("UmbraCount"){public void run(){
       try{CardCheck c=new CardCheck(root);log.line("Photos on the card="+c.before.size()+" free MB="+room());checkCard=c;}catch(Throwable t){uncounted=t;}
    }};
    counter.start();
 }
 private void counted()throws Exception{
    long t=now();counter.join();
    if(uncounted!=null||checkCard==null)throw new IOException("Photos not counted "+(uncounted==null?"":Trace.why(uncounted)));
    if(now()-t>5)log.line("START waited for the count ms="+(now()-t));
 }
 private String model(){
    try{
       Class<?> p=cls("com.sony.scalar.sysutil.ScalarProperties");Method get=p.getMethod("getString",String.class);
       for(String k:new String[]{"PROP_VERSION_PLATFORM","PROP_VERSION_FIRMWARE"})try{log.line(k+" "+get.invoke(null,p.getField(k).get(null)));}catch(Exception ignored){}
       Object v=get.invoke(null,p.getField("PROP_MODEL_NAME").get(null));if(v!=null)return v.toString();
    }catch(Throwable ignored){}
    return Build.MODEL;
 }
 void arm(SurfaceHolder holder){
    synchronized(access){
       if(!ready||armed||stopped||done||removed||screen.exiting())return;
       ready=false;
       try{
          opening=true;watch=new Watch(this);watch.start();screen.opens();
          log.line("PLAN "+plan+" / "+Spare.text());if(plan.raw)rawMemory();if(leaves())return;one=screen.simple||plan.raw&&raw==null;
          android.os.Process.setThreadPriority(one?android.os.Process.THREAD_PRIORITY_DEFAULT:android.os.Process.THREAD_PRIORITY_URGENT_DISPLAY);
          if(!one){events=new HandlerThread("UmbraEvents",android.os.Process.THREAD_PRIORITY_URGENT_DISPLAY);events.start();}
          step("CameraEx.open");
          Class<?> ce=cls(EX),opt=cls(EX+"$OpenOptions");
          Object settings=opt.newInstance();
          try{opt.getMethod("setInheritSetting",Boolean.TYPE).invoke(settings,true);}catch(Exception ignored){}
          try{opt.getMethod("setRecordingMode",Integer.TYPE).invoke(settings,0);}catch(Exception ignored){}
          opt.getMethod("setTargetMedia",String.class).invoke(settings,sd.mediaId);
          final Method openCamera=ce.getMethod("open",Integer.TYPE,opt);final Object with=settings;
          ex=there(new Late(){
             Object open()throws Exception{return openCamera.invoke(null,0,with);}
             void undo(Object o){log.mark("CameraEx.open came back too late");release(o,false);}
          });
          cam=(Camera)call(ex,"getNormalCamera");
          cam.setPreviewDisplay(holder);
          watchShutter(ce);
          if(leaves())return;
          step("Own settings");own=new OwnSettings(ex,cam,log);own.simulated=simulated();own.left(screen.getSharedPreferences("umbra",0));if(own.drive&&shortOf==null)shortOf="CHECK YOUR DRIVE MODE";own.single();
          if(leaves())return;
          step("CameraSequence.open");
          Class<?> cs=cls(SEQ);
          final Method openSequence=cs.getMethod("open",ce);
          sequence=there(new java.util.concurrent.Callable<Object>(){public Object call()throws Exception{return openSequence.invoke(null,ex);}});
          if(sequence==null)throw new IllegalStateException("No sequence");
          if(!one){step("Sharing mode");sharing=true;share(1);}
          callback=Proxy.newProxyInstance(Shooter.class.getClassLoader(),new Class<?>[]{cb},new InvocationHandler(){
             public Object invoke(Object o,Method m,Object[] a){
                if(!m.getName().equals("onShutterSequence"))return identity(o,m,a);
                if(o==callback)arrived(a==null?null:a[0]);
                return null;
             }
          });
          if(leaves())return;
          step("Register");
          Method register=cs.getMethod("setShutterSequenceCallback",cb,cls(SEQ+"$Options"));
          try{register.invoke(sequence,callback,options(1));}
          catch(java.lang.reflect.InvocationTargetException e){
             log.mark("REFUSED "+Trace.why(e)+own.all());
             boolean in=false;
             if(own.plain())try{register.invoke(sequence,callback,options(1));in=true;log.mark("ACCEPTED without HDR and multi frame noise reduction");}
             catch(java.lang.reflect.InvocationTargetException still){log.mark("REFUSED again "+Trace.why(still));}
             if(!in){
                if(one)throw e;
                if(raw!=null){raw.close();raw=null;}
                one=true;share(0);sharing=false;
                register.invoke(sequence,callback,options(1));
                log.mark("SIMPLE mode accepted");screen.notice("ONE PHOTO AT A TIME");
             }
          }
          registered=true;
          lock(false);
          if(leaves())return;
          step("Live view");
          cam.startPreview();liveAt=readyAt=now();
          counted();
          if(!one)reserve();
          preview=new Preview(this,ex,cam,raw!=null&&raw.look!=null);if(!one)Debug.startAllocCounting();
          log.line("MEMORY open "+Spare.text());
          armed=true;log.mark("ARMED look ready="+looks.ready);screen.changed();tell();
          own.report();
          if(shortOf!=null){screen.notice(shortOf);shortOf=null;}
          screen.opened(ex,cam);
          screen.changed();again(0);
       }catch(Throwable t){error(t);}
       finally{opening=false;}
    }
 }
 /** The camera or the user has closed the app while it opens. After 0.4 had opened the camera beside Sony's own software, no app got it any more. */
 private boolean leaves(){
    if(!screen.exiting())return false;
    log.mark("OPENING stopped after "+stage+", the app closes");end("Closing","");return true;
 }
 /** Memory for one RAW, before the camera opens, as in Probe 0.80. The look's own memory comes first, so the check counts it. */
 private void rawMemory(){
    if(screen.simple)return;
    step("Memory for RAW");long t=now();
    while(!looks.loaded()&&!screen.unlucky()&&now()-t<8000)SystemClock.sleep(10);
    RawOut r=null;
    try{
       r=new RawOut(this,sd.root,screen.front());boolean ok=r.reserve();
       // Right after a change of mode the app that just closed may still be giving its memory back.
       for(int i=0;i<4&&!ok&&!screen.exiting();i++){SystemClock.sleep(300);log.beat();ok=r.reserve();}
       if(ok&&plan.lut){r.look=new RawLook(log);r.dng=screen.dng();}
       if(ok){raw=r;PackedLut.spare=Spare.LEAVE*1024;}
       else shortOf="LITTLE MEMORY: TAKE THE BATTERY OUT BRIEFLY";
    }catch(Throwable e){log.mark("RAW memory "+Trace.why(e));if(r!=null&&raw==null)r.close();shortOf="LITTLE MEMORY: TAKE THE BATTERY OUT BRIEFLY";}
    log.mark("RAW "+(raw!=null?"six quick photos":"one at a time")+" after ms="+(now()-t));
 }
 /** The quick order cannot go on. The camera opens again, with one photo at a time. */
 void simpler(String why){
    log.mark("ONE at a time from now on, "+why);screen.simple=true;leave=true;screen.changed();
 }
 /** The photo has no RAW file. Its JPEG is not affected. */
 void noRaw(int n){trouble=true;screen.notice("NO RAW FILE FOR PHOTO "+n);tell();}
 /** Something was lost since the last pause, so the screen must not say that everything is saved. */
 private volatile boolean trouble;
 /** Nothing is on its way to the card any more, the RAW files included. */
 boolean quiet(){
    Order v=five;RawOut r=raw;
    return !flying&&flyingRaw==null&&!storing&&!saving&&(v==null||v.idle())&&!unchecked()&&(r==null||r.left()==0);
 }
 /** Every photo since the app opened is complete on the card. */
 boolean saved(){return armed&&!done&&shots>0&&!trouble&&quiet();}
 /** Nobody is about to press, and no save is near. For checks of the card and for the names of the RAW files. */
 boolean calm(){return !half&&!flying&&flyingRaw==null&&!storing&&pressed==0&&now()-Math.max(pressedAt,halfAt)>1200;}
 /** Opening can hang too: in Probe 0.79 it did, and only the battery helped. */
 volatile boolean opening;
 /** What the camera reports comes in on the thread that opened it. */
 private HandlerThread events;
 private Object there(java.util.concurrent.Callable<Object> c)throws Exception{
    if(events==null)return c.call();
    java.util.concurrent.FutureTask<Object> f=new java.util.concurrent.FutureTask<Object>(c);new Handler(events.getLooper()).post(f);
    try{return f.get(15,java.util.concurrent.TimeUnit.SECONDS);}
    catch(java.util.concurrent.TimeoutException e){
       if(c instanceof Late&&!((Late)c).leave())return f.get();
       // Another try beside this one would open the camera twice.
       releaseFailed=true;Leftover.hold(f);throw e;
    }catch(java.util.concurrent.ExecutionException e){Throwable t=e.getCause();throw t instanceof Exception?(Exception)t:e;}
 }
 private Object options(int saves)throws Exception{
    Class<?> type=cls(SEQ+"$Options");Object o=type.newInstance();
    Method text=type.getMethod("setOption",String.class,String.class),flag=type.getMethod("setOption",String.class,Boolean.TYPE),count=type.getMethod("setOption",String.class,Integer.TYPE);
    String use=one?map:Modes.layout(body,map,dir());
    text.invoke(o,"MEMORY_MAP_FILE",use);
    if(!one)flag.invoke(o,"INTERIM_PRE_REVIEW_ENABLED",true);
    count.invoke(o,"EXPOSURE_COUNT",1);count.invoke(o,"RECORD_COUNT",saves);
    flag.invoke(o,"AUTO_RELEASE_LOCK_ENABLED",true);
    log.line("LAYOUT "+use+" saves="+saves);
    return o;
 }
 void lock(boolean v)throws Exception{cls(SEQ).getMethod("setReleaseLock",Boolean.TYPE).invoke(sequence,v);}
 /** Sony's own multi-shot apps set this before they choose their memory layout. It is set back when the camera closes. */
 private void share(int policy)throws Exception{
    cls(HW+"MemoryMapConfig").getMethod("setAllocationPolicy",Integer.TYPE).invoke(null,policy);
    log.mark("SHARING mode set to "+policy);
 }
 private String dir(){return screen.getApplicationInfo().nativeLibraryDir;}
 static Object identity(Object o,Method m,Object[] a){
    if(m.getName().equals("hashCode"))return System.identityHashCode(o);
    if(m.getName().equals("toString"))return "UmbraCallback";
    if(m.getName().equals("equals"))return o==a[0];
    return null;
 }
 private volatile int status;
 private void watchShutter(Class<?> ce){
    try{
       Class<?> type=cls(EX+"$ShutterListener");
       shutterListener=Proxy.newProxyInstance(Shooter.class.getClassLoader(),new Class<?>[]{type},new InvocationHandler(){
          public Object invoke(Object o,Method m,Object[] a){
             if(!m.getName().equals("onShutter"))return identity(o,m,a);
             if(o==shutterListener)exposed((Integer)a[0]);
             return null;
          }
       });
       ce.getMethod("setShutterListener",type).invoke(ex,shutterListener);
    }catch(Throwable e){log.line("No shutter listener "+Trace.why(e));}
    cam.setErrorCallback(new Camera.ErrorCallback(){public void onError(int code,Camera c){log.mark("Camera error "+code);}});
 }

 // Focus. The camera fires sooner when it already believes the button is half pressed (0.53).
 private volatile boolean focusing,refocus;private boolean letGo;
 /** The half press on the screen's thread, before anything else hears of it. */
 void near(boolean down){if(down&&!half)halfAt=now();half=down;Pieces p=pieces;if(down&&p!=null&&(open()||soon()))p.third=false;Preview v=preview;if(v!=null)v.refresh(down?"at the half press":"after the button was let go");}
 /** The half press, up or down. Focus stays held until every photo is saved: the camera fires late when it was let go just
     before (0.53), and Sony's focus was never called during a save. In 0.73 it was held all the time. */
 void press(boolean down){
    if(!down){if(focusing)letGo=true;refocus=false;}
    else if(armed&&!stopped&&!done&&cam!=null)try{
       // The a7 reports every half press twice. Without a focus motor the focus that is still held will do.
       if(!focusing||letGo){
          if(!storing&&!fired){letGo=false;aim();}
          else if(focusing&&screen.manualFocus())letGo=false;
          else if(!screen.manualFocus())refocus=true;
       }
    }catch(Exception e){log.line("Focus "+Trace.why(e));}
    nudge();
 }
 private void aim(){
    final long t=now();
    cam.autoFocus(new Camera.AutoFocusCallback(){public void onAutoFocus(boolean ok,Camera c){log.line("FOCUS answered ok="+ok+" ms="+(now()-t));screen.focused(ok);}});
    focusing=true;
 }
 private void unfocus(){letGo=false;cam.cancelAutoFocus();focusing=false;screen.focused(false);}

 // Taking photos.
 /** flying: a photo was asked for and is not here yet. storing: a photo is being finished and saved. */
 volatile boolean flying,storing;
 /** When the save that runs now began, for the watch. The rest goes on beside a save, so it would not notice. */
 volatile long savingAt;
 volatile Object flyingRaw;
 /** What the photo was taken with: the look, the RAW table for its white balance, and whether the live view had the look on. */
 volatile Looks.Look flyingLook,shotLook;volatile LookFile.White flyingTable,shotTable;volatile boolean flyingWorn,shotWorn;
 volatile long requested,readyAt,liveAt;
 /** The press that waits to be taken, or 0, and the one that was. By the button's own time. */
 volatile long pressed,pressedAt;
 volatile String doing="nothing",pressedIn="nothing";
 /** blocked: a save runs while a press would be possible. Such a press is taken right after it. */
 volatile boolean blocked;
 /** The order of six quick photos, or null for one at a time. */
 volatile Order five;
 private boolean missed;private int plain;
 /** Older presses are dropped: the moment has passed. */
 static final long LATE=700,PACE=1000;
 /** True while there is no place for another photo. Any thread. */
 boolean full(){
    Order v=five;return one||v==null?flying||flyingRaw!=null||saving:v.full();
 }
 /** The look in the live view, or null. */
 private volatile Preview preview;private Object dressed;private boolean dressOn;
 /** The live view follows the look in use and the setting. */
 private void dress(){
    Looks.Look l=looks.now;boolean on=screen.preview();if(!looks.ready||l==dressed&&on==dressOn||preview==null)return;
    dressed=l;dressOn=on;preview.set(on,l==null?null:l.live(log));
 }
 /** The white balance that is set: "" for the user's own, else Sony's name and kelvin, as in LookFile.White.key(). */
 private volatile String white="";
 /** The one that belongs there now. "?": the user has to choose one first, because finished RAW tables only exist for fixed ones. */
 private String wish(){
    Looks.Look l=looks.now;if(!looks.ready)return white;
    if(l!=null&&l.file.white>0)return "color-temp,"+l.file.white;
    if(!plan.lut||!plan.raw||one||l==null||l.file.noRaw!=null)return "";
    String k=screen.rawWhite();return l.file.find(k)!=null?k:"?";
 }
 private boolean whiter(){return !wish().equals(white);}
 /** The table for the next RAW, or null. */
 LookFile.White table(){Looks.Look l=looks.now;return l==null?null:l.file.find(white);}
 /** An undeveloped photo gets the white balance of a later one, so no photo is taken with another one until all are developed. */
 private boolean developed(){return !flying&&flyingRaw==null&&!storing&&!saving&&(five==null||five.idle());}
 private void white(){
    String w=wish();
    if(w.equals("?"))try{
       // Already on a fixed one: no question.
       LookFile.White is=looks.now.file.table(own.mode(),own.kelvin());
       if(is==null){screen.askWhite(own.mode());return;}
       w=is.key();screen.rawWhite(w);log.mark("WHITE stays at "+w);
    }catch(Exception e){log.mark("WHITE "+Trace.why(e));screen.askWhite("");return;}
    int c=w.indexOf(',');boolean ok=c<0?own.own():own.white(w.substring(0,c),Integer.parseInt(w.substring(c+1)));
    if(!ok)screen.notice(c<0?"CHECK YOUR WHITE BALANCE":"WHITE BALANCE NOT SET");
    white=w;screen.whiter();tell();
 }
 /** For the setup: whether RAW-LUT would have to ask for a white balance with the look in use. */
 boolean asks(){
    Looks.Look l=looks.now;if(!armed||!looks.ready||l==null||l.file.white>0||l.file.noRaw!=null)return false;
    try{return l.file.table(own.mode(),own.kelvin())==null;}catch(Exception e){return true;}
 }
 /** A press fires at once. The screen says WAIT for as long as this is false. Any thread. */
 boolean open(){
    if(!armed||done||leave||whiter())return false;
    if(one)return !full();
    Order v=five;return v!=null&&v.open()&&!focusLater();
 }
 /** Not ready, but in a moment without anybody doing anything: a press now is taken then. */
 private boolean soon(){
    if(!armed||done||leave)return false;String w=wish();if(!w.equals(white))return !w.equals("?")&&developed();
    Order v=five;return !one&&v!=null&&(v.soon()||v.open());
 }
 /** With a focus motor the focus waits for the end of a save. */
 private boolean focusLater(){return storing&&(refocus||!focusing&&!screen.manualFocus());}
 /** The button is half pressed. A finger that just stays there does not hold back everything for ever. */
 boolean about(){return half&&now()-halfAt<5000;}
 /** When the shutter opened for the first time after the last photo. For a moment after that the next press is likely (Probe 0.88). */
 volatile long openAt;private long openFor;
 final Object mouth=new Object();private boolean told;private long shutAt;
 /** Tells the screen whether a press fires. Any thread. */
 void tell(){
    synchronized(mouth){
       boolean o=open();
       if(o!=told){
          told=o;long t=now();if(o&&openFor!=pressedAt){openFor=pressedAt;openAt=t;}
          if(o)log.line("OPEN"+(shutAt==0?"":" again, closed for ms="+(t-shutAt))+" waiting="+waiting);else shutAt=t;
       }
    }
    screen.sign();screen.awake((armed||done)&&!cleaned&&!quiet());
 }
 /** The shutter button, on the screen's thread. t: when it was pressed. A press without room is dropped, not taken later. */
 void ask(long t){
    if(leave||done)return;
    long late=now()-t;
    if(!armed||!looks.ready){log.line("FREE press ignored, still starting");return;}
    if(wish().equals("?")){screen.notice("CHOOSE A WHITE BALANCE FIRST");return;}
    if(pressed!=0||!open()&&!soon()){log.line("FREE press ignored, "+(flying?"a photo is being taken":full()?"no room":"not ready")+" / waiting="+waiting+" heard after ms="+late);return;}
    if(!cardRoom){screen.notice("CARD FULL");log.line("FREE press ignored, card full");return;}
    if(screen.exposure()<0){screen.notice("BULB does not work in this app yet");return;}
    pressedIn=(open()?"ready":doing)+(storing?", save":"")+(pieces!=null&&pieces.busy()?", look":"");
    pressed=t;Preview v=preview;if(v!=null)v.refresh("at the full press");h.removeCallbacks(pump);h.postAtFrontOfQueue(pump);
    log.line("FREE press heard after ms="+late+" during "+pressedIn+" since ready="+(t-readyAt)+" waiting="+waiting);
 }
 private final Runnable pump=new Runnable(){public void run(){pump();}};
 void nudge(){again(0);}
 /** One pump in the queue at a time. */
 void again(long ms){
    h.removeCallbacks(pump);h.postDelayed(pump,ms);
    // The press may have put its own in the queue just before this one took it out.
    if(ms>0&&pressed!=0)h.postAtFrontOfQueue(pump);
 }
 void tally(){Order v=five;waiting=v!=null?v.count():flyingRaw!=null||saving?1:0;screen.changed();}
 /** Does one thing, then queues itself again, so a press always comes in between. */
 private void pump(){
    synchronized(access){
       if(done||cleaned||stopped||removed||!armed)return;
       if(one&&flying)return;
       try{
          working=true;
          if(landed){landed=false;h.removeCallbacks(timeout);h.removeCallbacks(cancel);cancel.run();log.beat();watch.extra=0;tally();}
          if(!storing&&sideError!=null){Throwable t=sideError;sideError=null;throw t;}
          dress();
          if(!leave&&developed()&&whiter())white();
          if(take())return;
          if(!flying&&!storing&&flyingRaw==null&&!fired){
             if(refocus){refocus=false;if(half){if(focusing)cam.cancelAutoFocus();letGo=false;aim();}tell();}
             else if(letGo&&!half&&focusing&&(five==null||five.idle()))unfocus();
             if(kept){kept=false;screen.settle();}
          }
          if(five!=null){five.step();return;}
          // One photo at a time.
          if(flying||saving||flyingRaw!=null)idle(40);else if(leave)finish();else idle(100);
       }catch(Throwable t){error(t);}
       finally{doing="nothing";}
    }
 }
 /** Takes the press that waits, when it can be taken. True when there was one that is settled now. */
 private boolean take()throws Exception{
    long p=pressed;if(p==0)return false;
    long age=now()-p;
    if(!leave&&!open()&&soon()&&age<=LATE)return false;
    // The look must be off the live view first, or the JPEG would keep it.
    if(!leave&&open()&&age<=LATE&&preview!=null&&!preview.clear())return false;
    if(leave||!open()||age>LATE){
       pressed=0;if(preview!=null)preview.refresh("after a press that was dropped");log.line("FREE press dropped, "+(leave?"leaving":open()?"too late":"not ready any more")+" ms="+age);tell();again(0);return true;
    }
    pressedAt=p;snap();pressed=0;again(0);return true;
 }
 /** Work that must never be in the way of a press: reading another look, and looking for the saved files on the card. */
 void idle(long ms){
    working=flying||storing||saving||five!=null&&!five.idle();
    if(looks.unsettled()&&!half&&pressed==0&&!flying){
       if(!looks.settle()){screen.notice("THIS LOOK FILE IS DAMAGED");screen.changed();}
       again(50);
    }
    else if((raw==null||raw.dead())&&(five==null||five.idle())&&!half&&pressed==0&&!flying&&!storing&&!saving&&unchecked()&&now()-Math.max(pressedAt,halfAt)>1500){
       long t=now();look();long took=now()-t;if(took>30)log.line("CHECK of the card ms="+took);again(200);
    }else if(five!=null&&!five.idle()||flying||saving||flyingRaw!=null||storing||unchecked()||raw!=null&&raw.left()>0)again(ms);
 }
 /** The dials wait: a photo is being taken or saved. */
 private boolean kept;
 private void snap()throws Exception{
    if(trouble&&quiet())trouble=false;
    int n=shots+1;stage="Photo "+n;log.beat();
    screen.shutter(true,true);kept=true;shotLook=looks.now;shotTable=table();shotWorn=preview!=null&&preview.worn();
    if(!focusing&&!storing)try{aim();letGo=true;}catch(Exception e){log.line("Focus "+Trace.why(e));}
    log.line("FREE photo "+n+" press to request ms="+(now()-pressedAt)+(shots>0?" between requests ms="+(now()-requested):"")+" look="+(pieces!=null&&pieces.busy())+" save since ms="+(savingAt==0?-1:now()-savingAt)+" held focus="+focusing);
    if(five!=null)five.give();
    request();
 }
 /** Asks Sony for one photo. A long exposure gets more time before it counts as missing. */
 private void request()throws Exception{
    int open=screen.exposure(),extra=Math.max(0,open)*5/2;watch.extra=extra;
    requested=now();status=-1;fired=true;pending=true;synchronized(gate){flying=true;}
    nativeShot.invoke(ex);
    log.line("FREE request call ms="+(now()-requested)+" live view restarted before ms="+(requested-liveAt)+" half="+half+" exposure="+open);log.flush();
    h.postDelayed(cancel,3000+Math.max(0,open));h.postDelayed(timeout,10000+extra);
    tally();tell();
 }
 private final Runnable cancel=new Runnable(){public void run(){
    if(pending&&ex!=null){
       pending=false;
       try{call(ex,"cancelTakePicture");}catch(Throwable t){releaseFailed=true;log.line("Release "+Trace.why(t));}
    }
 }};
 /** No photo came. The ones that wait are finished, then the camera is opened again, so nothing is left half done. */
 private final Runnable timeout=new Runnable(){public void run(){
    synchronized(access){
       if(!flying||done||cleaned)return;
       log.mark("FREE no photo "+(shots+1)+" status="+status);
       h.removeCallbacks(timeout);h.removeCallbacks(cancel);cancel.run();
       synchronized(gate){flying=false;}fired=false;missed=true;leave=true;again=true;if(preview!=null)preview.refresh("no photo");tell();
       screen.notice("NO PHOTO, RESTARTING");again(0);
    }
 }};
 /** Sony reports a shot when its shutter has fired. */
 private void exposed(int code){
    long t=now();status=code;
    log.mark("SHUTTER photo "+(shots+1)+" status="+code+" press to exposure ms="+(t-pressedAt)+" / app ms="+(requested-pressedAt)+" camera ms="+(t-requested)+" / pressed during "+pressedIn);
    // Cancelled or refused: no need to wait the full time for a photo that will not come.
    if(code!=0&&flying)h.postDelayed(timeout,1500);else if(!one)sweep();
 }
 /** The shutter of the photo that is on its way has fired. */
 boolean shut(){return flying&&status==0;}
 /** Java stops the whole app for 50 to 95 ms when it cleans up its memory, whenever that is full. So the app does it itself, right after a
     shutter, when no press can come for half a second (Probe 0.91 to 0.95). */
 private long madeAt;private int sweeps,theirs;
 private void sweep(){
    int made=Debug.getGlobalAllocSize(),count=Debug.getGlobalGcInvocationCount();Runtime j=Runtime.getRuntime();
    // This counter leaves out the app's own clean-ups.
    if(count!=theirs){theirs=count;madeAt=made;}
    long kb=(made-madeAt)/1024,free=j.freeMemory()/1024;Order v=five;
    if(!(kb>1000||kb>300&&free<400)||v==null||v.tight())return;
    madeAt=made;final int n=++sweeps;log.line("SWEEP "+n+" new kB="+kb+" free="+free+" by Java="+count);
    new Thread("UmbraSweep"){public void run(){long t=now();System.gc();log.line("SWEEP "+n+" ms="+(now()-t));}}.start();
 }
 private final Object gate=new Object();private volatile boolean landed;
 /** After closing gave up waiting. */
 private boolean over;
 private void arrived(Object raw){
    if(raw==null)return;
    if(!one){
       // Never waits for the camera's thread: that one may be closing and waiting for this photo.
       synchronized(gate){
          if(over||!flying||cleaned){release(raw,true);return;}
          shots++;log.line("RAW photo "+shots+" ms="+(now()-requested));
          // The camera's thread may be looking right now, so the photo itself is shown last. In 0.11 it was first, and its look was missing once.
          flyingLook=looks.take(shotLook);flyingTable=shotTable;flyingWorn=shotWorn;landed=true;flyingRaw=raw;flying=false;gate.notifyAll();
       }
       // Whatever the live view shows from now on does not get into this photo any more (Probe 0.95).
       Preview v=preview;if(v!=null)v.refresh("when the photo arrived");
       again(0);return;
    }
    synchronized(access){
       if(cleaned||!fired||!flying){release(raw,true);return;}
       h.removeCallbacks(timeout);shots++;log.beat();watch.extra=0;
       log.line("RAW photo "+shots+" ms="+(now()-requested));
       flyingRaw=raw;flying=false;withRaw();
    }
 }
 Object scale(Object from,int w,int h)throws Exception{
    Object f=cls(G+"imagefilter.ScaleImageFilter").newInstance();long t=now();
    try{
       f.getClass().getMethod("setDestSize",Integer.TYPE,Integer.TYPE).invoke(f,w,h);
       f.getClass().getMethod("setSource",cls(IMAGE),Boolean.TYPE).invoke(f,from,false);
       if(!Boolean.TRUE.equals(call(f,"execute")))throw new IllegalStateException("Scaling refused");
       Object o=call(f,"getOutput");if(o==null)throw new IllegalStateException("No scaled picture");
       log.line("SCALED to "+w+"x"+h+" ms="+(now()-t));return o;
    }finally{release(f,false);}
 }
 /** Sony's own developing. */
 Object make(Object raw,boolean give,boolean keepRaw)throws Exception{
    if(!Boolean.TRUE.equals(call(raw,"isValid")))throw new IllegalStateException("Invalid RAW");
    Object filter=cls(DEV).newInstance();
    try{
       if(keepRaw){
          filter.getClass().getMethod("setRawFileStoreEnabled",Boolean.TYPE).invoke(filter,true);
          log.line("RAWFILE enabled="+call(filter,"isRawFileStoreEnabled"));
       }
       filter.getClass().getMethod("setSource",cls(RAW),Boolean.TYPE).invoke(filter,raw,give);
       long t=now();
       if(!Boolean.TRUE.equals(call(filter,"execute")))throw new IllegalStateException("Developing refused");
       Object image=call(filter,"getOutput");
       if(image==null)throw new IllegalStateException("No developed photo");
       width=(Integer)call(image,"getWidth");height=(Integer)call(image,"getHeight");
       log.line("DEVELOPED "+width+"x"+height+" ms="+(now()-t));
       return image;
    }finally{release(filter,false);}
 }
 /** The memory for waiting photos and their look, or null for one at a time. */
 private volatile Pieces pieces;
 /** Before the first photo, with all three areas free. */
 private void reserve()throws Exception{
    Pieces p=null;boolean lut=raw!=null&&raw.look!=null;
    try{p=new Pieces(dir(),ex,log);p.prepare();if(raw!=null)raw.start(p);p.blocks();five=lut?new Solo(this,p):new Five(this,p);pieces=p;log.mark("ORDER six quick photos, "+plan);}
    catch(Throwable e){five=null;if(p!=null)p.close();log.mark("ORDER one at a time. No memory for waiting photos "+Trace.why(e));
       // An area that something else left taken stays taken until the camera has no power. Without it, opening again for RAW fails too:
       // live view does not start (0.14 after Probe 0.84).
       boolean taken=(""+e.getMessage()).startsWith("No room for");
       if(raw==null){one=true;shortOf="ONE AT A TIME: TAKE THE BATTERY OUT BRIEFLY";}
       else if(taken)noArea();else simpler("no small pieces");}
 }
 /** Another size than L in 3:2 cannot wait or get a look. This photo is saved as it is, then the camera opens again for one at a time. */
 void odd(int n,Object image,Looks.Look l,Throwable e)throws Exception{
    plain(n,e);try{hand(image,"photo "+n+" without look",false,n);}finally{looks.done(l);}simpler("photos of another size");
 }
 /** Finishes the photos and opens the camera again. */
 void reopen(String why){log.mark("REOPEN "+why);leave=true;again=true;screen.changed();}
 /** Something went wrong on another thread. */
 volatile Throwable sideError;
 void plain(int n,Throwable e){
    plain++;log.mark("LUT FAILED photo "+n+" "+Trace.why(e)+" / saving it as it is");
    screen.notice(width==6000&&height==4000?"PHOTO "+n+" SAVED WITHOUT LOOK":"NO LOOK: SET JPEG TO L AND 3:2");
 }
 void hand(Object image,String what,boolean both)throws Exception{hand(image,what,both,0);}
 /** both: Sony writes the RAW too. n: the photo whose RAW the app writes itself, or 0. */
 void hand(Object image,String what,boolean both,int n)throws Exception{
    log.mark("BEGIN storeImage "+what);
    Save s=new Save();s.at=now();s.raw=both;s.n=n;s.what=what;s.w=(Integer)call(image,"getWidth");s.h=(Integer)call(image,"getHeight");
    Method store=cls(SEQ).getMethod("storeImage",cls(IMAGE),Boolean.TYPE);
    RawOut r=raw;boolean ok=false;
    try{
       if(r==null){savingAt=now();store.invoke(sequence,image,true);}
       else{r.pause(true);synchronized(r.turn){savingAt=now();store.invoke(sequence,image,true);}}
       ok=true;
    }finally{savingAt=0;if(r!=null){r.pause(false);if(!ok&&n>0)r.jpeg(n,null);}release(image,true);}
    log.mark("END storeImage "+what+" ms="+(now()-s.at));
    synchronized(saves){saves.add(s);}
    room();
 }

 // JPEG and RAW together: one photo at a time, everything inside Sony's callback, as proven in 0.29 to 0.55.
 private volatile boolean saving;
 private void withRaw(){
    Object raw=flyingRaw,image=null;boolean ok=false;Looks.Look l=looks.take(shotLook);
    saving=true;tally();tell();
    try{
       working=true;
       image=make(raw,true,plan.raw);raw=null;flyingRaw=null;
       l=looks.ready(l);boolean gold=l!=null&&grade(image,shots,l);
       if(removed)throw new java.io.IOException("Card removed");
       Object mine=image;image=null;hand(mine,"photo "+shots+(gold?" with "+l.name:" without look")+(plan.raw?" + RAW":""),plan.raw);
       ok=true;
    }catch(Throwable t){
       // Still here: its one save was not asked for yet, because image is empty from before that call on. After one that failed there is no
       // second one, it could be one too many.
       if(image!=null&&!removed)try{Object mine=image;image=null;hand(mine,"photo "+shots+" as it is after an error",plan.raw);}catch(Throwable e){log.mark("Last photo "+Trace.why(e));}
       error(t);
    }
    finally{release(image,true);release(raw,true);flyingRaw=null;looks.done(l);}
    if(ok)h.post(new Runnable(){public void run(){afterRaw();}});
 }
 private void afterRaw(){
    synchronized(access){
       if(done||cleaned)return;
       try{
          h.removeCallbacks(cancel);cancel.run();
          if(stopped||removed)return;
          if(!leave){
             lock(false);
             if(focusing&&!half)unfocus();
             cam.startPreview();liveAt=now();if(preview!=null)preview.refresh("after the photo");
          }
          fired=false;screen.shutter(false,false);h.post(rawSaved);
       }catch(Throwable t){error(t);}
    }
 }
 /** The next photo waits until both files are complete on the card. */
 private final Runnable rawSaved=new Runnable(){public void run(){
    if(done||cleaned||stopped)return;
    working=true;
    // The raw stays in the camera's only place for one until its file is written. The JPEG does not need that place.
    boolean go=!look()||removed;
    // Only for the one photo: with an older JPEG still open, the RAW found would be the older one.
    boolean alone;synchronized(saves){alone=saves.size()==1;}
    if(!go&&plan.raw&&alone)try{String s;synchronized(checkCard){s=checkCard.rawDone();}if(s!=null){go=true;log.line("RAW file complete first, "+s+" ms="+(now()-requested));}}catch(Exception e){log.line("RAW file "+Trace.why(e));}
    if(!go){log.beat();h.postDelayed(this,40);return;}
    saving=false;readyAt=now();log.mark("FREE ready again ms="+(readyAt-requested)+(plan.raw?" with RAW":" one at a time"));screen.settle();kept=false;tally();tell();again(0);
 }};
 private boolean grade(Object image,int n,Looks.Look l){
    long t=now();
    try{log.mark("BEGIN Full LUT photo "+n);PackedLut.apply(image,dir(),ex,log,this,l.table(),true);log.mark("Full LUT ms="+(now()-t));return true;}
    catch(Throwable e){plain(n,e);return false;}
 }

 // The files on the card.
 private volatile boolean cardRoom=true;
 /** Free space in MB. Below a safe margin no photo is taken, because every promised save must be possible. */
 private long room(){
    try{
       StatFs f=new StatFs(sd.root.getPath());long mb=(long)f.getAvailableBlocks()*f.getBlockSize()>>20;
       cardRoom=mb>=(plan.raw?300:120);return mb;
    }catch(RuntimeException e){return -1;}
 }
 private static final class Save{int w,h,n;long at,seen;boolean raw;String key,what;}
 private final java.util.LinkedList<Save> saves=new java.util.LinkedList<Save>();
 private boolean unchecked(){synchronized(saves){return !saves.isEmpty();}}
 /** When the last look at the card ended. Guarded by checkCard. */
 private long lookedAt;
 int lost;
 /** Looks for the oldest photo that is not confirmed on the card yet. True while there are any. */
 boolean look(){
    synchronized(checkCard){
       Save s;synchronized(saves){s=saves.peek();}
       if(s==null||removed)return false;
       // Only time in which the card is really looked at counts. A half press or a long exposure can keep everybody away from it.
       if(s.seen==0||now()-lookedAt>1000)s.seen=now();
       long age=now()-s.seen;
       try{
          if(s.key==null){
             String key=checkCard.verify(s.w,s.h);
             if(key!=null){s.key=key;log.line("CHECKED DCIM/"+key+" "+checkCard.size+" bytes, "+s.what);checkCard.advance(key);}
             else if(age>15000)confirmed(s,false);
          }
          if(s.key!=null){
             if(!s.raw)confirmed(s,true);
             else{
                String arw=checkCard.raw(s.key);
                if(arw!=null){log.line("CHECKED RAW "+arw);confirmed(s,true);}
                else if(age>25000){trouble=true;screen.notice("RAW FILE MISSING");confirmed(s,true);}
             }
          }
       }catch(Exception e){checkCard.reason=Trace.why(e);if(age>25000)confirmed(s,false);}
       lookedAt=now();
       return unchecked();
    }
 }
 private void confirmed(Save s,boolean ok){
    RawOut r=raw;if(r!=null&&s.n>0)r.jpeg(s.n,ok?new File(checkCard.dcim,s.key):null);
    synchronized(saves){saves.remove(s);}
    if(!ok){lost++;trouble=true;log.mark("NOT CONFIRMED "+s.what+" / "+checkCard.last+" "+checkCard.reason);screen.notice("NOT FOUND ON CARD: "+s.what.toUpperCase(java.util.Locale.US));checkCard.skip();}
    tell();
 }

 // Closing.
 void release(Object item,boolean validOnly){
    if(item==null)return;
    try{if(!validOnly||Boolean.TRUE.equals(call(item,"isValid")))call(item,"release");}
    catch(Throwable t){log.line("Release "+item.getClass().getName()+" / "+Trace.why(t));}
 }
 private void error(Throwable t){
    java.io.StringWriter w=new java.io.StringWriter();t.printStackTrace(new java.io.PrintWriter(w));
    log.line("ERROR at "+stage+"\r\n"+w);
    if(!armed&&stage.equals("Live view"))noArea();
    else if(!armed&&stage.equals("Register"))fail("The camera refused","Close the app. Set Drive Mode to Single Shooting, HDR off and the mode dial to P, A, S or M. Then open the app again.");
    else fail("Stopped",stage+" / "+Trace.why(t));
 }
 /** The looks could not be loaded. Any thread. */
 void unusable(){h.post(new Runnable(){public void run(){synchronized(access){fail("Not enough memory for the look","Take the battery out for a few seconds, then open the app again.");}}});}
 private void noArea(){fail("The camera's image memory is taken","Take the battery out for a few seconds, then open the app again. Your settings are fine.");}
 private void fail(String caption,String message){failed=true;again=false;end(caption,message);}
 void finish(){
    // The names of the RAW files come from the finished JPEGs.
    // After an error, photos are left that only the closing saves. Their RAWs wait for those JPEGs, so waiting here would be for nothing.
    int n=raw==null||five!=null&&five.stays()?0:raw.left();
    if(n>0){
       if(n!=leftLast){leftLast=n;leftAt=now();screen.changed();}
       if(now()-leftAt<30000&&!removed){log.beat();again(60);return;}
       log.mark("RAW files not finished="+n);
    }
    end("Closing",shots+" photos"+(plain>0?", "+plain+" without look":""));}
 private int leftLast=-1;private long leftAt;
 private void end(String caption,String message){
    if(done)return;
    done=true;ready=false;pressed=0;tell();
    log.mark("RESULT "+caption+" / "+message+" / photos="+shots+" without look="+plain+" missed="+missed);
    phase(caption,message);
    h.post(cleanup);
 }
 final Runnable cleanup=new Runnable(){public void run(){
    synchronized(access){
       if(cleaned)return;
       // One at a time, the photo comes in on this thread. So the closing comes back until it is here and saved.
       if(one&&flying&&!removed&&now()<due()){h.removeCallbacks(this);h.postDelayed(this,20);return;}
       armed=false;
       try{screen.closing();}catch(Throwable t){log.mark("CLOSING the view "+Trace.why(t));}
       closeCamera();cleaned=true;
       log.mark("Camera closed");
       screen.closed(Shooter.this);
    }
 }};
 /** Until when a photo that was asked for can still come, its exposure included. 0: the camera refused it. */
 private long due(){return status>0?0:requested+3000+watch.extra;}
 /** For a pause by the camera: how long a photo that was asked for may still take, its save included, in ms. */
 int flight(){return flying?(int)Math.max(0,due()-now())+3000:0;}
 /** Everything still held when the camera has to close early. Nothing Sony was promised is left out if it can be saved. */
 private void rescue(){
    h.removeCallbacks(pump);h.removeCallbacks(rawSaved);
    // A photo that was just asked for still comes, and its save is promised. This was missing until 0.10.
    synchronized(gate){
       long t=now();
       while(!one&&flying&&!removed&&now()<Math.max(t+3000,due()))try{gate.wait(100);}catch(InterruptedException e){break;}
       if(flying)log.mark("RESCUE photo "+(shots+1)+" did not come");else if(landed)log.mark("RESCUE waited for photo "+shots+" ms="+(now()-t));
       over=true;
       // The exposure is over. From here on the watch waits its normal time again. The beat comes first, or the watch could close the app right here.
       if(watch!=null){log.beat();watch.extra=0;}
    }
    if(five!=null){five.rescue();waiting=0;working=false;return;}
    // Only after an error with one photo at a time. Its promised save is still made.
    if(flyingRaw!=null){
       Object r=flyingRaw;flyingRaw=null;
       if(removed)release(r,true);else try{hand(make(r,true,false),"photo "+shots+" without look, on closing",false);}catch(Throwable t){log.line("Last photo "+Trace.why(t));}
    }
    waiting=0;working=false;
 }
 /** A step of closing failed. The next ones still have to give the camera back. */
 private void broke(String step,Throwable t){releaseFailed=true;log.mark("CLOSING "+step+" failed "+Trace.why(t));}
 private void closeCamera(){
    // The process does not end before the threads that may still work on photos. Those of raw and pieces are looked after in their close().
    try{rescue();}catch(Throwable t){waiting=0;working=false;if(five!=null)Leftover.hold((Object[])five.threads());broke("the photos",t);}
    // Every photo is handed to Sony and seen on the card before the camera is closed.
    try{for(long end=now()+25000;!removed&&now()<end&&checkCard!=null&&look();){log.beat();SystemClock.sleep(100);}}catch(Throwable t){broke("the check of the card",t);}
    if(raw!=null)try{raw.close();}catch(Throwable t){broke("the RAW files",t);}
    if(raw!=null)PackedLut.spare=24000;raw=null;
    if(pieces!=null)try{pieces.close();}catch(Throwable t){broke("the image memory",t);}
    pieces=null;
    h.removeCallbacks(timeout);h.removeCallbacks(cancel);cancel.run();
    if(focusing&&cam!=null)try{cam.cancelAutoFocus();focusing=false;}catch(Throwable t){log.line("AF release "+Trace.why(t));}
    if(registered)try{cls(SEQ).getMethod("setShutterSequenceCallback",cb).invoke(sequence,new Object[]{null});}catch(Throwable t){releaseFailed=true;log.line("Detach callback "+Trace.why(t));}
    registered=false;callback=null;
    if(shutterListener!=null&&ex!=null)try{cls(EX).getMethod("setShutterListener",cls(EX+"$ShutterListener")).invoke(ex,new Object[]{null});}catch(Throwable ignored){}
    shutterListener=null;
    if(preview!=null)try{preview.close();}catch(Throwable t){broke("the live view",t);}
    preview=null;Debug.stopAllocCounting();
    if(cam!=null)try{cam.stopPreview();}catch(Exception ignored){}
    if(own!=null)try{own.restore();if(own.problem)screen.notice("CHECK YOUR WHITE BALANCE");if(own.drive)screen.notice("CHECK YOUR DRIVE MODE");}catch(Throwable t){broke("your settings",t);}
    own=null;
    if(sequence!=null){String s=new ExitLock().close(sequence);sequence=null;log.line(s);if(s.contains("failed"))releaseFailed=true;}
    if(ex!=null)try{call(ex,"release");}catch(Throwable t){releaseFailed=true;log.line("Camera release "+Trace.why(t));}
    ex=null;cam=null;if(events!=null)events.quit();events=null;
    // Failed once when the camera closed 0.4 by itself. So it is tried more than once.
    for(int i=1;sharing;i++)try{share(0);sharing=false;if(i>1)log.mark("SHARING mode set back at try "+i);}
    catch(Throwable t){log.mark("Sharing mode not set back, try "+i+" "+Trace.why(t));if(i==6){releaseFailed=true;break;}SystemClock.sleep(200);}
    if(releaseFailed){again=false;failed=true;phase("Switch the camera off and on","It did not close cleanly. Your saved photos are safe.");}
 }
}
