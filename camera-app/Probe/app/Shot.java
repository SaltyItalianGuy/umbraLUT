// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import android.hardware.Camera;
import android.os.*;
import android.util.Pair;
import android.view.SurfaceHolder;
import java.io.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.*;

/** One opening of the camera, and one photo at a time, in the order of umbraLUT (app/Shooter.java). Sony's software is only called on the
    camera's thread. That thread also hears the photo arrive, and develops and saves it inside Sony's callback, as Shooter does. The test
    waits on the stage's thread, so a photo that is on its way while the camera has to close still arrives and gets its save.
    Whoever opens it closes it in a finally. */
final class Shot {
 /** Between developing and saving. The memory of the photo is only open here. */
 interface Step{void run(Chip photo)throws Throwable;}
 /** After the photo is on the card, at least this long until the next one. */
 private static final long PAUSE=3000;
 /** Longer exposures would not be finished when the camera is switched off: it waits 8 s for the app. */
 private static final int LONGEST=500;
 private static final long ROOM=120L<<20;
 /** A photo was asked for and got no save. Nothing else is shot in this process. */
 private static boolean broken;
 private final Kit k;private final boolean six;
 /** Set it before open(). Sony then tells when the live view has started. */
 boolean listen;
 private HandlerThread thread;private Handler h;private String map;private boolean closed;
 // Only on the camera's thread.
 Object ex;Camera cam;private Object sequence,callback,shutter,preview;private OwnSettings own;private Method nativeShot,store;
 private boolean registered,sharing,focusing,pending,unclean;
 /** What Sony answered when it refused to work with the owner's settings, or null. taken: it took the plain ones. */
 volatile String refused;volatile boolean taken;
 /** Drive mode, noise reduction and so on, as the owner had set them. */
 volatile String found;
 /** The live view was asked for, and Sony said that it runs. */
 volatile long liveAt,previewAt;volatile int previews;

 Shot(Kit k,boolean six){this.k=k;this.six=six;}
 private static long now(){return Shooter.now();}
 /** Runs it on the camera's thread and waits, without a limit: the guard sees when it hangs. */
 <T> T on(Callable<T> c)throws Exception{
    FutureTask<T> f=new FutureTask<T>(c);
    if(!h.post(f))throw new IllegalStateException("The camera's thread has ended");
    for(;;)try{T r=f.get();k.beat();return r;}
    catch(InterruptedException ignored){}
    catch(ExecutionException e){Throwable t=e.getCause();if(t instanceof Exception)throw (Exception)t;throw (Error)t;}
 }
 /** A record that must never stop what it announces. */
 private void mark(String s){try{k.step(s);}catch(Throwable e){k.log.mark("JOURNAL "+Trace.why(e));}}

 // Opening.
 void open()throws Exception{
    k.need(k.card.root!=null,"No card");
    map=SonyMap.detect(k.log,Body.model());
    k.need(map!=null&&map.contains("_PictureEffectPlus_00_"),"No memory table that the app knows");
    final SurfaceHolder place=k.surface();
    thread=new HandlerThread("ProbeCamera",android.os.Process.THREAD_PRIORITY_DEFAULT);thread.start();h=new Handler(thread.getLooper());
    on(new Callable<Object>(){public Object call()throws Exception{start(place);return null;}});
 }
 private long lap;private StringBuilder laps;
 private void lap(String s){long t=now();laps.append(' ').append(s).append('=').append(t-lap);lap=t;}
 private void start(SurfaceHolder place)throws Exception{
    laps=new StringBuilder();
    Class<?> ce=Shooter.cls(Shooter.EX),opt=Shooter.cls(Shooter.EX+"$OpenOptions"),cs=Shooter.cls(Shooter.SEQ),cb=Shooter.cls(Shooter.SEQ+"$ShutterSequenceCallback");
    // Everything that the save needs is looked up before anything is promised.
    nativeShot=ce.getMethod("burstableTakePicture");store=cs.getMethod("storeImage",Shooter.cls(Shooter.IMAGE),Boolean.TYPE);
    k.step("open");lap=now();
    Object settings=opt.newInstance();
    try{opt.getMethod("setInheritSetting",Boolean.TYPE).invoke(settings,true);}catch(Exception ignored){}
    try{opt.getMethod("setRecordingMode",Integer.TYPE).invoke(settings,0);}catch(Exception ignored){}
    opt.getMethod("setTargetMedia",String.class).invoke(settings,k.card.mediaId);
    ex=ce.getMethod("open",Integer.TYPE,opt).invoke(null,0,settings);
    cam=(Camera)Shooter.call(ex,"getNormalCamera");
    cam.setPreviewDisplay(place);
    watch(ce);lap("open");
    own=new OwnSettings(ex,cam,k.log);own.simulated=Mapped.simulated();own.left(k.screen.getSharedPreferences("umbra",0));
    found=own.all();own.single();lap("settings");
    k.step("sequence");
    sequence=cs.getMethod("open",ce).invoke(null,ex);
    if(sequence==null)throw new IllegalStateException("No sequence");
    lap("sequence");
    if(six){k.step("sharing");sharing=true;share(1);}
    callback=Proxy.newProxyInstance(Shot.class.getClassLoader(),new Class<?>[]{cb},new InvocationHandler(){
       public Object invoke(Object o,Method m,Object[] a){
          if(!m.getName().equals("onShutterSequence"))return Shooter.identity(o,m,a);
          if(o==callback&&a!=null)arrived(a[0]);
          return null;
       }
    });
    k.step("register");
    Method register=cs.getMethod("setShutterSequenceCallback",cb,Shooter.cls(Shooter.SEQ+"$Options"));
    try{register.invoke(sequence,callback,options());}
    catch(InvocationTargetException e){
       refused=Trace.why(e);k.log.mark("REFUSED "+refused+own.all());
       try{if(!own.plain())throw e;register.invoke(sequence,callback,options());taken=true;k.log.mark("ACCEPTED without HDR and multi frame noise reduction");}
       catch(InvocationTargetException still){throw new Fail("The camera refused. Set Drive Mode to Single Shooting, HDR off and the dial to P, A, S or M. "+Trace.why(still));}
    }
    registered=true;lap("register");
    lock(false);
    k.step("startPreview");live();lap("startPreview");
    k.put("open_ms",laps.toString().trim());own.report();
 }
 private Object options()throws Exception{
    Class<?> type=Shooter.cls(Shooter.SEQ+"$Options");Object o=type.newInstance();
    Method text=type.getMethod("setOption",String.class,String.class),flag=type.getMethod("setOption",String.class,Boolean.TYPE),count=type.getMethod("setOption",String.class,Integer.TYPE);
    String use=six?Modes.layout(Body.model(),map,k.libs()):map;
    text.invoke(o,"MEMORY_MAP_FILE",use);
    if(six)flag.invoke(o,"INTERIM_PRE_REVIEW_ENABLED",true);
    count.invoke(o,"EXPOSURE_COUNT",1);count.invoke(o,"RECORD_COUNT",1);
    flag.invoke(o,"AUTO_RELEASE_LOCK_ENABLED",true);
    k.log.line("LAYOUT "+use+" saves=1");
    return o;
 }
 private void lock(boolean v)throws Exception{Shooter.cls(Shooter.SEQ).getMethod("setReleaseLock",Boolean.TYPE).invoke(sequence,v);}
 private void share(int policy)throws Exception{
    Shooter.cls(Shooter.HW+"MemoryMapConfig").getMethod("setAllocationPolicy",Integer.TYPE).invoke(null,policy);
    k.log.mark("SHARING mode set to "+policy);
 }
 void live(){previewAt=0;liveAt=now();cam.startPreview();}
 private void watch(Class<?> ce)throws Exception{
    Class<?> type=Shooter.cls(Shooter.EX+"$ShutterListener");
    shutter=Proxy.newProxyInstance(Shot.class.getClassLoader(),new Class<?>[]{type},new InvocationHandler(){
       public Object invoke(Object o,Method m,Object[] a){
          if(!m.getName().equals("onShutter"))return Shooter.identity(o,m,a);
          shutAt=now();status=(Integer)a[0];k.log.mark("SHUTTER status="+status+" ms="+(shutAt-requested));
          return null;
       }
    });
    ce.getMethod("setShutterListener",type).invoke(ex,shutter);
    cam.setErrorCallback(new Camera.ErrorCallback(){public void onError(int code,Camera c){k.log.mark("Camera error "+code);}});
    if(listen)listen();
 }
 /** Sony tells when the live view has started. New here, L2 tries it first. */
 void listen()throws Exception{
    Class<?> type;try{type=Shooter.cls(Shooter.EX+"$PreviewStartListener");}catch(ClassNotFoundException e){throw new Fail("This camera has no PreviewStartListener");}
    preview=Proxy.newProxyInstance(Shot.class.getClassLoader(),new Class<?>[]{type},new InvocationHandler(){
       public Object invoke(Object o,Method m,Object[] a){
          if(m.getDeclaringClass()==Object.class)return Shooter.identity(o,m,a);
          previewAt=now();previews++;k.log.line("PREVIEW started ms="+(previewAt-liveAt));return null;
       }
    });
    Shooter.cls(Shooter.EX).getMethod("setPreviewStartListener",type).invoke(ex,preview);
 }
 /** Waits until Sony has said that the live view runs. False when it did not. */
 boolean started(long most)throws Stopped{
    for(long end=now()+most;previewAt==0&&now()<end;)k.sleep(20);
    return previewAt!=0;
 }

 // Settings.
 private Object modifier(Camera.Parameters p)throws Exception{return ex.getClass().getMethod("createParametersModifier",Camera.Parameters.class).invoke(ex,p);}
 /** Sony's own setting by name, such as MultiShootNRMode. */
 Object setting(final String name)throws Exception{
    return on(new Callable<Object>(){public Object call()throws Exception{return Shooter.call(modifier(cam.getParameters()),"get"+name);}});
 }
 /** All parameters of the camera, without anything that says who or where. */
 TreeMap<String,String> settings()throws Exception{
    String all=on(new Callable<String>(){public String call(){return cam.getParameters().flatten();}});
    TreeMap<String,String> r=new TreeMap<String,String>();
    for(String s:all.split(";")){int i=s.indexOf('=');if(i>0&&!secret(s.substring(0,i)))r.put(s.substring(0,i),s.substring(i+1));}
    return r;
 }
 static boolean secret(String key){
    String s=key.toLowerCase(Locale.US);
    for(String x:new String[]{"gps","serial","owner","artist","author","copyright","name","ssid","mac","user"})if(s.contains(x))return true;
    return false;
 }
 /** In ms, 0 when it is not known, -1 for bulb. */
 private int exposure()throws Exception{
    Pair<?,?> s=(Pair<?,?>)Shooter.call(modifier(cam.getParameters()),"getShutterSpeed");int n=(Integer)s.first,d=(Integer)s.second;
    return n==65535?-1:n<=0||d<=0?0:(int)(1000L*n/d);
 }

 // The photo.
 private volatile Promise promise;private CardCheck files;
 private volatile long requested,shutAt;private volatile int status,exposed;
 private long rawAt,developMs,stepMs,savedAt,storeMs,seenAt;private int width,height;
 /** The eight properties of the photo and its place on the card, after photo(). key is null when it was not found. */
 volatile String layout;String key;long size;
 /** After the live view runs again, ends Sony's own review of the photo. New, L6 tries it first. */
 boolean endReview;
 private final Promise.Sony sony=new Promise.Sony(){
    public boolean valid(Object raw){try{return Boolean.TRUE.equals(Shooter.call(raw,"isValid"));}catch(Throwable e){return false;}}
    public Object develop(Object raw)throws Throwable{
       if(!valid(raw))throw new IllegalStateException("Invalid RAW");
       Object filter=Shooter.cls(Shooter.DEV).newInstance(),image=null;
       try{
          filter.getClass().getMethod("setSource",Shooter.cls(Shooter.RAW),Boolean.TYPE).invoke(filter,raw,true);
          long t=now();
          if(!Boolean.TRUE.equals(Shooter.call(filter,"execute")))throw new IllegalStateException("Developing refused");
          image=Shooter.call(filter,"getOutput");developMs=now()-t;
       }finally{release(filter,false);}
       // The photo is here. Nothing may throw from now on, or it would get no save.
       if(image!=null)try{width=(Integer)Shooter.call(image,"getWidth");height=(Integer)Shooter.call(image,"getHeight");k.log.mark("DEVELOPED "+width+"x"+height+" ms="+developMs);}catch(Throwable e){width=6000;height=4000;}
       return image;
    }
    public void store(Object image)throws Throwable{
       mark("store");long t=now();
       try{store.invoke(sequence,image,true);}finally{savedAt=now();storeMs=savedAt-t;release(image,true);k.beat();}
       k.log.mark("END storeImage ms="+storeMs);
    }
    public void drop(Object raw){release(raw,true);}
 };
 private void release(Object item,boolean validOnly){
    if(item==null)return;
    try{if(!validOnly||Boolean.TRUE.equals(Shooter.call(item,"isValid")))Shooter.call(item,"release");}
    catch(Throwable t){k.log.line("Release "+item.getClass().getName()+" / "+Trace.why(t));}
 }
 private void arrived(Object raw){
    rawAt=now();k.log.mark("RAW ms="+(rawAt-requested));
    Promise p=promise;if(p!=null)p.arrived(raw);else release(raw,true);
 }
 /** On the camera's thread. */
 private final Runnable cancel=new Runnable(){public void run(){
    if(!pending||ex==null)return;
    pending=false;
    try{Shooter.call(ex,"cancelTakePicture");}catch(Throwable t){unclean=true;k.log.line("Release "+Trace.why(t));}
 }};
 /** Something the owner has to do first. The test can then run again. */
 void later(String text)throws Stopped{k.ask(text);throw new Stopped();}
 /** Takes one photo, gives it to the step, saves it once, and waits until it is complete on the card. What the step threw comes out
     here, after all that. what: for SHOTS.TXT. */
 void photo(final String what,final Step step)throws Throwable{
    k.need(!broken,"An earlier photo got no save. Switch the camera off and on");
    k.need(registered&&(promise==null||promise.state()==Promise.State.SAVED&&key!=null),"The last photo is not finished");
    if(files==null)files=new CardCheck(k.card.root);
    StatFs f=new StatFs(k.card.root.getPath());if((long)f.getAvailableBlocks()*f.getBlockSize()<ROOM)later("The card needs 120 MB of free space. Make room, then start the test again.");
    while(seenAt!=0&&now()-seenAt<PAUSE)k.sleep(100);
    exposed=on(new Callable<Integer>(){public Integer call()throws Exception{return exposure();}});
    if(exposed<0||exposed>LONGEST)later("The exposure is too long for this test. Set 1/2 s or faster, or go where there is more light, then start the test again.");
    final Promise p=new Promise(sony,new Promise.Step(){public void run(Object image)throws Throwable{
       long t=now();Chip c=null;
       try{c=new Chip(image,k,ex);c.describe();layout=c.layout+" even="+c.even;k.put("layout",layout);if(step!=null)step.run(c);}
       finally{if(c!=null)c.close();stepMs=now()-t;}
    }});
    k.step("request");k.check();
    layout=key=null;status=-1;shutAt=0;promise=p;
    on(new Callable<Object>(){public Object call()throws Exception{
       if(!focusing)try{cam.autoFocus(new Camera.AutoFocusCallback(){public void onAutoFocus(boolean ok,Camera c){k.log.line("FOCUS answered ok="+ok);}});focusing=true;}catch(RuntimeException e){k.log.line("Focus "+Trace.why(e));}
       requested=now();pending=true;p.ask();nativeShot.invoke(ex);return null;
    }});
    land(p);
    k.need(p.state()==Promise.State.SAVED,p.lost==null?"No photo came, shutter status="+status:"The photo got no save. Switch the camera off and on. "+Trace.why(p.lost));
    Throwable bad=p.wrong;
    try{on(new Callable<Object>(){public Object call()throws Exception{after();return null;}});}catch(Throwable t){if(bad==null)bad=t;}
    boolean there=look(15000);
    if(there&&preview!=null)for(long end=now()+12000;previewAt==0&&now()<end&&!k.stopped();Guard.nap(20))k.beat();
    list(what,p);
    if(bad!=null)throw bad;
    k.need(there,"The photo was not found on the card. "+files.reason);
 }
 /** Waits for the photo, and until its save is over. */
 private void land(Promise p){
    long end=requested+10000+exposed*5/2,stop=0;boolean let=false;
    while(p.flying()){
       long t=now();
       // Cancelled or refused: no need to wait the full time.
       if(status>0)end=Math.min(end,shutAt+1500);
       if(k.stopped()){if(stop==0)stop=t;end=Math.min(end,stop+3000+exposed);}
       if(t>=end)break;
       if(!let&&t>=requested+3000+exposed){let=true;h.post(cancel);}
       k.beat();p.await(20);
    }
    if(p.flying())h.post(cancel);else{k.beat();p.finish();k.beat();}
    if(p.state()==Promise.State.LOST)broken=true;
 }
 private void after()throws Exception{
    cancel.run();
    if(k.stopped())return;
    lock(false);
    if(focusing){cam.cancelAutoFocus();focusing=false;}
    live();
    if(endReview){k.step("end review");endReview();}
 }
 /** On the camera's thread. The one private call, looked up by its name. */
 void endReview()throws Exception{
    Method m;try{m=ex.getClass().getDeclaredMethod("native_cancelAutoPictureReview");}catch(NoSuchMethodException e){throw new Fail("This camera has no cancelAutoPictureReview");}
    m.setAccessible(true);long t=System.nanoTime();m.invoke(ex);k.put("end_review_ms",BufferTest.ms(System.nanoTime()-t));
 }
 /** Only after storeImage has come back. True when the photo is complete on the card. */
 private boolean look(long most){
    for(long end=now()+most;now()<end;Guard.nap(100)){
       k.beat();
       if(!files.dcim.isDirectory())return false;
       try{
          String n=files.verify(width,height);
          if(n!=null){key=n;size=files.size;files.advance(n);seenAt=now();k.log.mark("CHECKED DCIM/"+n+" bytes="+size);return true;}
       }catch(IOException e){files.reason=Trace.why(e);}
    }
    return false;
 }
 /** One line for each photo in UPROBE/SHOTS.TXT. The card has the photo already, so nothing here may hide it. */
 private void list(String what,Promise p){
    int layers=-1;if(key!=null)try{layers=Layers.of(new File(files.dcim,key));}catch(IOException e){k.log.line("Layers "+Trace.why(e));}
    String s=k.name()+" "+(key==null?"NOT FOUND":key)+" bytes="+size+" size="+width+"x"+height+" layout="+layout+" exposure="+exposed+" shutter="+(shutAt==0?-1:shutAt-requested)+" raw="+(rawAt-requested)+" develop="+developMs+" step="+stepMs+" store="+storeMs+" file="+(key==null?-1:seenAt-savedAt)+" preview="+(previewAt==0?-1:previewAt-liveAt)+" layers="+layers+" / "+what+(p.wrong==null?"":" / step ended with "+Trace.why(p.wrong));
    k.log.mark("SHOT "+s);k.note((key==null?"Not found on the card":key)+"  "+size/1000000+" MB");
    try{FileOutputStream o=new FileOutputStream(new File(k.folder,"SHOTS.TXT"),true);try{o.write((s+"\r\n").getBytes("US-ASCII"));o.getFD().sync();}finally{o.close();}}
    catch(IOException e){k.log.mark("SHOTS "+Trace.why(e));}
 }
 long storeMs(){return storeMs;}
 long previewMs(){return previewAt==0?-1:previewAt-liveAt;}

 // Closing.
 /** Also after an error in the middle of opening. Waits for a photo that is on its way, and never leaves one without its save. */
 void close()throws Exception{
    if(closed)return;closed=true;
    if(thread==null)return;
    Promise p=promise;
    if(p!=null&&key==null){
       for(long end=now()+3000+exposed;p.flying()&&now()<end;p.await(50))k.beat();
       p.giveUp();k.beat();p.finish();k.beat();
       if(p.state()==Promise.State.SAVED)look(25000);else if(p.state()==Promise.State.LOST){broken=true;k.log.mark("CLOSE without a save for the last photo");}
    }
    mark("release");
    try{on(new Callable<Object>(){public Object call(){release();return null;}});}finally{thread.quit();}
    k.need(!unclean,"The camera did not close cleanly. Switch it off and on");
 }
 private void release(){
    cancel.run();
    if(focusing&&cam!=null)try{cam.cancelAutoFocus();focusing=false;}catch(Throwable t){k.log.line("AF release "+Trace.why(t));}
    if(registered)try{Shooter.cls(Shooter.SEQ).getMethod("setShutterSequenceCallback",Shooter.cls(Shooter.SEQ+"$ShutterSequenceCallback")).invoke(sequence,new Object[]{null});}catch(Throwable t){unclean=true;k.log.line("Detach callback "+Trace.why(t));}
    registered=false;callback=null;
    for(String x:new String[]{shutter==null?null:"ShutterListener",preview==null?null:"PreviewStartListener"})
       if(x!=null&&ex!=null)try{Shooter.cls(Shooter.EX).getMethod("set"+x,Shooter.cls(Shooter.EX+"$"+x)).invoke(ex,new Object[]{null});}catch(Throwable t){k.log.line("Detach "+x+" "+Trace.why(t));}
    shutter=preview=null;
    if(cam!=null)try{cam.stopPreview();}catch(Exception ignored){}
    if(own!=null)own.restore();own=null;
    if(sequence!=null){String s=new ExitLock().close(sequence);sequence=null;k.log.line(s);if(s.contains("failed"))unclean=true;}
    if(ex!=null)try{Shooter.call(ex,"release");}catch(Throwable t){unclean=true;k.log.line("Camera release "+Trace.why(t));}
    ex=null;cam=null;
    // Failed once when the camera closed 0.4 by itself. So it is tried more than once.
    for(int i=1;sharing;i++)try{share(0);sharing=false;}
    catch(Throwable t){k.log.mark("Sharing mode not set back, try "+i+" "+Trace.why(t));if(i==6){unclean=true;break;}SystemClock.sleep(200);}
    k.log.mark("Camera closed");
 }

 interface Use{void run(Shot s)throws Throwable;}
 /** Opens the camera for one use and closes it again, whatever happens. An error while closing does not hide the first one. */
 static void alone(Kit k,boolean listen,Use u)throws Throwable{
    drop();Shot s=new Shot(k,false);s.listen=listen;Throwable first=null;
    try{s.open();u.run(s);}catch(Throwable t){first=t;}
    try{s.close();}catch(Throwable t){if(first==null)first=t;else k.log.mark("CLOSE "+Trace.why(t));}
    if(first!=null)throw first;
 }

 // One camera for several tests without photos.
 private static Shot kept;private static boolean refusedOnce;
 /** The camera that stays open for the next tests of this stage. It is closed when the stage ends. */
 static Shot kept(Kit k,boolean six)throws Exception{
    if(kept!=null)return kept;
    k.need(!refusedOnce,"The camera did not open before");
    final Shot s=new Shot(k,six);boolean ok=false;
    k.atEnd("closing",new Kit.End(){public void close()throws Exception{s.close();}});
    try{s.open();ok=true;kept=s;return s;}finally{if(!ok){refusedOnce=true;s.close();}}
 }
 private static void drop()throws Exception{Shot s=kept;kept=null;if(s!=null)s.close();}
}
