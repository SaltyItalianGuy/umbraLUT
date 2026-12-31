// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.FrameLayout;
import cam.umbra.view.Wheels;
import java.io.*;
import java.util.*;

/** What the menu and the stages share: one page of text, the camera's buttons, and the messages to Sony's software. */
abstract class ProbeScreen extends Activity {
 static final String NAME="Umbra Probe",VERSION="1.0",FOLDER="UPROBE";
 static final int UP=1,DOWN=2,CENTRE=3,MENU=4,BIN=5,OTHER=6;
 /** The one that is in front in this process, or null. */
 static volatile ProbeScreen front;
 final Handler ui=new Handler();
 private Page page;private boolean registered;
 private final BroadcastReceiver removal=new BroadcastReceiver(){public void onReceive(Context c,Intent i){removed();}};
 /** The card was taken out. */
 abstract void removed();
 /** One press or one step of a wheel. On the screen's thread. */
 abstract void key(int key);
 /** MENU was held for 3 seconds. */
 void held(){}
 protected void onCreate(Bundle b){
    super.onCreate(b);
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    FrameLayout root=new FrameLayout(this);under(root);
    page=new Page(this);root.addView(page,new FrameLayout.LayoutParams(-1,-1));setContentView(root);
    IntentFilter f=new IntentFilter();f.addDataScheme("file");
    for(String a:new String[]{Intent.ACTION_MEDIA_EJECT,Intent.ACTION_MEDIA_UNMOUNTED,Intent.ACTION_MEDIA_REMOVED,Intent.ACTION_MEDIA_BAD_REMOVAL})f.addAction(a);
    try{registerReceiver(removal,f);registered=true;}catch(RuntimeException ignored){}
 }
 /** What lies under the text, and the colour between the two. */
 void under(FrameLayout root){}
 int background(){return 0xff101010;}
 protected void onResume(){
    super.onResume();front=this;
    try{sendBroadcast(new Intent("com.android.server.DAConnectionManagerService.AppInfoReceive").putExtra("package_name",getPackageName()).putExtra("class_name",getComponentName().getClassName()));}
    catch(SecurityException ignored){}
 }
 protected void onPause(){if(front==this)front=null;super.onPause();}
 protected void onDestroy(){if(registered)unregisterReceiver(removal);super.onDestroy();}
 /** Asks the camera not to fall asleep, or lets it again. */
 final void awake(boolean on){
    try{sendBroadcast(new Intent("com.android.server.DAConnectionManagerService.apo").putExtra("apo_info",on?"APO/NO":"APO/NORMAL"));}catch(RuntimeException ignored){}
 }
 static File folder(Sd.Session card)throws IOException{
    if(card.root==null)throw new IOException(card.error);
    return Sd.folder(card.root,card.volume,0,FOLDER);
 }
 static Journal journal(File folder)throws IOException{
    return new Journal(folder,Sd.read("/proc/sys/kernel/random/boot_id"),new Journal.Clock(){public long now(){return SystemClock.elapsedRealtime();}});
 }

 // Buttons.
 private static final int STALE=500;private static final long HOLD=3000;
 private boolean menuDown,wasHeld;
 private final Runnable hold=new Runnable(){public void run(){wasHeld=true;held();}};
 private static int which(KeyEvent e){
    int s=e.getScanCode(),k=e.getKeyCode();
    if(s==103||k==KeyEvent.KEYCODE_DPAD_UP)return UP;
    if(s==108||k==KeyEvent.KEYCODE_DPAD_DOWN)return DOWN;
    if(s==232||k==KeyEvent.KEYCODE_DPAD_CENTER||k==KeyEvent.KEYCODE_ENTER)return CENTRE;
    if(s==514||k==KeyEvent.KEYCODE_MENU)return MENU;
    if(s==595||k==KeyEvent.KEYCODE_BACK||k==KeyEvent.KEYCODE_DEL)return BIN;
    // Left alone, the mode dial and PLAY make the system close the app. The shutter does nothing here.
    if(Wheels.modeDial(s)||s==620||s==207||s==516||s==517||s==518||k==KeyEvent.KEYCODE_FOCUS||k==KeyEvent.KEYCODE_CAMERA)return OTHER;
    return 0;
 }
 public boolean dispatchKeyEvent(KeyEvent e){
    boolean down=e.getAction()==KeyEvent.ACTION_DOWN;int by=Wheels.turned(e.getScanCode()),k=by!=0?by>0?DOWN:UP:which(e);
    if(k==0)return super.dispatchKeyEvent(e);
    if(k==MENU){
       // Leaves when it is let go, because holding it means something else.
       if(down&&!menuDown){menuDown=true;wasHeld=false;ui.postDelayed(hold,HOLD);}
       else if(!down&&menuDown){menuDown=false;ui.removeCallbacks(hold);if(!wasHeld)key(MENU);}
       return true;
    }
    if(down&&k!=OTHER&&(e.getRepeatCount()==0||k==UP||k==DOWN)&&SystemClock.uptimeMillis()-e.getEventTime()<=STALE)key(k);
    return true;
 }

 // The page.
 static final int WHITE=0xffffffff,GREY=0xffb0b0b0,GREEN=0xff70d070,RED=0xffff7060,AMBER=0xffffc040;
 static final class Row{final String left,right;final int color;Row(String left,String right,int color){this.left=left;this.right=right;this.color=color;}}
 /** Any thread. rows is not changed afterwards. chosen: the row with the bar, or -1 for text that is wrapped. The list moves so that this row can be seen. */
 final void show(final String title,final List<Row> rows,final int chosen,final String foot){
    ui.post(new Runnable(){public void run(){page.title=title;page.rows=rows;page.chosen=chosen;page.foot=foot;page.invalidate();}});
 }
 /** The text on the screen, for the simulation's log. */
 final String text(){
    StringBuilder s=new StringBuilder(page.title);int i=0;
    for(Row r:page.rows)s.append(i++==page.chosen?"\n> ":"\n  ").append(r.left).append(r.right.length()>0?" | ":"").append(r.right);
    return s.append("\n").append(page.foot).toString();
 }
 static List<Row> plain(String... lines){ArrayList<Row> l=new ArrayList<Row>();for(String s:lines)l.add(new Row(s,"",WHITE));return l;}
 private final class Page extends View {
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    String title=NAME,foot="";List<Row> rows=new ArrayList<Row>();int chosen=-1;
    Page(Context c){super(c);}
    protected void onDraw(Canvas c){
       float k=getWidth()/640f,line=24*k,left=24*k,right=getWidth()-left,top=74*k,end=getHeight()-44*k;
       c.drawColor(background());
       p.setTextAlign(Paint.Align.LEFT);p.setTypeface(Typeface.DEFAULT_BOLD);p.setTextSize(22*k);p.setColor(WHITE);c.drawText(title,left,40*k,p);
       p.setTypeface(Typeface.DEFAULT);p.setTextSize(15*k);p.setColor(GREY);c.drawText(foot,left,getHeight()-16*k,p);
       p.setTextSize(17*k);float y=top;
       if(chosen<0){
          for(Row r:rows){p.setColor(r.color);for(String s:wrap(r.left,right-left)){if(y>end)return;c.drawText(s,left,y,p);y+=line;}}
          return;
       }
       int fit=Math.max(1,(int)((end-top)/line)),from=Math.max(0,Math.min(rows.size()-fit,chosen-fit/2));
       for(int i=from;i<rows.size()&&i<from+fit;i++,y+=line){
          Row r=rows.get(i);
          if(i==chosen){p.setColor(0xff304860);c.drawRect(left-8*k,y-18*k,right+8*k,y+6*k,p);}
          p.setTextAlign(Paint.Align.LEFT);p.setColor(WHITE);c.drawText(r.left,left,y,p);
          p.setTextAlign(Paint.Align.RIGHT);p.setColor(r.color);c.drawText(cut(r.right,right-left-p.measureText(r.left)-16*k),right,y,p);
       }
    }
    private String cut(String s,float wide){
       if(p.measureText(s)<=wide)return s;
       int n=s.length();while(n>0&&p.measureText(s.substring(0,n)+"..")>wide)n--;return s.substring(0,n)+"..";
    }
    private List<String> wrap(String s,float wide){
       ArrayList<String> l=new ArrayList<String>();String line="";
       for(String w:s.split(" ")){String t=line.length()==0?w:line+" "+w;if(p.measureText(t)>wide&&line.length()>0){l.add(line);line=w;}else line=t;}
       l.add(line);return l;
    }
 }
}