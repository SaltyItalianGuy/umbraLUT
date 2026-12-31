// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.io.*;
import java.util.*;

/** Tests of the journal, the plan and the lists on the PC. The argument is an empty folder. */
public final class ProbeTest {
 private static File base;private static int folders;
 private static long time=1000;
 private static final Journal.Clock CLOCK=new Journal.Clock(){public long now(){return time+=10;}};
 private static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);}
 private static File folder(){File f=new File(base,"T"+folders++);check(f.mkdirs(),"folder "+f);return f;}
 private static Journal journal(File f,String boot)throws IOException{return new Journal(f,boot,CLOCK);}
 private static final class Fake extends Test {
    private final boolean any;
    Fake(String id,char risk,String stage,int photos,boolean any,String... needs){super(id,id,risk,stage,photos,1,needs);this.any=any;}
    String decides(){return "";}
    boolean any(){return any;}
    void run(Kit k){}
 }
 public static void main(String[] a)throws Exception{
    base=new File(a[0]);
    records();torn();full();shared();verdicts();plan();lists();
    System.out.println("Umbra Probe: journal, plan and lists are right");
 }
 private static void records()throws Exception{
    File f=folder();Journal j=journal(f,"3f9c21aa-1234");
    check(j.read().isEmpty()&&Journal.after(j.read())==0,"new journal");
    StringBuilder s=new StringBuilder("map;of\n");for(int i=0;i<200;i++)s.append('x');
    j.put("BEGIN","P3","photo=3 of 11");j.put("STEP","P3",s.toString());
    List<Journal.Rec> l=journal(f,"3f9c21aa-1234").read();
    check(l.size()==2&&l.get(0).tag.equals("BEGIN")&&l.get(0).boot.equals("3f9c21aa")&&l.get(0).test.equals("P3")&&l.get(0).text.equals("photo=3 of 11"),"record");
    check(l.get(1).seq==1&&l.get(1).text.startsWith("map,of xxx")&&l.get(1).text.length()<Journal.SIZE,"text is cleaned and cut");
    File file=new File(f,"JOUR0001.TXT");
    check(file.length()==131072&&f.list().length==1,"one file of full size");
    RandomAccessFile r=new RandomAccessFile(file,"r");byte[] b=new byte[128];r.seek(128);r.readFully(b);r.close();
    check(b[126]=='\r'&&b[127]=='\n',"line end");
    boolean no=false;try{j.put("MAYBE","P3","");}catch(IllegalArgumentException e){no=true;}check(no,"unknown tag");
 }
 private static void torn()throws Exception{
    File f=folder();Journal j=journal(f,"aaaaaaaa");j.put("BEGIN","F1","");j.put("STEP","F1","one");j.put("STEP","F1","two");
    RandomAccessFile r=new RandomAccessFile(new File(f,"JOUR0001.TXT"),"rw");r.seek(2*128+20);r.write(new byte[20]);r.close();
    j=journal(f,"aaaaaaaa");check(j.read().size()==2,"torn record is left out");
    j.put("END","F1","");List<Journal.Rec> l=j.read();
    check(l.size()==3&&l.get(2).tag.equals("END")&&Journal.open(l)==null,"goes on behind a torn record");
 }
 private static void full()throws Exception{
    File f=folder();Journal j=journal(f,"aaaaaaaa");
    for(int i=0;i<1030;i++)j.put("STEP","F13","n="+i);
    List<Journal.Rec> l=j.read();
    check(l.size()==1030&&l.get(1029).seq==1029&&l.get(1029).text.equals("n=1029")&&new File(f,"JOUR0002.TXT").exists(),"goes on in a second file");
    f=folder();j=journal(f,"aaaaaaaa");for(int i=0;i<930;i++)j.put("STEP","F13","");
    j=journal(f,"aaaaaaaa");j.put("END","F13","");
    check(new File(f,"JOUR0002.TXT").exists()&&j.read().size()==931,"an almost full file is not begun again");
 }
 /** The menu and a stage are two processes. */
 private static void shared()throws Exception{
    File f=folder();Journal menu=journal(f,"aaaaaaaa"),stage=journal(f,"aaaaaaaa");
    stage.put("BEGIN","F1","");stage.put("END","F1","");menu.put("SKIP","F2","lifted");stage.put("BEGIN","F3","");
    List<Journal.Rec> l=menu.read();check(l.size()==4,"nothing overwritten");
    for(int i=0;i<4;i++)check(l.get(i).seq==i,"numbers go up");
 }
 private static String verdict(String boot,String after,String... records)throws Exception{
    File f=folder();Journal j=journal(f,boot);j.put("BEGIN","P3","");j.put("STEP","P3","map");
    for(String r:records){String[] x=r.split(" ",2);j.put(x[0],"P3",x[1]);}
    j=journal(f,after);List<Journal.Rec> l=j.read();Journal.Rec o=Journal.open(l);
    if(o==null)return null;
    String v=j.verdict(l,o);j.put("SKIP",o.test,v);check(Journal.open(j.read())==null,"settled");return v;
 }
 private static void verdicts()throws Exception{
    String a="aaaaaaaa",b="bbbbbbbb";
    check(verdict(a,b,"END ok")==null&&verdict(a,b,"FAIL no")==null&&verdict(a,b,"SKIP x")==null,"ended tests are not open");
    check(verdict(a,b,"PAUSE quiet=9000","WATCH ms=20000").equals("HUNG at map, the app closed itself"),"watch");
    check(verdict(a,a,"CRASH NullPointerException").equals("APP ERROR at map: NullPointerException"),"crash");
    check(verdict(a,b,"PAUSE quiet=300").equals("INTERRUPTED at map")&&verdict(a,a,"PAUSE quiet=5999").startsWith("INTERRUPTED"),"pause");
    check(verdict(a,a,"PAUSE quiet=6000").equals("PROBABLY HUNG at map")&&verdict(a,b,"PAUSE broken").startsWith("PROBABLY"),"pause of a hang");
    check(verdict(a,b,"PAUSE quiet=300","STEP store").startsWith("FROZE at store"),"a hang after the pause");
    check(verdict(a,b,"STEP store").equals("FROZE at store, or the battery went out"),"freeze");
    check(verdict(a,a).equals("APP DIED at map"),"died");
    // Without an id of the start, only the clock tells: it begins again at zero.
    check(verdict(null,null).startsWith("APP DIED"),"died, no id");
    File f=folder();journal(f,null).put("BEGIN","P3","");time=0;Journal j=journal(f,null);
    check(j.verdict(j.read(),Journal.open(j.read())).startsWith("FROZE at the start"),"freeze, no id");
 }
 private static String next(Plan p){Test t=p.next();return t==null?"-":t.id;}
 private static void plan()throws Exception{
    List<Test> all=Arrays.<Test>asList(new Fake("F1",'R',Test.FACTS,0,true),new Fake("F2",'W',Test.FACTS,0,true),new Fake("L1",'C',Test.LIVE,0,false),
      new Fake("D1",'C',Test.SIX,0,false,"P1"),new Fake("P1",'S',Test.ONE,1,false),new Fake("P2",'N',Test.ONE,1,false,"P1"),new Fake("X1",'X',Test.FACTS,0,false));
    File f=folder();Journal j=journal(f,"aaaaaaaa");
    Plan p=new Plan(all,j.read());
    check(next(p).equals("F1")&&p.batch().size()==2&&p.open()==3,"start");
    j.put("END","F1","");j.put("FAIL","F2","");p=new Plan(all,j.read());
    check(next(p).equals("L1")&&p.batch().size()==1&&p.locked(all.get(1))==null&&p.locked(all.get(3)).equals("Needs P1 first"),"needs");
    j.put("END","L1","");p=new Plan(all,j.read());check(next(p).equals("P1")&&p.batch().isEmpty(),"the photo comes before D");
    j.put("END","P1","");check(next(new Plan(all,j.read())).equals("D1"),"D after its photo");
    j.put("SKIP","D1","FROZE at map, or the battery went out");p=new Plan(all,j.read());
    check(p.freezes==1&&next(p).equals("P2")&&p.locked(all.get(3)).startsWith("Left out"),"a frozen test is left out");
    j.put("SKIP","D1","lifted by the owner");p=new Plan(all,j.read());check(p.freezes==0&&next(p).equals("D1"),"unlocked");
    j.put("SKIP","D1","INTERRUPTED at map");check(next(new Plan(all,j.read())).equals("D1"),"interrupted may run again");
    j.put("END","D1","");j.put("SKIP","six","PROBABLY HUNG at release");p=new Plan(all,j.read());
    check(p.locked(all.get(3)).startsWith("Closing part six")&&p.skips(all.get(3)).equals(Collections.singletonList("six")),"a hang while closing locks the part");
    j.put("SKIP","P2","HUNG at look, the app closed itself");p=new Plan(all,j.read());
    check(p.freezes==2&&p.locked(all.get(4)).startsWith("Locked after 2")&&p.locked(all.get(0))==null&&p.locked(all.get(6)).startsWith("Locked")&&next(p).equals("-"),"two freezes leave the facts");
    j.put("SKIP","F2","APP ERROR: NullPointerException");p=new Plan(all,j.read());check(p.freezes==2&&p.locked(all.get(1)).startsWith("Left out"),"an error of the app is no freeze");
 }
 /** The real lists. On another camera only facts that read or write in the own folder, and the other lists are not even loaded. */
 private static void lists()throws Exception{
    java.lang.reflect.Method loaded=ClassLoader.class.getDeclaredMethod("findLoadedClass",String.class);loaded.setAccessible(true);
    for(Test t:Plan.tests(false))check(t.any()&&(t.risk=='R'||t.risk=='W')&&t.stage.equals(Test.FACTS),t.id+" on another camera");
    for(String s:new String[]{"TestsBench","TestsLive","TestsPhoto"})check(loaded.invoke(ProbeTest.class.getClassLoader(),"cam.umbra.intercept."+s)==null,s+" loaded on another camera");
    HashSet<String> ids=new HashSet<String>();List<Test> all=Plan.tests(true);
    for(Test t:all){
       check(t.id.matches("[A-Z][0-9]{1,2}")&&ids.add(t.id),"name "+t.id);
       check(Plan.RISKS.indexOf(t.risk)>=0&&(t.photos>0)==(t.risk=='S'||t.risk=='N'||t.risk=='X'&&t.photos>0),"class of "+t.id);
       check(t.photos==0||t.stage.equals(Test.ONE)||t.risk=='S'&&t.stage.equals(Test.FACTS),"photos of "+t.id);
       check(Arrays.asList(Test.FACTS,Test.BENCH,Test.LIVE,Test.ONE,Test.SIX).contains(t.stage),"part of "+t.id);
       for(String s:new String[]{t.title,t.decides(),t.freeze()})check(s.length()>0&&s.matches("[ -~]+"),"text of "+t.id);
    }
    for(Test t:all)for(String n:t.needs)check(ids.contains(n)&&!n.equals(t.id),t.id+" needs "+n);
 }
}
