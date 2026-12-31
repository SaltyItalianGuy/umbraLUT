// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import android.content.SharedPreferences;
import java.io.*;
import java.util.*;

/** The looks on the card and the one in use, or none at all. Loaded when the app starts. A photo keeps the look it was taken with, so a
    look can be changed while photos are still waiting: a table is only given back when no photo needs it any more. */
final class Looks {
 static final class Look {
    final String name;final LookFile file;
    private long table;private int users;
    /** The file could not be read. */
    volatile boolean bad;
    private Profile live;private boolean asked;
    Look(LookFile f){name=f.name;file=f;}
    long table(){return table;}
    String key(){return file.fileName;}
    /** For the live view, or null. */
    synchronized Profile live(Trace log){if(!asked){asked=true;live=file.live(log);}return live;}
 }
 final List<Look> all=new java.util.concurrent.CopyOnWriteArrayList<Look>();
 /** Files that cannot be used: name and reason. */
 final List<String[]> broken=new java.util.concurrent.CopyOnWriteArrayList<String[]>();
 /** Null when there is no look. Photos are saved as Sony makes them then. */
 volatile Look now;
 /** The table of the look in use is in memory. */
 boolean loaded(){Look l=now;return ready&&(l==null||l.table!=0||l.bad);}
 /** The list is complete and the table of the look in use is in memory. No photo is taken before that. */
 volatile boolean ready;
 private final SharedPreferences store;private final Trace log;
 Looks(SharedPreferences store,Trace log){this.store=store;this.log=log;}
 /** Reads the list and loads the last choice, else the first one that works. lut: rather one that works in RAW-LUT. */
 void open(File root,boolean lut)throws Exception{
    long t=Shooter.now();
    PackedLut.ready();
    if(root!=null){ArrayList<String[]> no=new ArrayList<String[]>();for(LookFile f:LookFile.list(new File(root,"UMBRA"),log,no))all.add(new Look(f));broken.addAll(no);}
    log.line("LOOKS on the card="+all.size()+" not usable="+broken.size()+" ms="+(Shooter.now()-t));t=Shooter.now();
    String want=store.getString("look","");if(want.startsWith("app:"))want=want.substring(4);
    ArrayList<Look> order=new ArrayList<Look>();
    for(Look l:all)if(l.key().equals(want)&&!(lut&&l.file.noRaw!=null))order.add(0,l);else order.add(l);
    if(lut)for(Look l:all)if(l.file.noRaw!=null){order.remove(l);order.add(l);}
    synchronized(this){for(Look l:order){now=l;if(load(l)){good=l;break;}now=null;}}
    ready=true;Look l=now;
    log.mark("LOOK at start "+(l==null?"none":l.name+" kind="+PackedLut.kind(l.table)+" RAW tables="+l.file.whites+(l.file.noRaw==null?"":" "+l.file.noRaw))+" "+PackedLut.choice+" ms="+(Shooter.now()-t));
 }
 /** The look for the next photos, at once. Its table is read later, by settle() or by the first photo that needs it. */
 synchronized void choose(Look l){if(l==now||l.bad)return;now=l;chosenAt=Shooter.now();}
 private long chosenAt;private Look good;
 private static final int SETTLED=500;
 /** Something to do for settle(), now or soon. */
 boolean unsettled(){return ready&&now!=good;}
 /** Reads the table once the choice has settled, on a thread of its own, so a press is not held up. False when the file is bad: the last
     good look is back then. */
 synchronized boolean settle(){
    if(now==good||Shooter.now()-chosenAt<SETTLED)return true;
    Look l=now;
    if(l.table==0&&!l.bad){if(loading==null)read(l);return true;}
    if(l.table!=0){keep(l);log.mark("LOOK "+l.name+" in use, since the choice ms="+(Shooter.now()-chosenAt));return true;}
    now=good;return false;
 }
 /** True when the look is in memory or known to be bad. Else it is being read, or will be. Never waits. */
 synchronized boolean prepare(Look l){
    if(l==null||l.table!=0||l.bad)return true;
    if(loading==null)read(l);
    reader.setPriority(Thread.NORM_PRIORITY);return false;
 }
 private Look loading;private Thread reader;
 private void read(final Look l){
    loading=l;
    reader=new Thread("UmbraLookRead"){public void run(){
       long t=Shooter.now(),p=0;Throwable bad=null;
       try{p=l.file.load();}catch(Throwable e){bad=e;}
       synchronized(Looks.this){
          l.table=p;loading=null;
          if(bad!=null){l.bad=true;log.mark("LOOK not loaded "+l.key()+" / "+Trace.why(bad));broken.add(new String[]{l.key(),LookFile.why(l.key(),bad instanceof Exception?(Exception)bad:new Exception(bad))});}
          else log.mark("LOOK "+l.name+" from "+l.key()+" ms="+(Shooter.now()-t));
          trim(l);Looks.this.notifyAll();
       }
    }};
    reader.setPriority(Thread.MIN_PRIORITY);reader.start();
 }
 /** Waits for the table. The lock is free meanwhile. */
 private boolean load(Look l){
    if(l==null)return false;
    while(l.table==0&&!l.bad){
       if(loading==null)read(l);
       reader.setPriority(Thread.NORM_PRIORITY);
       try{wait();}catch(InterruptedException e){Thread.currentThread().interrupt();return false;}
    }
    return l.table!=0;
 }
 /** Written to the camera in the background: waiting for it here held up a press. */
 private void keep(Look l){Look old=good;good=l;if(old!=null)trim(old);store.edit().putString("look",l.key()).apply();}
 /** For a photo: the look with its table in memory, or the last good one when the file is bad. Null: no look. */
 synchronized Look ready(Look l){
    if(l==null||load(l))return l;
    Look use=load(good)?good:null;if(use!=null)use.users++;l.users--;if(now==l)now=use;return use;
 }
 synchronized Look take(Look l){if(l!=null)l.users++;return l;}
 synchronized void done(Look l){if(l==null)return;l.users--;trim(l);}
 private void trim(Look l){if(l!=good&&l!=now&&l.users<=0&&l.table!=0){PackedLut.give(l.table);l.table=0;}}
 /** The app's process can live on after it closes, so nothing may stay behind. */
 synchronized void close(){ready=false;Look a=now,b=good;now=good=null;if(a!=null)trim(a);if(b!=null)trim(b);}
}
