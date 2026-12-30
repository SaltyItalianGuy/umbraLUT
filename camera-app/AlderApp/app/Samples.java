// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.alder.intercept;

import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.os.*;
import java.io.*;
import java.nio.*;
import java.util.*;

/**
 * One and the same picture, plain and with every look on it, made with the full table and the same code as a photo.
 * SAMPLE.YUV holds the plain one, see sample/make.py. When Umbra Studio put a picture on the card (SampleFile), that one is
 * used, with the finished pictures next to it. What is missing or damaged there is made here. A thread of its own makes them ahead, one look at a time, and stays out
 * of the way of photos that wait. Bitmaps are only handed out, drawn and recycled on the screen's thread.
 */
final class Samples {
 interface App {/** Photos are being worked on and nobody is looking at the list. */ boolean busy();void ready();}
 static final int W=cam.alder.view.HudMenu.PICTURE_W,H=cam.alder.view.HudMenu.PICTURE_H,SIZE=W*H*2;
 /** So many stay in memory, 0.2 MB each. */
 static final int KEEP=12;
 private final AssetManager assets;private final Trace log;private final App app;
 private final Handler ui=new Handler();
 private final LinkedHashMap<Looks.Look,Bitmap> made=new LinkedHashMap<Looks.Look,Bitmap>(16,.75f,true);
 private final Set<Looks.Look> bad=new HashSet<Looks.Look>();
 private final ArrayList<Looks.Look> todo=new ArrayList<Looks.Look>();
 private Bitmap before;private boolean first=true;
 private Looks.Look want,making;private long wantAt;
 private Thread thread;private volatile boolean end;
 private ByteBuffer plain;
 /** Where Umbra Studio puts its pictures, null without a card. */
 private volatile File dir;
 void card(File root){dir=root==null?null:new File(root,"ALDER/SAMPLE");}
 /** The picture from the card. Null for the app's own. Only used by the thread. */
 private SampleFile own;
 private int ready;
 Samples(AssetManager a,Trace log,App app){assets=a;this.log=log;this.app=app;}
 /** Makes the first ones ahead, as many as stay in memory. */
 synchronized void prepare(List<Looks.Look> all){
    if(end)return;
    int n=made.size()+todo.size();
    for(Looks.Look l:all)if(n<KEEP&&!made.containsKey(l)&&!bad.contains(l)&&!todo.contains(l)&&making!=l){todo.add(l);n++;}
    go();
 }
 /** The plain picture, null while it is being made. */
 synchronized Bitmap before(){if(before==null&&first&&!end)go();return before;}
 synchronized boolean bad(Looks.Look l){return bad.contains(l);}
 /** Null while it is being made. The one asked for last comes first, the ones the wheel only passed are left for later. */
 synchronized Bitmap of(Looks.Look l){
    Bitmap b=made.get(l);
    if(b!=null){want=null;return b;}
    if(!bad.contains(l)&&!end&&want!=l){want=l;wantAt=SystemClock.uptimeMillis();if(making!=l)go();}
    return null;
 }
 synchronized void end(){end=true;todo.clear();want=null;notifyAll();for(Bitmap b:made.values())b.recycle();made.clear();if(before!=null)before.recycle();before=null;}
 private void go(){
    if(todo.isEmpty()&&want==null&&!first)return;
    if(thread!=null){notifyAll();return;}
    thread=new Thread("AlderSample"){public void run(){work();}};thread.setPriority(Thread.MIN_PRIORITY);thread.start();
 }
 private void work(){
    long t=SystemClock.uptimeMillis();int n=0;
    while(true){
       Looks.Look l;
       synchronized(this){
          if(want!=null&&(made.containsKey(want)||bad.contains(want)))want=null;
          if(end||todo.isEmpty()&&want==null&&!first){
             thread=null;plain=null;
             if(n>0)log.line("SAMPLES "+n+" from the card="+ready+" ms="+(SystemClock.uptimeMillis()-t));ready=0;return;
          }
          // The plain one comes first, everything else is compared with it.
          l=first?null:want!=null?want:todo.get(0);
          if(want==null&&app.busy()){try{wait(200);}catch(InterruptedException e){}continue;}
          making=l;
          // Somebody looks at an empty place, so this one is not a job for the background.
          Thread.currentThread().setPriority(want!=null?Thread.NORM_PRIORITY:Thread.MIN_PRIORITY);
       }
       Bitmap b=null;Throwable wrong=null;
       try{b=make(l);}catch(Throwable e){wrong=e;}
       n++;if(l==null)plain(b,wrong);else give(l,b,wrong);
    }
 }
 private void plain(final Bitmap b,Throwable wrong){
    if(wrong!=null)log.mark("SAMPLE without a look "+Trace.why(wrong));
    synchronized(this){first=false;making=null;if(end){if(b!=null)b.recycle();return;}before=b;}
    ui.post(new Runnable(){public void run(){app.ready();}});
 }
 private void give(final Looks.Look l,final Bitmap b,Throwable wrong){
    if(wrong!=null)log.mark("SAMPLE "+l.name+" "+Trace.why(wrong));
    synchronized(this){
       making=null;todo.remove(l);
       if(want==l){want=null;log.line("SAMPLE waited for "+l.name+" ms="+(SystemClock.uptimeMillis()-wantAt));}
       if(end){if(b!=null)b.recycle();return;}
       if(b==null)bad.add(l);
       else{
          Bitmap old=made.put(l,b);if(old!=null)drop(old);
          if(made.size()>KEEP){Iterator<Bitmap> i=made.values().iterator();Bitmap x=i.next();i.remove();drop(x);}
       }
    }
    ui.post(new Runnable(){public void run(){app.ready();}});
 }
 /** Not while the screen may be drawing it. */
 private void drop(final Bitmap b){ui.post(new Runnable(){public void run(){b.recycle();}});}
 private ByteBuffer plain()throws IOException{
    if(plain!=null)return plain;
    ByteBuffer b=ByteBuffer.allocateDirect(SIZE);
    if(own!=null){b.put(own.yuv);return plain=b;}
    byte[] part=new byte[16384];
    InputStream in=assets.open("SAMPLE.YUV",AssetManager.ACCESS_STREAMING);
    try{for(int n;(n=in.read(part))>0;)b.put(part,0,n);}finally{in.close();}
    if(b.position()!=b.capacity())throw new IOException("Sample picture incomplete");
    return plain=b;
 }
 private Bitmap make(Looks.Look l)throws Exception{
    Bitmap done=finished(l);if(done!=null)return done;
    int line=W*2;byte[] yuv=new byte[SIZE];
    ByteBuffer all=plain().duplicate();all.rewind();
    ByteBuffer b=ByteBuffer.allocateDirect(SIZE);b.put(all);
    // A table of its own, so the ones for the photos are never touched.
    if(l!=null){
     long table=l.file.load();
     try{int kind=PackedLut.kind(table);if(!Direct.tint(table,b,SIZE,line,0,kind,Direct.fast(table,kind)))throw new IOException("LUT failed");}
     finally{PackedLut.give(table);}
    }
    b.clear();b.get(yuv);
    Bitmap o=Bitmap.createBitmap(W,H,Bitmap.Config.ARGB_4444);
    int[] row=new int[W],near=new int[3*(W+2)],next=new int[3*(W+2)];
    for(int y=0;y<H;y++){steps(yuv,y*line,W,row,near,next);o.setPixels(row,0,W,0,y,W,1);int[] x=near;near=next;next=x;}
    return o;
 }
 /** From the card, null when it has to be made here. */
 private Bitmap finished(Looks.Look l){
    if(dir==null||l!=null&&own==null)return null;
    File f=l==null?SampleFile.before(dir):SampleFile.after(dir,l.file.crc);
    if(!f.exists())return null;
    try{
       SampleFile s=l==null?SampleFile.before(dir,W,H):SampleFile.after(dir,W,H,l.file.crc,own.id);
       Bitmap b=bitmap(s.pixels);
       if(l==null){own=s;log.line("SAMPLE picture from the card "+Integer.toHexString(s.id));}
       ready++;return b;
    }catch(Exception e){log.mark("SAMPLE "+f.getName()+" not used "+Trace.why(e));return null;}
 }
 private static Bitmap bitmap(byte[] pixels){
    Bitmap o=Bitmap.createBitmap(W,H,Bitmap.Config.ARGB_4444);
    if(straight()){o.copyPixelsFromBuffer(ByteBuffer.wrap(pixels));return o;}
    ShortBuffer in=ByteBuffer.wrap(pixels).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();int[] row=new int[W];
    for(int y=0;y<H;y++){
       for(int x=0;x<W;x++){int v=in.get();row[x]=0xff000000|(v>>12&15)*17<<16|(v>>8&15)*17<<8|(v>>4&15)*17;}
       o.setPixels(row,0,W,0,y,W,1);
    }
    return o;
 }
 /** Whether this system keeps a pixel the way the file does. */
 private static boolean straight(){
    Bitmap b=Bitmap.createBitmap(2,1,Bitmap.Config.ARGB_4444);b.eraseColor(0xff112233);
    byte[] d=new byte[b.getRowBytes()];b.copyPixelsToBuffer(ByteBuffer.wrap(d));b.recycle();
    return d.length==4&&d[0]==0x3f&&d[1]==0x12;
 }
 /** One row in the 16 steps per colour of the a7's screen. What a pixel misses goes to its neighbours (Floyd-Steinberg).
     near and next hold those rests in sixteenths, for this row and the one below. */
 static void steps(byte[] d,int at,int w,int[] out,int[] near,int[] next){
    Arrays.fill(next,0);
    for(int x=0;x<w;x+=2,at+=4){
       int u=(d[at]&255)-128,v=(d[at+2]&255)-128;
       int r=(1436*v)>>10,g=(-352*u-731*v)>>10,b=(1815*u)>>10;
       for(int k=0;k<2;k++){
          int y=d[at+1+2*k]&255,i=3*(x+k+1);
          out[x+k]=0xff000000|one(y+r,i,near,next)<<16|one(y+g,i+1,near,next)<<8|one(y+b,i+2,near,next);
       }
    }
 }
 private static int one(int v,int i,int[] near,int[] next){
    v=v<0?0:v>255?255:v;v+=near[i]>>4;
    int q=(v+8)/17;q=q<0?0:q>15?15:q;q*=17;
    int e=v-q;
    near[i+3]+=7*e;next[i-3]+=3*e;next[i]+=5*e;next[i+3]+=e;
    return q;
 }
}
