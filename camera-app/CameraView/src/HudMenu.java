// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.alder.view;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/**
 * The side bar: every list of the app in one place, over the running live view. The readings at the bottom of the
 * picture stay free. It opens on the names of the lists, on top, where left and right go from list to list. Down goes into
 * the list, up from its first row comes back out. White is where you are.
 */
public final class HudMenu extends View {
 public interface Rows {
   String title();int count();String name(int row);String value(int row);
   /** False shows the value dimmed. */
   boolean lit(int row);
   /** Whether there is another value to go to. The row then shows small arrows while the cursor is on it. */
   boolean changes(int row);
   void change(int row,int by);
   /** The row where going down from the names arrives. */
   int first();
   /** True when going to a row chooses it, so there is nothing to change on it. */
   boolean picks();
   /** The row was gone to. */
   void at(int row);
 }
 /** A list that shows the same picture twice: plain on top, and below it as the row it stands on. Going through the rows only looks at them, the centre button takes one
     and closes the bar. */
 public interface Pictures extends Rows {
   Bitmap before();
   /** Null while it is being made. */
   Bitmap picture(int row);
   void pick(int row);
   /** The row in use, marked at the edge, or -1. */
   int used();
   /** Why there is no picture and the row cannot be taken, or null. */
   String why(int row);
   /** A line below the picture, or null. */
   String credit(int row);
 }
 /** A list that explains some of its rows next to them. */
 public interface Told extends Rows {
   /** A title, then lines as in lines(). Null for a row that needs none. */
   String[] told(int row);
   /** The centre button on this row. True when it opened something else, false when it only means OK. */
   boolean act(int row);
 }
 private boolean pictures(){return rows instanceof Pictures;}
 /** The size of each picture: two of them fill what the bar leaves free, with a thin line between them. */
 public static final int PICTURE_W=428,PICTURE_H=239;
 static final int WIDE=212;
 private static final int HEAD=34,SHORT=28,TALL=40,LEFT=12;
 private static final int DIM=0xffd0d0d0,INK=0xff000000,WHITE=0xffffffff,NAMES=-1;
 private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
 private Rows[] pages={};
 private Rows rows;
 private int row,top;
 private HudView view;
 /** The bar lies on the picture, at the size of the rest of the view. */
 public void setPlace(HudView v){view=v;}
 private void show(boolean v){setVisibility(v?VISIBLE:GONE);view.setBar(v);if(!v)view.setPanel(false);covers();}
 /** The page with pictures covers everything. */
 private void covers(){view.hide(1,pictures());}
 private Runnable closed;
 public HudMenu(Context c){
   super(c);p.setTypeface(Typeface.DEFAULT_BOLD);
   setBackgroundColor(Color.TRANSPARENT);setWillNotDraw(false);setVisibility(GONE);
 }
 public void setPages(Rows... r){pages=r;}
 /** Runs when the bar closes, not when another list is shown. */
 public void onClose(Runnable r){closed=r;}
 public boolean open(){return rows!=null;}
 public boolean shows(Rows r){return rows==r;}
 public void toggle(Rows r){if(rows==r)close();else show(r);}
 public void show(Rows r){rows=r;row=NAMES;top=0;show(true);invalidate();}
 public void close(){if(rows==null)return;rows=null;show(false);if(closed!=null)closed.run();}
 /** Up and down, through the rows and the names on top. It stops at both ends. */
 public void move(int by){
   if(row==NAMES){if(by>0)enter();return;}
   row=Math.max(NAMES,Math.min(rows.count()-1,row+by));
   if(row!=NAMES)rows.at(row);
   invalidate();
 }
 private void enter(){if(rows.count()==0)return;row=Math.max(0,Math.min(rows.count()-1,rows.first()));rows.at(row);invalidate();}
 /** Left and right: another list on the names and where there is nothing to change on a row, else another value. */
 public void side(int by){if(row==NAMES||rows.picks())page(by);else{rows.change(row,by);invalidate();}}
 /** The next or previous list, always from its name. */
 public void page(int by){
   int i=0;while(i<pages.length-1&&pages[i]!=rows)i++;
   rows=pages[(i+by+pages.length)%pages.length];row=NAMES;top=0;covers();invalidate();
 }
 /** Goes into the list, and there means OK: it takes the look, or keeps the settings as they are, and closes the bar. */
 public void centre(){
   if(row==NAMES)enter();
   else{
     if(pictures())((Pictures)rows).pick(row);
     Rows r=rows;int at=row;close();
     if(r instanceof Told)((Told)r).act(at);
   }
 }
 protected void onDraw(Canvas c){
   if(rows==null)return;
   String[] s=row!=NAMES&&rows instanceof Told?((Told)rows).told(row):null;view.setPanel(s!=null);
   if(pictures()){beside(c,(Pictures)rows);return;}
   float LONG=view.clear();view.enter(c);
   box(c,0,0,WIDE,LONG,0xa8000000);
   names(c);
   rest(c,LONG);
   if(s!=null)told(c,s,LONG);
 }
 /** The names of the lists. */
 private void names(Canvas c){
   float x=LEFT;
   for(Rows r:pages){
     p.setTextSize(16);float w=p.measureText(r.title());boolean here=r==rows;
     if(here&&row==NAMES)box(c,x-8,0,x+w+8,HEAD-1,WHITE);
     else if(here)box(c,x,27,x+w,29,WHITE);
     label(c,r.title(),x,23,16,here?row==NAMES?INK:WHITE:DIM);
     x+=w+18;
   }
 }
 private final Rect from=new Rect();private final RectF to=new RectF();
 private final Paint copy=new Paint(),smooth=new Paint(Paint.FILTER_BITMAP_FLAG);
 /** The same bar with the pictures next to it. The live view is covered, so nothing else is next to the colours. At 640 across
     the picture is drawn dot for dot. */
 private void beside(Canvas c,Pictures r){
   float k=getWidth()/640f,high=getHeight()/k;
   c.drawColor(0xff000000);c.scale(k,k);
   names(c);rest(c,high);
   int at=row==NAMES?Math.max(0,r.used()):row;if(at>=r.count())return;
   put(c,r.before(),0,"Before");String no=r.why(at),by=r.credit(at);
   if(no==null){put(c,r.picture(at),high-PICTURE_H,"After");if(by!=null){p.setTextSize(12);edged(c,cut(by,PICTURE_W-80),WIDE+70,high-10,12);}}
   else{box(c,WIDE,high-PICTURE_H,640,high,0xff181818);text(c,p,"Cannot be used",WIDE+20,high-PICTURE_H+36,20,WHITE);lines(c,p,new String[]{no},0,WIDE+20,620,high-PICTURE_H+64);}
 }
 private void put(Canvas c,Bitmap b,float y,String name){
   if(b!=null){from.set(0,0,b.getWidth(),b.getHeight());to.set(WIDE,y,640,y+PICTURE_H);c.drawBitmap(b,from,to,getWidth()==640?copy:smooth);}
   else box(c,WIDE,y,640,y+PICTURE_H,0xff181818);
   // With the dark edge of the live view's text, so it reads on clouds and on land.
   float x=WIDE+10,foot=y+PICTURE_H-10;
   edged(c,name,x,foot,15);
 }
 private void edged(Canvas c,String s,float x,float y,float size){
   p.setTextSize(size);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(4);p.setColor(HudView.EDGE);c.drawText(s,x,y,p);
   p.setStyle(Paint.Style.FILL);label(c,s,x,y,size,WHITE);
 }
 private void rest(Canvas c,float LONG){
   boolean tall=!rows.picks()&&rows.count()<10;
   int high=tall?TALL:SHORT,all=rows.count(),n=Math.min((int)(LONG-HEAD)/high,all),in=Math.max(row,0);
   if(row>=all)row=in=all-1;
   top=Math.max(in-n+1,Math.min(in,top));
   for(int i=0;i<n;i++){
     int at=top+i;float y=HEAD+high*i;boolean here=at==row;
     if(here)box(c,0,y,WIDE,y+high-1,WHITE);
     // The one in use, also while another one is looked at.
     if(pictures()&&((Pictures)rows).used()==at)box(c,0,y,5,y+high-1,here?0xff808080:WHITE);
     String s=rows.value(at);int name=here?INK:tall||row==NAMES?DIM:WHITE,value=here?tall&&!rows.lit(at)?0xff808080:INK:!rows.lit(at)?0xffb0b0b0:row==NAMES?DIM:WHITE;
     if(tall){
       label(c,rows.name(at),LEFT,y+15,13,name);
       p.setTextSize(18);s=cut(s,WIDE-2*LEFT);label(c,s,LEFT,y+34,18,value);
       if(here&&rows.changes(at))arrows(c,LEFT,LEFT+p.measureText(s),y+27.5f);
     }else{
       int size=rows.picks()?12:17;p.setTextSize(size);float w=s.length()==0?0:p.measureText(s)+8;
       // A long name gets a little smaller before it is cut.
       int big=17;String own=rows.name(at);for(p.setTextSize(big);big>14&&p.measureText(own)>WIDE-2*LEFT-w;p.setTextSize(big))big--;
       label(c,cut(own,WIDE-2*LEFT-w),LEFT,y+20,big,name);
       if(w>0)label(c,s,WIDE-LEFT-w+8,y+20,size,value);
       if(here&&rows.changes(at))arrows(c,WIDE-LEFT-w+8,WIDE-LEFT,y+13.5f);
     }
   }
   // Where this part is in a long list.
   if(all>n){float h=LONG-HEAD;box(c,WIDE-3,HEAD+h*top/all,WIDE,HEAD+h*(top+n)/all,WHITE);}
 }
 /** The panel next to the bar. It covers the live view, because text on a picture is hard to read outdoors. */
 private void told(Canvas c,String[] s,float LONG){
   box(c,WIDE,0,640,LONG,INK);label(c,s[0],WIDE+20,26,20,WHITE);lines(c,p,s,1,WIDE+20,620,54);
 }
 /** Lines from number first on, broken to fit between l and r. One that starts with + or - gets that sign in front of it. */
 public static void lines(Canvas c,Paint p,String[] s,int first,float l,float r,float y){
   for(int i=first;i<s.length;i++){
     String t=s[i];char sign=t.length()==0?' ':t.charAt(0);boolean point=sign=='+'||sign=='-';float x=point?l+18:l;
     if(point){t=t.substring(1);text(c,p,sign=='+'?"+":"\u2013",l,y,16,WHITE);}
     p.setTextSize(15);
     while(t.length()>0){
       int n=p.breakText(t,true,r-x,null);if(n<t.length()){int k=t.lastIndexOf(' ',n);if(k>0)n=k;}
       text(c,p,t.substring(0,n),x,y,15,point?WHITE:DIM);t=t.substring(n).trim();y+=19;
     }
     y+=7;
   }
 }
 public static void text(Canvas c,Paint p,String s,float x,float y,float size,int colour){p.setTextSize(size);p.setColor(colour);c.drawText(s,x,y,p);}
 private final Path arrow=new Path();
 /** On both sides of a value from l to r, in the free margin, so the value itself does not move. */
 private void arrows(Canvas c,float l,float r,float y){
   p.setColor(INK);arrow.rewind();
   arrow.moveTo(l-4,y-5);arrow.lineTo(l-9,y);arrow.lineTo(l-4,y+5);arrow.close();
   arrow.moveTo(r+4,y-5);arrow.lineTo(r+9,y);arrow.lineTo(r+4,y+5);arrow.close();
   c.drawPath(arrow,p);
 }
 private String cut(String s,float wide){return p.measureText(s)<=wide?s:s.substring(0,p.breakText(s,true,wide-p.measureText("..."),null))+"...";}
 private void box(Canvas c,float l,float t,float r,float b,int colour){p.setColor(colour);c.drawRect(l,t,r,b,p);}
 private void label(Canvas c,String s,float x,float y,float size,int colour){p.setTextSize(size);p.setColor(colour);c.drawText(s,x,y,p);}
}
