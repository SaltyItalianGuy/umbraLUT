// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import android.os.*;
import android.view.*;
import android.widget.FrameLayout;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** Runs the tests that the menu asked for, one after another on its own thread, in a process of its own that ends afterwards. Knows
    nothing about the camera: a test opens it, and closes it or leaves that to Kit.atEnd(). */
abstract class ProbeStage extends ProbeScreen {
 /** What the menu hands over: the tests, the journal's next number, and when a button was last pressed. */
 static final String IDS="ids",SEQ="seq",PRESSED="pressed";
 /** The camera falls asleep 60 s after the last press. */
 private static final int AWAKE=45000;
 final Trace log=new Trace();
 private volatile Kit kit;private volatile Journal journal;
 /** Leave as soon as it is safe. */
 volatile boolean stopped;
 /** A record BEGIN has no end yet. */
 private volatile boolean open;
 private volatile String crashed;
 volatile Kit.Keys listener;volatile SurfaceHolder surface;
 private volatile long pressed;
 private Thread worker;private boolean gone;
 /** Counted down when the camera is closed and the journal is complete. */
 private final CountDownLatch done=new CountDownLatch(1);

 /** One of the names in Test. */
 abstract String stage();
 private boolean camera(){return !stage().equals(Test.FACTS)&&!stage().equals(Test.BENCH);}
 protected void onCreate(Bundle b){
    super.onCreate(b);
    // Android may start a stage again that was cut off. It must not repeat what may have frozen the camera.
    if(b!=null){done.countDown();finish();return;}
    pressed=getIntent().getLongExtra(PRESSED,0);
    Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler(){public void uncaughtException(Thread t,Throwable e){crash(t,e);}});
    awake(true);
    worker=new Thread("ProbeStage"){public void run(){
       try{work();}
       catch(Throwable e){log.mark("STAGE "+Trace.why(e));say("This part cannot run",Trace.why(e));Guard.nap(4000);}
       awake(false);
       Kit k=kit;if(k!=null){log.close(own());k.guard.end();}
       done.countDown();
       ui.post(new Runnable(){public void run(){finish();}});
       leave();
    }};
    worker.start();
 }
 void under(FrameLayout root){
    if(!camera())return;
    SurfaceView v=new SurfaceView(this);v.getHolder().setType(SurfaceHolder.SURFACE_TYPE_PUSH_BUFFERS);
    v.getHolder().addCallback(new SurfaceHolder.Callback(){
       public void surfaceCreated(SurfaceHolder h){surface=h;}
       public void surfaceChanged(SurfaceHolder h,int f,int w,int g){}
       public void surfaceDestroyed(SurfaceHolder h){surface=null;stopped=true;}
    });
    root.addView(v,new FrameLayout.LayoutParams(-1,-1));
 }
 int background(){return camera()?0x90101010:super.background();}
 /** The spare log of each stage lies in a folder of its own. */
 private File own(){File f=new File(getFilesDir(),stage());f.mkdirs();return f;}

 // On the stage's thread.
 private void work()throws Exception{
    Sd.Session card=new Sd.Session();File folder=folder(card);
    Journal j=journal(folder);journal=j;
    List<Journal.Rec> all=j.read();
    if(Journal.after(all)!=getIntent().getIntExtra(SEQ,-1))return;
    boolean a7=Body.a7();
    if(!a7&&!stage().equals(Test.FACTS))throw new IOException("Only for the "+Body.A7);
    log.open(card,own());log.line("PART "+stage()+" / "+Spare.text());
    Kit k=new Kit(this,j,log,new Guard(this,card.root),card,folder);kit=k;k.guard.start();
    List<Test> tests=Plan.tests(a7);
    try{
       for(String id:getIntent().getStringArrayExtra(IDS)){
          Test t=find(tests,id);
          if(stopped)break;
          String no=new Plan(tests,j.read()).locked(t);
          if(no!=null)log.line(id+" not run: "+no);else if(!one(k,t))break;
       }
    }finally{close(k);}
 }
 private Test find(List<Test> tests,String id){
    for(Test t:tests)if(t.id.equals(id)&&t.stage.equals(stage()))return t;
    throw new IllegalArgumentException(id+" does not belong here");
 }
 /** False when no other test should follow in this process. */
 private boolean one(Kit k,Test t)throws IOException{
    title=t.id+" "+t.title;synchronized(notes){notes.clear();}draw();
    if(Shooter.now()-pressed+t.seconds*1000L>AWAKE)try{k.ask("The camera must not fall asleep. Press the centre button to go on.");}catch(Stopped e){return false;}
    log.mark("BEGIN "+t.id+" "+t.title);
    open=true;boolean on=true;
    // Without a record on the card the test does not run.
    try{journal.put("BEGIN",t.id,"class="+t.risk+" photos="+t.photos);}catch(IOException e){open=false;throw e;}
    k.test=t;long at=Shooter.now();String tag="END",text;
    try{t.run(k);text="ms="+(Shooter.now()-at);}
    catch(Fail e){tag="FAIL";text=e.getMessage();}
    catch(Stopped e){tag="SKIP";text=Plan.STOPPED+" by the owner or the camera";on=false;}
    catch(Throwable e){tag="SKIP";text=Plan.ERROR+": "+Trace.why(e);trace(e);on=false;}
    if(crashed!=null){tag="SKIP";text=Plan.ERROR+": "+crashed;on=false;}
    listener=null;k.guard.extra=0;
    try{end(t.id,tag,text);}finally{k.test=null;}
    return on;
 }
 private void end(String name,String tag,String text)throws IOException{
    log.mark(tag+" "+name+" "+text);journal.put(tag,name,text);open=false;
 }
 private void trace(Throwable e){
    StringBuilder s=new StringBuilder("ERROR "+e);int n=0;
    for(StackTraceElement x:e.getStackTrace())if(n++<12)s.append(" / ").append(x.getClassName()).append('.').append(x.getMethodName()).append(':').append(x.getLineNumber());
    log.line(s.toString());
 }
 /** Closes what the tests left open, the camera above all. It has a record of its own under the stage's name. The camera is closed
     even when the card no longer takes records. */
 private void close(Kit k)throws IOException{
    if(!k.keeps())return;
    title="Closing the camera";synchronized(notes){notes.clear();}draw();
    IOException card=null;
    open=true;
    try{journal.put("BEGIN",stage(),"closing");}catch(IOException e){card=e;}
    String tag="END",text="closed";
    try{k.close();}catch(Throwable e){tag="SKIP";text=Plan.ERROR+": "+Trace.why(e);}
    if(card!=null)throw card;
    end(stage(),tag,text);
 }

 // Leaving.
 void removed(){stopped=true;}
 protected void onPause(){
    long quiet=log.quiet();stopped=true;
    if(done.getCount()>0){
       if(open)record("PAUSE",Journal.quiet(quiet));
       log.mark("PAUSE by the camera, last sign of life ms="+quiet);
       awake(false);
       Kit k=kit;Test t=k==null?null:k.test;if(t!=null)t.paused(k);
       // Sony's software must not start while the camera is still being closed.
       try{done.await(8,TimeUnit.SECONDS);}catch(InterruptedException ignored){}
    }
    super.onPause();
 }
 protected void onDestroy(){super.onDestroy();synchronized(this){gone=true;}leave();}
 /** The process ends once the screen is gone and the camera is closed, never before. */
 private synchronized void leave(){if(gone&&done.getCount()==0)android.os.Process.killProcess(android.os.Process.myPid());}
 /** With a limit, because the stage's thread may hang inside the journal. */
 private void record(final String tag,final String text){
    final Kit k=kit;final Journal j=journal;if(k==null||j==null)return;
    Watch.limited(3000,new Runnable(){public void run(){try{j.put(tag,k.name(),text);}catch(IOException e){log.mark("JOURNAL "+Trace.why(e));}}});
 }
 /** The guard found no sign of life. */
 void stuck(long quiet){stopped=true;if(open)record("WATCH","ms="+quiet);}
 /** Ends the process although something in it hangs. */
 void end(){
    ui.post(new Runnable(){public void run(){finish();}});
    Guard.nap(1000);android.os.Process.killProcess(android.os.Process.myPid());
 }
 private void crash(Thread t,Throwable e){
    crashed=Trace.why(e);stopped=true;trace(e);
    if(open)record("CRASH",crashed);
    awake(false);log.flush();
    // The test ends by itself where that is possible, so that a photo is saved and the camera closed. The guard ends one that hangs.
    if(t!=worker)try{done.await(60,TimeUnit.SECONDS);}catch(InterruptedException ignored){}
    Guard.nap(1200);android.os.Process.killProcess(android.os.Process.myPid());
 }

 // Screen and buttons.
 private volatile String title="Starting",question,foot;private volatile int answer;
 private final ArrayDeque<String> notes=new ArrayDeque<String>();
 void note(String s){synchronized(notes){notes.add(s);if(notes.size()>12)notes.remove();}draw();}
 void say(String s,String line){title=s;synchronized(notes){notes.clear();}note(line);}
 /** null takes the question away. */
 void ask(String text,String under){answer=0;question=text;foot=under;draw();}
 /** The button that answered the question, or 0. */
 int answer(){return answer;}
 private void draw(){
    ArrayList<Row> l=new ArrayList<Row>();String q=question;
    if(q!=null)l.add(new Row(q,"",AMBER));
    synchronized(notes){for(String s:notes)l.add(new Row(s,"",WHITE));}
    show(title,l,-1,stopped?"Stopping":q!=null?foot:"MENU: stop");
 }
 void key(int key){
    if(key==MENU){stopped=true;log.mark("MENU, the owner wants to stop");draw();}
    else if(question!=null)answer=key;
 }
 public boolean dispatchKeyEvent(KeyEvent e){
    pressed=Shooter.now();
    Kit.Keys l=listener;if(l!=null&&l.key(e))return true;
    return super.dispatchKeyEvent(e);
 }
}
