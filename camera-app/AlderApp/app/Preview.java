// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.alder.intercept;

import android.hardware.Camera;
import android.os.*;

/** The look in the live view, only an approximation of the real one. In RAW-LUT it is always on, because it does not reach the sensor's data
    (Probe 0.94). For JPEGs it must be off when the shutter fires, or the photo keeps it for good. So the half press takes it off, which
    takes 0.07 to 0.1 s, a full press waits until that is done, and it comes back when the photo's data has arrived (Probe 0.95).
    A thread of its own switches, one after the other. */
final class Preview {
 private final Shooter s;private final NativeLook live;private final boolean always;
 private final HandlerThread thread;private final Handler q;
 private volatile Profile look;private volatile boolean allowed,refused,ended;
 /** want: what was asked for last. bare: the look is off, and stays off until somebody asks for it. */
 private boolean want;private volatile boolean bare=true;private Profile asked;
 Preview(Shooter s,Object ex,Camera cam,boolean always){
    this.s=s;this.always=always;live=new NativeLook(ex,cam,s.log);
    thread=new HandlerThread("AlderTint");thread.start();q=new Handler(thread.getLooper());
 }
 /** Any thread. */
 void set(boolean allow,Profile p){allowed=allow;look=p;refresh("changed");}
 /** A press may be taken. */
 boolean clear(){return always||bare;}
 /** The next photo's small picture gets the look from the live view. */
 boolean worn(){return always&&want&&!bare&&!refused;}
 /** Something happened that may change whether the look belongs there now. */
 synchronized void refresh(final String when){
    if(ended)return;
    final Profile p=look;final boolean on=allowed&&!refused&&p!=null&&(always||!s.half&&!s.flying&&s.pressed==0);
    if(on==want&&(!on||p==asked))return;
    want=on;asked=p;if(on)bare=false;
    q.removeCallbacksAndMessages(null);
    q.post(new Runnable(){public void run(){turn(on,p,when);}});
 }
 private void turn(boolean on,Profile p,String when){
    long t=Shooter.now();String bad=null,how="";
    try{
       if(on){how=live.on(p);if(live.shown==null){bad="not possible, "+how;refused=true;}}
       else{for(int i=0;i<3&&!live.off();i++)SystemClock.sleep(30);if(live.shown!=null)bad="did not come off";}
    }catch(Throwable e){bad=Trace.why(e);refused=true;for(int i=0;i<3&&!live.off();i++)SystemClock.sleep(30);}
    boolean off=live.shown==null;synchronized(this){if(off&&(!want||refused)){bare=true;if(refused)want=false;}}
    s.log.line("LIVE "+(on?"on ":"off ")+when+" ms="+(Shooter.now()-t)+(bad==null?"":" / "+bad));
    if(bad!=null){s.screen.notice(how.equals(NativeLook.PLAIN)?"NO LOOK PREVIEW: LIVE VIEW DISPLAY IS ON SETTING EFFECT OFF":"NO LOOK PREVIEW");refused=true;if(!off)s.reopen("the look did not come off the live view");}
    s.again(0);
 }
 /** Before the live view stops. Sony's own picture is back then, and the camera gets its memory back. */
 void close(){
    synchronized(this){ended=true;q.removeCallbacksAndMessages(null);}
    thread.quit();try{thread.join(4000);}catch(InterruptedException e){Thread.currentThread().interrupt();}
    if(!live.close())s.log.mark("LIVE look not taken off");
 }
}
