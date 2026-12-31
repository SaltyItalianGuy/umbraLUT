// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.view;

import android.content.Context;
import android.graphics.*;
import android.os.*;
import android.view.View;

/**
 * Everything drawn over the live view, on a transparent background. It can stand in a window with a thread of its own, so that
 * drawing never holds up the thread that hears the buttons. What is set from another thread is passed on to that one.
 * Each value repaints only its own patch, and only when it changed. hold(true) stops all drawing
 * during a capture, hold(false) catches up in one go.
 *
 * Positions are in units of 1/640 of the picture's width, inside the picture itself, whatever
 * the shape of the screen or its pixels.
 *
 * One text size and weight for everything and one baseline along the bottom, where the groups stand
 * evenly spaced from corner to corner. Nothing is in colour while all is well.
 *
 * A 3:2 picture leaves a strip free on a 4:3 screen. On the a7's screen all of it (52 lines) lies under the picture and
 * holds the whole bottom row. In its finder the picture sits in the middle, with 26 lines above and below: enough for the
 * values, while the histogram stays over the picture's corner. With that item off, everything lies over the picture.
 */
public final class HudView extends View {
 static final int WHITE=0xffffffff,EDGE=0xe0000000,LOW=0xffff5a46,SHARP=0xff5fe08a;
 private static final int GRAPH=40,TEXT=18,FOOT=12,STRIP=48,SLIM=24;
 // Fixed starts, 38 apart from the end of a usual value to the next start. The longest values still fit.
 private static final float APERTURE_X=10,SHUTTER_X=83,ISO_X=173,ZERO_X=369,STOP=25;
 private final HudItems items;
 private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
 private final Path path=new Path();
 private final RectF[] place=new RectF[HudItems.COUNT];
 private final RectF picture=new RectF();
 private final int[] bars=new int[HudFormat.BARS];
 private boolean fixed,held,stale;
 /** What changed during a capture, in screen pixels. stale: all of it. */
 private final Rect late=new Rect();
 private float sx=1,sy=1,H=427,screenAspect;
 // The baselines of the bottom row and of the histogram, from the top of the picture.
 private float foot=415,base=415;
 private boolean slim;
 private String look="",shutter="--",aperture="F--",iso="--";
 private boolean isoAuto,metered;
 private int battery=-1,thirds;
 private int frames;
 private Handler home;
 /** The thread that draws this view. Null: the thread that made it. */
 public void setHome(Handler h){home=h;}
 public Handler home(){Handler h=home;return h==null?new Handler(Looper.getMainLooper()):h;}
 private boolean pass(Runnable r){Handler h=home;if(h==null||h.getLooper()==Looper.myLooper())return false;h.post(r);return true;}
 private Runnable drawn;
 /** Runs once, on the drawing thread, after this was drawn for the first time. */
 public void onDrawn(Runnable r){drawn=r;}
 /** For what lies over the picture and covers all of it: photos, looks, messages. One bit each. */
 public void hide(final int bit,final boolean v){
   if(pass(new Runnable(){public void run(){hide(bit,v);}}))return;
   int now=v?hidden|bit:hidden&~bit;if(now!=hidden){boolean other=(now==0)!=(hidden==0);hidden=now;wants();if(other)invalidate();}
 }
 private int hidden;
 /** Whether a press would be ignored now. Asked on the drawing thread, so the answer is never an old one. */
 public interface Sign {boolean closed();/** Every photo is complete on the card. */boolean saved();}
 private Sign sign;
 public void setSign(Sign s){sign=s;}
 public void sign(){home().post(asks);}
 private final Runnable asks=new Runnable(){public void run(){if(sign!=null){boolean c=sign.closed();setNotice(c?WAITING:sign.saved()?SAVED:0);}}};
 /** For tests: how often it was drawn, and what it shows. */
 public int frames(){return frames;}
 public String describe(){return shutter+" "+aperture+" ISO "+iso+(isoAuto?" A":"")+" meter="+thirds;}

 public HudView(Context c,HudItems items){
   super(c);this.items=items;items.attach(this);wants();
   setBackgroundColor(Color.TRANSPARENT);setWillNotDraw(false);
   p.setTypeface(Typeface.DEFAULT_BOLD);p.setStrokeJoin(Paint.Join.ROUND);
   for(int i=0;i<place.length;i++)place[i]=new RectF();
 }
 /** The live picture in screen pixels, from Sony. Null goes back to fitting 3:2 in the middle. aspect is the glass, width/height. */
 public void setPicture(final Rect r,final float aspect){
   if(pass(new Runnable(){public void run(){setPicture(r,aspect);}}))return;
   boolean known=r!=null&&r.width()>0&&r.height()>0;
   if(known==fixed&&aspect==screenAspect&&(!known||picture.left==r.left&&picture.top==r.top&&picture.right==r.right&&picture.bottom==r.bottom))return;
   fixed=known;screenAspect=aspect;
   if(known)picture.set(r);
   arrange();redraw();
 }
 /** Grey while the app still starts: the values are those of last time, and a press is not taken yet. */
 public void setReady(final boolean v){
   if(pass(new Runnable(){public void run(){setReady(v);}}))return;
   if(v==dim){dim=!v;redraw();}}
 private boolean dim;
 /** The values as they stand, for the next start. */
 public String state(){return shutter+"\n"+aperture+"\n"+iso+"\n"+isoAuto+"\n"+(fixed?(int)picture.left+" "+(int)picture.top+" "+(int)picture.right+" "+(int)picture.bottom+" "+screenAspect:"");}
 public void restore(String[] s){shutter=s[0];aperture=s[1];iso=s[2];isoAuto="true".equals(s[3]);
   // Where the picture stood, so nothing jumps when Sony reports it.
   String[] r=s[4].split(" ");
   if(r.length==5)try{setPicture(new Rect(Integer.parseInt(r[0]),Integer.parseInt(r[1]),Integer.parseInt(r[2]),Integer.parseInt(r[3])),Float.parseFloat(r[4]));}catch(NumberFormatException e){}
   redraw();
 }
 public void setLook(final String title){
   if(pass(new Runnable(){public void run(){setLook(title);}}))return;
   String name=title==null?"":title;if(!name.equals(look)){look=name;touch(HudItems.LOOK);touch(HudItems.WAIT);}}
 /** Percent, or -1 when the camera has not said. */
 public void setBattery(final int percent){
   if(pass(new Runnable(){public void run(){setBattery(percent);}}))return;
   if(percent!=battery){battery=percent;touch(HudItems.BATTERY);}}
 public void setShutter(final int n,final int d){
   if(pass(new Runnable(){public void run(){setShutter(n,d);}}))return;
   String s=HudFormat.shutter(n,d);if(!s.equals(shutter)){shutter=s;touch(HudItems.SHUTTER);}}
 public void setAperture(final int hundredths){
   if(pass(new Runnable(){public void run(){setAperture(hundredths);}}))return;
   String s=HudFormat.aperture(hundredths);if(!s.equals(aperture)){aperture=s;touch(HudItems.APERTURE);}}
 public void setIso(final int value,final boolean auto){
   if(pass(new Runnable(){public void run(){setIso(value,auto);}}))return;
   String s=HudFormat.iso(value);
   if(!s.equals(iso)||auto!=isoAuto){iso=s;isoAuto=auto;touch(HudItems.ISO);}
 }
 /** Where the bar stands, in thirds of a stop. 0 is the exposure the compensation dial asks for. */
 public void setMeter(final int value){
   if(pass(new Runnable(){public void run(){setMeter(value);}}))return;
   if(!metered||value!=thirds){metered=true;thirds=value;touch(HudItems.METER);}}
 public void setHistogram(final short[] y){
   if(pass(new Runnable(){public void run(){setHistogram(y);}}))return;
   if(HudFormat.bars(y,bars,GRAPH))touch(HudItems.HISTOGRAM);
 }
 private volatile boolean graph;
 private void wants(){graph=items.on(HudItems.HISTOGRAM)&&hidden==0;}
 /** Somebody can see the histogram. Any thread. */
 boolean wantsHistogram(){return graph;}
 /** True while a press would be ignored because the photo memory is full. Nothing shows otherwise. */
 public void setFull(boolean v){setNotice(v?WAITING:0);}
 private static final int WAITING=1,SAVED=2;private int full;
 private void setNotice(final int v){
   if(pass(new Runnable(){public void run(){setNotice(v);}}))return;
   // Also while everything else holds still for a photo: this has to be true at all times.
   if(v!=full){full=v;boolean still=held;held=false;touch(HudItems.WAIT);held=still;}}
 /** The frame of the flexible focus spot, in thousandths from the middle, as Sony counts. */
 public void setSpot(final boolean on,final int x,final int y,final int wide,final int tall){
   if(pass(new Runnable(){public void run(){setSpot(on,x,y,wide,tall);}}))return;
   if(on==spotOn&&x==spotX&&y==spotY&&wide==spotW&&tall==spotH)return;
   spotOn=on;spotX=x;spotY=y;spotW=wide;spotH=tall;redraw();
 }
 /** Amber with arrows while the arrow keys move it, green once the camera says it is in focus. */
 public void setSpotState(final boolean moving,final boolean sharp){
   if(pass(new Runnable(){public void run(){setSpotState(moving,sharp);}}))return;
   if(moving!=spotMoving||sharp!=spotSharp){spotMoving=moving;spotSharp=sharp;if(spotOn)redraw();}}
 private boolean spotOn,spotMoving,spotSharp;private int spotX,spotY,spotW=130,spotH=190;
 private void spot(Canvas c){
   float x=320+spotX*.32f,y=H/2+spotY*H/2000,w=spotW*.16f,h=spotH*H/4000;
   for(int i=0;i<2;i++){
     p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(i==0?4.5f:2);p.setColor(i==0?EDGE:spotMoving?WHITE:spotSharp?SHARP:WHITE);
     c.drawRect(x-w,y-h,x+w,y+h,p);
     if(spotMoving)for(int k=0;k<4;k++){
       float dx=k==0?-1:k==1?1:0,dy=k==2?-1:k==3?1:0,ax=x+dx*(w+13),ay=y+dy*(h+13);
       path.reset();path.moveTo(ax-dx*6+dy*6,ay-dy*6+dx*6);path.lineTo(ax,ay);path.lineTo(ax-dx*6-dy*6,ay-dy*6-dx*6);c.drawPath(path,p);
     }
   }
 }
 /** While the side bar is open it shows the look itself, and WAIT stands next to it. */
 void setBar(final boolean v){
   if(pass(new Runnable(){public void run(){setBar(v);}}))return;
   if(v!=bar){bar=v;redraw();}}
 private boolean bar,panel;
 /** A text of the side bar covers the picture. Nothing is drawn on it. */
 void setPanel(final boolean v){
   if(pass(new Runnable(){public void run(){setPanel(v);}}))return;
   if(panel!=v){panel=v;invalidate();}
 }
 /** Draws in the coordinates of the picture: 640 across. Returns its height in the same units. */
 public float enter(Canvas c){c.translate(picture.left,picture.top);c.scale(sx,sy);return H;}
 /** Where the live picture is on the screen, so a photo can take exactly its place. */
 public RectF picture(){return new RectF(picture);}
 /** How far the picture is free of readings, from its top. All of it when they stand below. */
 float clear(){return foot<H?H-42:H;}
 /** The line the readings at the bottom stand on. */
 public float foot(){return foot;}
 public void itemsChanged(){
   if(pass(new Runnable(){public void run(){itemsChanged();}}))return;
   wants();arrange();redraw();}
 public void hold(final boolean v){
   if(pass(new Runnable(){public void run(){hold(v);}}))return;
   if(v==held)return;
   held=v;
   if(v)return;
   if(stale)invalidate();else if(!late.isEmpty())invalidate(late);
   stale=false;late.setEmpty();
 }
 private void redraw(){if(held)stale=true;else invalidate();}
 private void touch(int item){
   if(!items.on(item))return;
   RectF r=place[item];
   int left=(int)Math.floor(picture.left+r.left*sx)-1,top=(int)Math.floor(picture.top+r.top*sy)-1,
     right=(int)Math.ceil(picture.left+r.right*sx)+1,bottom=(int)Math.ceil(picture.top+r.bottom*sy)+1;
   if(held)late.union(left,top,right,bottom);else invalidate(left,top,right,bottom);
 }
 protected void onSizeChanged(int w,int h,int ow,int oh){arrange();}
 private void arrange(){
   int w=getWidth(),h=getHeight();
   if(w==0||h==0)return;
   float glass=screenAspect>0?screenAspect:w/(float)h;
   if(!fixed){int[] r=HudFormat.fit(w,h,glass,1.5f);picture.set(r[0],r[1],r[2],r[3]);}
   // One unit has the same length across and down on the glass, also when the pixels are not square.
   float pixel=glass*h/w;
   sx=picture.width()/640;sy=sx*pixel;H=picture.height()/sy;
   float strip=Math.min((h-picture.bottom)/sy,60);
   boolean below=items.on(HudItems.BELOW)&&strip>=SLIM;
   slim=below&&strip<STRIP;
   foot=below?H+strip/2+6:H-FOOT;base=below&&!slim?H+strip-6:H-FOOT;
   place[HudItems.LOOK].set(4,4,330,34);
   place[HudItems.WAIT].set(4,4,580,34);
   place[HudItems.BATTERY].set(588,4,636,34);
   place[HudItems.GRID].set(0,0,640,H);
   place[HudItems.SHUTTER].set(78,foot-22,146,foot+9);
   place[HudItems.APERTURE].set(5,foot-22,62,foot+9);
   place[HudItems.ISO].set(168,foot-22,274,foot+9);
   place[HudItems.METER].set(268,foot-24,474,foot+11);
   place[HudItems.HISTOGRAM].set(494,base-GRAPH-8,637,base+7);
 }
 private boolean shows(Canvas c,int item){
   RectF r=place[item];
   return items.on(item)&&!c.quickReject(r,Canvas.EdgeType.AA);
 }
 /** White letters with a dark edge read on snow as well as at night, without a box behind them. */
 private void text(Canvas c,String s,float x,float y,int colour){
   p.setTextSize(TEXT);
   p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(4.5f);p.setColor(EDGE);c.drawText(s,x,y,p);
   p.setStyle(Paint.Style.FILL);p.setColor(colour);c.drawText(s,x,y,p);
 }
 private float wide(String s){p.setTextSize(TEXT);return p.measureText(s);}
 private void rect(Canvas c,float l,float t,float r,float b,int colour){p.setStyle(Paint.Style.FILL);p.setColor(colour);c.drawRect(l,t,r,b,p);}
 private void shape(Canvas c,int colour,float edge){
   p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(edge);p.setColor(EDGE);c.drawPath(path,p);
   p.setStyle(Paint.Style.FILL);p.setColor(colour);c.drawPath(path,p);
 }
 protected void onDraw(Canvas c){
   frames++;
   if(drawn!=null){Runnable r=drawn;drawn=null;post(r);}
   if(hidden!=0)return;
   if(dim)c.saveLayerAlpha(0,0,getWidth(),getHeight(),110,Canvas.HAS_ALPHA_LAYER_SAVE_FLAG);
   c.save();c.translate(picture.left,picture.top);c.scale(sx,sy);
   if(!panel&&shows(c,HudItems.GRID)){c.save();if(bar)c.clipRect(HudMenu.WIDE,0,640,H);grid(c);c.restore();}
   if(spotOn&&!panel)spot(c);
   float end=bar?HudMenu.WIDE+10:10;
   if(!bar&&items.on(HudItems.LOOK)&&look.length()>0){
     String s=look;
     if(wide(s)>300)s=s.substring(0,p.breakText(s,true,285,null))+"...";
     if(shows(c,HudItems.LOOK))text(c,s,10,26,WHITE);
     end+=wide(s)+14;
   }
   if(full!=0&&!panel&&shows(c,HudItems.WAIT))text(c,full==SAVED?"ALL SAVED":"WAIT",end,26,WHITE);
   if(battery>=0&&shows(c,HudItems.BATTERY))battery(c);
   if(shows(c,HudItems.SHUTTER))text(c,shutter,SHUTTER_X,foot,WHITE);
   if(shows(c,HudItems.APERTURE))text(c,aperture,APERTURE_X,foot,WHITE);
   // A trailing A marks a value the camera chose itself.
   if(shows(c,HudItems.ISO))text(c,"ISO "+iso+(isoAuto&&!"AUTO".equals(iso)?"A":""),ISO_X,foot,WHITE);
   if(shows(c,HudItems.METER))meter(c);
   if(shows(c,HudItems.HISTOGRAM))histogram(c);
   c.restore();
   if(dim)c.restore();
 }
 private void grid(Canvas c){
   for(int i=1;i<3;i++){
     float x=640*i/3f,y=H*i/3;
     rect(c,x-1.5f,0,x+1.5f,H,0x66000000);
     rect(c,0,y-1.5f,640,y+1.5f,0x66000000);
   }
   for(int i=1;i<3;i++){
     float x=640*i/3f,y=H*i/3;
     rect(c,x-.6f,0,x+.6f,H,0xccffffff);
     rect(c,0,y-.6f,640,y+.6f,0xccffffff);
   }
 }
 private void battery(Canvas c){
   boolean low=battery>=0&&battery<=15;
   int colour=low?LOW:WHITE;
   float l=594,t=10,r=626,b=26;
   // Dark, light, dark: an outline that stays open in the middle.
   p.setStyle(Paint.Style.STROKE);
   p.setColor(EDGE);p.setStrokeWidth(5);c.drawRect(l,t,r,b,p);
   rect(c,r,t+3,r+6,b-3,EDGE);
   rect(c,l,t,r,b,0xb0000000);
   p.setStyle(Paint.Style.STROKE);p.setColor(colour);p.setStrokeWidth(2);c.drawRect(l,t,r,b,p);
   rect(c,r+1,t+5,r+4,b-5,colour);
   if(battery>=0){
     float full=r-l-6,part=Math.max(2,full*Math.min(100,battery)/100);
     rect(c,l+3,t+3,l+3+part,b-3,colour);
   }
 }
 private void meter(Canvas c){
   float mid=ZERO_X,y=foot;
   for(int i=-9;i<=9;i++){
     float x=mid+i*STOP/3;
     if(i%3!=0){rect(c,x-2,y-7,x+2,y-3,EDGE);rect(c,x-1,y-6,x+1,y-4,WHITE);}
   }
   for(int i=-3;i<=3;i++){
     String s=Integer.toString(Math.abs(i));
     float x=mid+i*STOP,half=wide(s)/2;
     text(c,s,x-half,y,WHITE);
     if(i==-3)text(c,"-",x-half-wide("-")-1,y,WHITE);
     if(i==3)text(c,"+",x+half+1,y,WHITE);
   }
   if(!metered)return;
   // A bar through the scale, taller than the numbers so it also stands out on the 0. Past 3 stops it stands outside the sign.
   float x=thirds>9?mid+3*STOP+22:thirds<-9?mid-3*STOP-20:mid+thirds*STOP/3;
   float up=slim?17:19.5f,down=slim?5:7.5f;
   rect(c,x-2.5f,y-up-1.5f,x+2.5f,y+down+1.5f,EDGE);rect(c,x-1,y-up,x+1,y+down,WHITE);
 }
 private void histogram(Canvas c){
   float l=501,w=128;
   path.reset();path.moveTo(l,base);
   for(int i=0;i<HudFormat.BARS;i++)path.lineTo(l+(i+.5f)*w/HudFormat.BARS,base-bars[i]);
   path.lineTo(l+w,base);path.close();
   shape(c,0xe0ffffff,3);
   rect(c,l-2.5f,base-GRAPH-3,l+1.5f,base+2,EDGE);rect(c,l+w-1.5f,base-GRAPH-3,l+w+2.5f,base+2,EDGE);
   rect(c,l-2.5f,base-1.5f,l+w+2.5f,base+2.5f,EDGE);
   rect(c,l-1.2f,base-GRAPH-2,l,base+1,WHITE);rect(c,l+w,base-GRAPH-2,l+w+1.2f,base+1,WHITE);
   rect(c,l-1.2f,base-.5f,l+w+1.2f,base+1,WHITE);
 }
}
