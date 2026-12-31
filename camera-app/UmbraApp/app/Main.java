// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;

import android.app.Activity;
import java.io.*;
import android.content.*;
import android.content.res.AssetManager;
import android.graphics.*;
import android.hardware.Camera;
import android.os.*;
import android.view.*;
import android.widget.FrameLayout;
import cam.umbra.view.*;

/** The screen: live view, camera view and lists. Starts itself anew when RAW is switched. */
public class Main extends Activity implements SurfaceHolder.Callback,ViewKeys.App {
 /** The app's name. Also in AndroidManifest.xml. */
 static final String NAME="umbraLUT",VERSION="0.20.0";
 /** The readings, in a window with a thread of its own (Probe 0.72). first: the same with the values of last time, until that window is there. */
 protected HudView hud;private HudView first;
 private HandlerThread painter;private FrameLayout root;private volatile boolean placed,windowed;
 protected HudMenu menu;
 protected volatile CameraReadout readout;
 protected volatile CameraControls controls;
 private HudItems items;
 private ViewKeys keys;
 private Notice notice;
 private Cover cover;
 private Stuck stuck;
 private Viewer viewer;
 private HandlerThread thread;
 private Handler worker;
 private final Handler ui=new Handler();
 protected Trace log;
 private Looks looks;
 private Samples samples;
 private Sd.Session card;
 private SharedPreferences store;
 private final Shooter.Plan plan=new Shooter.Plan();
 /** The one this screen was started with. The menu changes the other one at once, but this process cannot follow it. */
 private Shooter.Plan started;
 protected volatile Shooter shooter;
 private volatile SurfaceHolder surface;
 private volatile boolean exiting;
 private boolean registered,moving,sharp;
 private final BroadcastReceiver removal=new BroadcastReceiver(){public void onReceive(Context c,Intent i){
   Shooter s=shooter;if(s!=null)s.removed=true;close();
 }};
 protected void onCreate(Bundle b){
   super.onCreate(b);
   getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
   store=getSharedPreferences("umbra",MODE_PRIVATE);
   plan.raw=store.getBoolean("raw",false);plan.lut=store.getBoolean("rawlut",false);dng=store.getBoolean("dng",false);preview=store.getBoolean("preview",true);rawWhite=store.getString("rawwhite","");
   started=plan.copy();
   screens++;if(plan.raw||made!=null)PackedLut.most=Leftover.rows(plan.raw,plan.lut);if(made==null)made=plan.toString();
   setup=new Setup(this,answers);
   log=new Trace();crashes(log);born();looks=new Looks(store,log);
   samples=new Samples(getAssets(),log,new Samples.App(){
     public boolean busy(){Shooter s=shooter;return !browsing&&s!=null&&(s.waiting>0||s.half);}
     public void ready(){menu.invalidate();}
   });
   thread=new HandlerThread("UmbraCapture");thread.start();painter=new HandlerThread("UmbraScreen");painter.start();worker=new Handler(thread.getLooper());stuck=new Stuck(ui,log);
   root=new FrameLayout(this);
   SurfaceView feed=new SurfaceView(this);
   feed.getHolder().setType(SurfaceHolder.SURFACE_TYPE_PUSH_BUFFERS);feed.getHolder().addCallback(this);
   root.addView(feed,new FrameLayout.LayoutParams(-1,-1));
   backdrop(root);
   items=new HudItems(this);first=new HudView(this,items);hud=new HudView(this,items);menu=new HudMenu(this);notice=new Notice();cover=new Cover();
   viewer=new Viewer(this,new Viewer.App(){
     public int saving(){Shooter s=shooter;return s==null?0:s.waiting;}
     public void close(String why){look(false);notice(why);}
   },hud,log);
   keys=new ViewKeys(menu,this);
   menu.setPlace(hud);menu.setPages(looksList,settings,items);
   menu.onClose(new Runnable(){public void run(){browsing=false;Shooter s=shooter;if(s!=null)s.nudge();planned();}});
   blind=new View(this);blind.setBackgroundColor(0xff000000);
   // The layout stands there from the first moment, grey and with the values of last time.
   String[] last=store.getString("last","").split("\n",-1);if(last.length==6){hud.restore(last);first.restore(last);own=last[5];first.setLook(own);named();}
   hud.setReady(false);first.setReady(false);
   hud.setSign(new HudView.Sign(){public boolean closed(){Shooter s=shooter;return s!=null&&s.armed&&!s.done&&!s.open();}
     public boolean saved(){Shooter s=shooter;return s!=null&&s.saved();}});
   hud.setHome(new Handler(painter.getLooper()));
   for(View v:new View[]{blind,first,menu,viewer,cover,setup,notice})root.addView(v,new FrameLayout.LayoutParams(-1,-1));
   setContentView(root);
   if(!store.getBoolean("setup",false)){setup.start();hud.hide(8,true);}
   IntentFilter f=new IntentFilter();f.addDataScheme("file");
   for(String a:new String[]{Intent.ACTION_MEDIA_EJECT,Intent.ACTION_MEDIA_UNMOUNTED,Intent.ACTION_MEDIA_REMOVED,Intent.ACTION_MEDIA_BAD_REMOVAL})f.addAction(a);
   try{registerReceiver(removal,f);registered=true;}catch(RuntimeException ignored){}
   worker.post(new Runnable(){public void run(){begin();}});
 }
 /** Puts the readings in their own window, over everything else. It takes no buttons. */
 private void place(){
   if(placed)return;placed=true;
   hud.home().post(new Runnable(){public void run(){
     try{
       PackedLut.cores(6);
       WindowManager.LayoutParams w=new WindowManager.LayoutParams(-1,-1,WindowManager.LayoutParams.TYPE_APPLICATION,
         WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN|WindowManager.LayoutParams.FLAG_FULLSCREEN,PixelFormat.TRANSLUCENT);
       hud.onDrawn(new Runnable(){public void run(){ui.post(new Runnable(){public void run(){first.setVisibility(View.GONE);}});}});
       getWindowManager().addView(hud,w);windowed=true;log.line("WINDOW of its own for the readings");
     }catch(Throwable e){
       log.mark("WINDOW refused, the readings share the button's thread "+Trace.why(e));
       ui.post(new Runnable(){public void run(){
         hud.setHome(ui);int at=root.indexOfChild(first);root.removeView(first);root.addView(hud,at,new FrameLayout.LayoutParams(-1,-1));
       }});
     }
   }});
 }
 private void unplace(){
   final HandlerThread t=painter;if(t==null)return;painter=null;
   // Without a window of their own the readings are on this thread, which cannot wait for itself.
   if(hud.home().getLooper()==Looper.myLooper()){t.quit();return;}
   hud.home().post(new Runnable(){public void run(){if(windowed)try{getWindowManager().removeView(hud);}catch(RuntimeException ignored){}windowed=false;t.quit();}});
   try{t.join(1500);}catch(InterruptedException ignored){}
   t.quit();
 }
 /** For the simulation, which has no live view. */
 protected void backdrop(FrameLayout root){}
 protected void onResume(){
   super.onResume();
   Intent i=new Intent("com.android.server.DAConnectionManagerService.AppInfoReceive");
   i.putExtra("package_name",getPackageName());i.putExtra("class_name",getComponentName().getClassName());
   try{sendBroadcast(i);}catch(SecurityException ignored){}
 }

 // On the camera's thread.
 private void begin(){
   card=new Sd.Session();
   // The live view does not wait for the log and the looks. The shutter does.
   loader=new Thread("UmbraStart"){public void run(){load();}};loader.start();
   next();
 }
 private Thread loader;
 /** For the test build and the simulation, before the looks are read. */
 protected void before(Sd.Session card){}
 /** For the test build: what the camera has to wait for before it opens. The watch runs already. On the camera's thread. */
 protected void opens(){}
 private void load(){
   log.open(card,getFilesDir());before(card);
   samples.card(card.root);try{looks.open(card.root,plan.raw&&plan.lut);}catch(Throwable e){log.mark("Looks "+Trace.why(e));}
   if(exiting)return;
   if(!looks.ready){lost=true;Shooter s=shooter;if(s!=null)s.unusable();return;}
   changed();Shooter x=shooter;if(x!=null)x.nudge();
   told();
   if(!setup.open()){
     if(looks.all.isEmpty())notice("NO LOOKS ON THE CARD. CONNECT THE CAMERA TO UMBRA LAB.");
     else if(!looks.broken.isEmpty())notice(looks.broken.size()==1?looks.broken.get(0)[0]+" CANNOT BE USED, SEE LOOKS":looks.broken.size()+" LOOKS CANNOT BE USED, SEE LOOKS");
     else if(plan.raw&&plan.lut&&looks.now!=null&&looks.now.file.noRaw!=null)notice(looks.now.file.noRaw);
   }
   ui.post(new Runnable(){public void run(){setup.invalidate();}});
   // Made ahead, so they are there when the list opens. Not in the first seconds, which belong to the first photos.
   ui.postDelayed(new Runnable(){public void run(){if(!exiting)samples.prepare(looks.all);}},4000);
   if(card.root!=null)ui.postDelayed(new Runnable(){public void run(){if(!exiting)viewer.start(card.root);}},2500);
 }
 /** Umbra Lab reads here what this version can use. */
 private void told(){
   byte[] now=(NAME+" "+VERSION+" look 3\r\n").getBytes();
   if(card.root!=null)try{
     File f=new File(Sd.folder(card.root,card.volume,0,"UMBRA"),"APP.TXT");
     if(f.length()==now.length){DataInputStream in=new DataInputStream(new FileInputStream(f));byte[] b=new byte[now.length];try{in.readFully(b);}finally{in.close();}if(java.util.Arrays.equals(b,now))return;}
     FileOutputStream o=new FileOutputStream(f);try{o.write(now);o.getFD().sync();}finally{o.close();}
     log.line("APP.TXT written");
   }catch(Exception e){log.line("APP.TXT "+Trace.why(e));}
 }
 private volatile boolean lost;
 boolean unlucky(){return lost||exiting;}
 /** The app closes. Opening the camera has to stop then: its thread hears of it only afterwards. Any thread. */
 boolean exiting(){return exiting;}
 /** One photo at a time with RAW, until the app starts again. */
 volatile boolean simple;
 boolean simulated(){return false;}
 /** The front part of a RAW file of this camera. */
 byte[] front()throws IOException{
   InputStream in=getAssets().open("FRONT.BIN",AssetManager.ACCESS_STREAMING);
   try{ByteArrayOutputStream o=new ByteArrayOutputStream(470000);byte[] b=new byte[65536];int n;while((n=in.read(b))>0)o.write(b,0,n);return o.toByteArray();}finally{in.close();}
 }
 private boolean awake;
 /** The camera does not go to sleep by itself while photos are on their way to the card. The message is the one that public camera apps
     send. Not on the button's thread. Any thread. */
 synchronized void awake(final boolean on){
   if(on==awake)return;awake=on;
   Handler h=on&&hud!=null?hud.home():null;
   Runnable r=new Runnable(){public void run(){
     try{sendBroadcast(new Intent("com.android.server.DAConnectionManagerService.apo").putExtra("apo_info",on?"APO/NO":"APO/NORMAL"));log.line("AWAKE "+(on?"asked for":"no longer needed"));}
     catch(RuntimeException e){log.line("AWAKE refused "+Trace.why(e));}
   }};
   if(h!=null)h.post(r);else r.run();
 }
 private static volatile Trace newest;
 /** Writes into the log why the app crashed. Android then does what it always does. Once for each process. */
 private static void crashes(Trace log){
   boolean first=newest==null;newest=log;if(!first)return;
   final Thread.UncaughtExceptionHandler android=Thread.getDefaultUncaughtExceptionHandler();
   Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler(){public void uncaughtException(Thread t,Throwable e){
     try{StringWriter w=new StringWriter();e.printStackTrace(new PrintWriter(w));newest.mark("CRASH in "+t.getName()+"\r\n"+w);SystemClock.sleep(500);}catch(Throwable ignored){}
     android.uncaughtException(t,e);
   }});
 }
 /** How long the camera took from starting this app's process to its first line of code. */
 private void born(){
   try{
     BufferedReader r=new BufferedReader(new FileReader("/proc/self/stat"));String s;try{s=r.readLine();}finally{r.close();}
     long at=Long.parseLong(s.substring(s.lastIndexOf(')')+2).split(" ")[19])*10;
     log.line("START process to app ms="+(SystemClock.elapsedRealtime()-at));
   }catch(Exception e){log.line("START "+Trace.why(e));}
 }
 /** Opens the camera. The look, the log and the card stay. */
 private void next(){
   if(exiting)return;
   Shooter s=new Shooter(this,worker,log,looks,started);shooter=s;changed();
   s.check(card);if(lost)s.unusable();
   if(surface!=null)s.arm(surface);
 }
 /** Live view runs. */
 void opened(Object ex,Camera camera){
   CameraReadout.Log line=new CameraReadout.Log(){public void line(String t){log.line(t);}};
   final CameraReadout r=new CameraReadout(this,hud,line);
   final CameraControls c=new CameraControls(hud,r,worker,line);
   readout=r;controls=c;
   try{r.start(ex,camera);c.start(ex,camera);}catch(Throwable e){log.mark("View "+Trace.why(e));}
   c.onChange(new Runnable(){public void run(){menu.invalidate();}});
   ui.post(new Runnable(){public void run(){if(controls==c)keys.use(c);}});
 }
 /** The camera is about to be closed. */
 void closing(){
   CameraControls c=controls;CameraReadout r=readout;controls=null;readout=null;
   try{if(c!=null)c.close();if(r!=null)r.close();}catch(Throwable e){log.line("View "+Trace.why(e));}
   ui.post(new Runnable(){public void run(){keys.use(null);}});
   changed();
 }
 void closed(Shooter s){
   awake(false);
   if(exiting){changed();return;}
   if(!quit&&(s.again||s.leave&&!s.failed)){next();return;}
   if(s.failed){changed();return;}
   ui.post(new Runnable(){public void run(){close();}});
 }
 /** The user wants to leave, not only to open the camera again. */
 private volatile boolean quit;
 /** hold: nothing is drawn. busy: settings wait. */
 void shutter(boolean hold,boolean busy){
   CameraReadout r=readout;CameraControls c=controls;
   if(r!=null)r.hold(hold);if(busy&&c!=null)c.busy(true);
 }
 /** The white balance was changed for a look. */
 void whiter(){CameraControls c=controls;if(c!=null)c.modeTurned();}
 /** Settings may change again. */
 void settle(){CameraControls c=controls;if(c!=null)c.busy(false);}
 boolean manualFocus(){CameraControls c=controls;return c!=null&&c.manual();}
 int exposure(){CameraReadout r=readout;return r==null?0:r.exposure();}
 private volatile boolean viewing;
 /** Photos are being looked at, so nobody is about to shoot. */
 boolean viewing(){return viewing;}
 /** Opens or closes the photo viewer. The camera stays ready behind it and photos go on being saved. */
 private void look(boolean on){
   Shooter x=shooter;
   if(on==viewing||on&&(x==null||!x.armed||x.done||x.leave))return;
   if(on)menu.close();
   viewing=on;
   if(on){if(card.root!=null)viewer.start(card.root);viewer.open();}else viewer.close();
   hud.hide(2,on);
   if(on)x.nudge();
 }
 /** The looks are open. */
 private volatile boolean browsing;
 void focused(final boolean ok){ui.post(new Runnable(){public void run(){sharp=ok;hud.setSpotState(moving,sharp);}});}
 private boolean alone(){Shooter s=shooter;return s!=null&&s.armed&&s.single();}
 void notice(final String s){log.line("NOTICE "+s);ui.post(new Runnable(){public void run(){if(setup.open())later=s;else notice.show(s);}});}
 /** The setup covers the screen, so a message that comes meanwhile is shown after it. */
 private String later;
 private void later(){ui.post(new Runnable(){public void run(){String s=later;if(s!=null&&!setup.open()){later=null;notice.show(s);}}});}
 private void named(){hud.setLook(own.length()==0?"":own+(!plan.raw?"":plan.lut?"   RAW-LUT":"   RAW"));}
 private String own="";private boolean shown;private View blind;
 private final Runnable refresh=new Runnable(){public void run(){
   Shooter s=shooter;
   if(s==null)return;
   Looks.Look l=looks.now;
   boolean ready=s.armed&&looks.ready;
   if(looks.ready){own=l==null?"No look":l.name;named();}
   if(ready&&!shown){shown=true;log.mark("START ready for a photo");}
   hud.setReady(!switching&&(ready||s.done));blind.setVisibility(s.armed?View.GONE:View.VISIBLE);
   hud.sign();
   viewer.changed();
   RawOut r=s.raw;int raws=r==null?0:r.left();
   if(s.leave&&!s.done&&(s.waiting>0||raws>0))notice.show(s.waiting>0?"SAVING "+s.waiting:"SAVING "+raws+" RAW");
   cover.update();
 }};
 /** Whether a press fires has changed. Any thread. */
 void sign(){hud.sign();}
 /** Something to show may have changed. Any thread. */
 void changed(){ui.removeCallbacks(refresh);ui.post(refresh);}

 // On the screen's thread.
 /** Closes the camera and the app. What still waits is saved first. */
 private void close(){
   if(exiting)return;
   if(shown)store.edit().putString("last",hud.state()+"\n"+own).commit();
   exiting=true;look(false);viewer.end();samples.end();changed();
   worker.post(new Runnable(){public void run(){
     Shooter s=shooter;if(s==null||s.cleaned)over();else{s.stopped=true;s.cleanup.run();after(s);}
   }
   private void after(final Shooter s){if(s.cleaned)over();else worker.postDelayed(new Runnable(){public void run(){after(s);}},50);}
   private void over(){
     // The watch ends with the camera, but the card can still hang below.
     ui.postDelayed(hangs,20000);
     try{
       try{loader.join(5000);}catch(InterruptedException ignored){}
       // Not at the start, which belongs to the first photo. One that was left behind is still there now, one that was just ending is not.
       boolean ends=ends();log.line("PROCESS made for "+made+(ends?" ends":" stays")+" after closing, PROCESSES"+Leftover.census(new File("/proc"),getPackageName()));
       stuck.end();looks.close();log.close(getFilesDir());
       // Before the other process starts, which needs it for its own photos. ready() has the same lock, so a new screen of this process that is
       // not counted yet finds nothing and takes its own.
       synchronized(PackedLut.class){if(Leftover.frees(ends,screens,hung))PackedLut.release();}
     }finally{shut.countDown();}
     runOnUiThread(new Runnable(){public void run(){
       ui.removeCallbacks(hangs);ended=true;Shooter s=shooter;
       if(!isFinishing()){
         // Only when all went well, and not when the camera itself closes the app.
         if(switching&&!paused&&(s==null||!s.failed)){startActivity(new Intent(Main.this,twin()));overridePendingTransition(0,0);}
         finish();
       }
       gone();
     }});thread.quit();
   }});
 }
 /** Screens of this process that are not gone or have not finished closing, and the way of shooting its memory was taken for. A new screen
     can start before the old one is gone. Changed on the screen's thread only. */
 private static volatile int screens;private static volatile String made;
 private boolean destroyed,ended,counted;private volatile boolean hung;
 /** Closing got stuck after the camera was given back. The spare log stays, and the next start saves it as a LOST file. */
 private final Runnable hangs=new Runnable(){public void run(){hung=ended=true;finish();gone();}};
 /** True for the process that is only for one session, see Again. */
 protected boolean second(){return false;}
 private boolean ends(){Shooter s=shooter;return Leftover.ends(second(),switching,hung||s!=null&&s.failed,made,plan.toString());}
 /** The screen is gone, the camera given back and the log closed, in whichever order. Only then may the process end. */
 private void gone(){
   if(!destroyed||!ended||counted)return;
   counted=true;screens--;ui.post(last);
 }
 private final Runnable last=new Runnable(){private int asked;public void run(){
   int v=Leftover.verdict(screens,ends(),Leftover.busy());
   // What has not ended after a minute never will. Then the process stays, as it always did before.
   if(v==Leftover.WAIT){if(asked++<60)ui.postDelayed(this,1000);}
   else if(v==Leftover.END){android.util.Log.i("UMBRA","process ends");android.os.Process.killProcess(android.os.Process.myPid());}
 }};
 /** Counted down once the camera and its memory are given back and the log is closed. */
 private final java.util.concurrent.CountDownLatch shut=new java.util.concurrent.CountDownLatch(1);
 /** The camera takes over, for example when it is switched off. In 0.4 Sony's own software started while the memory was
     still being given back, and afterwards no app got it any more. So this waits, and Android starts the next app later. */
 private boolean paused;
 protected void onPause(){
   paused=true;
   boolean ours=exiting;long t=SystemClock.elapsedRealtime();
   if(!ours)log.mark("PAUSE by the camera, not by the user");
   close();
   // Photos that wait are still saved, 3 to 4 s each on the a7 at worst. One that is being exposed comes first.
   Shooter k=shooter;RawOut r=k==null?null:k.raw;int wait=4000+(k==null?0:k.flight()+Math.min(4,k.waiting)*3000)+(r==null?0:(r.look!=null?Math.min(4,r.left())*4000:Math.min(2,r.left())*3000));
   try{boolean done=shut.await(wait,java.util.concurrent.TimeUnit.MILLISECONDS);if(!ours&&!done)log.mark("PAUSE goes on before the camera is closed");}catch(InterruptedException ignored){}
   if(!ours)android.util.Log.i("UMBRA","pause waited ms="+(SystemClock.elapsedRealtime()-t));
   unplace();
   super.onPause();
 }
 protected void onDestroy(){if(registered)unregisterReceiver(removal);super.onDestroy();destroyed=true;gone();}
 public void onBackPressed(){leave();}
 private void leave(){
   Shooter s=shooter;quit=true;
   if(s==null||s.done||!s.armed)close();else{s.leave=true;s.nudge();changed();}
 }
 public void surfaceCreated(final SurfaceHolder s){
   surface=s;place();
   worker.post(new Runnable(){public void run(){Shooter x=shooter;if(x!=null&&x.ready)x.arm(s);}});
 }
 public void surfaceChanged(SurfaceHolder s,int f,int w,int h){}
 public void surfaceDestroyed(SurfaceHolder s){surface=null;close();}
 /** What was set in the lists or in the setup. The camera's thread reads it. */
 private volatile boolean dng,preview=true,chosen;private volatile String rawWhite="";private Setup setup;
 boolean dng(){return dng;}
 boolean preview(){return preview;}
 /** The fixed white balance for RAW-LUT with a look that has none of its own, or "". Any thread. */
 String rawWhite(){return rawWhite;}
 void rawWhite(String key){rawWhite=key;store.edit().putString("rawwhite",key).commit();}
 /** RAW-LUT needs a fixed white balance and has none. */
 void askWhite(final String own){
   ui.post(new Runnable(){public void run(){Shooter s=shooter;if(setup.open()||exiting||switching||quit||s==null||!s.plan.lut||rawWhite.length()>0&&looks.now!=null&&looks.now.file.find(rawWhite)!=null)return;menu.close();look(false);setup.ask(own);hud.hide(8,true);}});
 }
 private final Setup.App answers=new Setup.App(){
   public int mode(){return About.of(plan);}
   public boolean dng(){return dng;}
   public boolean preview(){return preview;}
   public boolean asks(){Shooter s=shooter;return s!=null&&s.asks();}
   public java.util.List<String[]> whites(){
     java.util.ArrayList<String[]> l=new java.util.ArrayList<String[]>();Looks.Look k=looks.now;
     if(k!=null)for(LookFile.White w:k.file.whites)l.add(new String[]{w.key(),shown(w)});return l;
   }
   public boolean noLooks(){return looks.ready&&looks.all.isEmpty();}
   public java.util.List<String[]> broken(){return looks.broken;}
   public void finished(int mode,boolean d,boolean on,String white){
     hud.hide(8,false);later();plan.raw=mode>0;plan.lut=mode==About.LUT;dng=d;preview=on;store.edit().putBoolean("setup",true).commit();
     log.mark("SETUP "+plan+" dng="+d+" preview="+on+" white="+white);chosen=white.length()>0;if(chosen)rawWhite(white);planned();chosen=false;
     Shooter s=shooter;if(s!=null)s.nudge();
   }
   public void white(String key){hud.hide(8,false);later();log.mark("WHITE chosen "+key);rawWhite(key);Shooter s=shooter;if(s!=null)s.nudge();}
   public void out(){setup.close();hud.hide(8,false);leave();}
 };
 private static String shown(LookFile.White w){return w.kelvin>0?w.kelvin+" K":Labels.of(w.mode);}
 /** After a list was closed. Another way of shooting needs other memory, see Again. */
 void planned(){
   Shooter s=shooter;boolean anew=s!=null&&!switching&&!quit&&!exiting&&!s.plan.same(plan);
   // Closing a list may be the first part of a press, so only a new start waits: the other process reads the file.
   if(anew||store.getBoolean("raw",false)!=plan.raw||store.getBoolean("rawlut",false)!=plan.lut||store.getBoolean("dng",false)!=dng||store.getBoolean("preview",true)!=preview){
     SharedPreferences.Editor e=store.edit().putBoolean("raw",plan.raw).putBoolean("rawlut",plan.lut).putBoolean("dng",dng).putBoolean("preview",preview);
     if(anew)e.commit();else e.apply();
   }
   if(s!=null&&s.raw!=null)s.raw.dng=dng;
   // The white balance is asked for again each time RAW-LUT is switched on.
   if(s!=null&&plan.raw&&plan.lut&&!(s.plan.raw&&s.plan.lut)&&!chosen)rawWhite("");
   // After an error the list closes by itself. The message stays then, and Centre starts the other process, see dispatchKeyEvent().
   if(anew){log.line("PLAN changes to "+plan+", the app starts anew");switching=true;if(!s.failed)leave();}
 }
 /** The app closes only to open again with another way of shooting. */
 private volatile boolean switching;
 /** The same screen in the other process. */
 protected Class<?> twin(){return Again.class;}
 private static final int STALE=500;private int keyLines;
 public boolean dispatchKeyEvent(KeyEvent e){
   if(exiting)return true;
   int code=e.getScanCode(),key=e.getKeyCode();
   long late=SystemClock.uptimeMillis()-e.getEventTime();boolean down=e.getAction()==KeyEvent.ACTION_DOWN;
   if(down&&e.getRepeatCount()==0&&keyLines++<500)log.line("KEY "+code+"/"+key+" late="+late+" viewer="+viewing+" bar="+menu.open());
   // The mode dial and the compensation dial report a position, not a press. That is never too old, and nothing else would tell it.
   if(Wheels.modeDial(code)||code==620)return keys.handle(e);
   // Pressed while the screen was busy. The moment has passed, so it is dropped. Only leaving is still wanted.
   if(down&&late>STALE&&code!=595&&key!=4&&key!=67){log.line("KEY old, ignored "+code+"/"+key+" late="+late);return true;}
   if(setup.open()){
     if(code==516||code==517||code==518||key==27||key==80){if(shooter!=null&&(code==516||key==80))shooter.half=false;return true;}
     setup.key(e);return true;
   }
   // Left alone, PLAY may make the system close the app.
   if(code==207||viewing&&(code==514||key==KeyEvent.KEYCODE_MENU)){if(e.getAction()==KeyEvent.ACTION_DOWN&&e.getRepeatCount()==0)look(!viewing);return true;}
   if(viewing){
     // The shutter goes straight back to shooting.
     if(code==516||code==517||code==518||key==27||key==80)look(false);
     else if(code==595||key==4||key==67){if(e.getAction()==KeyEvent.ACTION_DOWN&&e.getRepeatCount()==0)notice("DELETING IS NOT POSSIBLE HERE");return true;}
     else{viewer.key(e);return true;}
   }
   // The lists need the looks.
   if(!looks.ready&&code!=595&&key!=4&&key!=67&&code!=516&&code!=517&&code!=518&&key!=27&&key!=80)return true;
   boolean ours=keys.handle(e);browsing=menu.shows(looksList);
   if(browsing)samples.prepare(looks.all);
   if(ours)return true;
   int s=e.getScanCode(),k=e.getKeyCode();
   boolean out=s==595||k==4||k==67,half=s==516||s==517||k==80,full=s==518||k==27,centre=s==232||k==23||k==66;
   if(!out&&!half&&!full&&!(centre&&shooter!=null&&shooter.done))return super.dispatchKeyEvent(e);
   if(e.getRepeatCount()!=0)return true;
   final boolean press=down;
   final Shooter x=shooter;
   if(out){if(down)leave();return true;}
   if(x==null)return true;
   if(x.done){
     // Try again after a problem. After a change of mode that needs the other process, so this one closes and starts it.
     if(centre&&down&&x.failed&&x.cleaned&&!x.releaseFailed&&switching){x.failed=false;close();}
     else if(centre&&down&&x.failed&&x.cleaned&&!x.releaseFailed&&looks.ready){x.failed=false;worker.post(new Runnable(){public void run(){if(shooter==x)next();}});}
     return true;
   }
   if(half){
     x.near(down);
     if(x.armed)worker.post(new Runnable(){public void run(){x.press(press);}});
   }else if(full&&down)x.ask(Shooter.now()-(SystemClock.uptimeMillis()-e.getEventTime()));
   return true;
 }

 // The lists.
 private final HudMenu.Pictures looksList=new HudMenu.Pictures(){
   private Looks.Look look(int row){return row<looks.all.size()?looks.all.get(row):null;}
   /** The ones that cannot be used stand at the end. */
   private String[] no(int row){int i=row-looks.all.size();return i>=0&&i<looks.broken.size()?looks.broken.get(i):null;}
   public String title(){return "Looks";}
   public boolean picks(){return true;}
   public int count(){return Math.max(1,looks.all.size()+looks.broken.size());}
   public String name(int row){Looks.Look l=look(row);String[] n=no(row);return l!=null?l.name:n!=null?n[0]:"No looks";}
   public String value(int row){Looks.Look l=look(row);return l==null?no(row)!=null?"not usable":"":l.bad||samples.bad(l)?"damaged":lut()&&l.file.noRaw!=null?"no RAW":"";}
   private boolean lut(){return plan.raw&&plan.lut;}
   public String why(int row){
     Looks.Look l=look(row);String[] n=no(row);
     if(l==null)return n!=null?n[1]+".":"No looks on the card. Connect the camera to Umbra Lab.";
     if(l.bad||samples.bad(l))return "This look file is damaged. Send it again with Umbra Lab.";
     return lut()&&l.file.noRaw!=null?"This look does not work with RAW-LUT: "+l.file.noRaw.toLowerCase(java.util.Locale.US)+".":null;
   }
   public String credit(int row){Looks.Look l=look(row);return l==null||l.file.credit.length()==0?null:l.file.credit;}
   public Bitmap before(){return samples.before();}
   public Bitmap picture(int row){Looks.Look l=look(row);return l==null?null:samples.of(l);}
   public int used(){return looks.all.indexOf(looks.now);}
   /** The table for the photos is read when the choice settles. */
   public void pick(int row){
     Looks.Look l=look(row);
     if(l==null||why(row)!=null){if(count()>1||l!=null)notice("THIS LOOK CANNOT BE USED");}else{looks.choose(l);changed();}
   }
   public boolean lit(int row){Looks.Look l=look(row);return l!=null&&l==looks.now;}
   public int first(){return used();}
   public boolean changes(int row){return false;}
   public void change(int row,int by){}
   public void at(int row){}
 };
 private static final int MODE=0,TYPE=1,SEEN=2,OWN=3;
 private final HudMenu.Told settings=new HudMenu.Told(){
   private boolean lut(){return plan.raw&&plan.lut;}
   private int last(){return OWN+theirs();}
   public String[] told(int row){
     return row==MODE?alone()?About.single(About.of(plan)):About.mode(About.of(plan)):row==TYPE?About.type(dng):row==SEEN?About.preview(preview,About.of(plan)):
       row==last()?About.AGAIN:row>last()?About.CREDITS:look(row)?About.white(looks.now.file.white):fixed(row)?About.FIXED:null;
   }
   public boolean act(int row){if(row!=last())return false;setup.start();hud.hide(8,true);return true;}
   /** The look in use brings its own white balance. It is the first of the camera's settings. */
   private boolean look(int row){Looks.Look l=looks.now;return row==OWN&&l!=null&&l.file.white!=0;}
   /** In RAW-LUT only the ones with a finished table can be chosen. */
   private boolean fixed(int row){Looks.Look l=looks.now;Shooter s=shooter;return row==OWN&&s!=null&&s.plan.lut&&s.plan.raw&&!s.single()&&l!=null&&l.file.white==0&&l.file.noRaw==null;}
   private int theirs(){CameraControls c=controls;return c==null?0:c.count();}
   public String title(){return "Camera";}
   public boolean picks(){return false;}
   public void at(int row){}
   public int count(){return last()+2;}
   public int first(){return 0;}
   public String name(int row){CameraControls c=controls;return row==MODE?"Shooting mode":row==TYPE?"RAW type":row==SEEN?"Live view mode":row==last()?"First-time setup":row>last()?"About umbraLUT":c==null?"":c.name(row-OWN);}
   public String value(int row){
     CameraControls c=controls;
     if(row==MODE)return About.MODES[About.of(plan)];
     if(row==TYPE)return lut()?About.TYPES[dng?1:0]:"Only with RAW-LUT";
     if(row==SEEN)return About.SEEN[preview?0:1];
     if(row==last())return "Open again";
     if(row>last())return "Version "+VERSION;
     if(look(row))return looks.now.file.white+" K";
     if(fixed(row)){LookFile.White w=looks.now.file.find(rawWhite);return w==null?"Choose":shown(w);}
     return c==null?"":c.value(row-OWN);
   }
   public boolean lit(int row){CameraControls c=controls;return row==MODE||row==SEEN||row>=last()||row==TYPE&&lut()||row>=OWN&&!look(row)&&(fixed(row)||c!=null&&c.lit(row-OWN));}
   public boolean changes(int row){CameraControls c=controls;return row==MODE||row==SEEN||row==TYPE&&lut()||row>=OWN&&row<last()&&!look(row)&&(fixed(row)?looks.now.file.whites.size()>1:c!=null&&c.changes(row-OWN));}
   public void change(int row,int by){
     CameraControls c=controls;
     if(row==MODE){int k=((About.of(plan)+by)%3+3)%3;plan.raw=k>0;plan.lut=k==2;}
     else if(row==TYPE){if(lut())dng=!dng;}
     else if(row==SEEN)preview=!preview;
     else if(row>=last()||look(row))return;
     else if(fixed(row)){
       java.util.List<LookFile.White> l=looks.now.file.whites;int n=l.size(),i=l.indexOf(looks.now.file.find(rawWhite));
       rawWhite(l.get(i<0?0:((i+by)%n+n)%n).key());Shooter s=shooter;if(s!=null)s.nudge();
     }
     else if(c!=null)c.change(row-OWN,by);
   }
 };
 public HudMenu.Rows settings(){return settings;}
 public HudMenu.Rows looks(){return looksList;}
 public void spot(boolean v){moving=v;hud.setSpotState(moving,sharp);}

 /** One line in the middle of the lower half, for something the user has to know. It goes away by itself. */
 private final class Notice extends View {
   private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
   private String text="";
   private final Runnable end=new Runnable(){public void run(){text="";invalidate();}};
   Notice(){super(Main.this);p.setTypeface(Typeface.DEFAULT_BOLD);p.setTextAlign(Paint.Align.CENTER);setWillNotDraw(false);}
   void show(String s){if(!s.equals(text)){text=s;invalidate();}ui.removeCallbacks(end);ui.postDelayed(end,4000);}
   protected void onDraw(Canvas c){
     if(text.length()==0)return;
     float k=getWidth()/640f,x=getWidth()/2f,y=getHeight()*.72f;
     p.setTextSize(18*k);java.util.List<String> l=wrap(p,text,getWidth()-80*k);float w=0;for(String t:l)w=Math.max(w,p.measureText(t)/2);
     p.setColor(0xd8000000);c.drawRect(x-w-14*k,y-22*k,x+w+14*k,y+(11+24*(l.size()-1))*k,p);
     p.setColor(0xffffffff);for(String t:l){c.drawText(t,x,y,p);y+=24*k;}
   }
 }
 /** Covers the picture while there is no live view. */
 private final class Cover extends View {
   private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
   Cover(){super(Main.this);p.setTypeface(Typeface.DEFAULT_BOLD);setWillNotDraw(false);}
   protected void onDraw(Canvas c){
     Shooter s=shooter;if(!shows(s))return;
     c.drawColor(0xff101010);
     float k=getWidth()/640f,y=getHeight()/2f;
     boolean trouble=s!=null&&(s.failed||s.stuck);
     p.setTextSize(26*k);p.setColor(0xffffffff);
     c.drawText(trouble?s.title:"Closing",40*k,y-20*k,p);
     p.setTextSize(16*k);p.setColor(0xffc8c8c8);
     if(!trouble){c.drawText("Saving the last photos",40*k,y+10*k,p);return;}
     float at=y+10*k;
     for(String line:wrap(p,s.subtitle,getWidth()-80*k)){c.drawText(line,40*k,at,p);at+=22*k;}
     if(!s.stuck){p.setColor(0xffffffff);c.drawText(s.releaseFailed?"Bin: close the app":"Centre: try again     Bin: close the app",40*k,at+16*k,p);}
   }
 private String was="";
   private boolean shows(Shooter s){
     if(switching&&(s==null||!s.failed&&!s.stuck))return false;
     if(!exiting&&!quit&&(s==null||!s.done&&!s.stuck))return false;
     return !(quit&&!exiting&&s!=null&&s.armed&&!s.done&&!s.stuck);
   }
   /** Draws only when there is something new. Until 0.10 every photo drew the whole screen again. */
   void update(){
     Shooter s=shooter;boolean on=shows(s);hud.hide(4,on);
     String now=!on?"":(s==null?"":s.failed+" "+s.stuck+" "+s.title+" "+s.subtitle)+exiting;
     if(!now.equals(was)){was=now;invalidate();}
   }
 }
 private static java.util.List<String> wrap(Paint p,String s,float wide){
     java.util.List<String> l=new java.util.ArrayList<String>();String line="";
     for(String w:s.split(" ")){String t=line.length()==0?w:line+" "+w;if(p.measureText(t)>wide&&line.length()>0){l.add(line);line=w;}else line=t;}
     l.add(line);return l;
   }
}
