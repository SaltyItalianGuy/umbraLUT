// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Six quick photos and more after them, with or without a RAW for each one, as proven in Probe 0.92 (and 0.95).
 * The first photo is developed and gets its look at once. It is saved right after the shutter of the third. Every later one is copied aside
 * while Sony develops it, and a small picture made from that keeps its promise. When its turn comes the undeveloped photo goes back into
 * Sony's place, is developed again, and its look goes straight into the small picture, enlarged to full size.
 * Waiting places, in this order: the upper pieces, two blocks in one area, and a spare block in the third area once photo 1 is saved.
 * The sixth stays in Sony's place. That place must be empty for a shot, so a press is possible whenever what lies there has a copy or is not needed any more.
 * The steps run on the camera's thread. UmbraSave, UmbraShrink and UmbraGrow work beside it, never two of them on the same memory.
 */
final class Five implements Order {
 static final int GROUP=6;
 /** One photo from its arrival until it is saved. at: where its undeveloped data waits, or -1. keeper: what keeps its promise. */
 private static final class Photo{int n,/** Its number since the last pause. */k;volatile int at=-1;Looks.Look look;volatile Object keeper;boolean gold;}
 private final Shooter s;private final Pieces pieces;
 /** Writes the RAW files, or null. */
 private final RawOut raw;
 /** Not saved yet, oldest first. */
 final List<Photo> all=new CopyOnWriteArrayList<Photo>();
 /** The open undeveloped photo in Sony's place, whose data lies in there, and the photo that has its only copy there. */
 private Object last;private Photo inside;private volatile Photo only;
 /** The developed photo that gets its look, whose it is, and whether it carries its own promise. */
 private Object image;private volatile Photo current;private boolean own;
 /** The one that is being saved, the same way, and the enlarged picture. */
 private volatile Object outgoing,extra;private volatile Photo out;private boolean outOwn;
 /** block: Sony's place is in use for a moment. looking: a look runs or waits to be ended. due: a look has to start.
     finished: the look of the photo to be saved is complete. poured: the links and the pieces are free again. */
 private volatile boolean block,saving,shrinking,growing,landing,looking,due,finished,poured=true;
 private Thread saver,shrinker,grower;
 private int held;
 private synchronized void hold(int d){held+=d;}
 Five(Shooter s,Pieces p){this.s=s;pieces=p;raw=s.raw;p.direct=true;}

 public int count(){return all.size()+(s.flyingRaw!=null?1:0);}
 private boolean coming(){return s.flying||s.flyingRaw!=null;}
 public boolean full(){return only!=null||count()+(s.flying?1:0)>=GROUP;}
 public boolean open(){return !block&&!s.blocked&&!coming()&&!full();}
 /** Not ready, but only until a photo is put away or a step of about half a second is over. A press now is taken right after it. */
 public boolean soon(){
    if(s.flying||count()>GROUP-1)return false;
    if(s.flyingRaw!=null)return ahead||!saving&&!shrinking&&!held()&&room();
    return sure||only==null&&(block||s.blocked);
 }
 /** Whether the photo that is here now can be put away at once. */
 private volatile boolean sure;
 private boolean room(){return all.isEmpty()||!pieces.hasRoom()||place()>=0;}
 /** A pause counts from the press, and from the moment the shutter was open again. */
 private static final long AFTER=700;
 private boolean recent(){return s.about()||Shooter.now()-s.pressedAt<Shooter.PACE||Shooter.now()-s.openAt<AFTER;}
 /** A look goes straight into the picture that will be saved, so there is no area to develop a new photo. The save comes first then. */
 private boolean held(){return looking&&(landing||extra!=null);}
 /** The first photo is saved between two shots: from the shutter of the third until that photo is put away. */
 private volatile boolean ahead;private Photo hushed;private int series;
 private boolean between(){return looking&&own&&current!=null&&current.n+2==s.shots+1&&!pieces.hasRoom();}
 public boolean tight(){return between();}
 /** The card is kept free of RAWs for the saves that the shutter waits for. For every save it cost the RAWs 3 s in all (Probe 0.91). */
 private volatile boolean quiet;private volatile long quietAt;
 private synchronized void hush(boolean v){if(v!=quiet&&raw!=null){quiet=v;quietAt=Shooter.now();raw.quiet(v);}}
 public boolean stays(){return !all.isEmpty();}
 public boolean idle(){return all.isEmpty()&&!saving&&!shrinking;}

 /** A press is taken. What lies in Sony's place has a copy, so the place can go back. */
 public void give()throws Exception{
    if(last==null)return;
    Object r=last;last=null;inside=null;s.release(r,true);s.lock(false);
 }
 private Object make(Object raw,boolean give)throws Exception{Object x=s.make(raw,give,false);hold(1);return x;}
 private void drop(Object x){if(x!=null){s.release(x,true);hold(-1);}}
 private void step(Photo p,String what){s.doing=what+" photo "+p.n;s.stage="Photo "+p.n+" "+what;s.log.mark("FIVE photo "+p.n+" "+what+" waiting="+all.size());}
 private void reopen()throws Exception{s.cam.startPreview();s.liveAt=Shooter.now();s.lock(false);}
 /** A free waiting place, or -1. The pieces come second: with one photo in a block and one in the pieces, nothing has to move
     before a save beside the next look. */
 private int place(){return !pieces.hasRoom()?!pieces.isFull(Pieces.UPPER)?Pieces.UPPER:-1:!pieces.isFull(0)?0:!pieces.isFull(Pieces.UPPER)?Pieces.UPPER:!pieces.isFull(1)?1:-1;}
 /** The photo after the one that is being saved, when at most one more waits behind it. A finished save takes its photo off the list a moment
     before it says so. In 0.12 the wrong photo could be taken in that moment, so this looks at one unchanging copy of the list. */
 private Photo next(){
    Photo[] a=all.toArray(new Photo[0]);if(a.length<2||a[0]!=out)return null;
    int c=0;for(int k=2;k<a.length;k++)if(a[k].at>=0)c++;return c<2?a[1]:null;
 }
 private void failed(Throwable t){if(s.sideError==null)s.sideError=t;s.log.mark("SIDE "+Trace.why(t));}

 /** One step. Queues itself again. */
 public void step()throws Exception{
    pieces.third=!s.flying&&!recent();
    Photo c=current;
    if(c!=null&&c.k<=2&&looking&&!saving&&hushed!=c&&pieces.share()>=75){hushed=c;hush(true);}
    // When the save cannot start after all, the RAWs go on.
    if(quiet&&!saving&&!pieces.busy()&&Shooter.now()-quietAt>900)hush(false);
    if(s.flying){
       // Right after the shutter of the third photo the first one is saved, if its look is done.
       if(!ahead&&!s.leave&&s.shut()&&between()&&last==null&&!pieces.busy()&&!shrinking&&!saving&&extra==null&&pieces.areas()==0){
          ahead=true;s.log.mark("SAVE between shots, photo "+c.n+" right after the shutter of photo "+(s.shots+1));save();
       }
       s.idle(10);return;
    }
    if(s.flyingRaw==null)ahead=false;
    if(ahead){beside();ahead=false;s.again(0);return;}
    if(s.flyingRaw!=null&&(saving||!held())){if(saving||shrinking||raw!=null&&raw.waiting()&&pieces.hasRoom()&&place()<0)s.idle(5);else{hush(false);arrival();s.again(0);}return;}
    if(due){
       // Beside a save there is no area for a second full picture. The look that goes straight into it waits for the end of the save.
       if(poured&&(own||!saving)&&s.pressed==0&&s.looks.prepare(current.look)){due=false;look();s.again(0);}else s.idle(10);
       return;
    }
    if(saving&&finished&&last!=null&&!looking&&!shrinking&&s.pressed==0&&only==null&&!(s.open()&&recent())){Photo n=next();if(n!=null&&fetch(n,true)){s.again(0);return;}}
    if(saving||shrinking){s.idle(10);return;}
    if(looking){
       if(!landing&&pieces.busy()&&!growing&&(full()||s.leave)&&extra==null&&!own)grow();
       if(landing||pieces.busy()||s.open()&&recent()){s.idle(10);return;}
       save();s.again(0);return;
    }
    if(!all.isEmpty()){
       // The fourth or fifth photo never came, so nothing can be developed again. Closing saves the small pictures.
       if(last==null&&s.leave){s.finish();return;}
       // This shuts the shutter for about half a second. Not in the middle of quick photos, as long as there is room.
       if(s.pressed!=0||s.open()&&recent()){s.idle(10);return;}
       s.log.beat();if(fetch(all.get(0),false))s.again(0);else s.idle(10);return;
    }
    if(s.leave){s.finish();return;}
    s.idle(100);
 }
 private Photo come(){
    Photo p=new Photo();p.n=s.shots;p.look=s.flyingLook;block=true;if(all.isEmpty()&&!saving)series=0;p.k=++series;
    if(raw!=null){if(raw.dead())s.noRaw(p.n);else raw.expect(p.n);}all.add(p);last=s.flyingRaw;inside=only=p;s.flyingRaw=null;s.tell();return p;
 }
 /** The third photo, while the first one is being saved. */
 private void beside()throws Exception{
    sure=true;Photo p=come();long w=Shooter.now();
    // Sony's save waits for the developing when that starts first, and both together then take 0.3 s longer (Probe 0.87 to 0.89).
    while(saving&&Shooter.now()-w<600){long b=s.savingAt;if(b!=0&&Shooter.now()-b>=12)break;android.os.SystemClock.sleep(2);}
    step(p,"developing beside the save");Object f=make(last,false);p.keeper=f;
    saver.join(15000);
    if(saving)throw new IllegalStateException("The save got stuck");
    if(s.sideError!=null)throw new java.io.IOException(Trace.why(s.sideError));
    pieces.blocks();pieces.park(last,0);p.keeper=null;tucked(p,0,f);done(p);
 }
 private void arrival()throws Exception{
    sure=room();Photo p=come();
    if(all.size()==1){
       if(pieces.hasRoom()&&!pieces.isFull(0)&&!pieces.isFull(1))pieces.dropRoom();
       int q=raw==null?-1:place();if(raw!=null&&q<0)q=spot(false);
       step(p,"developing");image=both(last,q,true);if(raw!=null)raw.only(p.n,q);last=null;inside=only=null;current=p;own=true;reopen();
       try{pieces.fits(image);}
       catch(Exception e){
          // Another size, for example JPEG M. It cannot be enlarged either, so one at a time takes over, before anything waits.
          Object x=image;image=null;current=null;all.clear();hold(-1);s.odd(p.n,x,p.look,e);done(p);return;
       }
       due=true;done(p);return;
    }
    int k=place();if(k<0&&!pieces.hasRoom()){pieces.blocks();k=place();}
    // Photo 1 is saved already, and nothing is developed. So the third area can take this photo at once, and the shutter opens for one more.
    if(k<0&&image==null&&outgoing==null&&extra==null&&!saving&&held==0&&pieces.areas()==1&&all.get(0).k>1&&all.size()<GROUP&&!s.leave){
       pieces.spare();k=Pieces.SPARE;s.log.mark("ROOM for one more quick photo, "+p.n+" goes into the third area");
    }
    // With every place taken it stays in Sony's place, and the shutter stays shut until one is free.
    if(k<0){s.cam.startPreview();s.liveAt=Shooter.now();}else tuck(p,k);
    done(p);
 }
 private void done(Photo p){
    block=sure=false;s.fired=false;s.readyAt=Shooter.now();
    s.log.line("FREE put away ms="+(s.readyAt-s.requested)+" waiting="+all.size()+" at="+p.at+" ready="+s.open());
    s.screen.shutter(false,false);s.tally();s.tell();
 }
 /** A place for the data of a photo whose RAW still has to go out. small: the two blocks are about to be given back. */
 private int spot(boolean small)throws Exception{
    if(!pieces.isFull(Pieces.UPPER))return Pieces.UPPER;
    if(small)return -1;
    if(!pieces.hasRoom())pieces.blocks();
    return place();
 }
 /** Develops a photo that waits in Sony's place, and copies its data to k beside that. Without a place it only develops.
     give: Sony's place goes back after both. */
 private Object both(final Object raw,final int k,boolean give)throws Exception{
    if(k<0)return make(raw,give);
    final Throwable[] bad=new Throwable[1];
    Thread c=new Thread("UmbraCopy"){public void run(){try{pieces.park(raw,k);}catch(Throwable t){bad[0]=t;}}};
    c.start();Object f=null;boolean ok=false;
    try{f=make(raw,false);}finally{c.join(15000);ok=!c.isAlive()&&bad[0]==null;if(!ok)drop(f);}
    if(!ok)throw new java.io.IOException("Copy: "+(bad[0]==null?"it got stuck":Trace.why(bad[0])));
    if(give)s.release(raw,true);
    return f;
 }
 /** Puts a photo aside. After that the shutter may open, and its small picture is made beside that. */
 private void tuck(Photo p,int k)throws Exception{step(p,"putting aside");tucked(p,k,both(last,k,false));}
 /** f: the photo, developed. */
 private void tucked(final Photo p,int k,final Object f)throws Exception{
    // The photo before it leaves the pieces for a block, because coming back from there later takes 0.1 s instead of 0.8.
    int i=all.indexOf(p);final Photo b=i>0?all.get(i-1):null;
    final boolean shift=k==0&&b!=null&&b.at==Pieces.UPPER&&!pieces.isFull(1);
    p.at=k;if(!shift&&raw!=null)raw.at(p.n,k);only=null;s.cam.startPreview();s.liveAt=Shooter.now();shrinking=true;
    shrinker=new Thread("UmbraShrink"){public void run(){
       try{
          // With an area free, the small picture could end up there and leave no room for the next save.
          int n=3-held-pieces.areas();if(n>0)pieces.occupy(n);
          p.keeper=s.scale(f,624,416);
          if(shift){
             // Not while its data is on the way out as a RAW.
             if(raw!=null)raw.moving.lock();
             try{pieces.shift(Pieces.UPPER,1);b.at=1;if(raw!=null)raw.moved(b.n,1);}finally{if(raw!=null)raw.moving.unlock();}
             if(raw!=null)raw.at(p.n,p.at);
          }
       }catch(Throwable t){failed(t);}
       finally{
          pieces.vacate();
          // Without a small picture the full one is all that can still meet the promise.
          if(p.keeper==null)p.keeper=f;else drop(f);
          shrinking=false;s.again(0);
       }
    }};shrinker.start();
 }
 /** Photo m already has the small picture that keeps its promise. */
 private static boolean tiny(Photo m)throws Exception{return m.keeper!=null&&(Integer)Shooter.call(m.keeper,"getWidth")<=624;}
 /** The next photo that waits goes back into Sony's place and is developed again. No press fires in that time.
     beside: while the photo before it is still being saved. False when the data for a RAW must be read out first. */
 private boolean fetch(Photo p,boolean beside)throws Exception{
    if(last==null)throw new IllegalStateException("No open place for photo "+p.n);
    boolean out=raw==null||raw.isOut(p.n);if(p.at>=0&&!out||beside&&raw!=null&&raw.waiting())return false;
    if(raw!=null&&!raw.moving.tryLock())return false;
    try{
       int keep=-1;if(!out&&(keep=spot(beside))<0)return false;
       block=true;s.tell();
       if(only!=null&&only!=p){
          Photo m=only;
          if(tiny(m)){step(m,"putting aside again");pieces.spare();pieces.park(last,Pieces.SPARE);m.at=Pieces.SPARE;only=null;}
          else if(pieces.has(Pieces.SPARE)){
             // Both are taken. The developed picture goes before the data gets the last area.
             step(m,"developing, then putting aside");Object f=make(last,false);m.keeper=f;m.keeper=s.scale(f,624,416);drop(f);
             pieces.spare(Pieces.SPARE2);pieces.park(last,Pieces.SPARE2);m.at=Pieces.SPARE2;only=null;s.cam.startPreview();s.liveAt=Shooter.now();
          }else{
             pieces.spare();tuck(m,Pieces.SPARE);shrinker.join(15000);
             if(shrinking)throw new IllegalStateException("The small picture got stuck");
             if(s.sideError!=null)throw new java.io.IOException(Trace.why(s.sideError));
          }
       }
       step(p,"developing again");back(p);
       if(beside){
          // The save beside the next look needs the area of the two blocks. One more waiting photo fits in the pieces.
          for(Photo o:all)if(o!=p&&(o.at==0||o.at==1)){pieces.shift(o.at,Pieces.UPPER);o.at=Pieces.UPPER;if(raw!=null)raw.at(o.n,o.at);}
          pieces.dropRoom();
       }
       // Not by its place in the list: a save that ends right now takes its photo out of there.
       boolean end=p.n==s.shots;
       image=both(last,keep,end);if(keep>=0)raw.only(p.n,keep);current=p;own=end;only=null;
       // Nothing else waits. Sony's place can go back now, so the next press has nothing to do first.
       if(end){last=null;inside=null;reopen();}
       else only=home();
    }finally{block=false;if(raw!=null)raw.moving.unlock();}
    due=true;s.readyAt=Shooter.now();s.tally();s.tell();return true;
 }
 /** The data of p into Sony's place. */
 private void back(Photo p)throws Exception{
    int from=p.at;
    if(from>=0){if(inside==p)pieces.discard(from);else{pieces.unpark(from,last);if(from>=Pieces.SPARE)pieces.dropSpare(from);}}
    inside=p;p.at=-1;if(from>=0&&from<Pieces.SPARE)settle(from);
 }
 /** The photo in a spare area goes into the place that has just become free. The newest one goes first. */
 private void settle(int from)throws Exception{
    int k=pieces.has(Pieces.SPARE2)?Pieces.SPARE2:Pieces.SPARE;
    for(Photo o:all)if(o.at==k){pieces.shift(k,from);o.at=from;if(raw!=null)raw.at(o.n,from);pieces.dropSpare(k);return;}
 }
 /** The look and the save need the last spare area. The photo in it goes into Sony's place, whose own one is developed. The shutter stays
     shut until it has a place again. */
 private Photo home()throws Exception{
    for(Photo o:all)if(o.at==Pieces.SPARE){if(raw!=null)raw.hide(o.n);pieces.unpark(Pieces.SPARE,last);o.at=-1;inside=o;pieces.dropSpare(Pieces.SPARE);return o;}
    return null;
 }
 private void look(){
    Photo p=current;step(p,"starting the look of");looking=true;pieces.landed=false;
    try{
       p.look=s.looks.ready(p.look);if(p.look==null)return;
       // A photo that is taken meanwhile waits until the save has ended, so only when one more fills everything, or in a pause.
       if(!own&&!saving&&!shrinking&&extra==null&&p.keeper!=null&&held+pieces.areas()<3&&(count()+(s.flying?1:0)>=GROUP-1||!recent())){land(p);return;}
       pieces.start(image,p.look.table());
    }
    catch(Throwable e){s.plain(p.n,e);}
 }
 /** The picture that keeps the promise is enlarged first, and the look goes straight into it. */
 private void land(final Photo p){
    final Object from=image;landing=true;
    grower=new Thread("UmbraGrow"){public void run(){
       try{
          pieces.area();extra=s.scale(p.keeper,6000,4000);hold(1);
          try{pieces.land(from,extra,p.look.table());}
          catch(Exception e){s.log.mark("LAND not possible, "+Trace.why(e));if(!pieces.open())pieces.start(from,p.look.table());}
       }catch(Throwable t){failed(t);}finally{landing=false;s.again(0);}
    }};grower.start();
 }
 /** Ends the look and saves the photo, beside everything else. */
 private void save(){
    outgoing=image;out=current;outOwn=own;image=null;current=null;own=false;finished=poured=false;
    final Photo p=out;saving=s.storing=true;looking=false;s.tell();
    saver=new Thread("UmbraSave"){public void run(){
       try{
          if(p.k<=2)hush(true);
          if(pieces.open())try{pieces.finish();p.gold=true;s.log.line("FREE LUT photo "+p.n+" pass ms="+pieces.took);}
          catch(Exception e){if(pieces.busy())throw e;s.plain(p.n,e);}
          finished=true;s.again(0);
          if(grower!=null)grower.join(15000);
          if(growing)throw new IllegalStateException("The enlarging got stuck");
          Object o;
          if(outOwn){gate(p);pieces.area();o=outgoing;outgoing=null;}
          else if(pieces.landed&&p.gold&&extra!=null){Object x=outgoing;outgoing=null;drop(x);poured=true;s.again(0);gate(p);pieces.area();o=extra;extra=null;}
          else{
             s.stage="Photo "+p.n+" enlarging its small picture";
             if(extra==null){pieces.area();extra=s.scale(p.keeper,6000,4000);hold(1);}
             pieces.pour(outgoing,extra);Object x=outgoing;outgoing=null;drop(x);poured=true;s.again(0);
             gate(p);pieces.area();o=extra;extra=null;
          }
          poured=true;write(p,o,"");
       }catch(Throwable t){failed(t);}
       finally{synchronized(s.mouth){s.blocked=false;saving=s.storing=false;}s.tally();s.tell();s.again(0);}
    }};
    saver.start();
 }
 /** o carries the promise of p. */
 private void write(Photo p,Object o,String when)throws Exception{
    s.stage="Photo "+p.n+" saving";
    try{s.hand(o,"photo "+p.n+(p.gold?" with "+p.look.name:" without look")+(pieces.busy()?" during a look":"")+when,false,p.n);}
    catch(Exception e){unsaved(p);throw e;}
    finally{hold(-1);all.remove(p);s.looks.done(p.look);s.release(p.keeper,true);p.keeper=null;}
 }
 private void unsaved(Photo p){s.screen.notice("PHOTO "+p.n+" COULD NOT BE SAVED");}
 /** Just before a save. If the last undeveloped photo is still open, a press would have to wait for the save. So the save waits:
     for the next photo to be developed when nothing waits behind that one, which closes it, otherwise for a pause in the presses.
     Between two shots the camera's thread waits for this save, so a press cannot be taken before it. */
 private void gate(Photo p)throws Exception{
    long t=Shooter.now();
    for(;;){
       synchronized(s.mouth){
          boolean w=s.pressed!=0&&!ahead||last!=null&&(only==null&&all.size()==2&&!coming()&&!s.leave||s.open()&&recent());
          if(!w||Shooter.now()-t>5000||s.sideError!=null||s.done||s.stopped){s.blocked=last!=null;break;}
       }
       if(Shooter.now()-t>400)hush(false);
       Thread.sleep(5);
    }
    if(Shooter.now()-t>15)s.log.line("SAVE held back ms="+(Shooter.now()-t));
    s.tell();
 }
 /** While no press can come, the third area is free. Then the picture that keeps the promise is enlarged beside the look. */
 private void grow(){
    final Photo p=current;growing=true;
    grower=new Thread("UmbraGrow"){public void run(){
       try{pieces.area();extra=s.scale(p.keeper,6000,4000);hold(1);}
       catch(Throwable t){failed(t);}finally{growing=false;s.again(0);}
    }};grower.start();
 }

 // Closing.
 public Thread[] threads(){return new Thread[]{shrinker,grower,saver};}
 /** Everything that still waits is developed and saved in full, one after the other. The small pictures are the last resort. */
 public void rescue(){
    for(Thread t:threads())if(t!=null)try{t.join();}catch(InterruptedException e){Thread.currentThread().interrupt();}
    // After an error there is time to read out what lies ready. When the camera closes the app, the photos come first.
    hush(false);if(raw!=null)raw.stop(s.stopped?0:12000);
    if(s.flyingRaw!=null){Photo p=new Photo();p.n=s.shots;p.look=s.flyingLook;all.add(p);last=s.flyingRaw;inside=p;s.flyingRaw=null;if(raw!=null)s.noRaw(p.n);}
    if(!s.removed&&!all.isEmpty())complete();
    // It may have stopped early, with an older photo in Sony's place. The newest one, which has no picture yet, goes back in there first.
    if(!s.removed&&last!=null&&!all.isEmpty()){
       Photo z=all.get(all.size()-1);
       if(z.keeper==null&&z.at>=0)try{pieces.unpark(z.at,last);z.at=-1;inside=z;}
       catch(Throwable t){s.log.mark("RESCUE photo "+z.n+" "+Trace.why(t));s.release(last,true);last=null;}
    }
    // Without a card nothing is saved. A look that still runs must not write into a picture that was given back.
    if(s.removed&&pieces.open())try{pieces.finish();}catch(Throwable t){s.log.line("The last look "+Trace.why(t));}
    // Whatever still waits undeveloped cannot be used any more, but its memory is needed: a save without a free area waits for ever.
    for(Photo p:all)p.at=-1;
    pieces.dropSpare();pieces.dropRoom();
    if(outgoing!=null){Object x=outgoing;outgoing=null;keep(out,x,outOwn);}
    if(image!=null){Object x=image;image=null;keep(current,x,own);}
    drop(extra);extra=null;
    // A photo saved while an earlier one still has a save to come froze the camera. So after the first one left out, all are.
    // A save that threw is not one left out, see complete().
    boolean gap=false;
    for(Photo p:all){
       Object o=p.keeper;p.keeper=null;
       if(!s.removed&&o==null&&last!=null&&p==all.get(all.size()-1))try{o=make(last,true);last=null;hold(-1);}catch(Throwable t){s.log.mark("RESCUE "+Trace.why(t));}
       if(o!=null&&!s.removed&&!gap)try{pieces.area();}catch(Exception e){gap=true;}
       if(s.removed||o==null||gap){s.release(o,true);if(raw!=null)raw.jpeg(p.n,null);if(!s.removed){s.log.mark("RESCUE "+(o==null?"nothing left of photo ":"no save possible for photo ")+p.n);unsaved(p);}gap=true;}
       else{
          boolean small=true;try{small=(Integer)Shooter.call(o,"getWidth")<=624;}catch(Exception ignored){}
          if(small)s.screen.notice("PHOTO "+p.n+" ONLY SAVED SMALL");
          try{s.hand(o,"photo "+p.n+(small?" as a small picture":"")+", on closing",false,p.n);}catch(Throwable t){s.log.line("Open photo "+Trace.why(t));unsaved(p);}
       }
       s.looks.done(p.look);
    }
    all.clear();s.release(last,true);last=null;
 }
 /** x has the pixels of p. It can only be saved when it carries the promise. */
 private void keep(Photo p,Object x,boolean own){
    if(own&&all.contains(p)){s.release(p.keeper,true);p.keeper=x;}else drop(x);
 }
 private void complete(){
    // When the camera itself closes the app, there may not be time for all of them.
    long until=s.stopped?Shooter.now()+12000:Long.MAX_VALUE;s.log.mark("COMPLETE photos="+all.size()+(s.stopped?", in a hurry":""));
    // The spare place is empty when putting a photo in there failed. It would be in the way.
    for(int k=Pieces.SPARE;k<=Pieces.SPARE2;k++){boolean used=false;for(Photo p:all)used|=p.at==k;if(!used)pieces.dropSpare(k);}
    try{
       if(pieces.open())try{pieces.finish();if(current!=null)current.gold=true;}catch(Throwable t){s.log.line("The last look "+Trace.why(t));}
       
       // The look is already in the picture that keeps the promise.
       if(pieces.landed&&extra!=null){
          if(image!=null&&current!=null&&current.gold&&!own){drop(image);image=null;out=current;outOwn=false;poured=true;}
          else if(outgoing!=null&&out!=null&&out.gold&&!outOwn){drop(outgoing);outgoing=null;poured=true;}
       }
       // An enlarged picture that nothing was poured into yet only takes room.
       if(extra!=null&&!(poured&&outgoing==null&&out!=null&&all.contains(out))){drop(extra);extra=null;}
       // A photo that has its full picture does not need its undeveloped data, and that may fill the last free area.
       for(Photo p:all)if(p.at>=0&&p.keeper!=null&&(Integer)Shooter.call(p.keeper,"getWidth")>624){pieces.discard(p.at);p.at=-1;}
       tidy();
       for(Photo p:all){
          if(Shooter.now()>until){s.log.mark("COMPLETE no more time");return;}
          Object o=whole(p);if(o==null){s.log.mark("COMPLETE nothing in full of photo "+p.n);return;}
          tidy();
          try{pieces.area();}catch(Exception e){if(p.keeper==null)p.keeper=o;else drop(o);throw e;}
          // A save that threw costs its own photo only. It counts as made and is never repeated. That is assumed, not known from the a7.
          try{write(p,o,", on closing");}catch(Exception e){s.log.mark("COMPLETE photo "+p.n+" not saved "+Trace.why(e));}
          s.log.beat();
       }
    }catch(Throwable t){s.log.mark("COMPLETE stopped "+Trace.why(t));}
 }
 private void tidy(){for(Photo x:all)if(x.at==0||x.at==1)return;if(pieces.hasRoom())pieces.dropRoom();}
 /** Photo p in full, in a picture that carries its own promise. */
 private Object whole(Photo p)throws Exception{
    Object x;
    if(outgoing!=null&&out==p){x=outgoing;outgoing=null;return outOwn?x:grown(p,x);}
    if(extra!=null&&poured&&out==p){x=extra;extra=null;return x;}
    if(image!=null&&current==p){x=image;image=null;return own?x:grown(p,x);}
    if(p.keeper!=null&&(Integer)Shooter.call(p.keeper,"getWidth")>624){x=p.keeper;p.keeper=null;if(p.at>=0)pieces.discard(p.at);p.at=-1;return x;}
    if(last==null)return null;
    Photo end=all.get(all.size()-1);
    if(inside!=p){
       if(p.at<0)return null;
       Photo in=inside;
       if(in!=null&&all.contains(in)&&in.at<0){int k=place();if(k<0){k=pieces.has(Pieces.SPARE)?Pieces.SPARE2:Pieces.SPARE;pieces.spare(k);}pieces.park(last,k);in.at=k;}
    }
    back(p);boolean mine=p==end;
    x=make(last,mine);if(mine){last=null;inside=null;return x;}
    home();return grown(p,x);
 }
 private Object grown(Photo p,Object x)throws Exception{
    Object e=null;boolean ok=false;
    try{
       if(p.keeper==null)throw new IllegalStateException("Nothing keeps the promise of photo "+p.n);
       pieces.area();e=s.scale(p.keeper,6000,4000);hold(1);pieces.pour(x,e);ok=true;return e;
    }finally{drop(x);if(!ok)drop(e);}
 }
}
