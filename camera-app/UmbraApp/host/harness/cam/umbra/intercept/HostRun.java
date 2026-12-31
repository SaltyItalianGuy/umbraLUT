// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import android.content.SharedPreferences;
import android.os.*;
import com.sony.scalar.graphics.OptimizedImage;
import com.sony.scalar.hardware.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;

/** One run of the real camera code against the simulated camera, in a process of its own. The seed decides everything that is not given:
    how many photos and how fast, what goes wrong, how it ends, and how long each step of the camera takes. Afterwards the rules are checked.
    Call: HostRun folder key=value ... Threads still race, so a seed repeats the scenario but not always the result. */
final class HostRun {
 // The scenario.
 private static long seed=1;private static String mode="JPEG",end="leave",fault="none",gap="quick",look="same";private static int at=1,photos=1,exposure,hook;private static boolean dng,direct=true,drive,blind,empty,little;/** Sony's software does not open the chip's memory. */static boolean closed;
 /** What the app has asked for: the camera must not go to sleep. */static volatile boolean awake;
 private static void draw(){
    Random r=new Random(seed*7919);mode=new String[]{"JPEG","RAWJPEG","RAWLUT"}[(int)(seed%3)];dng=r.nextBoolean();direct=r.nextInt(8)>0;drive=r.nextInt(8)==0;blind=r.nextInt(5)==0;
    photos=r.nextInt(3)==0?1+r.nextInt(3):4+r.nextInt(7);gap=r.nextInt(3)>0?"quick":"slow";look=r.nextInt(3)==0?"change":"same";
    if(r.nextInt(2)==0){
       String[][] can={{"save fails","develop fails","shrink fails","enlarge fails","chip error","buffer refused","shot refused","photo missing","JPEG cut off","bad look","slow open","late open","look fails","long exposure"},{"RAW not opened","card error","card full","RAW not closed","RAW thread dies","ARW missing"}};
       int n=r.nextInt(mode.equals("JPEG")?can[0].length:can[0].length+can[1].length);fault=n<can[0].length?can[0][n]:can[1][n-can[0].length];
       at=1+r.nextInt(fault.equals("look fails")?300:fault.equals("chip error")||fault.equals("buffer refused")?60:fault.startsWith("card")||fault.equals("RAW thread dies")?9*photos:photos);
       if(fault.equals("long exposure")){exposure=2000+r.nextInt(6000);photos=1+r.nextInt(3);}
    }
    int e=r.nextInt(12);end=e<4?"leave":e<6?"wait":e<11?"power":"card out";if(e>=6)hook=1+r.nextInt(12*photos);empty=r.nextInt(6)==0;closed=r.nextInt(6)==0;little=!mode.equals("JPEG")&&(r.nextInt(8)==0||fault.equals("ARW missing"));
 }
 private static void set(String k,String v){
    if(k.equals("mode"))mode=v;else if(k.equals("end"))end=v;else if(k.equals("gap"))gap=v;else if(k.equals("look"))look=v;else if(k.equals("photos"))photos=Integer.parseInt(v);else if(k.equals("exposure"))exposure=Integer.parseInt(v);
    else if(k.equals("hook"))hook=Integer.parseInt(v);else if(k.equals("dng"))dng=v.equals("1");else if(k.equals("direct"))direct=v.equals("1");else if(k.equals("drive"))drive=v.equals("1");else if(k.equals("blind"))blind=v.equals("1");else if(k.equals("empty"))empty=v.equals("1");else if(k.equals("closed"))closed=v.equals("1");else if(k.equals("little"))little=v.equals("1");
    else if(k.equals("fault")){String[] a=v.split(":");fault=a[0];at=a.length>1?Integer.parseInt(a[1]):1;}else throw new IllegalArgumentException(k);
 }

 // What is heard, and what is wrong.
 private static PrintStream out;private static PrintWriter log;private static final long start=System.nanoTime();
 private static final LinkedHashSet<String> wrong=new LinkedHashSet<String>();
 private static synchronized void write(String s){log.println((System.nanoTime()-start)/1000000+" ["+Thread.currentThread().getName()+"] "+s);}
 static void broken(String rule,String s){synchronized(wrong){wrong.add(rule+" "+s);}write("BROKEN "+rule+" "+s);}
 private static final class Shot{int n,id;String look;int adds,raw=-1;}
 private static final TreeMap<Integer,Shot> shots=new TreeMap<Integer,Shot>();private static final List<Integer> came=new ArrayList<Integer>();
 private static final StringBuilder text=new StringBuilder();
 private static final Pattern FREE=Pattern.compile("FREE photo (\\d+) press.*"),RAW=Pattern.compile("RAW photo (\\d+) ms.*");
 /** Every line of the app's log. */
 static void heard(String s){
    write(s);
    synchronized(shots){
       text.append(s).append("\n");Matcher m=FREE.matcher(s);
       if(m.matches()){
          Shooter x=main.shooter;Shot p=new Shot();p.n=Integer.parseInt(m.group(1));p.look=x.shotLook==null?null:x.shotLook.name;p.adds=p.look==null?0:p.look.equals("LOOKB")?5:1;
          if(x.shotTable!=null)p.raw=p.adds==5?5:1+x.shotTable.index;shots.put(p.n+1000*opened,p);
       }
       m=RAW.matcher(s);if(m.matches()&&!came.isEmpty()){Shot p=shots.get(Integer.parseInt(m.group(1))+1000*opened);if(p!=null)p.id=came.get(came.size()-1);}
    }
 }
 /** The numbers of the photos start again each time the camera is opened. */
 private static volatile int opened;static void opened(){opened++;}
 private static void mock(String s){
    write("MOCK "+s);
    // The simulated card goes on when it was pulled. A real camera can keep no promise then.
    if(pulled&&s.startsWith("FATAL promised"))return;
    if(s.startsWith("FATAL")){broken("I1",s.substring(6));if(s.contains("for ever")||s.contains("still has one to come")){Thread t=new Thread("Freeze"){public void run(){finish("the camera would be frozen now");}};t.start();SystemClock.sleep(60000);}}
    else if(s.startsWith("buffer refused")&&!plan.did("buffer refused"))broken("I9",s);
    else if(s.startsWith("shutter WITH")&&!mode.equals("RAWLUT"))broken("I10","the live view had its look on when the shutter fired");
    else if(s.startsWith("own settings left")&&!s.equals("own settings left drive="+(drive?"burst":"single")+" timer=0 hdr=off nr=false wb=auto"))broken("I11",s);
 }

 // The pixels. Every photo has its own, so a wrong, mixed or damaged one is seen.
 private static final int LINE=12000,MB=1<<20;private static final HashMap<Integer,byte[]> rows=new HashMap<Integer,byte[]>(),data=new HashMap<Integer,byte[]>();
 private static synchronized byte[] made(HashMap<Integer,byte[]> in,int id,int n){byte[] b=in.get(id);if(b==null){b=new byte[n];new Random(id*31L+n).nextBytes(b);in.put(id,b);}return b;}
 private static byte[] rows(int id){return made(rows,id,LINE+1024);}
 private static int shift(int y){return y*7&1023;}
 private static byte[] data(int id){return made(data,id,MB);}
 /** What the picture shows. */
 private static String shows(OptimizedImage i,int id){
    for(int k=0;k<=came.size();k++){
       int n=k==0?id:k;byte[] t=rows(n);
       if(i.px!=null){int a=i.px[5]-t[5]&255;boolean same=true;for(int x=0;x<i.px.length&&same;x++)same=(byte)(t[x%LINE]+a)==i.px[x];if(same)return n+" small adds="+a;continue;}
       int first=-1,bad=0,wide=2*(i.odd?6016:6064);byte[] r=new byte[LINE];
       for(int y=0;y<4000;y++){
          ByteBuffer b=i.real.duplicate();b.clear();b.position(y*wide);b.get(r);int o=shift(y),a=r[5]-t[o+5]&255;boolean same=true;for(int x=0;x<LINE&&same;x++)same=(byte)(t[o+x]+a)==r[x];
          if(!same||first>=0&&a!=first)bad++;if(first<0){if(!same)break;first=a;}
       }
       if(first>=0)return n+" full adds="+first+(bad>0?" and "+bad+" other rows":"");
    }
    return "nothing known";
 }
 private static final class Save{int id;String shows;}
 private static final List<Save> saves=Collections.synchronizedList(new ArrayList<Save>());

 /** How long the camera's steps take: close to those of the a7 in docs/CAMERA-NOTES.md, the rest is estimated. */
 static final class Plan extends Hooks {
    private final HashMap<String,Integer> calls=new HashMap<String,Integer>();private final HashSet<String> done=new HashSet<String>();private int hooks,times;
    private synchronized int call(String s){Integer n=calls.get(s);n=n==null?1:n+1;calls.put(s,n);return n;}
    synchronized boolean did(String s){return done.contains(s);}
    synchronized int times(){return times;}
    public int ms(String s){
       int n=call("ms "+s);synchronized(this){if(!s.equals("card")&&!s.equals("copy")&&++hooks==hook)act();}
       int a,b;if(s.equals("open")){a=fault.equals("slow open")?3000:fault.equals("late open")?16000:200;b=a+300;}else if(s.equals("shutter")){a=25;b=100;}else if(s.equals("arrive")){a=200+exposure;b=a+100;}
       else if(s.equals("develop")){a=330;b=370;}else if(s.equals("shrink")){a=30;b=60;}else if(s.equals("enlarge")){a=80;b=200;}else if(s.equals("save")){a=550;b=1100;}
       else if(s.equals("JPEG")){a=300;b=1500;}else if(s.equals("copy")){a=60;b=90;}else if(s.equals("read")){a=600;b=1000;}else if(s.equals("card")){a=60;b=90;}else throw new IllegalArgumentException(s);
       return a+new Random(seed*31+s.hashCode()*7L+n).nextInt(b-a);
    }
    public boolean fails(String s){int n=call(s);if(!s.equals(fault)||(s.equals("card full")?n<at:n!=at))return false;synchronized(this){done.add(s);times++;}write("FAULT "+s+" at call "+n);return true;}
    /** The time for the look on this many bytes of a photo, on two to three cores. */
    void look(int bytes){SystemClock.sleep(Math.max(1,2500L*bytes/48000000));}
    public void fill(ByteBuffer p,int id){
       synchronized(shots){came.add(id);}p.clear();byte[] b=data(id).clone();for(int k=0;k<24;k++){b[0]=(byte)k;b[1]=(byte)id;p.put(b);}
    }
    public boolean whole(ByteBuffer p,int id){p.clear();byte[] b=data(id).clone(),r=new byte[MB];for(int k=0;k<24;k++){b[0]=(byte)k;b[1]=(byte)id;int n=Math.min(MB,RawLook.A7-k*MB);p.get(r,0,n);if(Arrays.mismatch(r,0,n,b,0,n)>=0)return false;}return true;}
    private void real(OptimizedImage i){i.realAt=HostNative.PackedLut_reserve(BufferTest.IMAGE);i.real=HostNative.PackedLut_wrap(i.realAt,BufferTest.IMAGE);}
    public void paint(OptimizedImage i,int id){real(i);ByteBuffer b=i.real.duplicate();byte[] t=rows(id);for(int y=0;y<4000;y++){b.position(y*12128);b.put(t,shift(y),LINE);}}
    public void scaled(OptimizedImage from,OptimizedImage i){
       if(i.px==null){real(i);return;}if(from.real==null)return;
       byte[] r=new byte[LINE];ByteBuffer b=from.real.duplicate();b.clear();b.get(r);for(int k=0;k<i.px.length;k++)i.px[k]=r[k%LINE];
    }
    public String saved(OptimizedImage i,int id){Save s=new Save();s.id=id;s.shows=shows(i,id);saves.add(s);if(!awake)broken("I16","a photo is saved while the camera may go to sleep");write("SAVED raw="+id+" shows "+s.shows);return "";}
    public byte[] notes(int n){return HostJpeg.notes(front,n);}
 }
 static Plan plan;static final HashMap<Long,Integer> tables=new HashMap<Long,Integer>();
 private static byte[] front;static Main main;private static File card;private static volatile boolean pulled;private static volatile long closing;private static volatile int allowed;

 /** The end, at any moment: the camera is switched off, or the card is pulled. */
 private static void act(){
    main.ui.post(new Runnable(){public void run(){
       if(main.exiting)return;write("ACT "+end);Shooter k=main.shooter;if(end.equals("card out")){pulled=true;if(k!=null)k.removed=true;}
       // As long as Main.onPause() waits.
       RawOut r=k==null?null:k.raw;allowed=4000+(k==null?0:k.flight()+Math.min(4,k.waiting)*3000)+(r==null?0:(r.look!=null?Math.min(4,r.left())*4000:Math.min(2,r.left())*3000));
       closing=System.nanoTime();main.close();
    }});
 }
 private static void pause(long ms){try{Thread.sleep(ms);}catch(InterruptedException e){}}
 /** The photographer. */
 private static void shoot(){
    Random r=new Random(seed*104729);
    for(int i=0,tries=0;i<photos&&tries<3*photos+3;tries++){
       long t=System.nanoTime();
       for(;;){Shooter s=main.shooter;if(main.exiting||s!=null&&s.failed||System.nanoTime()-t>60000000000L)return;if(s!=null&&s.open()||blind&&s!=null&&s.armed&&i>0&&System.nanoTime()-t>300000000L)break;pause(3);}
       pause(gap.equals("quick")?r.nextInt(150):1200+r.nextInt(3000));
       if(look.equals("change")&&r.nextBoolean())main.ui.post(new Runnable(){public void run(){Looks l=main.looks;if(l.all.size()>1&&l.now!=null){l.choose(l.now==l.all.get(0)?l.all.get(1):l.all.get(0));main.shooter.nudge();}}});
       final Shooter s=main.shooter;int before=taken();press(true);pause(30+r.nextInt(120));
       final long[] took=new long[1];Runnable p=new Runnable(){public void run(){long a=System.nanoTime();main.full();synchronized(took){took[0]=(System.nanoTime()-a)/1000000;took.notify();}}};
       synchronized(took){main.ui.post(p);try{took.wait(8000);}catch(InterruptedException e){}}
       if(took[0]>300)broken("I14","the button's thread was held up for "+took[0]/1000+" s");
       pause(40+r.nextInt(200));press(false);
       for(int k=0;k<200&&taken()==before&&s.pressed!=0;k++)pause(5);if(taken()>before)i++;
    }
 }
 private static int taken(){synchronized(shots){return shots.size();}}
 private static void press(final boolean down){main.ui.post(new Runnable(){public void run(){main.half(down);}});}

 public static void main(String[] a)throws Exception{
    File dir=new File(a[0]);for(String x:a)if(x.startsWith("seed="))seed=Long.parseLong(x.substring(5));draw();
    for(int i=1;i<a.length;i++){int k=a[i].indexOf('=');if(!a[i].startsWith("seed="))set(a[i].substring(0,k),a[i].substring(k+1));}
    out=System.out;dir.mkdirs();log=new PrintWriter(new FileWriter(new File(dir,"log.txt")),true);
    System.setOut(new PrintStream(new OutputStream(){private final StringBuilder b=new StringBuilder();public synchronized void write(int c){if(c=='\n'){HostRun.write(b.toString().trim());b.setLength(0);}else b.append((char)c);}}));
    String line="mode="+mode+" photos="+photos+" gap="+gap+" look="+look+" fault="+fault+":"+at+" exposure="+exposure+" end="+end+" hook="+hook+" dng="+(dng?1:0)+" direct="+(direct?1:0)+" drive="+(drive?1:0)+" blind="+(blind?1:0)+" empty="+(empty?1:0)+" closed="+(closed?1:0)+" little="+(little?1:0);
    write("SEED "+seed+" "+line);out.println("RUN seed="+seed+" "+line);
    plan=new Plan();card=new File(dir,"card").getCanonicalFile();File own=new File(dir,"own"),proc=new File(dir,"proc");for(File f:new File[]{new File(card,empty?"DCIM":"DCIM/999TESTS"),new File(card,"A7PROBE"),new File(card,"UMBRA"),own,proc})f.mkdirs();
    HostNative.PROC=proc.getPath();int kb=little?25000:60000;
    Files.write(new File(proc,"meminfo").toPath(),("MemFree: "+kb+" kB\nCached: "+kb+" kB\n").getBytes());Files.write(new File(proc,"cpuinfo").toPath(),("CPU architecture: "+(direct?7:5)+"\n").getBytes());
    for(File f:new File("looks").listFiles()){
       byte[] b=Files.readAllBytes(f.toPath());
       if(f.getName().endsWith(".ALT")){
          java.util.zip.CRC32 c=new java.util.zip.CRC32();c.update(b,LookFile.HEAD,LookFile.TABLE);tables.put(c.getValue(),f.getName().equals("LOOKB.ALT")?5:1);
          if(fault.equals("bad look")&&f.getName().equals("LOOKB.ALT")){look="change";b[100000]++;}
       }
       Files.write(new File(new File(card,"UMBRA"),f.getName()).toPath(),b);
    }
    if(tables.size()!=2)throw new IllegalStateException("The two looks are the same");
    if(drive)new File(card,"A7PROBE/DRIVE").createNewFile();front=Files.readAllBytes(Paths.get("FRONT.BIN"));
    Environment.card=card;CardCheck.FULL=1;Hooks.now=plan;
    android.util.Log.tap=new android.util.Log.Tap(){public void line(String t,String s){if(t.equals("MOCK"))mock(s);else write(t+" "+s);}};
    Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler(){public void uncaughtException(Thread t,Throwable e){trace(e);broken("CRASH",t.getName().replaceAll("[0-9]","")+" "+Trace.why(e));finish("the app crashed");}});
    android.os.Process.onKill=new Runnable(){public void run(){if(!fault.equals("save hangs"))broken("I13","Watch closed the app at "+main.shooter.stage.replaceAll("[0-9]+","N"));finish("closed by Watch");}};
    Looper.prepareMainLooper();
    Sd.Session sd=new Sd.Session();sd.root=card;sd.volume="harness";sd.mediaId="external";sd.error=null;Shooter.Plan p=new Shooter.Plan();p.raw=!mode.equals("JPEG");p.lut=mode.equals("RAWLUT");
    main=new Main(sd,own,new File("FRONT.BIN"),new Store(),p,dng);main.exposure=exposure;main.begin();
    Thread d=new Thread("Photographer"){public void run(){
       shoot();
       if(!end.equals("leave"))for(int i=0;i<1200&&!main.exiting;i++){Shooter s=main.shooter;if(s==null||s.failed||s.quiet())break;pause(50);}
       // Not every run reaches the moment that was drawn for its end.
       if(end.equals("power")||end.equals("card out"))act();else main.ui.post(new Runnable(){public void run(){write("ACT leave");main.leave();}});
       long t=System.nanoTime();
       while(!main.over){
          Shooter s=main.shooter;if(s!=null&&s.failed&&s.cleaned&&!main.exiting)main.ui.post(new Runnable(){public void run(){main.leave();}});
          if(System.nanoTime()-t>150000000000L){stacks();broken("I13","the app does not end");finish("stopped after 150 s");}
          pause(20);
       }
       long ms=closing==0?0:(System.nanoTime()-closing)/1000000;pause(1300);after(ms);finish("ended");
    }};
    d.setDaemon(true);d.start();Looper.loop();
 }
 private static void trace(Throwable e){StringWriter w=new StringWriter();e.printStackTrace(new PrintWriter(w));write(w.toString());}
 private static void stacks(){for(Map.Entry<Thread,StackTraceElement[]> e:Thread.getAllStackTraces().entrySet())if(e.getKey().getName().startsWith("Umbra"))write(e.getKey().getName()+" "+Arrays.toString(e.getValue()));}
 private static final class Store implements SharedPreferences,SharedPreferences.Editor{
    private final Map<String,Object> m=new java.util.concurrent.ConcurrentHashMap<String,Object>();
    public String getString(String k,String n){Object v=m.get(k);return v==null?n:(String)v;}
    public boolean getBoolean(String k,boolean n){Object v=m.get(k);return v==null?n:(Boolean)v;}
    public Editor edit(){return this;}
    public Editor putString(String k,String v){m.put(k,v);return this;}
    public Editor putBoolean(String k,boolean v){m.put(k,v);return this;}
    public Editor remove(String k){m.remove(k);return this;}
    public boolean commit(){return true;}
    public void apply(){}
 }

 // The rules.
 /** Only after a normal end: what the app still holds. */
 private static void after(long ms){
    if(Peek.free()!=3)broken("I12","only "+Peek.free()+" of 3 areas are free after closing");else if(!Peek.empty())broken("I12","a small picture or a piece was not given back");if(Peek.buffers()>0)broken("I12","buffers of the image chip were not given back: "+Peek.buffers());
    if(Peek.pictures()!=0)broken("I12","pictures were not given back: "+Peek.pictures());if(Peek.open())broken("I12","an undeveloped photo is still open");if(CameraEx.live!=null)broken("I12","the camera is still open");
    String l=HostNative.left();if(l.length()>0)broken("I12","normal memory was not given back:"+l);
    if(MemoryMapConfig.policy!=0)broken("I11","the sharing mode was not set back");
    TreeSet<String> t=new TreeSet<String>();for(Thread x:Thread.getAllStackTraces().keySet())if(x.isAlive()&&x.getName().startsWith("Umbra"))t.add(x.getName());if(!t.isEmpty()){stacks();broken("I15","threads go on after closing: "+t);}
    if(end.equals("power")&&ms>allowed)broken("PAUSE","closing took longer than Main.onPause waits");
 }
 private static boolean said(String s){return main.notices.contains(s);}
 private static boolean noted(String s){synchronized(shots){return text.indexOf(s)>=0;}}
 private static byte[] raw(int id,int at,int n){byte[] d=data(id),r=new byte[n];for(int i=0;i<n;i++){int x=at+i,k=x&MB-1;r[i]=k==0?(byte)(x>>20):k==1?(byte)id:d[k];}return r;}
 /** What was added everywhere to the sensor's data of photo id in this file, or -1 when it is not that photo. */
 private static int holds(File f,int id)throws IOException{
    int n=holds(f,id,front.length,6048);return n>=0?n:holds(f,id,8192,Dng.ROW);
 }
 private static int holds(File f,int id,int from,int row)throws IOException{
    if(f.length()<from+(long)row*4024)return -1;int adds=-1;RandomAccessFile in=new RandomAccessFile(f,"r");
    try{
       in.seek(from);byte[] b=new byte[row*8];
       for(int y=0;y<4024;y+=8){
          in.readFully(b);byte[] r=raw(id,y*6048,8*6048);
          for(int k=0;k<8;k++)for(int x=0;x<row;x++){int a=b[k*row+x]-r[k*6048+x%6048]&255;if(adds<0)adds=a;if(a!=adds)return -1;}
       }
       return adds;
    }finally{in.close();}
 }
 private static boolean whole(File f)throws IOException{RandomAccessFile in=new RandomAccessFile(f,"r");try{in.seek(f.length()-2);return in.readUnsignedShort()==0xffd9;}finally{in.close();}}
 private static void files()throws IOException{
    TreeMap<Integer,String> name=new TreeMap<Integer,String>();File dir=new File(card,"DCIM/999TESTS");File[] all=dir.listFiles();if(all==null)all=new File[0];Arrays.sort(all);
    for(File f:all){
       if(!f.getName().matches("[A-Z0-9_-]{1,8}\\.[A-Z0-9]{3}"))broken("I8","a name that the camera refuses: "+f.getName());
       if(!f.getName().endsWith(".JPG"))continue;
       byte[] b=new byte[80];FileInputStream in=new FileInputStream(f);try{in.read(b);}finally{in.close();}
       Matcher m=Pattern.compile("raw=(\\d+) ").matcher(new String(b,"ISO-8859-1"));if(m.find())name.put(Integer.parseInt(m.group(1)),f.getName().replace(".JPG",""));
    }
    List<File> first=new ArrayList<File>();for(File f:all)if(f.getName().endsWith(".TMP"))first.add(f);for(File f:new File(card,"A7PROBE").listFiles())if(f.getName().endsWith(".TMP"))first.add(f);
    for(File f:first)if(!noted("stays as "+f.getName()))broken("I8","a RAW stays under its first name on the card, and the log does not say so");
    boolean one=noted("one at a time from now")||noted("RAW one at a time")||noted("ORDER one at a time")||noted("SIMPLE mode")||noted("ONE at a time"),lut=mode.equals("RAWLUT");
    // What nobody can avoid: the photo whose own save failed, and RAWs on a full card.
    boolean once=(fault.equals("save fails")||fault.equals("save hangs"))&&plan.did(fault),filled=plan.did("card full");int plain=0,none=0;TreeSet<Integer> known=new TreeSet<Integer>();
    for(Shot s:shots.values()){
       if(s.id==0)continue;known.add(s.id);Save v=null;synchronized(saves){for(Save x:saves)if(x.id==s.id)v=x;}
       File raw=null;String n=name.get(s.id);int adds=-1;
       if(n!=null)for(String e:new String[]{".ARW",".DNG"}){File f=new File(dir,n+e);if(f.exists())raw=f;}
       // One at a time, Sony writes the RAW. The simulated one is only a stub.
       boolean sony=raw!=null&&raw.length()<1000000;if(raw!=null&&!sony){adds=holds(raw,s.id);if(adds<0)broken("I7","the RAW next to a photo does not hold its data");}
       // A RAW without its name still counts as the photo, and so does one that opens under a name of its own.
       int kept=adds;if(raw==null&&!mode.equals("JPEG")){for(File f:first)if(kept<0)kept=holds(f,s.id);for(File f:all)if(kept<0&&f.getName().endsWith("R.ARW"))kept=holds(f,s.id);}
       boolean full=v!=null&&v.shows.startsWith(s.id+" full"),small=v!=null&&v.shows.startsWith(s.id+" small");
       if(v!=null&&!full&&!small){broken("I6","a saved picture shows "+(v.shows.startsWith("nothing")?"nothing of the photo":"another photo"));continue;}
       if(!full&&!(lut&&kept>=0)){
          if(small&&lut&&filled&&said("NO RAW FILE FOR PHOTO "+s.n))continue;
          if(small)broken("I5",lut?"only the small picture of a photo is left, its RAW is lost":"a photo is only saved small"+(kept>=0?", its RAW is there":""));
          else if(once&&!lut)once=false;
          else broken("I5",kept<0?"a photo is lost completely":"no JPEG of a photo, only its RAW");
       }
       if(full&&n!=null&&whole(new File(dir,n+".JPG")))synchronized(main.notices){for(String x:main.notices)if(x.startsWith("NOT FOUND ON CARD: PHOTO "+s.n+" ")){broken("I5","a photo is complete on the card, and the app says that it is not there");break;}}
       if(full&&v.shows.contains("other rows"))broken("I6","a photo has rows with and without its look");
       else if(full){
          int got=Integer.parseInt(v.shows.substring(v.shows.indexOf('=')+1));boolean bad=fault.equals("bad look")&&s.adds==5&&got<=1;
          if(got==0&&s.adds!=0&&!lut&&!bad&&(noted("photo "+s.n+" without look, on closing")||end.equals("power")&&noted("Cancelled before save"))){
             // That is how it is meant when the camera is switched off. There is no time for looks.
             if(noted("RESULT Stopped"))broken("I6","after one failure the waiting photos are saved without their look");
          }else if(got==0&&s.adds!=0&&!lut&&!bad){
             if(++plain>plan.times())broken("I6",(plan.times()>0?"more than one photo lost its look after one failure":"a photo has no look")+", "+(said("PHOTO "+s.n+" SAVED WITHOUT LOOK")||said("NO LOOK: SET JPEG TO L AND 3:2")?"with":"without")+" a message");
          }else if(got!=0&&got!=s.adds&&!bad)broken("I6",got==2*s.adds?"a photo has its look twice":"a photo has the look of another one");
       }
       if(mode.equals("JPEG")||v==null||sony||one)continue;
       // It has a name of its own then, and the screen tells it.
       if(raw==null&&kept>=0){boolean named=false;synchronized(main.notices){for(String x:main.notices)named|=x.startsWith("PHOTO "+s.n+" IS ");}if(named)continue;}
       boolean told=said("NO RAW FILE FOR PHOTO "+s.n);if(raw==null&&told&&!filled&&++none==2&&plan.times()==1)broken("I7","more than one photo has no RAW after one failure");
       if(raw==null){if(plan.times()==0||!told)broken("I7","a photo has no RAW "+(plan.times()==0?"without any failure":"after a failure")+", "+(told?"with":"without")+" a message");}
       else if(!lut&&adds>0)broken("I7","a normal RAW has a look");
       else if(lut&&adds>=0&&adds!=s.raw&&!(fault.equals("bad look")&&s.adds==5)){
          if(adds!=0)broken("I7","a RAW has the look of another photo, or has it twice");
          else if(!said("PHOTO "+s.n+": RAW WITHOUT THE LOOK"))broken("I7","a RAW has no look, without a message");
          else if(plan.times()==0)broken("I7","a RAW has no look without any failure");
       }
    }
    if(Pattern.compile("SAVE held back ms=[5-9][0-9]{3}").matcher(text).find())broken("I14","a save and a press waited 5 s for each other");
    for(int id:came)if(!known.contains(id))broken("I5","a photo came from the camera and was thrown away");
 }
 private static boolean finished;
 private static void finish(String how){
    synchronized(HostRun.class){if(finished)for(;;)try{HostRun.class.wait();}catch(InterruptedException e){}finished=true;}
    if(!pulled)try{pause(1700);files();}catch(Throwable e){trace(e);broken("HARNESS",Trace.why(e));}
    String order=noted("ORDER six quick photos")?"six quick":"one at a time";
    // Otherwise a mistake in the harness could hide everything.
    if(fault.equals("none")&&!little&&!came.isEmpty()&&(!order.equals("six quick")||!noted("LOOK at start LOOKA kind=1")))broken("HARNESS","the normal way was not used");
    synchronized(wrong){for(String s:wrong)out.println("BROKEN "+s);}
    String s="END "+how+", photos="+came.size()+" saves="+saves.size()+" order="+order+" fault happened="+(plan.times()>0)+" ms="+(System.nanoTime()-start)/1000000;out.println(s);out.flush();write(s);
    Runtime.getRuntime().halt(wrong.isEmpty()?0:1);
 }
}
