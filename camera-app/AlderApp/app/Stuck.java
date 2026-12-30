// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.alder.intercept;

import android.os.*;

/** Notes in the log when the screen's thread hangs, and where. */
final class Stuck implements Runnable {
 private static final int LIMIT=1500;
 private final Handler ui;private final Trace log;private volatile long beat;private volatile boolean over;
 Stuck(Handler ui,Trace log){
   this.ui=ui;this.log=log;beat=Shooter.now();
   Thread t=new Thread(this,"AlderStuck");t.setDaemon(true);t.start();
 }
 void end(){over=true;}
 public void run(){
   Runnable tick=new Runnable(){public void run(){beat=Shooter.now();}};
   boolean told=false;long since=0;
   while(!over){
     ui.post(tick);SystemClock.sleep(500);
     long quiet=Shooter.now()-beat;
     if(quiet>LIMIT&&!told){
       told=true;since=beat;StringBuilder s=new StringBuilder("SCREEN stuck at");int n=0;
       for(StackTraceElement e:Looper.getMainLooper().getThread().getStackTrace())if(n++<14)s.append(' ').append(e.getClassName()).append('.').append(e.getMethodName()).append(':').append(e.getLineNumber());
       log.mark(s.toString());
     }else if(told&&quiet<LIMIT){told=false;log.mark("SCREEN back after ms="+(beat-since));}
     ui.removeCallbacks(tick);
   }
 }
}
