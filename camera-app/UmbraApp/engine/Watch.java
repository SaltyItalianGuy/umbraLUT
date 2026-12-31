// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.io.File;

/** Leaves the app when a step never returns. It runs in its own thread and calls nothing of Sony's, because the call that
    is stuck may be holding Sony's software. It can only end this app: a stuck image chip still needs the power switch. */
final class Watch extends Thread {
 static final long LIMIT=20000,QUIET=2500;
 /** Added while a long exposure runs. */
 volatile long extra;
 private final Shooter p;
 Watch(Shooter p){super("UmbraWatch");this.p=p;setDaemon(true);}
 /** Only while a photo is being taken, processed or saved, or the camera is being closed. And while the camera opens. Never in the live view. */
 private boolean working(){return !p.cleaned&&(p.opening||p.fired||p.working||p.done||p.stopped);}
 public void run(){
    p.log.beat();
    for(;;){
       nap(500);
       if(p.cleaned)return;
       // Shooting goes on beside a save, so a save that hangs has its own clock. So has a RAW file, with more time for a slow card.
       long save=p.savingAt,card=RawOut.cardAt;final boolean slow=card!=0&&Shooter.now()-card>2*LIMIT;boolean hangs=slow||save!=0&&Shooter.now()-save>LIMIT;
       if(!hangs){
          if(!working()){p.log.beat();continue;}
          // extra first: it goes back to 0 only after a beat.
          long most=LIMIT+extra;if(p.log.quiet()<most)continue;
       }
       final String where=slow?"Writing a RAW file":p.stage;
       // The stuck thread may be inside the log, so the note gets its own thread and a limit.
       limited(3000,new Runnable(){public void run(){p.log.mark("WATCH no progress for ms="+(slow?2*LIMIT:LIMIT)+" at "+where+". Closing the app.");}});
       p.stuck=true;
       p.phase("Stuck at "+where,"Checking the card, then closing the app.");
       if(!settled()){
          p.phase("Stuck at "+where,"The card is busy. When its light is off, switch the camera off.");
          return;
       }
       if(p.cleaned)return;
       p.phase("Closing the app","Switch the camera off and on before the next photo.");
       nap(2500);
       // Android's message, not a call of Sony's. Without it the camera might never go to sleep by itself again.
       limited(1000,new Runnable(){public void run(){p.screen.awake(false);}});
       p.screen.runOnUiThread(new Runnable(){public void run(){p.screen.finish();}});
       nap(1000);
       android.os.Process.killProcess(android.os.Process.myPid());
       return;
    }
 }
 private static void nap(long ms){try{Thread.sleep(ms);}catch(InterruptedException ignored){}}
 /** False when it did not end in time. */
 static boolean limited(long ms,Runnable r){
    Thread t=new Thread(r,"UmbraWatchStep");t.setDaemon(true);t.start();
    try{t.join(ms);}catch(InterruptedException ignored){}
    return !t.isAlive();
 }
 /** True once no photo file on the card has changed for a while. A card that does not answer counts as busy. */
 private boolean settled(){
    if(p.checkCard==null)return true;
    final long[] now=new long[1];long last=-1,since=0;
    for(long end=System.nanoTime()+40000000000L;System.nanoTime()<end;nap(500)){
       if(!limited(5000,new Runnable(){public void run(){now[0]=sum(p.checkCard.dcim);}}))return false;
       long t=System.nanoTime();
       if(now[0]!=last){last=now[0];since=t;}
       else if((t-since)/1000000>=QUIET)return true;
    }
    return false;
 }
 static long sum(File dcim){
    long n=0;File[] dirs=dcim.listFiles();
    if(dirs!=null)for(File d:dirs){File[] f=d.listFiles();if(f!=null)for(File x:f)n+=x.length()*31+x.lastModified()/1000+7;}
    return n;
 }
}
