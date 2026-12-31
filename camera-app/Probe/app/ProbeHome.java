// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import android.app.ActivityManager;
import android.content.*;
import android.os.*;
import java.io.*;
import java.util.*;

/** The menu: which tests there are, what became of them, and what happened when the camera froze. Never opens the camera. */
public final class ProbeHome extends ProbeScreen {
 private static final String FROZEN="If nothing changes for 40 seconds and the card light is off: switch off, take the battery out for 10 seconds, put it back, open Umbra Probe. It knows which test it was and leaves it out.";
 private Handler worker;
 private volatile boolean visible;private volatile long pressed;
 // Only on the worker.
 private Sd.Session card;private File folder;private Journal journal;private String model;private boolean a7;
 /** "Run all without photos" goes on after each part. */
 private boolean chain;private List<Test> asked;private int seq;
 /** Made anew by the worker, null while nothing can be chosen. */
 private volatile Plan plan;private volatile String name="Unknown camera",message,notice="";
 // Only on the screen's thread.
 private int chosen;private Test detail;

 protected void onCreate(Bundle b){
    super.onCreate(b);HandlerThread t=new HandlerThread("ProbeHome");t.start();worker=new Handler(t.getLooper());
 }
 protected void onResume(){super.onResume();visible=true;pressed=Shooter.now();worker.post(refresh);}
 protected void onPause(){visible=false;super.onPause();}
 /** The camera's memory is small, so nothing stays behind. */
 protected void onDestroy(){
    super.onDestroy();worker.post(new Runnable(){public void run(){android.os.Process.killProcess(android.os.Process.myPid());}});
 }
 void removed(){finish();}

 // On the worker.
 private final Runnable refresh=new Runnable(){public void run(){try{refresh();}catch(IOException e){trouble(e);}}};
 private void trouble(IOException e){plan=null;show(NAME,plain(Trace.why(e),"Put in a card that has been used in the camera, then open the app again."),-1,"MENU: close");}
 private void refresh()throws IOException{
    awake(false);plan=null;
    for(long t=Shooter.now();alive();Guard.nap(300)){
       if(!visible)return;
       show(NAME,plain(Shooter.now()-t<60000?"Waiting until the last part is closed.":"The last part does not close. Switch the camera off, take the battery out for 10 seconds, then open Umbra Probe again."),-1,"");
    }
    if(!visible)return;
    card=new Sd.Session();folder=folder(card);journal=journal(folder);
    if(model==null){model=Body.model();a7=Body.A7.equals(model);if(model!=null)name=model;}
    List<Journal.Rec> all=journal.read();int before=seq;
    Journal.Rec open=Journal.open(all);
    if(open!=null){
       chain=false;String v=journal.verdict(all,open);
       journal.put("SKIP",open.test,v);all=journal.read();
       message=open.test+": "+v+". "+(new Plan(Collections.<Test>emptyList(),all).of(open.test).state==Plan.State.AGAIN?"It may run again.":"It is left out from now on.");
    }
    Plan now=new Plan(Plan.tests(a7),all);seq=Journal.after(all);
    if(chain){
       // Not when nothing ran, or something was stopped or froze.
       boolean on=seq>before;for(Test x:asked){Plan.Result r=now.of(x.id);if(r.state==Plan.State.AGAIN||r.froze)on=false;}
       List<Test> more=now.batch();chain=on&&!more.isEmpty();
       if(chain){start(more);return;}
    }
    plan=now;ui.post(draw);
 }
 private boolean alive(){
    List<ActivityManager.RunningAppProcessInfo> l=((ActivityManager)getSystemService(ACTIVITY_SERVICE)).getRunningAppProcesses();
    if(l!=null)for(ActivityManager.RunningAppProcessInfo i:l)if(i.processName.startsWith(getPackageName()+":"))return true;
    return false;
 }
 private void start(List<Test> tests){
    asked=tests;String[] ids=new String[tests.size()];for(int i=0;i<ids.length;i++)ids[i]=tests.get(i).id;
    String s=tests.get(0).stage;
    Class<?> c=s.equals(Test.FACTS)?ProbeFacts.class:s.equals(Test.BENCH)?ProbeBench.class:s.equals(Test.LIVE)?ProbeLive.class:s.equals(Test.ONE)?ProbeOne.class:ProbeSix.class;
    startActivity(new Intent(this,c).putExtra(ProbeStage.IDS,ids).putExtra(ProbeStage.SEQ,seq).putExtra(ProbeStage.PRESSED,pressed));
 }
 private void report(Plan p)throws IOException{
    StringBuilder s=new StringBuilder(NAME+" "+VERSION+"\r\ntest;class;result;text\r\n");
    for(Test t:p.all){Plan.Result r=p.of(t.id);s.append(t.id).append(';').append(kind(t)).append(';').append(r.state).append(';').append(r.text).append("\r\n");}
    for(int n=1;n<100;n++){
       File f=new File(folder,String.format(Locale.US,"REPORT%02d.TXT",n));if(!f.createNewFile())continue;
       FileOutputStream o=new FileOutputStream(f);try{o.write(s.toString().getBytes("US-ASCII"));o.getFD().sync();}finally{o.close();}
       notice="Written: "+FOLDER+"/"+f.getName();return;
    }
    throw new IOException("No free report name");
 }

 // On the screen's thread.
 /** all: go on with the next part afterwards. */
 private void run(final List<Test> tests,final boolean all){
    plan=null;show(NAME,plain("Starting"),-1,"");
    worker.post(new Runnable(){public void run(){chain=all;start(tests);}});
 }
 private static String kind(Test t){return t.risk=='W'?"RW":String.valueOf(t.risk);}
 private static String means(char risk){
    switch(risk){
       case 'R':return "Only reads.";
       case 'W':return "Reads, and writes only in its own folder.";
       case 'M':return "Processor and normal memory.";
       case 'C':return "Opens the camera, takes no photo.";
       case 'S':return "Photo with steps that are known to work.";
       case 'N':return "Photo with one new step.";
       default:return "Could freeze the camera.";
    }
 }
 private static String result(Plan.Result r){
    switch(r.state){case PASS:return "passed";case FAIL:return "failed: "+r.text;case NEW:return "not run";default:return r.text;}
 }
 private static int color(Plan.State s){return s==Plan.State.PASS?GREEN:s==Plan.State.NEW?GREY:s==Plan.State.AGAIN?AMBER:RED;}
 private static String photos(Test t){return t.photos==0?"":t.photos==1?"  1 photo":"  "+t.photos+" photos";}
 private final Runnable draw=new Runnable(){public void run(){
    Plan p=plan;if(p==null)return;
    if(message!=null)show("What happened last time",plain(message),-1,"Centre: go on");
    else if(detail!=null)detail(p,detail);
    else list(p);
 }};
 private void detail(Plan p,Test t){
    ArrayList<Row> l=new ArrayList<Row>();String no=p.locked(t);Plan.Result r=p.of(t.id);
    l.add(new Row("Class "+kind(t)+". "+means(t.risk)+photos(t)+"  About "+t.seconds+" s.","",WHITE));
    l.add(new Row(t.decides(),"",WHITE));
    l.add(new Row("Could go wrong: "+t.freeze(),"",WHITE));
    l.add(new Row("Last result: "+result(r),"",color(r.state)));
    if(no!=null)l.add(new Row(no,"",AMBER));
    else if("RWM".indexOf(t.risk)<0)l.add(new Row(FROZEN,"",GREY));
    show(t.id+" "+t.title,l,-1,(no==null?"Centre: start     MENU: back":"MENU: back")+(p.skips(t).isEmpty()?"":"     Hold MENU for 3 s: unlock"));
 }
 private void list(Plan p){
    ArrayList<Row> l=new ArrayList<Row>();Test next=p.next();int n=p.open();
    l.add(new Row("Next test",next==null?"none left":next.id+" "+next.title+"  "+kind(next)+photos(next),WHITE));
    l.add(new Row("Run all without photos",n==0?"none left":n==1?"1 test":n+" tests",WHITE));
    for(Test t:p.all){Plan.Result r=p.of(t.id);l.add(new Row(t.id+" "+t.title,kind(t)+photos(t)+"  "+result(r),color(r.state)));}
    l.add(new Row("Write the report","",WHITE));l.add(new Row("Close","",WHITE));
    chosen=Math.max(0,Math.min(l.size()-1,chosen));
    show(NAME+" "+VERSION+"   "+name,l,chosen,notice.length()>0?notice:p.freezes>=Plan.ENOUGH?p.freezes+" freezes. Only the facts can still run.":
      !Body.A7.equals(name)?"This is not the a7, so only the facts can run.":"Centre: choose     MENU: close");
 }
 private Test at(Plan p){return detail!=null?detail:chosen==0?p.next():chosen>=2&&chosen<2+p.all.size()?p.all.get(chosen-2):null;}
 void key(int key){
    pressed=Shooter.now();final Plan p=plan;
    if(p==null){if(key==MENU||key==BIN)finish();return;}
    if(message!=null){if(key==CENTRE||key==MENU){message=null;draw.run();}return;}
    notice="";
    if(detail!=null){
       if(key==MENU||key==BIN)detail=null;
       else if(key==CENTRE&&p.locked(detail)==null){run(Collections.singletonList(detail),false);detail=null;return;}
    }else if(key==MENU||key==BIN){finish();return;}
    else if(key==UP)chosen--;else if(key==DOWN)chosen++;
    else if(key==CENTRE){
       if(chosen==1){List<Test> l=p.batch();if(!l.isEmpty()){run(l,true);return;}}
       else if(chosen==2+p.all.size()){worker.post(new Runnable(){public void run(){try{report(p);}catch(IOException e){notice=Trace.why(e);}ui.post(draw);}});return;}
       else if(chosen==3+p.all.size()){finish();return;}
       else detail=at(p);
    }
    draw.run();
 }
 /** Unlocks a test that was left out. */
 void held(){
    final Plan p=plan;Test t=p==null||message!=null?null:at(p);if(t==null)return;
    final List<String> names=p.skips(t);if(names.isEmpty())return;
    worker.post(new Runnable(){public void run(){
       try{for(String s:names)journal.put("SKIP",s,Plan.LIFTED+" by the owner");refresh();}catch(IOException e){trouble(e);}
    }});
 }
}
