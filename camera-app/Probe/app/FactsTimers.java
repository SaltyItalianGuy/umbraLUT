// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import android.os.SystemClock;
import java.util.concurrent.*;

/** F12: how fine the clocks are and how late the system wakes a thread. */
final class FactsTimers extends Test {
 private static final int[] SLEEPS={1,2,5,10,20},LATER={5,15,40};
 FactsTimers(){super("F12","Clocks",'R',FACTS,0,18);}
 String decides(){return "How exact all later times are.";}
 private static long millis(boolean elapsed){return elapsed?SystemClock.elapsedRealtime():SystemClock.uptimeMillis();}
 /** The smallest step of a clock in ms, or -1 when it stands still. */
 private static long step(boolean elapsed){
    long end=System.nanoTime()+2000000000L,last=millis(elapsed),r=-1;
    for(int n=0;n<20&&System.nanoTime()<end;){long t=millis(elapsed);if(t!=last){if(r<0||t-last<r)r=t-last;last=t;n++;}}
    return r;
 }
 void run(Kit k)throws Throwable{
    k.note("This takes 15 seconds.");
    long back=0,fine=Long.MAX_VALUE,last=System.nanoTime();
    for(int i=0;i<200000;i++){long t=System.nanoTime(),d=t-last;if(d<back)back=d;else if(d>0&&d<fine)fine=d;last=t;}
    k.check();long elapsed=step(true),up=step(false);k.check();
    long n=System.nanoTime(),e=millis(true),u=millis(false);
    k.sleep(10000);
    n=System.nanoTime()-n;e=millis(true)-e;u=millis(false)-u;
    long[][] slept=new long[SLEEPS.length][50],late=new long[LATER.length][20];
    for(int i=0;i<SLEEPS.length;i++)for(int j=0;j<50;j++){long t=System.nanoTime();Thread.sleep(SLEEPS[i]);slept[i][j]=System.nanoTime()-t;k.check();}
    for(int i=0;i<LATER.length;i++)for(int j=0;j<20;j++){
       final CountDownLatch gate=new CountDownLatch(1);final long[] at=new long[1];long t=System.nanoTime();
       k.screen.ui.postDelayed(new Runnable(){public void run(){at[0]=System.nanoTime();gate.countDown();}},LATER[i]);
       boolean heard=gate.await(3,TimeUnit.SECONDS);
       // The screen's thread also stands still while the camera takes the screen away. That is no wrong answer.
       k.check();k.need(heard,"The screen's thread does not answer");late[i][j]=at[0]-t;
    }
    k.put("nanoTime step ns",fine);k.put("nanoTime goes back ns",-back);k.put("elapsedRealtime step ms",elapsed);k.put("uptimeMillis step ms",up);
    k.put("in the same 10 s","nanoTime us="+n/1000+" elapsedRealtime ms="+e+" uptimeMillis ms="+u);
    for(int i=0;i<SLEEPS.length;i++)k.put("sleep "+SLEEPS[i],Facts.times(slept[i]));
    for(int i=0;i<LATER.length;i++)k.put("postDelayed "+LATER[i],Facts.times(late[i]));
    k.note("Finest step: "+fine+" ns");k.note("Sleep of 1 ms: "+Facts.times(slept[0]));k.note("Message after 5 ms: "+Facts.times(late[0]));
    k.need(back==0,"nanoTime goes back by ns="+-back);
 }
}
