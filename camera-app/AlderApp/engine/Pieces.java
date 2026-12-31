// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.alder.intercept;
import java.nio.*;
import java.util.*;
import java.util.concurrent.*;

/** The memory for waiting photos, and the look. Sixteen pieces of 3 MB lie in a separate store (0.43, 0.56). The camera only takes pieces
    from there while all three 48 MB areas are full, so the areas are filled for a moment and given back. The upper eight pieces hold an
    undeveloped photo. The look works directly in the photo's memory, and in the lower pieces when Sony's software does not allow that. */
final class Pieces extends PackedLut {
 static final int N=16,ROWS=H/N,PIECE=3145728;
 /** An undeveloped photo of the a7: 6048 bytes by 4024 rows. EACH: its rows in one piece. */
 private static final int ROW=6048,HIGH=4024,RAW=ROW*HIGH,EACH=(PIECE-OFFSET)/ROW;
 private final String dir;private final Object camera;
 private final Link.Place[] piece=new Link.Place[N];
 private Link[] link;
 /** Looks only use the lower eight pieces. Undeveloped photos move over a link of their own, so that also works beside a look. */
 private static final boolean half=true;private Link mover;
 /** Where an undeveloped photo can wait: the two blocks that share one area, the upper eight pieces, and two spare blocks that take
     an area of their own each for a short time. */
 static final int UPPER=2,SPARE=4,SPARE2=5;
 private final Link.Place[] block=new Link.Place[6];private final boolean[] full=new boolean[6];
 private static final int links=2,loose=5;
 /** Links to the chip, and threads that read, colour and write. Never on core 0. */
 private static final int CREW=3;
 /** The cores for the look: 1 to 3, or 1 and 2 while a press is possible. The threads that ask the chip stay on 1 and 2. Never core 0. */
 private static final int CORES=14,CHIP=6;
 private ExecutorService runner;private Future<Long> job;
 volatile long began,ended;volatile long took;private long look;
 Pieces(String dir,Object camera,Trace log)throws Exception{super(null,log,0);this.dir=dir;this.camera=camera;}
 private Object buffer(int bytes,String what)throws Exception{
    long t=System.nanoTime();Object b=null;
    try{b=d.getMethod("createBuffer",Integer.TYPE).invoke(dsp,bytes);}catch(java.lang.reflect.InvocationTargetException e){note(what+" refused "+Trace.why(e));}
    if(b==null)throw new java.io.IOException("No room for "+what+" after ms "+(System.nanoTime()-t)/1000000);
    if((Integer)buf.getMethod("getSize").invoke(b)!=bytes){free(b);throw new java.io.IOException("Size of "+what);}
    return b;
 }
 private void free(Object x){if(x!=null)try{Shooter.call(x,"release");}catch(Throwable e){note("Release "+Trace.why(e));}}
 /** Before the first photo, with all three areas free. */
 void prepare()throws Exception{
    long t=System.nanoTime();Object[] big=new Object[3];int[] b=new int[3];int whole=size(H);methods();
    dsp=d.getMethod("createProcessor",String.class).invoke(null,"sony-di-dsp");require(dsp!=null,"No image chip");
    d.getMethod("setProgram",String.class).invoke(dsp,path(dir));
    try{
       for(int i=0;i<3;i++){big[i]=buffer(whole,"block "+(i+1));b[i]=addr(big[i],whole);}
       for(int i=0;i<N;i++){
          Object x=buffer(PIECE,"piece "+(i+1));piece[i]=new Link.Place(x,0,PIECE);piece[i]=new Link.Place(x,addr(x,PIECE),PIECE);
          for(int j=0;j<3;j++)require(apart(piece[i].base,PIECE,b[j],whole),"A piece lies in a block");
          for(int j=0;j<i;j++)require(apart(piece[i].base,PIECE,piece[j].base,PIECE),"Overlapping pieces");
       }
    }finally{for(Object x:big)free(x);}
    link=new Link[links];for(int i=0;i<links;i++)link[i]=new Link(dir,camera,log);
    // The pieces given back leave room for Sony's small pictures while all three areas are full (0.74, 0.79).
    if(half){mover=new Link(dir,camera,log);for(int i=8-loose;i<8;i++){free(piece[i].buffer);piece[i]=null;}}
    note("PIECES ready ms="+ms(System.nanoTime()-t)+" first at "+Integer.toHexString(piece[0].base)+" last at "+Integer.toHexString(piece[N-1].base)+" links="+links);
 }
 /** Asks for one whole 48 MB area and gives it back at once. The camera refuses this after 5 s when there is none, while a save
     would wait for it without end. */
 void area()throws Exception{long t=System.nanoTime();free(buffer(size(H),"a save"));note("AREA is free, asked in ms="+ms(System.nanoTime()-t));}
 private Link.Place raw(Object raw)throws Exception{
    Object info=Shooter.call(raw,"getRawDataInfo");
    int x=info.getClass().getField("canvasSizeX").getInt(info),y=info.getClass().getField("canvasSizeY").getInt(info),n=mover.prop(raw,"memory-size");
    require(x==ROW&&y==HIGH&&n>=RAW&&n<=25165824,"Undeveloped photo "+x+"x"+y+" in "+n);
    return mover.place(raw,RAW);
 }
 /** Between Sony's place, or a block, and a waiting place. Also while a look runs. */
 private void raws(Link.Place sony,int k,boolean out)throws Exception{
    require(half,"Nothing can wait here");
    if(k!=UPPER){if(out)mover.copy(piece[N-1],sony,0,block[k],0,ROW/2,HIGH,ROW/2,ROW/2);else mover.copy(piece[N-1],block[k],0,sony,0,ROW/2,HIGH,ROW/2,ROW/2);return;}
    for(int i=0;i<8;i++){
       int row=i*EACH,n=Math.min(EACH,HIGH-row);Link.Place p=piece[i+8];
       if(out)mover.copy(p,sony,row*ROW,p,OFFSET,ROW/2,n,ROW/2,ROW/2);else mover.copy(p,p,OFFSET,sony,row*ROW,ROW/2,n,ROW/2,ROW/2);
    }
 }
 /** A copy of the undeveloped photo in Sony's place. After this Sony's place may be given back. */
 void park(Object raw,int k)throws Exception{long t=System.nanoTime();require(!full[k],"This place is taken");raws(raw(raw),k,true);full[k]=true;note("PARKED in "+k+" ms="+ms(System.nanoTime()-t));}
 /** Back into Sony's place, in the undeveloped photo that is open there. */
 void unpark(int k,Object raw)throws Exception{long t=System.nanoTime();require(full[k],"Nothing waits there");raws(raw(raw),k,false);full[k]=false;note("PUT BACK from "+k+" ms="+ms(System.nanoTime()-t));}
 /** From one waiting place to another. At least one of them is a block. */
 void shift(int from,int to)throws Exception{
    long t=System.nanoTime();require(from!=to&&full[from]&&!full[to]&&(from!=UPPER||to!=UPPER),"Places");
    if(from!=UPPER)raws(block[from],to,true);else raws(block[to],from,false);
    full[from]=false;full[to]=true;note("MOVED "+from+" to "+to+" ms="+ms(System.nanoTime()-t));
 }
 /** A whole waiting photo into normal memory. Not a chip copy, so it may run beside a look. */
 void out(int k,ByteBuffer to)throws Exception{out(k,to,null);}
 /** Hears how many rows have arrived. */
 interface Far{void rows(int n);}
 void out(int k,ByteBuffer to,Far far)throws Exception{
    require(half&&full[k]&&to.capacity()>=RAW,"Whole waiting photo");if(fetch(k,to,far)){to.clear();return;}int part=EACH*ROW;
    for(int at=0,i=0;at<RAW;at+=part,i++){
       int n=Math.min(part,RAW-at);to.clear();to.position(at);to.limit(at+n);ByteBuffer b=to.slice();
       if(k!=UPPER)readDirect.invoke(block[k].buffer,b,n,at);else readDirect.invoke(piece[8+i].buffer,b,n,OFFSET);
       if(far!=null)far.rows((at+n)/ROW);
    }
    to.clear();
 }
 private static final int[] SPOTS={3000000,12000000,21000000};
 static byte[] spot(){return new byte[ROW];}
 private static long sum(byte[] b){java.util.zip.CRC32 c=new java.util.zip.CRC32();c.update(b,0,b.length);return c.getValue();}
 /** Three checksums of an undeveloped photo, in memory and in its file. */
 static long[] marks(ByteBuffer all,byte[] b){
    long[] r=new long[3];for(int i=0;i<3;i++){ByteBuffer x=all.duplicate();x.clear();x.position(SPOTS[i]/ROW*ROW);x.get(b);r[i]=sum(b);}return r;
 }
 static long[] marks(java.io.RandomAccessFile f,long data,byte[] b)throws java.io.IOException{
    long[] r=new long[3];for(int i=0;i<3;i++){f.seek(data+SPOTS[i]/ROW*ROW);f.readFully(b);r[i]=sum(b);}return r;
 }
 /** The copy is not needed. */
 void discard(int k){if(k>=SPARE)dropSpare(k);else full[k]=false;}
 boolean isFull(int k){return full[k];}
 private Link.Place block(String what)throws Exception{Object x=buffer(RAW,what);try{return new Link.Place(x,new Link.Place(x,addr(x,RAW),RAW).base,RAW);}catch(Exception e){free(x);throw e;}}
 /** Room for two undeveloped photos, in one 48 MB area. */
 void blocks()throws Exception{
    try{
       for(int i=0;i<2;i++)block[i]=block("undeveloped photo "+(i+1));
       require(apart(block[0].base,RAW,block[1].base,RAW),"Overlapping blocks");
    }catch(Exception e){dropRoom();throw e;}
    note("ROOM at "+Integer.toHexString(block[0].base)+" and "+Integer.toHexString(block[1].base));
 }
 boolean hasRoom(){return block[0]!=null||block[1]!=null;}
 void dropRoom(){for(int i=0;i<2;i++)drop(i);}
 /** A third block, in the last free area. It must be given back before a save and before the next photo is developed.
     SPARE2 is a fourth one, for a moment while two photos change places. */
 void spare()throws Exception{spare(SPARE);}
 void spare(int k)throws Exception{
    require(k>=SPARE&&block[k]==null,"The spare place is taken");block[k]=block("the spare place");
    try{for(int i=0;i<block.length;i++)require(i==k||block[i]==null||apart(block[k].base,RAW,block[i].base,RAW),"Overlapping blocks");}
    catch(Exception e){drop(k);throw e;}
 }
 boolean has(int k){return block[k]!=null;}
 void dropSpare(){drop(SPARE);drop(SPARE2);}
 void dropSpare(int k){drop(k);}
 private void drop(int k){Link.Place x=block[k];block[k]=null;full[k]=false;if(x!=null)free(x.buffer);}
 /** Areas in use for undeveloped photos. */
 int areas(){return (hasRoom()?1:0)+(block[SPARE]!=null?1:0)+(block[SPARE2]!=null?1:0);}
 private final Object[] filled=new Object[3];
 /** Takes whole areas for a moment. */
 void occupy(int n)throws Exception{for(int i=0;i<n;i++)filled[i]=buffer(size(H),"area "+(i+1));}
 void vacate(){for(int i=0;i<3;i++){Object x=filled[i];filled[i]=null;free(x);}}
 /** A finished photo into a full-size picture with a row length of its own. The last rows are read back. Not beside a look. */
 void pour(Object from,Object into)throws Exception{
    long t=System.nanoTime();require(!busy(),"The look is still running");Link.Place a=photo(from);
    int cw=link[0].prop(into,"image-canvas-width"),off=link[0].prop(into,"image-data-offset"),n=link[0].prop(into,"memory-size");
    require(link[0].prop(into,"image-target-width")==W&&link[0].prop(into,"image-target-height")==H&&link[0].prop(into,"image-target-x-offset")==0&&link[0].prop(into,"image-target-y-offset")==0,"Unknown size of the enlarged picture");
    require(cw>=W&&cw<=8192&&(cw&3)==0&&off>=0&&(off&7)==0&&n>0&&n<=IMAGE&&off+2L*cw*(H-1)+2*W<=n,"Unknown layout of the enlarged picture, rows of "+cw);
    Link.Place p=piece[0],q=piece[1],b=link[0].place(into,n);
    require(apart(a.base,IMAGE,b.base,n),"The two pictures overlap");
    link[0].copy(p,a,0,b,off,W,H,STRIDE,cw);
    byte[] x=new byte[8*LINE],y=new byte[8*LINE];
    link[0].copy(p,a,2*(H-8)*STRIDE,p,OFFSET,W,8,STRIDE,W);readPart.invoke(p.buffer,x,0,x.length,OFFSET);
    link[0].copy(q,b,off+2*(H-8)*cw,q,OFFSET,W,8,cw,W);readPart.invoke(q.buffer,y,0,y.length,OFFSET);
    require(Arrays.equals(x,y),"The last rows differ");note("POURED rows of "+cw+" ms="+ms(System.nanoTime()-t));
 }
 /** Work memory for the small picture of a RAW-LUT photo: the end of the rows. A DNG is written from the start of them at the same time
     and must leave this much free, see RawOut.bake(). In 0.16 to 0.19 both used the start, which put the small picture into a DNG. */
 static final int SMALL=2*672*416;
 private static ByteBuffer small(int at,int n){ByteBuffer b=PackedLut.all();b.position(b.capacity()-SMALL+at);b.limit(b.position()+n);return b.slice();}
 /** The look on the small picture of a RAW-LUT photo, in two halves at the same time (Probe 0.84). No look for finished photos runs
     in that order, so the first two pieces are free. */
 void tone(Object small,final int w,int h,final long table)throws Exception{
    require(!busy()&&table!=0,"The look is still running");long t=System.nanoTime();
    final int cw=link[0].prop(small,"image-canvas-width"),ch=link[0].prop(small,"image-canvas-height"),off=link[0].prop(small,"image-data-offset"),n=link[0].prop(small,"memory-size");
    require(cw>=w&&cw<=W&&ch>=h&&off>=0&&(off&7)==0&&(cw&3)==0&&(h&3)==0&&n>0&&n<=IMAGE&&off+2L*cw*ch<=n&&2*h*cw<=SMALL&&OFFSET+h*cw<=PIECE,"Unknown layout of the small picture, "+cw+"x"+ch+" offset="+off+" memory="+n);
    final int half=h/2,bytes=2*half*cw,kind=PackedLut.kind(table);final boolean seven=Direct.fast(table,kind);final Link.Place to=link[0].place(small,n);final Throwable[] bad=new Throwable[1];
    Thread[] two=new Thread[2];
    for(int i=0;i<2;i++){final int k=i;two[i]=new Thread("AlderTone"){public void run(){try{
       calm();cores(CORES);Link l=link[k];Link.Place p=piece[k];ByteBuffer x=small(k*bytes,bytes);int at=off+k*bytes;
       l.copy(p,to,at,p,OFFSET,cw,half,cw,cw);x.clear();readDirect.invoke(p.buffer,x,bytes,OFFSET);
       x.clear();require(Direct.tint(table,x,bytes,2*cw,k*half,kind,seven),"LUT failed");x.clear();writePart.invoke(p.buffer,x,bytes,OFFSET);l.copy(p,p,OFFSET,to,at,cw,half,cw,cw);
    }catch(Throwable e){synchronized(bad){bad[0]=e;}}}};two[i].start();}
    for(Thread x:two)x.join();
    if(bad[0]!=null)throw new java.io.IOException(Trace.why(bad[0]));
    note("PREVIEW look "+w+"x"+h+" canvas "+cw+"x"+ch+" memory="+n+" ms="+ms(System.nanoTime()-t));
 }
 // Direct access to the chip's memory (Probe 0.86 to 0.88): the look in about 1 s instead of 2, and straight into the picture that is saved.
 /** When Sony's software does not open the memory, the old way does the work. */
 volatile boolean direct;
 static boolean sim(){try{Class.forName("com.sony.scalar.hardware.Areas");return true;}catch(Throwable e){return false;}}
 /** The address goes in as Sony reports it, with every bit. addr() checks the lower ones first. */
 private Direct open(Object m,int bytes)throws Exception{addr(m,8);return new Direct(m,prop(m,"memory-address"),bytes,sim());}
 private static final int JOB=32;private Object sourceImage;private volatile String way="";
 private Link.Place landing;private int landStep,landOff;
 /** The look of the last photo is in the other picture. Only true once it is complete. */
 volatile boolean landed;
 /** The look goes straight from a developed photo into the picture that will be saved, which may have a row length of its own. When direct
     access is refused, the photo gets the look in its own place. landed says where it is, after finish(). */
 void land(Object photo,Object into,long table)throws Exception{
    int cw=link[0].prop(into,"image-canvas-width"),off=link[0].prop(into,"image-data-offset"),n=link[0].prop(into,"memory-size");
    require(link[0].prop(into,"image-target-width")==W&&link[0].prop(into,"image-target-height")==H&&link[0].prop(into,"image-target-x-offset")==0&&link[0].prop(into,"image-target-y-offset")==0,"Unknown size of the enlarged picture");
    require(cw>=W&&cw<=8192&&(cw&3)==0&&off>=0&&(off&7)==0&&n>0&&n<=IMAGE&&off+2L*cw*(H-1)+2*W<=n,"Unknown layout of the enlarged picture, rows of "+cw);
    Link.Place b=link[0].place(into,n);require(apart(link[0].place(photo,IMAGE).base,IMAGE,b.base,n),"The two pictures overlap");
    landing=b;landStep=cw;landOff=off;
    try{start(photo,table);}finally{landing=null;}
 }
 /** The look row by row on up to three cores. False when nothing was touched and the old way has to do it. */
 private boolean straight(Link.Place other)throws Exception{
    if(!direct||first!=0||end!=N)return false;
    final int kind=kind(look);final boolean fast;final Direct d,e;
    try{fast=Direct.fast(look,kind);d=open(sourceImage,IMAGE);}catch(Exception x){note("DIRECT refused for the look, "+Trace.why(x));return false;}
    try{e=other==null?d:open(other.buffer,other.size);}catch(Exception x){d.close();note("DIRECT refused for the saved picture, "+Trace.why(x));return false;}
    final int off=other==null?0:landOff,step=2*(other==null?STRIDE:landStep);
    try{
       final java.util.concurrent.atomic.AtomicInteger next=new java.util.concurrent.atomic.AtomicInteger();final Throwable[] wrong=new Throwable[1];
       final long[] all=new long[3];final int[] on=new int[1];Thread[] t=new Thread[CREW];lutOn=0;
       for(int k=0;k<CREW;k++){final int me=k;t[k]=new Thread("AlderLook"){public void run(){
          calm();int cores=0;long[] n=new long[3];
          try{for(;;){
             // The third one stays off the core that hears the button while a press is likely.
             while(me==2&&!third&&next.get()<H&&wrong[0]==null)Thread.sleep(5);
             int want=third?CORES:CHIP;if(want!=cores){PackedLut.cores(want);cores=want;}
             int y=next.getAndAdd(JOB);if(y>=H||wrong[0]!=null)break;rowsAt=y;
             d.look(e,off,step,y,Math.min(JOB,H-y),look,kind,fast,n);synchronized(on){on[0]|=Pieces.on();}if(log!=null)log.beat();
          }}catch(Throwable x){wrong[0]=x;}
          synchronized(all){for(int i=0;i<3;i++)all[i]+=n[i];}
       }};t[k].start();}
       for(Thread x:t)x.join();
       if(wrong[0]!=null)throw new java.io.IOException(Trace.why(wrong[0]));
       readNs=all[0];lutNs=all[1];writeNs=all[2];lutOn=on[0];lastSlot=-1;
       edgeBuf.clear();last=crc(e.rows(H-8,8,off,step,edgeBuf),edge,0);
       if(other!=null){target=other;landed=true;}return true;
    }finally{if(e!=d)e.close();d.close();}
 }
 /** Undeveloped data straight into normal memory, on two cores. False when the old way has to do it. */
 private boolean fetch(int k,ByteBuffer to,Far far){
    if(!direct)return false;
    int part=EACH*ROW;
    try{
       if(k!=UPPER){Direct d=open(block[k].buffer,RAW);try{d.fetch(0,RAW,to,0,far,0);}finally{d.close();}}
       else for(int at=0,i=0;at<RAW;at+=part,i++){int n=Math.min(part,RAW-at);Direct d=open(piece[8+i].buffer,PIECE);try{d.fetch(OFFSET,n,to,at,far,at);}finally{d.close();}}
       // One stretch near the end once more, the way Sony's software reads it.
       int at=SPOTS[2]/ROW*ROW;byte[] a=spot(),b=spot();
       if(k!=UPPER)readPart.invoke(block[k].buffer,a,0,ROW,at);else readPart.invoke(piece[8+at/part].buffer,a,0,ROW,OFFSET+at%part);
       ByteBuffer x=to.duplicate();x.clear();x.position(at);x.get(b);require(Arrays.equals(a,b),"other bytes than Sony's way");return true;
    }catch(Exception e){note("DIRECT refused for a RAW, "+Trace.why(e));return false;}
 }
 private int slots(){return half?8-loose:N;}
 private Link.Place source,target;
 /** Throws when the photo has another size, for example JPEG M. Such a photo could not get into the enlarged picture. */
 void fits(Object x)throws Exception{layout(mover,x);}
 private Link.Place photo(Object x)throws Exception{layout(link[0],x);return link[0].place(x,IMAGE);}
 private static void layout(Link l,Object x)throws Exception{
    String[] keys={"image-canvas-width","image-canvas-height","image-target-width","image-target-height","image-target-x-offset","image-target-y-offset","image-data-offset","memory-size"};
    int[] want={STRIDE,H,W,H,0,0,0,IMAGE};
    for(int i=0;i<keys.length;i++)require(l.prop(x,keys[i])==want[i],"Layout changed "+keys[i]);
 }
 /** The caller must not save or release the photo before finish(). */
 void start(Object photo,long table)throws Exception{start(photo,table,0,N);}
 /** Only the strips from first up to end, so a look can stop half way for another photo and go on later. */
 private int first,end=N;
 void start(Object photo,long table,int first,int end)throws Exception{
    require(job==null&&!busy()&&first>=0&&first<end&&end<=N,"A look is still running");this.first=first;this.end=end;
    landed=false;final Link.Place other=landing;sourceImage=photo;source=target=photo(photo);look=table;
    if(runner==null)runner=Executors.newSingleThreadExecutor();
    readNs=writeNs=lutNs=waitNs=0;rowsAt=0;for(Link l:link)l.chip=0;began=System.nanoTime();ended=0;
    job=runner.submit(new Callable<Long>(){public Long call()throws Exception{
       try{way=other==null?"direct":"direct into the saved picture";if(!straight(other)){way="pieces";pass();}}finally{ended=System.nanoTime();}
       return (ended-began)/1000000;
    }});
 }
 private void strip(Link l,int i,Link.Place p,boolean out)throws Exception{
    int at=2*i*ROWS*STRIDE;
    if(out)l.copy(p,source,at,p,OFFSET,W,ROWS,STRIDE,W);else l.copy(p,p,OFFSET,target,at,W,ROWS,W,STRIDE);
 }
 /** The third thread, on the core that hears the button, only works while this is true. */
 volatile boolean third=true;private int active;
 private final Object lock=new Object();
 private int next,back;private Throwable bad;private int lastSlot;private volatile long last;
 private final ArrayDeque<Integer> open=new ArrayDeque<Integer>(),ready=new ArrayDeque<Integer>();
 /** By itself: new threads always start with the normal priority. The look has to give way to the button and to Sony's software. */
 static void calm(){try{android.os.Process.setThreadPriority(4);}catch(Throwable ignored){}}
 private static ExecutorService pool(){return Executors.newFixedThreadPool(CREW,new ThreadFactory(){public Thread newThread(final Runnable r){
    return new Thread(){public void run(){calm();mask=cores(CORES);r.run();}};
 }});}
 /** For the log only: the cores that were really used. */
 private static volatile int lutOn;
 private static int on(){try{return 1<<(cpu()&31);}catch(UnsatisfiedLinkError e){return 1<<31;}}
 /** The links take turns with whatever is due: a finished strip goes back first, otherwise the next one comes out. */
 private void pass()throws Exception{
    lutOn=0;active=0;home=cores(0);next=first;back=busyBack=0;final int stop=end,count=end-first;bad=null;open.clear();ready.clear();for(int i=0;i<slots();i++)open.add(i);
    final int[] slot=new int[N];
    final BlockingQueue<ByteBuffer> free=new LinkedBlockingQueue<ByteBuffer>();
    require(use>=CREW*ROWS,"No memory for the rows");for(int i=0;i<CREW;i++)free.add(part(i*ROWS,ROWS));
    final ExecutorService pool=pool(),chips=Executors.newFixedThreadPool(links);
    List<Future<Integer>> all=new ArrayList<Future<Integer>>();
    try{
       for(final Link l:link)all.add(chips.submit(new Callable<Integer>(){public Integer call()throws Exception{
          calm();cores(CHIP);
          try{for(;;){
             final int i;boolean out;
             synchronized(lock){
                long t=System.nanoTime();
                for(;;){
                   if(bad!=null||back==count)return 0;
                   if(!ready.isEmpty()){i=ready.remove();out=false;break;}
                   if(next<stop&&!open.isEmpty()){i=next++;slot[i]=open.remove();out=true;break;}
                   if(next==stop&&ready.isEmpty()&&back+busyBack==count)return 0;
                   require(System.nanoTime()-t<15000000000L,"The look got stuck");
                   lock.wait(1000);
                }
                waitNs+=System.nanoTime()-t;if(!out)busyBack++;
             }
             final Link.Place p=piece[slot[i]];strip(l,i,p,out);
             if(!out){synchronized(lock){busyBack--;back++;if(i==N-1)lastSlot=slot[i];open.add(slot[i]);lock.notifyAll();}continue;}
             pool.submit(new Runnable(){public void run(){
                ByteBuffer x=null;boolean in=false;
                try{
                   synchronized(lock){while(!third&&active>=2&&bad==null)lock.wait(20);active++;in=true;}
                   cores(third?CORES:CORES&6);
                   x=free.take();x.clear();long a=System.nanoTime();readDirect.invoke(p.buffer,x,ROWS*LINE,OFFSET);
                   x.clear();long b=System.nanoTime();if(!tint(look,x,ROWS*LINE,i*ROWS))throw new java.io.IOException("LUT failed");lutOn|=on();
                   if(i==N-1)last=crc(x,edge,(ROWS-8)*LINE);
                   x.clear();long c=System.nanoTime();writePart.invoke(p.buffer,x,ROWS*LINE,OFFSET);
                   synchronized(lock){readNs+=b-a;lutNs+=c-b;writeNs+=System.nanoTime()-c;ready.add(i);lock.notifyAll();}
                }catch(Throwable e){fail(e);}
                finally{if(in)synchronized(lock){active--;lock.notifyAll();}if(x!=null)free.add(x);}
             }});
          }}catch(Throwable e){fail(e);return 0;}
       }}));
       for(Future<Integer> f:all)f.get(25,TimeUnit.SECONDS);
    }finally{chips.shutdown();end(pool);chips.awaitTermination(15,TimeUnit.SECONDS);}
    if(bad!=null)throw new java.io.IOException(Trace.why(bad));
    require(back==count,"The look is not complete");
 }
 private int busyBack;
 private void fail(Throwable e){synchronized(lock){if(bad==null)bad=e;busyBack=0;lock.notifyAll();}}
 /** A look was started and not ended yet. */
 boolean open(){return job!=null;}
 boolean busy(){return began!=0&&ended==0;}
 /** Waits for the look, then reads the last rows back out of the photo into a piece that held something else. */
 void finish()throws Exception{
    try{
       took=job.get(15,TimeUnit.SECONDS);job=null;long c=0;for(Link l:link)c+=l.chip;
       note("LOOK done way="+way+" ms="+took+" chip on "+links+" links="+ms(c)+" read="+ms(readNs)+" write="+ms(writeNs)+" LUT="+ms(lutNs)+" links waiting="+ms(waitNs)+" threads="+CREW+" LUT ran on="+lutOn+" third="+third+(end-first==N?"":" strips "+first+" to "+end));
       if(end==N)ends();
    }
    // A look that failed is over. One that is late is not: it may still write into the photo.
    catch(ExecutionException e){job=null;throw new java.io.IOException(Trace.why(e.getCause()));}
 }
 /** Kept for the last rows of every look. New ones each time were 0.3 MB for Java to clean up. */
 private final byte[] edge=new byte[8*LINE];private final ByteBuffer edgeBuf=ByteBuffer.allocateDirect(8*LINE);
 /** How far the look is, in percent. */
 private volatile int rowsAt;int share(){return busy()?rowsAt*100/H:0;}
 private void ends()throws Exception{
    Link.Place p=piece[lastSlot==0?1:0];int from=OFFSET+(ROWS-8)*LINE;ByteBuffer z=edgeBuf;for(int i=0;i<8*LINE;i+=8)z.putLong(i,0);z.clear();writePart.invoke(p.buffer,z,8*LINE,from);
    link[0].copy(p,target,landed?landOff+2*(H-8)*landStep:2*(H-8)*STRIDE,p,from,W,8,landed?landStep:STRIDE,W);
    byte[] b=edge;readPart.invoke(p.buffer,b,0,b.length,from);
    java.util.zip.CRC32 c=new java.util.zip.CRC32();c.update(b,0,b.length);require(c.getValue()==last,"The last rows differ");
 }
 void close(){
    boolean idle=true;
    if(runner!=null){runner.shutdown();try{idle=runner.awaitTermination(15,TimeUnit.SECONDS);}catch(InterruptedException e){Thread.currentThread().interrupt();idle=false;}}
    if(!idle){Leftover.hold(runner);note("PIECES still busy, their memory is kept");return;}
    if(link!=null)for(Link l:link)if(l!=null)l.close();link=null;if(mover!=null)mover.close();mover=null;vacate();dropRoom();dropSpare();
    for(int i=0;i<N;i++){if(piece[i]!=null)free(piece[i].buffer);piece[i]=null;}
    if(dsp!=null)try{Shooter.call(dsp,"clearProgram");}catch(Throwable e){note("Clear "+Trace.why(e));}
    free(dsp);dsp=null;
 }
}
