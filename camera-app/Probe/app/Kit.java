// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import android.view.*;
import java.io.*;
import java.util.*;

/** What a test gets. One for each stage, made anew for each opening of its process. */
final class Kit {
 final ProbeStage screen;final Journal journal;final Trace log;final Guard guard;final Sd.Session card;
 /** UPROBE on the card. */
 final File folder;
 private final ArrayDeque<Object[]> ends=new ArrayDeque<Object[]>();
 volatile Test test;
 /** Gets every button before the stage does. True when it was used. On the screen's thread. */
 interface Keys{boolean key(KeyEvent e);}
 interface End{void close()throws Throwable;}
 Kit(ProbeStage screen,Journal journal,Trace log,Guard guard,Sd.Session card,File folder){
    this.screen=screen;this.journal=journal;this.log=log;this.guard=guard;this.card=card;this.folder=folder;
 }
 /** The name under which records are written now: the test, or the stage while it closes. */
 String name(){Test t=test;return t==null?screen.stage():t.id;}
 /** Before every step that could hang: open, register, startPreview, request, map, look, chip, store, release. On the card before it
     comes back. Never while storeImage runs. */
 void step(String s)throws IOException{log.mark("STEP "+name()+" "+s);journal.put("STEP",name(),s);log.beat();}
 private int queued;
 /** One result, in the RUN file. Trace drops lines when more than 62000 characters wait for the card, so long lists get a pause. */
 void put(String key,Object value){
    String s=name()+" "+key+"="+value;log.beat();log.line(s);queued+=s.length()+20;
    if(queued>30000){queued=0;log.flush();Guard.nap(500);}
 }
 /** One line on the screen, and in the RUN file. The last 12 stay. */
 void note(String s){log.beat();log.line(name()+" NOTE "+s);screen.note(s);}
 void need(boolean ok,String why)throws Fail{if(!ok)throw new Fail(why);}
 void beat(){log.beat();}
 boolean stopped(){return screen.stopped;}
 /** Call it often in long loops. Not between the shot and its save. */
 void check()throws Stopped{log.beat();if(screen.stopped)throw new Stopped();}
 void sleep(long ms)throws Stopped{
    for(long end=Shooter.now()+ms,left;(left=end-Shooter.now())>0;){check();Guard.nap(Math.min(200,left));}
    check();
 }
 /** Shows a text and waits for the centre button. */
 void ask(String text)throws Stopped{answer(text,"Centre: go on     MENU: stop",false);}
 /** Centre is yes, the bin is no. */
 boolean yes(String question)throws Stopped{return answer(question,"Centre: yes     Bin: no     MENU: stop",true)!=ProbeScreen.BIN;}
 private int answer(String text,String foot,boolean bin)throws Stopped{
    log.mark(name()+" ASK "+text);screen.ask(text,foot);
    try{for(;;){check();int k=screen.answer();if(k==ProbeScreen.CENTRE||bin&&k==ProbeScreen.BIN){log.mark(name()+" ANSWER "+(k==ProbeScreen.BIN?"no":"yes"));return k;}Guard.nap(50);}}finally{screen.ask(null,null);}
 }
 void keys(Keys k){screen.listener=k;}
 /** The place for the live view, in the stages live, one and six. */
 SurfaceHolder surface()throws Exception{
    for(long end=Shooter.now()+10000;screen.surface==null;Guard.nap(20)){check();need(Shooter.now()<end,"No place for the live view");}
    return screen.surface;
 }
 /** The folder of the .so files, and the app's private folder. */
 String libs(){return screen.getApplicationInfo().nativeLibraryDir;}
 File own(){return screen.getFilesDir();}
 /** Something that stays open for the next tests of this stage. Closed when the stage ends, the last one first, also after an error. */
 void atEnd(String step,End e){synchronized(ends){ends.addFirst(new Object[]{step,e});}}
 boolean keeps(){synchronized(ends){return !ends.isEmpty();}}
 void close()throws Throwable{
    Throwable first=null;
    for(;;){
       Object[] e;synchronized(ends){e=ends.poll();}
       if(e==null)break;
       try{step((String)e[0]);}catch(IOException x){log.mark("JOURNAL "+Trace.why(x));}
       try{((End)e[1]).close();}catch(Throwable t){log.mark("CLOSE "+e[0]+" "+Trace.why(t));if(first==null)first=t;}
    }
    if(first!=null)throw first;
 }
}