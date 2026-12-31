// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;

/**
 * RAW-LUT: only a RAW with the look inside, as proven in Probe 0.95 with six quick photos. Every photo is developed as soon as it comes, while its data
 * goes to a waiting place. The developed picture becomes a tiny one that keeps Sony's promise and gives the RAW its number, its notes and
 * its white balance. Nothing is developed later, so the white balance is always that of the photo. RawOut does the rest.
 */
final class Solo implements Order {
 /** Three wait in their places, one more in a spare area, and the last one in Sony's place. By then the first RAW is out. */
 static final int GROUP=6;
 private final Shooter s;private final Pieces pieces;private final RawOut raw;
 /** The photo at hand: undeveloped, developed, and its tiny picture. Exactly one save is promised for it. */
 private Object last;private volatile Object image,keeper;private int n;
 /** block: Sony's place is in use for a moment. saving: the tiny picture is made and saved. */
 private volatile boolean block,saving;private Thread saver;private Looks.Look use;private boolean worn;
 /** The photo that is in Sony's place because everything is taken, or 0. The shutter stays shut until a RAW is out. */
 private volatile int stay;
 Solo(Shooter s,Pieces p){this.s=s;pieces=p;raw=s.raw;}

 private boolean coming(){return s.flying||s.flyingRaw!=null;}
 public int count(){return raw.left()+(s.flyingRaw!=null?1:0);}
 public boolean full(){return stay>0;}
 public boolean open(){return !block&&!coming()&&stay==0;}
 public boolean soon(){return !s.flying&&stay==0&&(s.flyingRaw!=null?!saving&&(place()>=0||!pieces.has(Pieces.SPARE)):block);}
 public boolean tight(){return false;}
 public boolean idle(){return !saving&&!block&&last==null;}
 public boolean stays(){return image!=null||keeper!=null||last!=null;}
 public void give(){}
 /** A free waiting place, or -1. */
 private int place(){return !pieces.isFull(0)?0:!pieces.isFull(Pieces.UPPER)?Pieces.UPPER:!pieces.isFull(1)?1:-1;}

 public void step()throws Exception{
    if(s.flying){s.idle(10);return;}
    if(s.flyingRaw!=null){if(saving)s.idle(5);else{arrival();s.again(0);}return;}
    if(saving){s.idle(10);return;}
    if(stay>0){
       int k=place();if(k<0){s.idle(10);return;}
       pieces.park(last,k);raw.only(stay,k);Object x=last;last=null;s.release(x,true);s.lock(false);s.log.mark("ROOM photo "+stay+" left Sony's place");stay=0;s.tally();s.tell();s.again(0);return;
    }
    if(raw.dead()&&!s.leave){s.simpler("the RAW files failed");s.again(0);return;}
    if(s.leave){s.finish();return;}
    s.idle(100);
 }
 private void arrival()throws Exception{
    block=true;n=s.shots;s.doing="developing photo "+n;s.stage="Photo "+n+" developing";s.log.beat();
    use=s.looks.take(s.flyingLook);worn=s.flyingWorn;raw.expect(n,s.flyingLook,s.flyingTable);last=s.flyingRaw;s.flyingRaw=null;s.tell();
    try{
       int k=place();if(k<0&&!pieces.has(Pieces.SPARE)){pieces.spare();k=Pieces.SPARE;s.log.mark("ROOM photo "+n+" goes into the spare area");}
       if(k>=0){image=both(last,k);raw.only(n,k);s.release(last,true);last=null;}
       else{image=s.make(last,false,false);stay=n;s.log.mark("ROOM photo "+n+" stays in Sony's place");}
       if(!s.leave){s.cam.startPreview();s.liveAt=Shooter.now();if(stay==0)s.lock(false);}
       s.fired=false;s.readyAt=Shooter.now();saving=s.storing=true;
    }finally{block=false;}
    s.log.line("FREE put away ms="+(s.readyAt-s.requested)+" inside="+raw.inside()+" ready="+s.open());
    s.screen.shutter(false,false);s.tally();s.tell();small();
 }
 /** Develops it, and copies its data to place k beside that. */
 private Object both(final Object x,final int k)throws Exception{
    final Throwable[] bad=new Throwable[1];
    Thread c=new Thread("UmbraCopy"){public void run(){try{pieces.park(x,k);}catch(Throwable t){bad[0]=t;}}};
    c.start();Object f=null;boolean ok=false;
    try{f=s.make(x,false,false);}finally{c.join(15000);ok=!c.isAlive()&&bad[0]==null;if(!ok)s.release(f,true);}
    if(!ok)throw new java.io.IOException("Copy: "+(bad[0]==null?"it got stuck":Trace.why(bad[0])));
    return f;
 }
 private void small(){
    final int n=this.n;
    saver=new Thread("UmbraSmall"){public void run(){
       try{
          // The RAW files failed after this photo was asked for. Then the full picture is all there will be of it.
          if(raw.dead()){keeper=image;image=null;s.noRaw(n);save(n,"");return;}
          // With an area free, the tiny picture could end up there and leave no room for the save.
          int free=2-pieces.areas();
          try{if(free>0)pieces.occupy(free);keeper=s.scale(image,624,416);}
          // Without a tiny picture the full one keeps the promise.
          catch(Exception e){s.log.mark("SMALL photo "+n+" "+Trace.why(e));}
          finally{pieces.vacate();}
          if(keeper==null)keeper=image;else s.release(image,true);
          image=null;tone();save(n,"");
       }catch(Throwable t){if(s.sideError==null)s.sideError=t;s.log.mark("SIDE "+Trace.why(t));}
       finally{s.looks.done(use);use=null;synchronized(s.mouth){saving=s.storing=false;}s.tally();s.tell();s.again(0);}
    }};saver.start();
 }
 /** The gallery shows this picture, and Sony makes the preview inside the RAW from it. It has the look from the live view already when that
     was on. Without the look it is still good for its promise. */
 private void tone(){
    Object o=keeper;if(worn||use==null)return;
    try{
       int w=(Integer)Shooter.call(o,"getWidth"),h=(Integer)Shooter.call(o,"getHeight");if(w>700)return;
       use=s.looks.ready(use);if(use==null)throw new java.io.IOException("No look");
       pieces.tone(o,w,h,use.table());
    }catch(Exception e){s.log.mark("PREVIEW photo "+n+" without the look: "+Trace.why(e));}
 }
 private void save(int n,String when)throws Exception{
    // The camera refuses this after 5 s when there is no whole area free, while a save would wait for it without end.
    pieces.area();s.stage="Photo "+n+" saving its small picture";Object o=keeper;keeper=null;
    s.hand(o,"small picture of photo "+n+when,false,n);
 }

 // Closing.
 public Thread[] threads(){return new Thread[]{saver};}
 public void rescue(){
    if(saver!=null)try{saver.join();}catch(InterruptedException e){Thread.currentThread().interrupt();}
    boolean kept=stay>0;
    if(s.flyingRaw!=null){n=s.shots;last=s.flyingRaw;s.flyingRaw=null;raw.expect(n,s.flyingLook,s.flyingTable);}
    if(kept&&!s.removed&&last!=null){
       // Its small picture is saved already, only its data still needs a place.
       for(long end=Shooter.now()+12000;place()<0&&!raw.dead()&&Shooter.now()<end;)android.os.SystemClock.sleep(20);
       int k=place();if(k>=0)try{pieces.park(last,k);raw.only(stay,k);}catch(Throwable t){s.log.mark("RESCUE photo "+stay+" "+Trace.why(t));}
    }else if(!s.removed&&last!=null){
       // A place comes free when the RAW before it has its look.
       for(long end=Shooter.now()+8000;place()<0&&!raw.dead()&&Shooter.now()<end;)android.os.SystemClock.sleep(20);
       int k=place();
       if(k>=0)try{image=both(last,k);raw.only(n,k);}catch(Throwable t){s.log.mark("RESCUE photo "+n+" "+Trace.why(t));image=null;}
       if(image==null)try{image=s.make(last,false,false);s.log.mark("RESCUE photo "+n+" only as a JPEG");}catch(Throwable t){s.log.mark("RESCUE photo "+n+" "+Trace.why(t));}
    }
    s.release(last,true);last=null;
    // The blocks, the spare area and the full picture fill all three areas, and a save needs one. The tiny picture lies in the small pieces.
    if(keeper==null&&image!=null&&!s.removed&&!raw.dead()&&pieces.areas()>1)try{keeper=s.scale(image,624,416);}catch(Throwable t){s.log.mark("SMALL photo "+n+" "+Trace.why(t));}
    if(keeper==null){keeper=image;image=null;}
    s.release(image,true);image=null;
    if(keeper!=null){if(s.removed){s.release(keeper,true);keeper=null;}else try{save(n,", on closing");}catch(Throwable t){s.release(keeper,true);keeper=null;raw.jpeg(n,null);s.log.mark("RESCUE "+Trace.why(t));}}
    // The photos are nowhere else, so they get their time, also when the camera itself closes the app.
    raw.stop(s.stopped?15000:60000);
 }
}
