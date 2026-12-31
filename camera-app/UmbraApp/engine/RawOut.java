// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.*;

/** Writes every photo's sensor data as a RAW file next to its JPEG, as proven in Probe 0.80 (e2caba3). One thread reads a photo out of
    the chip's memory into normal memory, which takes about half a second. From then on the photo's place is free for the next one.
    A second thread writes to the card. When the photo's JPEG is complete, the front of the RAW is made from it, and the file gets the
    JPEG's name. A RAW that fails never holds up the photos.
    With a RawLook (RAW-LUT, Probe 0.82 and 0.83) the look goes into the data on its way to the card. The front is made first then, from
    the tiny JPEG. A photo's place is only given back when the look is through, so when that fails the photo still becomes a normal RAW. */
final class RawOut {
 /** The sensor's data, the pieces it is written in, and the cores for both threads. The third core hears the button. */
 private static final int A7=24337152,STEP=3<<20,CORES=6;
 private static final class Shot{
    final int n;int place=-1;/** alone: the place is only taken for the RAW. */boolean alone,out;
    /** The finished JPEG. none: there is none. */
    File jpeg,file;boolean none,written;long[] marks;
    /** RAW-LUT only. seen: the reading thread has it. rows: how many are in memory. broke: why there will not be more. */
    Looks.Look use;LookFile.White white;Header h;/** Becomes a DNG. */boolean dng;boolean seen;private int rows;private String broke;
    synchronized void far(int r){rows=r;notifyAll();}
    synchronized void broken(String w){broke=w;notifyAll();}
    synchronized void until(int r)throws Exception{while(rows<r&&broke==null)wait(200);if(broke!=null)throw new IOException(broke);}
    Shot(int n){this.n=n;}
 }
 /** Held while the data of any photo moves from one place to another. The camera's thread never waits for it. */
 final java.util.concurrent.locks.ReentrantLock moving=new java.util.concurrent.locks.ReentrantLock();
 /** Whoever writes to the card. Sony's save goes first. */
 final Object turn=new Object();
 private volatile boolean paused,stopped,over;
 private final Shooter s;private final Trace log;private final File dir;private final byte[] front;
 private Pieces pieces;private Thread reader,writer;
 /** Every photo whose RAW is not finished, oldest first. Also the lock for what is in there. */
 private final LinkedList<Shot> shots=new LinkedList<Shot>();
 /** The normal memory, for one photo. */
 private long memory;private ByteBuffer all,data;private boolean taken;private Shot full;
 /** For the names of the files until they get their own. */
 private int serial;
 volatile int good;
 /** Null: the normal RAW. */
 RawLook look;/** RAW-LUT as DNG. */volatile boolean dng;
 /** The camera only lets this app make files with short names in capitals. A longer one ended the test in Probe 0.76. The simulated camera
     takes any name, so the app checks it itself. */
 static File named(File dir,String name)throws IOException{
    if(!name.matches("[A-Z0-9_-]{1,8}\\.[A-Z0-9]{1,3}"))throw new IOException("The camera would not take the name "+name);
    return new File(dir,name);
 }
 RawOut(Shooter s,File root,byte[] front){this.s=s;log=s.log;dir=new File(root,"A7PROBE");this.front=front;serial=(int)(System.currentTimeMillis()/1000%100000)*100;}
 /** Before the camera opens. False when the camera would have too little left. */
 boolean reserve()throws IOException{
    memory=Spare.take(front.length+A7+4096,log);if(memory==0)return false;
    // Room for the front, then the photo, from the start of a memory page. The front stays zero here, the real one comes last.
    all=PackedLut.wrap(memory+((4096-(memory&4095))&4095),front.length+A7);
    all.put(new byte[front.length]);data=all.slice();all.clear();
    return true;
 }
 void start(Pieces x){
    pieces=x;
    reader=new Thread("UmbraRawRead"){public void run(){calm(0);try{if(look!=null)readLook();else read();}catch(InterruptedException e){}catch(Throwable t){failed("Reading a RAW: "+Trace.why(t));}}};
    writer=new Thread("UmbraRawWrite"){public void run(){calm(android.os.Process.THREAD_PRIORITY_BACKGROUND/2);try{write();}catch(InterruptedException e){}catch(Throwable t){failed("Writing a RAW: "+Trace.why(t));}}};
    reader.start();writer.start();
 }
 /** Reading goes before the look, on the same two cores: calmer than the look, it took 1.2 to 1.6 s instead of 0.5 (Probe 0.76). */
 private static void calm(int how){try{android.os.Process.setThreadPriority(how);}catch(RuntimeException ignored){}PackedLut.cores(CORES);}
 /** Photos go on without RAW files. */
 private volatile boolean dead;
 private void failed(String why){
    if(over)return;
    dead=true;log.mark("RAW FAILED "+why);List<Shot> l;synchronized(shots){l=new ArrayList<Shot>(shots);}
    for(Shot x:l)lost(x,"not finished");
    s.again(0);
 }

 // What the photos tell. Any thread.
 /** Photo n was taken. */
 void expect(int n){expect(n,null,null);}
 /** use: goes into the RAW. It is given back when the RAW is finished or lost. */
 void expect(int n,Looks.Look use,LookFile.White w){
    synchronized(shots){if(!dead&&!stopped){Shot x=new Shot(n);x.use=use;x.white=w;shots.add(x);return;}}
    s.looks.done(use);
 }
 boolean dead(){return dead;}
 /** Photos whose data still needs a place. */
 int inside(){synchronized(shots){int c=0;for(Shot x:shots)if(!x.out)c++;return c;}}
 private Shot of(int n){for(Shot x:shots)if(x.n==n)return x;return null;}
 /** Photo n waits undeveloped in place k. */
 void at(int n,int k){synchronized(shots){Shot x=of(n);if(x!=null&&!x.out){x.place=k;shots.notifyAll();}}}
 /** Photo n went from one place to another. The caller holds "moving". */
 void moved(int n,int k){synchronized(shots){Shot x=of(n);if(x!=null&&!x.out&&x.place>=0)x.place=k;}}
 /** Photo n cannot be read for a while. The caller holds "moving", so nobody reads it right now. at() ends this. */
 void hide(int n){synchronized(shots){Shot x=of(n);if(x!=null&&!x.out)x.place=-1;}}
 /** The data of photo n lies in place k for its RAW only. */
 void only(int n,int k){synchronized(shots){Shot x=of(n);if(x!=null&&!x.out){x.alone=true;x.place=k;shots.notifyAll();return;}}pieces.discard(k);}
 /** Nothing of photo n has to be kept for its RAW any more. */
 boolean isOut(int n){synchronized(shots){Shot x=of(n);return x==null||x.out;}}
 /** A place is only taken by a photo whose RAW has not been read yet. */
 boolean waiting(){synchronized(shots){for(Shot x:shots)if(x.alone&&!x.out)return true;return false;}}
 /** Some photo's data still has to be read out. */
 boolean reading(){synchronized(shots){for(Shot x:shots)if(x.place>=0&&!x.out)return true;return false;}}
 /** RAW-LUT: some photo that has or had a place is not finished. */
 private boolean coming(){synchronized(shots){for(Shot x:shots)if(x.place>=0||x.out)return true;return false;}}
 /** RAW files that are not finished yet. */
 int left(){synchronized(shots){return shots.size();}}
 /** The JPEG of photo n is complete on the card. null: it never came. */
 void jpeg(int n,File f){synchronized(shots){Shot x=of(n);if(x!=null){x.jpeg=f;x.none=f==null;}}}
 synchronized void pause(boolean v){saves=v;paused=saves||quiet;}
 /** Longer than a save: the card is kept free for one that comes soon. */
 synchronized void quiet(boolean v){quiet=v;paused=saves||quiet;}
 private boolean saves,quiet;

 private void read()throws Exception{
    for(;;){
       Shot x;
       synchronized(shots){for(;;){x=null;if(!taken)for(Shot y:shots)if(!y.out&&y.place>=0){x=y;break;}if(x!=null)break;shots.wait();}taken=true;}
       moving.lockInterruptibly();
       try{
          long t=System.nanoTime();int k;synchronized(shots){k=x.place;}String no=null;
          // It was taken away for a moment, before this thread could hold it.
          if(k<0){synchronized(shots){taken=false;}Thread.sleep(2);continue;}
          try{pieces.out(k,data);}catch(Exception e){no="not read, "+Trace.why(e);}
          if(x.alone)pieces.discard(k);
          synchronized(shots){x.out=true;x.place=-1;if(no==null)full=x;else taken=false;shots.notifyAll();}
          if(no!=null)lost(x,no);
          log.line("RAW "+x.n+" read from place "+k+" ms="+(System.nanoTime()-t)/1000000);
       }finally{moving.unlock();}
       s.again(0);
    }
 }
 /** RAW-LUT. Makes the front of the next RAW while the last one is written. Then it reads the photo, and the look follows right behind. */
 private void readLook()throws Exception{
    Header.Room[] rooms={new Header.Room(),new Header.Room()};
    for(int turns=0;;turns++){
       Shot x;synchronized(shots){for(;;){x=null;for(Shot y:shots)if(!y.seen&&y.place>=0){x=y;break;}if(x!=null)break;shots.wait();}x.seen=true;}
       // The oldest photo that is not confirmed is always this one or one before it.
       for(;;){synchronized(shots){if(x.jpeg!=null||x.none)break;}if(!paused)synchronized(turn){s.look();}Thread.sleep(15);}
       Header h=null;long t=System.nanoTime();
       if(x.jpeg!=null)try{File from=new File(dir,"SIM.JPG");if(!s.simulated()||!from.exists())from=x.jpeg;
          h=Header.build(front,from,front.length+A7,rooms[turns&1]);log.line("RAW "+x.n+" front ms="+(System.nanoTime()-t)/1000000+" / "+h.note);}
       catch(Throwable e){log.mark("RAW "+x.n+" NO HEADER "+Trace.why(e));}
       synchronized(shots){while(taken)shots.wait();taken=true;}
       t=System.nanoTime();int k=x.place;x.h=h;
       all.clear();all.put(h==null?new byte[front.length]:h.front);all.clear();
       synchronized(shots){full=x;shots.notifyAll();}
       final Shot y=x;
       try{pieces.out(k,data,new Pieces.Far(){public void rows(int r){y.far(r);}});log.line("RAW "+x.n+" read from place "+k+" ms="+(System.nanoTime()-t)/1000000);}
       catch(Exception e){x.broken("not read, "+Trace.why(e));}
    }
 }
 /** Its place is free for the next photo. */
 private void leave(Shot x){synchronized(shots){if(x.out)return;x.out=true;if(x.place>=0)pieces.discard(x.place);x.place=-1;}s.again(0);s.tell();}
 /** In a pause, so the first photo with a look does not wait for its table. */
 private Object refused;
 private void ahead(){
    Looks.Look l=s.looks.now;LookFile.White w=s.table();if(l==null||w==null||w==refused||look.has(l.file,w)||!s.calm())return;
    try{log.line("RAW table "+l.name+", "+w+" ms="+look.load(l.file,w));}catch(Exception e){refused=w;log.mark("RAW table "+Trace.why(e));s.screen.notice("RAW TABLE DAMAGED, SEND THE LOOK AGAIN");}
 }
 private ByteBuffer behind;/** The screen said that a DNG became an ARW. */private boolean told;
 /** The writing thread, for one photo that has its front. */
 private void bake(final Shot x)throws Exception{
    long t=System.nanoTime();Header h=x.h;String why;x.dng=dng&&PackedLut.all().capacity()>=RawLook.EVEN+Pieces.SMALL;
    if(dng&&!x.dng){log.mark("RAW "+x.n+" AS ARW, too little memory for a DNG, bytes="+PackedLut.all().capacity());if(!told){told=true;s.screen.notice("LITTLE MEMORY: ARW INSTEAD OF DNG");}}
    try{
       if(s.simulated()&&new File(dir,"NOLOOK2").delete())throw new IOException("A failure made for the simulation");
       if(x.use==null)throw new IOException("No look");if(x.white==null)throw new IOException("No table for this white balance");
       if(h.more>0){if(behind==null||behind.capacity()<h.more)behind=ByteBuffer.allocateDirect(Math.max(h.more,600000));behind.clear();behind.put(h.tail,0,h.more);}
       int red=Math.abs(h.balance[0]-x.white.red),blue=Math.abs(h.balance[2]-x.white.blue);if(red>12||blue>12){log.mark("RAW "+x.n+" WHITE BALANCE "+h.balance[0]+" "+h.balance[2]+" but the table "+x.white+" is for "+x.white.red+" "+x.white.blue);
          // More than 5 % is another setting. Less may only be another a7, estimated.
          if(red*20>x.white.red||blue*20>x.white.blue)s.screen.notice("PHOTO "+x.n+": ANOTHER WHITE BALANCE THAN ITS LOOK");}
       // The third core is the one that hears the button.
       int threads=s.calm()?3:2;long m=look.load(x.use.file,x.white);File f;synchronized(turn){f=temp(x);}
       long l=bake(x,f,threads);
       x.file=f;name(x);
       log.mark("RAW "+x.n+" with "+x.use.name+" complete, table ms="+m+" look ms="+l+" on cores="+threads+" everything ms="+(System.nanoTime()-t)/1000000);
       ended(x);return;
    }catch(InterruptedException e){throw e;}
    catch(Throwable e){why=Trace.why(e);}
    // Complete, only its name is missing.
    if(x.file!=null){lost(x,"stays as "+x.file.getName()+", "+why);return;}
    // The reading thread may still be filling the memory.
    try{x.until(RawLook.ROWS);}catch(IOException e){}
    log.mark("RAW "+x.n+" LOOK FAILED "+why);
    synchronized(shots){if(x.out)why=null;}
    if(why==null){
       // The look is on the whole photo, only writing went wrong. Once more, a piece at a time.
       File f;synchronized(turn){f=temp(x);}if(x.dng){look.last=true;try{bake(x,f,2);}finally{look.last=false;}}else put(f,h.more);x.file=f;
       try{name(x);}catch(Exception e){lost(x,"stays as "+f.getName()+", "+Trace.why(e));return;}
       log.mark("RAW "+x.n+" with "+x.use.name+" complete at the second try");ended(x);return;
    }
    pieces.out(x.place,data);all.clear();all.put(new byte[front.length]);all.clear();
    x.h=null;leave(x);if(x.use!=null)s.screen.notice("PHOTO "+x.n+": RAW WITHOUT THE LOOK");data(x);
 }
 private long bake(final Shot x,File f,int threads)throws Exception{
    RawLook.Pause p=new RawLook.Pause(){
       public boolean paused(){return paused;}public void rows(int r)throws Exception{x.until(r);}public void looked(){leave(x);}};
    return x.dng?look.even(all,front.length,f,Dng.front(x.h.balance,x.h.main,x.h.exposure),PackedLut.all(),threads,turn,p):look.bake(all,front.length,f,behind,x.h.more,threads,turn,p);
 }
 /** The whole memory into a new file. more: bytes of the preview behind it. The last try, so an error at the very end keeps the file. */
 private void put(File file,int more)throws Exception{
    int f=-1;boolean ok=false,made=false;
    try{
       synchronized(turn){f=good(begin(file.getPath()),"Not opened");}made=true;
       for(int at=0,end=front.length+A7;at<end;at+=STEP){while(paused)Thread.sleep(5);synchronized(turn){good(add(f,all,at,Math.min(STEP,end-at)),"Not written");}log.beat();}
       if(more>0)synchronized(turn){good(add(f,behind,0,more),"Not written");}
       made=false;int g=f;f=-1;synchronized(turn){good(end(g),"Not finished, stays as "+file.getName());}ok=true;
    }finally{if(f>=0)end(f);if(!ok&&made)file.delete();}
 }
 /** The number of its JPEG. */
 private void name(Shot x)throws Exception{
    String n=x.jpeg.getName();File to=named(x.jpeg.getParentFile(),n.substring(0,n.lastIndexOf('.'))+(x.dng?".DNG":".ARW"));
    if(!to.getParentFile().equals(x.file.getParentFile()))throw new IOException("in another folder");
    if(to.exists()||!x.file.renameTo(to))throw new IOException("could not become "+to.getName());
    log.mark("RAW "+x.n+" is "+to.getParentFile().getName()+"/"+to.getName()+" bytes="+to.length());
 }
 private void ended(Shot x){synchronized(shots){shots.remove(x);}s.looks.done(x.use);x.use=null;good++;s.again(0);s.tally();s.tell();}
 private long looked;
 private void write()throws Exception{
    for(;;){
       name();Shot x;
       synchronized(shots){if(full==null)shots.wait(40);x=full;}
       if(x!=null){try{if(x.h!=null)bake(x);else data(x);}catch(InterruptedException e){throw e;}catch(Throwable e){lost(x,"not written, "+Trace.why(e));}finally{synchronized(shots){full=null;taken=false;shots.notifyAll();}}continue;}
       if(stopped&&!reader.isAlive()&&(over||left()==0))return;
       // The camera's thread hears the presses, so with RAW it does not look for the photos on the card itself.
       if(!stopped&&Shooter.now()-looked>200&&s.calm()){synchronized(turn){if(s.calm())s.look();}looked=Shooter.now();}
       if(look!=null&&!stopped&&left()==0)ahead();
    }
 }
 /** This photo has no RAW. The photos and the other RAWs go on. */
 private void lost(Shot x,String why){
    boolean mine;synchronized(shots){mine=shots.remove(x);if(!x.out&&x.alone&&x.place>=0)pieces.discard(x.place);x.out=true;}
    if(!mine)return;
    if(x.use!=null){s.looks.done(x.use);x.use=null;s.tally();}
    log.mark("RAW LOST "+x.n+" "+why);s.noRaw(x.n);
 }
 /** When the write to the card that runs now began, or 0. The watch looks at it, because live view goes on beside a card that never answers. */
 static volatile long cardAt;
 static int begin(String path){cardAt=Shooter.now();try{return PackedLut.begin(path);}finally{cardAt=0;}}
 static int add(int f,ByteBuffer from,int at,int bytes){cardAt=Shooter.now();try{return PackedLut.add(f,from,at,bytes);}finally{cardAt=0;}}
 static int end(int f){cardAt=Shooter.now();try{return PackedLut.end(f);}finally{cardAt=0;}}
 private static int good(int r,String what)throws IOException{if(r<0)throw new IOException(what+", error "+-r);return r;}
 private final byte[] spot=Pieces.spot();private final Header.Room room=new Header.Room();
 /** In the folder of the photos. The camera gives a file a new name, but never moves it to another folder: in Probe 0.77 all ten RAWs
     stayed in A7PROBE. */
 private File temp(Shot x)throws IOException{
    // The next photo may already be in a new folder.
    File j;synchronized(shots){j=x.jpeg;}File d=j!=null?j.getParentFile():s.checkCard.folder();if(d==null)d=dir;
    for(int i=0;i<1000;i++){File f=named(d,String.format(Locale.US,"R%07d.TMP",serial++%10000000));if(!f.exists())return f;}
    throw new IOException("No free name");
 }
 private void data(Shot x)throws Exception{
    long t=System.nanoTime(),wait=0;int f=-1;boolean ok=false,made=false;File file=null;
    // RAW-LUT without a front: the look needs the white balance, so this one stays a normal RAW.
    if(look!=null&&!x.out){x.until(RawLook.ROWS);leave(x);s.screen.notice("PHOTO "+x.n+": RAW WITHOUT THE LOOK");}
    try{
       x.marks=Pieces.marks(data,spot);
       if(s.simulated()&&new File(dir,"NORAW2").delete())throw new IOException("A failure made for the simulation");
       // The front is still empty. Until the end the file does not look like a photo.
       synchronized(turn){file=temp(x);f=good(begin(file.getPath()),"Not opened");}made=true;
       for(int at=0,end=front.length+A7;at<end;at+=STEP){
          long w=System.nanoTime();while(paused)Thread.sleep(5);
          synchronized(turn){wait+=System.nanoTime()-w;good(add(f,all,at,Math.min(STEP,end-at)),"Not written");}
          log.beat();
       }
       // Every byte was handed over and there is no second try, so an error here does not delete what may be the only copy.
       made=false;int g=f;f=-1;long w=System.nanoTime();synchronized(turn){wait+=System.nanoTime()-w;good(end(g),"Not finished, stays as "+file.getName());}
       ok=true;
    }finally{if(f>=0)end(f);if(!ok&&made)file.delete();}
    synchronized(shots){x.file=file;x.written=true;}
    log.mark("RAW "+x.n+" data written ms="+(System.nanoTime()-t)/1000000+" of which waiting ms="+wait/1000000+" to "+file.getParentFile().getName()+"/"+file.getName());s.again(0);
 }
 /** The camera cannot move a file to another folder, so this makes a second one there. Only when the photo's folder was not known in time. */
 private void copy(File a,File b,long[] marks)throws Exception{
    if(b.exists())throw new IOException(b.getName()+" is already there");boolean ok=false;
    try{
       InputStream in=new FileInputStream(a);
       try{RandomAccessFile o=new RandomAccessFile(b,"rw");
          try{byte[] c=new byte[1<<18];int n;while((n=in.read(c))>0){o.write(c,0,n);log.beat();cardAt=Shooter.now();}o.getFD().sync();if(!Arrays.equals(Pieces.marks(o,front.length,spot),marks))throw new IOException("The copy differs");}finally{o.close();}
       }finally{in.close();}
       ok=b.length()==a.length();if(!ok)throw new IOException("The copy is too short");
    }finally{if(!ok)b.delete();}
    a.delete();
 }
 /** Gives every finished RAW whose JPEG is on the card its front and its name. */
 private void name()throws Exception{
    for(;;){
       Shot x=null;synchronized(shots){for(Shot y:shots)if(y.written&&(y.jpeg!=null||y.none)){x=y;break;}}
       if(x==null)return;
       // Not around a press. The data is on the card already, so this can wait for a pause.
       if(!stopped&&!s.calm())return;
       while(paused)Thread.sleep(5);
       try{synchronized(turn){cardAt=Shooter.now();try{if(x.none)alone(x);else finish(x);}finally{cardAt=0;}}}
       // A full Java memory costs this one RAW, not all that follow.
       catch(InterruptedException e){throw e;}catch(Throwable e){lost(x,"stays as "+x.file.getName()+", "+Trace.why(e));continue;}
       ended(x);
    }
 }
 /** Its JPEG did not come, and this may be the only copy of the photo. So the file gets the front of the pattern and opens as a RAW, with the
     wrong white balance. The name does not end in four digits, so the camera should not take it for one of its own numbers. */
 private void alone(Shot x)throws IOException{
    RandomAccessFile f=new RandomAccessFile(x.file,"rw");try{f.write(front);f.getFD().sync();}finally{f.close();}
    String n=x.file.getName();File to=named(x.file.getParentFile(),n.substring(1,8)+"R.ARW");
    if(to.exists()||!x.file.renameTo(to))throw new IOException("could not become "+to.getName());
    log.mark("RAW "+x.n+" without its JPEG is "+to.getParentFile().getName()+"/"+to.getName()+", the wrong white balance");s.screen.notice("PHOTO "+x.n+" IS "+to.getName()+", WITHOUT ITS COLOURS");
 }
 private void finish(Shot x)throws Exception{
    long t=System.nanoTime();Header h=null;String what;File j=x.jpeg,from=new File(dir,"SIM.JPG");if(!s.simulated()||!from.exists())from=j;
    try{h=Header.build(front,from,front.length+A7,room);what=h.note;}
    catch(Throwable e){what="NO HEADER, the wrong white balance: "+Trace.why(e);}
    RandomAccessFile f=new RandomAccessFile(x.file,"rw");
    try{
       if(h!=null&&h.more>0){f.seek(front.length+A7);f.write(h.tail,0,h.more);}
       f.seek(0);f.write(h==null?front:h.front);f.getFD().sync();
       if(!Arrays.equals(Pieces.marks(f,front.length,spot),x.marks))throw new IOException("The file differs from the photo");
    }finally{f.close();}
    String n=j.getName();File to=named(j.getParentFile(),n.substring(0,n.lastIndexOf('.'))+".ARW");
    long size=x.file.length();boolean same=to.getParentFile().equals(x.file.getParentFile());
    if(!same)copy(x.file,to,x.marks);
    else if(to.exists()||!x.file.renameTo(to))throw new IOException("could not become "+to.getName());
    if(to.length()!=size)throw new IOException("is not where it should be, bytes="+to.length());
    log.mark("RAW "+x.n+" complete as "+to.getParentFile().getName()+"/"+to.getName()+(same?"":" as a copy")+" bytes="+size+" ms="+(System.nanoTime()-t)/1000000+" / "+what);
 }
 /** No more reading after this. Photos whose data lies ready are still read for up to ms. What is in normal memory is still written. */
 void stop(long ms){
    if(stopped)return;
    if(reader!=null)for(long end=Shooter.now()+ms;(look!=null?coming():reading())&&!dead&&!s.removed&&Shooter.now()<end;)android.os.SystemClock.sleep(20);
    stopped=true;paused=false;if(reader==null)return;
    reader.interrupt();try{reader.join(5000);}catch(InterruptedException e){Thread.currentThread().interrupt();}
    List<Shot> l=new ArrayList<Shot>();synchronized(shots){for(Shot x:shots)if(!x.out)l.add(x);}
    for(Shot x:l)lost(x,"not read before closing");
 }
 /** After the last save. Waits for the files, then gives the memory back. */
 void close(){
    boolean idle=false;
    try{
       stop(0);
       if(writer!=null){
          for(int i=0;i<250&&writer.isAlive()&&left()>0&&!s.removed;i++){log.beat();writer.join(100);}
          over=true;writer.join(8000);
          if(writer.isAlive()||reader.isAlive()){log.mark("RAW threads still busy, their memory is kept");return;}
       }
       idle=true;
    }catch(InterruptedException e){Thread.currentThread().interrupt();return;}
    // over: the writing thread then ends by itself, after the file it is at. A write that still hangs must not make the watch of the next
    // opening close the app.
    finally{cardAt=0;if(!idle){over=true;Leftover.hold(reader,writer);}}
    synchronized(shots){for(Shot x:shots)log.mark("RAW LOST "+x.n+(x.file==null?"":" stays as "+x.file.getName()));}
    if(memory!=0)PackedLut.drop(memory);memory=0;all=data=null;if(look!=null)look.close();
 }
}
