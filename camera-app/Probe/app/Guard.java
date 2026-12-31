// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.io.File;

/** Ends the app when a test shows no sign of life for 20 seconds. Like Watch in umbraLUT: its own thread, and it calls nothing of
    Sony's, because the call that is stuck may be holding Sony's software. Runs in every stage. The sign of life is Trace.beat(). */
final class Guard extends Thread {
 static final long LIMIT=20000;
 private static final long QUIET=2500;
 /** Added while a step may take longer, in ms. Set it back afterwards. */
 volatile long extra;
 private volatile boolean over;
 private final ProbeStage stage;private final File root;
 Guard(ProbeStage stage,File root){super("ProbeGuard");this.stage=stage;this.root=root;setDaemon(true);}
 void end(){over=true;}
 public void run(){
    stage.log.beat();
    while(!over){
       nap(500);
       if(over||stage.log.quiet()<LIMIT+extra)continue;
       long quiet=stage.log.quiet();stage.stuck(quiet);
       stage.log.mark("WATCH no sign of life for ms="+quiet);
       stage.awake(false);
       stage.say("This test hangs","Waiting for the card, then the app closes itself.");
       boolean calm=settled(root);
       if(over)return;
       if(!calm){stage.say("This test hangs","The card is busy. When its light is off, switch the camera off.");return;}
       stage.say("Closing the app","Switch the camera off and on before the next test.");
       nap(2500);
       stage.end();
       return;
    }
 }
 static void nap(long ms){try{Thread.sleep(ms);}catch(InterruptedException ignored){}}
 /** True once no photo file has changed for a while. A card that does not answer counts as busy. */
 static boolean settled(File root){
    final File dcim=new File(root,"DCIM");final long[] now=new long[1];long last=-1,since=0;
    for(long end=System.nanoTime()+40000000000L;System.nanoTime()<end;nap(500)){
       if(!Watch.limited(5000,new Runnable(){public void run(){now[0]=Watch.sum(dcim);}}))return false;
       long t=System.nanoTime();
       if(now[0]!=last){last=now[0];since=t;}
       else if((t-since)/1000000>=QUIET)return true;
    }
    return false;
 }
}