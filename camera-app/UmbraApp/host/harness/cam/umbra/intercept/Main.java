// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import android.content.SharedPreferences;
import android.hardware.Camera;
import android.os.*;
import java.io.*;
import java.util.*;

/** The part of app/Main.java that the camera's code talks to, without a screen. closed(), close(), leave() and the button are copied from there. */
class Main {
 static final String NAME="umbraLUT",VERSION="HARNESS";
 final Handler ui=new Handler(Looper.getMainLooper());final HandlerThread thread=new HandlerThread("UmbraCapture");final Handler worker;
 final Trace log=new Trace();final Looks looks;final Shooter.Plan plan=new Shooter.Plan();final Sd.Session card;
 volatile Shooter shooter;volatile boolean simple,dng,quit,exiting,over;volatile String rawWhite="";volatile int exposure;private volatile boolean viewed;
 final List<String> notices=Collections.synchronizedList(new ArrayList<String>());
 private final File own,front;private final SharedPreferences store;private Thread loader;
 Main(Sd.Session card,File own,File front,SharedPreferences store,Shooter.Plan p,boolean dng){
    this.card=card;this.own=own;this.front=front;this.store=store;plan.raw=p.raw;plan.lut=p.lut;this.dng=dng;looks=new Looks(store,log);thread.start();worker=new Handler(thread.getLooper());
 }
 void begin(){
    PackedLut.most=plan.raw?plan.lut?850:750:1500;
    worker.post(new Runnable(){public void run(){
       loader=new Thread("UmbraStart"){public void run(){log.open(card,own);try{looks.open(card.root,plan.raw&&plan.lut);}catch(Throwable e){log.mark("Looks "+Trace.why(e));}if(!looks.ready&&shooter!=null)shooter.unusable();}};loader.start();next();
    }});
 }
 private void next(){if(exiting)return;HostRun.opened();Shooter s=new Shooter(this,worker,log,looks,plan.copy());shooter=s;s.check(card);s.arm(new android.view.SurfaceHolder(){});}
 static void tap(String s){HostRun.heard(s);}
 boolean exiting(){return exiting;}
 boolean unlucky(){return exiting;}
 boolean simulated(){return true;}
 void opens(){}
 byte[] front()throws IOException{return java.nio.file.Files.readAllBytes(front.toPath());}
 void awake(boolean on){HostRun.awake=on;}
 void opened(Object ex,Camera camera){viewed=true;}
 void closing(){viewed=false;}
 void closed(Shooter s){
    awake(false);if(exiting)return;
    if(!quit&&(s.again||s.leave&&!s.failed)){next();return;}
    if(s.failed)return;
    ui.post(new Runnable(){public void run(){close();}});
 }
 void close(){
    if(exiting)return;exiting=true;
    worker.post(new Runnable(){public void run(){Shooter s=shooter;if(s==null||s.cleaned)over();else{s.stopped=true;s.cleanup.run();after(s);}}
       private void after(final Shooter s){if(s.cleaned)over();else worker.postDelayed(new Runnable(){public void run(){after(s);}},50);}
       private void over(){try{loader.join(5000);}catch(InterruptedException e){}looks.close();log.close(own);thread.quit();over=true;}
    });
 }
 void leave(){Shooter s=shooter;quit=true;if(s==null||s.done||!s.armed)close();else{s.leave=true;s.nudge();}}
 void half(final boolean down){final Shooter x=shooter;if(x==null||x.done)return;x.near(down);if(x.armed)worker.post(new Runnable(){public void run(){x.press(down);}});}
 void full(){Shooter x=shooter;if(x!=null&&!x.done)x.ask(Shooter.now());}
 void shutter(boolean hold,boolean busy){}
 void whiter(){}
 void settle(){}
 void sign(){}
 void changed(){}
 void focused(boolean ok){}
 boolean manualFocus(){return true;}
 int exposure(){return viewed?exposure:0;}
 void notice(String s){log.line("NOTICE "+s);notices.add(s);}
 boolean dng(){return dng;}
 boolean preview(){return true;}
 String rawWhite(){return rawWhite;}
 void rawWhite(String key){rawWhite=key;}
 /** The user takes the first one that the look has. */
 void askWhite(String own){Looks.Look l=looks.now;if(l!=null&&!l.file.whites.isEmpty()){rawWhite=l.file.whites.get(0).key();shooter.nudge();}}
 SharedPreferences getSharedPreferences(String name,int mode){return store;}
 android.content.pm.ApplicationInfo getApplicationInfo(){android.content.pm.ApplicationInfo i=new android.content.pm.ApplicationInfo();i.nativeLibraryDir="lib";return i;}
 void runOnUiThread(Runnable r){ui.post(r);}
 void finish(){}
}
