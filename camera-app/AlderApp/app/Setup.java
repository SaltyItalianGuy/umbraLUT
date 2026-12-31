// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.alder.intercept;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import cam.alder.view.*;
import java.util.*;

/** The first-time setup, one question per screen, and the white balance question of RAW-LUT. The suggestion is already chosen, so the centre
    button goes straight through. Up, down and every wheel choose, the centre goes on, the bin goes back. */
final class Setup extends View {
 /** What the answers are written to. */
 interface App {
    int mode();boolean dng();boolean preview();
    /** RAW-LUT would have to ask for a white balance. */
    boolean asks();
    /** The white balances with a finished table, as key and label, and the one to suggest. */
    List<String[]> whites();
    boolean noLooks();
    /** Files that cannot be used: name and reason. */
    List<String[]> broken();
    /** white: "" when it was not asked. */
    void finished(int mode,boolean dng,boolean preview,String white);
    void white(String key);
    /** The bin on the first screen. */
    void out();
 }
 private static final int MODE=0,TYPE=1,LIVE=2,WHITE=3,NONE=4;
 private final App app;private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
 private boolean open,alone;private int step,at,mode;private boolean dng,preview;private String white="",from="";
 private List<String[]> whites=new ArrayList<String[]>();
 Setup(Context c,App a){super(c);app=a;p.setTypeface(Typeface.DEFAULT_BOLD);setVisibility(GONE);}
 boolean open(){return open;}
 /** The whole setup, with what is set now already chosen. */
 void start(){alone=false;mode=app.mode();dng=app.dng();preview=app.preview();white="";show(MODE);}
 /** Only the white balance. own: Sony's name of what the camera is set to. */
 void ask(String own){if(open)return;alone=true;from=own;show(WHITE);}
 private void show(int s){
    step=s;open=true;asks=null;if(s==WHITE)whites=app.whites();
    at=s==MODE?mode:s==TYPE?dng?1:0:s==LIVE?preview?0:1:0;if(s==WHITE)for(int i=0;i<whites.size();i++)if(whites.get(i)[0].equals(white))at=i;
    setVisibility(VISIBLE);invalidate();
 }
 void close(){open=false;setVisibility(GONE);}
 private int count(){return step==MODE?3:step==WHITE?whites.size():step==NONE?1:2;}
 private String option(int i){return step==MODE?About.MODES[i]:step==TYPE?About.TYPES[i]:step==LIVE?About.SEEN[i]:step==WHITE?whites.get(i)[1]:"Continue";}
 private String title(){return step==MODE?"Choose your shooting mode":step==TYPE?"Choose your RAW type":step==LIVE?"Live view mode":step==WHITE?"Choose a white balance":"No looks on the card";}
 private String[] about(){
    if(step==MODE)return About.mode(at);if(step==TYPE)return About.type(at==1);if(step==LIVE)return About.preview(at==0,mode);
    if(step==WHITE)return new String[]{at<whites.size()?whites.get(at)[1]:"",from.equals("auto")||!alone?"RAW-LUT cannot use auto white balance.":"There is no RAW table for the white balance your camera is set to.",
       "Choose the one that fits your light. You can change it at any time with Fn.","Your own setting comes back when you switch to another mode or leave umbraLUT."};
    ArrayList<String> l=new ArrayList<String>();l.add("Add looks with Umbra Studio");
    l.add("Put the camera's card in your computer, or connect the camera, and send it some looks from Umbra Studio.");
    l.add("Until then umbraLUT takes normal photos without a look.");
    for(String[] b:app.broken())if(l.size()<7)l.add("-"+b[0]+": "+b[1]);
    return l.toArray(new String[0]);
 }
 /** The camera takes about 35 ms for each of its answers, and next() runs several times per drawing. So a yes counts for the
    whole screen, and a no, which it also says while it starts, for one drawing. */
 private Boolean asks;
 private boolean asks(){if(asks==null)asks=app.asks();return asks;}
 /** Which screens there are, for the count on top. The last two depend on what is known at that point. */
 private int next(int s){
    if(s==MODE)return mode==About.LUT?TYPE:LIVE;
    if(s==TYPE)return LIVE;
    if(s==LIVE&&mode==About.LUT&&!app.whites().isEmpty()&&asks())return WHITE;
    if(s<=WHITE&&app.noLooks())return NONE;
    return -1;
 }
 private int before(int s){return s==MODE?-1:s==TYPE?MODE:s==LIVE?mode==About.LUT?TYPE:MODE:LIVE;}
 private void take(){
    if(step==MODE)mode=at;else if(step==TYPE)dng=at==1;else if(step==LIVE)preview=at==0;else if(step==WHITE&&at<whites.size())white=whites.get(at)[0];
    if(alone){close();app.white(white);return;}
    // Where to go is decided by what the camera says now.
    asks=null;int n=next(step);if(n>=0){show(n);return;}
    close();app.finished(mode,dng,preview,mode==About.LUT?white:"");
 }
 /** True when the button is used here. The mode dial and the shutter are not. */
 boolean key(KeyEvent e){
    int code=e.getScanCode(),k=e.getKeyCode();if(e.getAction()!=KeyEvent.ACTION_DOWN)return true;
    int by=Wheels.turned(code);if(by==0)by=code==103||k==KeyEvent.KEYCODE_DPAD_UP?-1:code==108||k==KeyEvent.KEYCODE_DPAD_DOWN?1:0;
    if(by!=0){int n=Math.max(0,Math.min(count()-1,at+by));if(n!=at){at=n;invalidate();}return true;}
    if(e.getRepeatCount()>0)return true;
    if(code==232||k==KeyEvent.KEYCODE_DPAD_CENTER||k==KeyEvent.KEYCODE_ENTER)take();
    else if(code==595||k==KeyEvent.KEYCODE_BACK||k==KeyEvent.KEYCODE_DEL){int b=alone?-1:before(step);if(b<0)app.out();else show(b);}
    return true;
 }
 private static final int INK=0xff000000,LIGHT=0xffffffff,DIM=0xffb8b8b8;
 protected void onDraw(Canvas c){
    if(asks!=null&&!asks)asks=null;
    c.drawColor(0xff101010);float k=getWidth()/640f,high=getHeight()/k;c.scale(k,k);
    int n=1,all=0,was=mode;if(step==MODE)mode=at;for(int s=MODE;s>=0;s=next(s)){all++;if(s==step)n=all;}
    mode=was;
    HudMenu.text(c,p,alone?"RAW-LUT":"First-time setup",24,34,15,DIM);
    if(!alone){String s=n+" of "+all;p.setTextSize(15);HudMenu.text(c,p,s,616-p.measureText(s),34,15,DIM);}
    HudMenu.text(c,p,title(),24,68,26,LIGHT);
    int row=36,rows=(int)((high-92-44)/row),top=Math.max(0,Math.min(at-rows/2,count()-rows));
    for(int i=top;i<count()&&i<top+rows;i++){
       float y=92+(i-top)*row;boolean here=i==at;
       if(here){p.setColor(LIGHT);c.drawRect(12,y,236,y+row-2,p);}
       HudMenu.text(c,p,option(i),24,y+24,18,here?INK:LIGHT);
    }
    String[] a=about();HudMenu.text(c,p,a[0],260,115,20,LIGHT);HudMenu.lines(c,p,a,1,260,616,142);
    HudMenu.text(c,p,(count()>1?"Wheel: choose     ":"")+"Centre: "+(next(step)>=0&&!alone?"next":"done")+(alone||step==MODE?"     Bin: close the app":"     Bin: back"),24,high-16,14,DIM);
 }
}
