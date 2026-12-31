// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.util.*;

/** Which tests there are, what became of them, and which may run now. No Android classes, tested on the PC. */
final class Plan {
 static final String RISKS="RWMCSNX";
 /** How the text of a SKIP begins. Journal.verdict() and the stage write them. */
 static final String FROZE="FROZE",PROBABLY="PROBABLY HUNG",HUNG="HUNG",ERROR="APP ERROR",DIED="APP DIED",
   INTERRUPTED="INTERRUPTED",STOPPED="STOPPED",LIFTED="lifted";
 /** After this many freezes only tests that read, or write in their own folder, remain. */
 static final int ENOUGH=2;
 /** NEW never ran, AGAIN was interrupted or unlocked, SKIPPED is left out until the owner unlocks it. */
 enum State{NEW,PASS,FAIL,AGAIN,SKIPPED}
 static final class Result{State state=State.NEW;String text="";boolean froze;}
 final List<Test> all;
 private final HashMap<String,Result> results=new HashMap<String,Result>();
 final int freezes;
 /** The tests for this body. The other classes are not even loaded on a camera that is not the a7. */
 static List<Test> tests(boolean a7){
    ArrayList<Test> l=new ArrayList<Test>();
    for(Test t:TestsFacts.ALL)if(a7||t.any()&&(t.risk=='R'||t.risk=='W')&&t.stage.equals(Test.FACTS))l.add(t);
    if(a7){l.addAll(Arrays.asList(TestsBench.ALL));l.addAll(Arrays.asList(TestsLive.ALL));l.addAll(Arrays.asList(TestsPhoto.ALL));}
    return l;
 }
 Plan(List<Test> all,List<Journal.Rec> recs){
    this.all=all;
    for(Journal.Rec r:recs){
       State s=r.tag.equals("END")?State.PASS:r.tag.equals("FAIL")?State.FAIL:!r.tag.equals("SKIP")?null:
         r.text.startsWith(INTERRUPTED)||r.text.startsWith(STOPPED)||r.text.startsWith(LIFTED)?State.AGAIN:State.SKIPPED;
       if(s==null)continue;
       Result x=new Result();x.state=s;x.text=r.text;x.froze=s==State.SKIPPED&&(r.text.startsWith(FROZE)||r.text.startsWith(PROBABLY)||r.text.startsWith(HUNG));
       results.put(r.test,x);
    }
    int n=0;for(Result x:results.values())if(x.froze)n++;freezes=n;
 }
 /** By a test's id, or by a stage's name for its closing. */
 Result of(String id){Result r=results.get(id);return r==null?new Result():r;}
 private Test find(String id){for(Test t:all)if(t.id.equals(id))return t;return null;}
 /** Why it cannot run now, or null. */
 String locked(Test t){
    if(freezes>=ENOUGH&&!(t.stage.equals(Test.FACTS)&&(t.risk=='R'||t.risk=='W')))return "Locked after "+freezes+" freezes";
    if(of(t.id).state==State.SKIPPED)return "Left out: "+of(t.id).text;
    if(of(t.stage).state==State.SKIPPED)return "Closing part "+t.stage+": "+of(t.stage).text;
    for(String n:t.needs)if(of(n).state!=State.PASS)return "Needs "+n+(find(n)==null?", which is not in this version":" first");
    return null;
 }
 /** The names whose skip the owner has to lift for this test, its own and that of its part. */
 List<String> skips(Test t){
    ArrayList<String> l=new ArrayList<String>();
    for(String s:new String[]{t.id,t.stage})if(of(s).state==State.SKIPPED)l.add(s);
    return l;
 }
 private boolean open(Test t){State s=of(t.id).state;return (s==State.NEW||s==State.AGAIN)&&locked(t)==null;}
 /** The first one in the list's order that has no result yet and may run, or null. */
 Test next(){for(Test t:all)if(open(t))return t;return null;}
 /** How many are left of "Run all without photos", as far as they may run now. */
 int open(){int n=0;for(Test t:all)if(t.batch()&&open(t))n++;return n;}
 /** The next tests without photos that share a process, or none. */
 List<Test> batch(){
    ArrayList<Test> l=new ArrayList<Test>();
    for(Test t:all)if(t.batch()&&open(t)&&(l.isEmpty()||l.get(0).stage.equals(t.stage)))l.add(t);
    return l;
 }
}