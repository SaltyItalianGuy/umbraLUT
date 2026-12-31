// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;

import android.content.Context;
import android.graphics.*;
import android.os.*;
import android.view.*;
import cam.umbra.view.*;
import java.io.*;
import java.util.*;

/**
 * Looks at the photos on the card, over the running live view. Browsing never decodes a photo itself: first comes the
 * 160 x 120 picture from the front of the file, then the 1616 x 1080 one behind it at half size, which still has more
 * pixels than the screen. The neighbours are loaded ahead. The photo itself is never opened: Android's own way to show a part of
 * it took over 2 s on the a7 and the app died there (0.7.1), and zooming is not needed.
 * The screen's thread owns everything here; a loader hands its results to it. Nothing is ever deleted.
 */
final class Viewer extends View {
 interface App {int saving();void close(String why);}
 private static final class Shot{JpegHead head;Bitmap thumb,view;boolean bad;String why;long retry;}
 private static final int WHITE=0xffffffff,EDGE=0xe0000000,THUMBS=30,NEWEST=12;
 private final App app;private final HudView hud;private final Trace log;
 private final Handler ui=new Handler();
 private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG|Paint.DITHER_FLAG);
 /** Guards the list, the place in it and the loaded pictures. */
 private final Object lock=new Object();
 private Photos photos;private List<String> keys=new ArrayList<String>();private final Map<String,Shot> shots=new HashMap<String,Shot>();
 private int at,way=1;private boolean open,refresh,over;private volatile boolean listed;private long again;
 private Thread loader;

 Viewer(Context c,App app,HudView hud,Trace log){
   super(c);this.app=app;this.hud=hud;this.log=log;
   setVisibility(GONE);setWillNotDraw(false);p.setTypeface(Typeface.DEFAULT_BOLD);p.setStrokeJoin(Paint.Join.ROUND);
 }
 /** Reads the list in the background, long before the viewer is needed. */
 void start(File root){
   synchronized(lock){if(over||loader!=null)return;photos=new Photos(root);refresh=true;}
   loader=new Thread("UmbraLoader"){public void run(){load();}};loader.setPriority(Thread.MIN_PRIORITY);loader.start();
 }
 void open(){
   if(open||loader==null)return;
   openedAt=wentAt=SystemClock.uptimeMillis();timing=2;seen=0;steps=0;
   synchronized(lock){open=true;at=0;way=1;refresh=true;listed=false;tight=misses=0;lock.notifyAll();}
   loader.setPriority(Thread.NORM_PRIORITY);
   log.line("VIEWER open, photos="+keys.size());
   setVisibility(VISIBLE);invalidate();
   ticked=openedAt;ui.removeCallbacks(tick);ui.postDelayed(tick,TICK);
 }
 /** Goes back to shooting by itself when the screen hung, or when no picture came. */
 private static final int TICK=500,HUNG=2500,NOTHING=4000;private long ticked;
 private final Runnable tick=new Runnable(){public void run(){
   if(!open)return;
   long now=SystemClock.uptimeMillis(),gap=now-ticked;ticked=now;
   Shot s=current();boolean told=s!=null&&s.bad,none;synchronized(lock){none=listed&&keys.isEmpty();}
   if(gap>HUNG||seen==0&&timing==2&&!told&&!none&&now-openedAt>NOTHING){log.mark("VIEWER gives up, gap ms="+gap+" open for ms="+(now-openedAt)+" drawn="+(timing<2));app.close("VIEWER CLOSED, READY TO SHOOT");return;}
   ui.postDelayed(this,TICK);
 }};
 void close(){
   if(!open)return;
   setVisibility(GONE);
   synchronized(lock){open=false;for(Shot s:shots.values()){drop(s);s.bad=false;}lock.notifyAll();}
   loader.setPriority(Thread.MIN_PRIORITY);
   log.line("VIEWER closed after "+seen+" photos");
 }
 void end(){close();synchronized(lock){over=true;for(Shot s:shots.values())if(s.thumb!=null)s.thumb.recycle();shots.clear();lock.notifyAll();}}
 /** A photo may have been added. Closed, only the first list can still be missing: open() reads the newest folder anyway. */
 void changed(){if(!open&&listed)return;synchronized(lock){refresh=true;lock.notifyAll();}if(open)invalidate();}

 // Loading.
 /** How little memory there is: 0 keeps eight pictures, 1 three, 2 only the one in sight, 3 that one at half the size. In RAW-LUT the
     photos on their way use most of the 24 MB an app gets, and eight pictures did not fit any more (0.16). */
 private int tight;
 private boolean kept(int i){int near=tight==0?2:tight==1?1:0,far=tight==0?5:near;return i>=0&&i<keys.size()&&(way>0?i>=at-near&&i<=at+far:i>=at-far&&i<=at+near);}
 private static void drop(Shot s){if(s.view!=null){s.view.recycle();s.view=null;}}
 /** Frees what is too far away. Before anything new is decoded, so the memory never holds more than eight pictures. */
 private void trim(){
   for(int i=0;i<keys.size();i++){Shot s=shots.get(keys.get(i));if(s!=null&&!kept(i)){drop(s);if(Math.abs(i-at)>THUMBS){if(s.thumb!=null)s.thumb.recycle();shots.remove(keys.get(i));}}}
 }
 /** Closed, only the small pictures of the newest photos stay, where PLAY begins. The rest of the memory belongs to the photos. */
 private void thin(){
   if(shots.size()<=NEWEST)return;
   Set<String> stay=new HashSet<String>(keys.subList(0,Math.min(NEWEST,keys.size())));
   for(Iterator<Map.Entry<String,Shot>> i=shots.entrySet().iterator();i.hasNext();){Map.Entry<String,Shot> e=i.next();if(!stay.contains(e.getKey())){Shot s=e.getValue();drop(s);if(s.thumb!=null)s.thumb.recycle();i.remove();}}
 }
 private boolean relist;private int job,misses;private String jobKey;private JpegHead jobHead;
 private static final int LIST=1,HEAD=2,VIEW=3;
 /** Closed, the card is read once, for the first PLAY, and not while photos wait. Reading it at every photo took time and memory from the shooting. */
 static boolean rests(boolean open,boolean listed,int saving){return !open&&(listed||saving>0);}
 private void next(){
   job=0;long now=SystemClock.uptimeMillis();
   if(rests(open,listed,app.saving())){again=0;return;}
   if(refresh||again>0&&now>=again&&(again=0)==0&&relist){refresh=false;relist=false;again=0;job=LIST;return;}
   if(!open)return;
   for(int k=0;k<7&&job==0;k++)want(at+(k==0?0:k==1?way:k==2?2*way:k==3?-way:(k-1)*way),true);
   for(int k=6;k<12&&job==0;k++)want(at+k*way,false);
 }
 private void want(int i,boolean view){
   if(i<0||i>=keys.size())return;
   String key=keys.get(i);Shot s=shots.get(key);
   if(s==null||s.head==null&&!s.bad)job=HEAD;
   else if(view&&s.view==null&&!s.bad&&kept(i))job=VIEW;
   // Nothing stays unreadable for good: the photo may only have been on its way, or the memory full.
   if(s!=null&&s.bad&&i==at){long now=SystemClock.uptimeMillis();if(now>=s.retry){s.bad=false;job=s.head==null?HEAD:VIEW;}else again=again==0?s.retry:Math.min(again,s.retry);}
   if(job!=0){jobKey=key;jobHead=s==null?null:s.head;}
 }
 private void load(){
   byte[] front=new byte[JpegHead.FRONT],data=new byte[0];Map<String,Integer> tries=new HashMap<String,Integer>();
   for(;;){
     int what;String key;JpegHead head;
     synchronized(lock){
       while(true){
         if(over)return;
         next();if(job!=0)break;
         if(!open){if(data.length>0)data=new byte[0];thin();}
         long wait=again==0?0:Math.max(1,again-SystemClock.uptimeMillis());
         try{lock.wait(wait);}catch(InterruptedException e){return;}
       }
       what=job;key=jobKey;head=jobHead;
     }
     try{
       if(what==LIST){list(front,tries);continue;}
       RandomAccessFile f=new RandomAccessFile(photos.file(key),"r");
       try{
         if(what==HEAD){
           JpegHead h=JpegHead.read(f,front);Bitmap b=null;
           if(h!=null&&h.thumbSize>0){BitmapFactory.Options o=new BitmapFactory.Options();o.inPreferredConfig=Bitmap.Config.RGB_565;b=BitmapFactory.decodeByteArray(front,h.thumbAt,h.thumbSize,o);}
           give(key,h,b,null,h==null);
         }else{
           BitmapFactory.Options o=new BitmapFactory.Options();int less=tight>1?2:1;o.inPreferredConfig=less>1?Bitmap.Config.RGB_565:Bitmap.Config.ARGB_8888;Bitmap b;
           if(head.viewSize>0){
             if(data.length<head.viewSize)data=new byte[head.viewSize+65536];
             f.seek(head.viewAt);f.readFully(data,0,head.viewSize);o.inSampleSize=tight>2?4:2;
             b=BitmapFactory.decodeByteArray(data,0,head.viewSize,o);
           }else{
             // Not a photo from this camera: there is nothing smaller to show.
             o.inSampleSize=1;while(Math.max(head.width,head.height)/o.inSampleSize>1000)o.inSampleSize*=2;
             b=BitmapFactory.decodeFile(photos.file(key).getPath(),o);
           }
           long t=SystemClock.uptimeMillis();b=fit(b,head);if(steps<12)log.line("VIEWER prepared ms="+(SystemClock.uptimeMillis()-t));
           if(b==null)full(key);else give(key,null,null,b,false);
         }
       }finally{f.close();}
     }catch(OutOfMemoryError e){data=new byte[0];if(what==LIST)missed(e);else full(key);}
      catch(Exception e){if(what==LIST)missed(e);else{log.line("VIEWER "+key+" "+Trace.why(e));give(key,null,null,null,true);}}
   }
 }
 /** The list failed. The old one is shown, fewer pictures stay, and the open viewer tries three more times. */
 private void missed(Throwable e){
   synchronized(lock){if(!keys.isEmpty())listed=true;tight=Math.max(1,tight);trim();if(open&&misses++<3){relist=true;again=SystemClock.uptimeMillis()+1000;}}
   postInvalidate();log.line("VIEWER no list, "+Trace.why(e));
 }
 /** Android 2.3 also answers with nothing instead of an error when the memory is full. Frees pictures and tries again with less. */
 private void full(String key){
   boolean last;synchronized(lock){last=tight>=3;if(!last){tight++;trim();}Shot s=shots.get(key);if(last&&s!=null)s.why="Not enough memory for the full picture";}
   log.line("VIEWER no memory for "+key+", now at "+tight+" java kB="+(Runtime.getRuntime().totalMemory()-Runtime.getRuntime().freeMemory())/1024);
   if(last)give(key,null,null,null,true);
 }
 private final Paint fine=new Paint(Paint.FILTER_BITMAP_FLAG|Paint.DITHER_FLAG);
 /** The picture as it will stand on the screen: its size, the way it was held, and in the 16 steps per colour of the
     a7's screen, with the steps in between made by a fine pattern. Drawing it is then a plain copy. */
 private Bitmap fit(Bitmap b,JpegHead h){
   if(b==null)return null;
   float w=side(h)?h.height:h.width,t=side(h)?h.width:h.height;RectF r=hud.picture();float z=Math.min(r.width()/w,r.height()/t);
   int W=Math.max(1,Math.round(w*z)),T=Math.max(1,Math.round(t*z));
   Bitmap o=null;
   try{
     o=Bitmap.createBitmap(W,T,Bitmap.Config.ARGB_4444);
     Matrix m=new Matrix();m.setRectToRect(new RectF(0,0,b.getWidth(),b.getHeight()),new RectF(0,0,h.width,h.height),Matrix.ScaleToFit.FILL);
     m.postConcat(held(h));m.postScale(W/w,T/t);
     new Canvas(o).drawBitmap(b,m,fine);return o;
   }finally{b.recycle();}
 }
 private void list(byte[] front,Map<String,Integer> tries){
   long t=SystemClock.uptimeMillis();
   boolean new_=photos.refresh();
   List<String> l=photos.all();boolean wait=false;
   // The newest photos may still be on their way to the card. They join the list once they are complete.
   int from=0;
   while(from<l.size()&&from<4){
     String k=l.get(from);boolean ok;
     synchronized(lock){ok=shots.containsKey(k)&&shots.get(k).head!=null;}
     if(!ok)try{RandomAccessFile f=new RandomAccessFile(photos.file(k),"r");try{ok=JpegHead.read(f,front)!=null;}finally{f.close();}}catch(IOException e){}
     Integer n=tries.get(k);
     if(ok||n!=null&&n>=20)break;
     tries.put(k,n==null?1:n+1);wait=true;from++;
   }
   final List<String> now=from==0?l:new ArrayList<String>(l.subList(from,l.size()));
   if(new_)log.line("VIEWER list "+now.size()+" photos ms="+(SystemClock.uptimeMillis()-t));
   synchronized(lock){
     listed=true;misses=0;if(wait){relist=true;again=SystemClock.uptimeMillis()+300;}
     if(!now.equals(keys)){
       String here=at<keys.size()?keys.get(at):null;boolean newest=at==0;
       keys=now;int i=here==null||newest?0:now.indexOf(here);at=Math.max(0,i);
     }
   }
   postInvalidate();
 }
 private void give(final String key,final JpegHead h,final Bitmap thumb,final Bitmap view,final boolean bad){
   synchronized(lock){
     int i=keys.indexOf(key);
     if(open&&steps<12){steps++;log.line("VIEWER loaded "+key+" "+(view!=null?"picture "+view.getWidth()+"x"+view.getHeight():thumb!=null?"small picture":"no picture")+(bad?" BAD":"")+" since PLAY ms="+(SystemClock.uptimeMillis()-openedAt)+" in sight="+(i==at));}
     if(over||!open||i<0||view!=null&&!kept(i)){if(thumb!=null)thumb.recycle();if(view!=null)view.recycle();return;}
     Shot s=shots.get(key);if(s==null)shots.put(key,s=new Shot());
     if(h!=null)s.head=h;if(thumb!=null)s.thumb=thumb;if(view!=null)s.view=view;if(bad){s.bad=true;s.retry=SystemClock.uptimeMillis()+1000;if(h==null&&s.head==null)s.why=null;}
     if(i!=at)return;
   }
   postInvalidate();
 }

 // Keys. The shutter and MENU or PLAY are the app's.
 void key(KeyEvent e){
   if(e.getAction()!=KeyEvent.ACTION_DOWN)return;
   int s=e.getScanCode(),k=e.getKeyCode(),x=s==105||k==21?-1:s==106||k==22?1:0;
   if(s==522||s==523||s==634||s==635)go(s==522||s==635?-1:1);
   else if(s==525||s==526)go(s==525?-10:10);
   // As in Sony's own playback, right is newer.
   else if(x!=0)go(-x);
 }
 /** Older is higher. */
 private void go(int by){
   synchronized(lock){
     int n=Math.max(0,Math.min(keys.size()-1,at+by));if(n==at||keys.isEmpty())return;
     way=by>0?1:-1;at=n;trim();lock.notifyAll();
   }
   wentAt=SystemClock.uptimeMillis();timing=2;
   invalidate();
 }

 private Shot current(){synchronized(lock){return at<keys.size()?shots.get(keys.get(at)):null;}}
 private static boolean side(JpegHead h){return h.turn==6||h.turn==8;}
 /** From the photo's own pixels to the way it was held. */
 private static Matrix held(JpegHead h){
   Matrix m=new Matrix();
   if(h.turn==3){m.setRotate(180);m.postTranslate(h.width,h.height);}
   else if(h.turn==6){m.setRotate(90);m.postTranslate(h.height,0);}
   else if(h.turn==8){m.setRotate(-90);m.postTranslate(0,h.width);}
   return m;
 }
 private Matrix place(JpegHead h){
   Matrix m=held(h);float w=side(h)?h.height:h.width,t=side(h)?h.width:h.height;
   RectF r=hud.picture();float z=Math.min(r.width()/w,r.height()/t);m.postScale(z,z);m.postTranslate(r.centerX()-w*z/2,r.centerY()-t*z/2);
   return m;
 }

 // Drawing.
 private long openedAt,wentAt;private int timing,seen,steps;
 protected void onDraw(Canvas c){
   long begun=SystemClock.uptimeMillis();c.drawColor(0xff000000);
   String key=null;Shot s=null;int n,i;boolean known;
   synchronized(lock){n=keys.size();i=at;known=listed;if(known&&i<n){key=keys.get(i);s=shots.get(key);}
     JpegHead h=s==null?null:s.head;
     if(h!=null){
       if(s.view!=null){RectF r=hud.picture();c.drawBitmap(s.view,Math.round(r.centerX()-s.view.getWidth()/2f),Math.round(r.centerY()-s.view.getHeight()/2f),null);}
       else if(s.thumb!=null){
         c.save();c.concat(place(h));RectF whole=new RectF(0,0,h.width,h.height);
         // The small one has black bars above and below.
         int w=s.thumb.getWidth(),t=Math.min(s.thumb.getHeight(),w*h.height/h.width),y=(s.thumb.getHeight()-t)/2;
         c.drawBitmap(s.thumb,new Rect(0,y,w,y+t),whole,p);
         c.restore();
       }
     }
   }
   c.save();float H=hud.enter(c);
   int saving=app.saving();
   if(key==null)text(c,!known?"":saving>0?"The first photo is being saved":"No photos on this card",10,H/2,WHITE);
   else{
     String name=key.substring(key.indexOf('/')+1,key.length()-4);
     text(c,name,10,26,WHITE);float end=10+p.measureText(name)+14;
     if(saving>0)text(c,"SAVING "+saving,end,26,WHITE);
     String where=(n-i)+"/"+n;p.setTextSize(18);text(c,where,630-p.measureText(where),26,WHITE);
     if(s!=null&&s.bad&&s.view==null)text(c,s.why!=null?s.why:saving>0?"This photo is still being saved":"This photo cannot be shown",10,H/2,WHITE);
     if(s!=null&&s.head!=null){
       text(c,HudFormat.aperture(s.head.aperture),10,hud.foot(),WHITE);text(c,HudFormat.shutter(s.head.shutterN,s.head.shutterD),83,hud.foot(),WHITE);
       text(c,s.head.iso>0?"ISO "+s.head.iso:"ISO --",173,hud.foot(),WHITE);
     }
   }
   c.restore();
   if(s!=null&&timing==2&&(s.thumb!=null||s.view!=null)){timing=1;first=SystemClock.uptimeMillis();if(seen==0)log.line("VIEWER first picture drawn");}
   if(s!=null&&timing==1&&s.view!=null){
     timing=0;seen++;long now=SystemClock.uptimeMillis();
     log.line("VIEWER "+(seen==1?"opened":"photo")+" first picture ms="+(first-wentAt)+" full picture ms="+(now-wentAt)+" drawing ms="+(now-begun)+" saving="+saving);
   }
 }
 private long first;
 private void text(Canvas c,String s,float x,float y,int colour){
   p.setTextSize(18);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(4.5f);p.setColor(EDGE);c.drawText(s,x,y,p);
   p.setStyle(Paint.Style.FILL);p.setColor(colour);c.drawText(s,x,y,p);
 }
}
