// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.io.*;
import java.nio.file.*;
import java.util.concurrent.*;
/** Closing, and what may stay behind. */
public class ProcessTest {
 private static void check(boolean b,String s){AppTest.check(b,s);}
 static void run(File root)throws Exception{
    leftover(root);
    late();
    settings();
    System.out.println("PASS closing and the end of a process");
 }
 /** A camera that opens after the app gave up waiting. */
 private static void late()throws Exception{
    for(int i=0;i<2;i++){
       final CountDownLatch opens=new CountDownLatch(1);final Object[] undone=new Object[1];
       Late l=new Late(){Object open()throws Exception{opens.await();return "camera";}void undo(Object o){undone[0]=o;}};
       FutureTask<Object> f=new FutureTask<Object>(l);Thread t=new Thread(f);t.start();
       if(i==0){check(l.leave(),"not there yet");Leftover.hold(f);check(Leftover.busy(),"the process ends while the camera opens");opens.countDown();t.join();check("camera".equals(undone[0])&&!Leftover.busy(),"a late camera is given back");}
       else{opens.countDown();t.join();check(!l.leave()&&undone[0]==null&&"camera".equals(f.get()),"a camera that came just in time");}
    }
 }
 /** A camera that takes a setting only after some tries. */
 private static void settings(){
    int[] refuses={0,1,2,9};int[] left={0,0,1,1};
    for(int i=0;i<refuses.length;i++)for(int quiet=0;quiet<2;quiet++){
       final int[] no={refuses[i]};final boolean silent=quiet==1;final java.util.HashMap<String,Object> is=new java.util.HashMap<String,Object>();is.put("SelfTimer",0);is.put("DriveMode","single");
       java.util.List<Object[]> all=java.util.Arrays.asList(new Object[]{"SelfTimer",Integer.TYPE,10},new Object[]{"DriveMode",String.class,"burst"});
       java.util.ArrayList<Object[]> r=OwnSettings.back(all,new OwnSettings.Door(){
          public void set(Object[] b)throws Exception{if(b[0].equals("DriveMode")&&no[0]-->0){if(silent)return;throw new Exception("refused");}is.put((String)b[0],b[2]);}
          public Object get(String n){return is.get(n);}
          public void told(String s){}
       });
       check(r.size()==left[i]&&(r.isEmpty()||r.get(0)[0].equals("DriveMode"))&&is.get("SelfTimer").equals(10)&&is.get("DriveMode").equals(left[i]==0?"burst":"single"),"settings put back, refused "+refuses[i]+" times");
    }
    // At the next start: drive mode, self-timer and HDR of the camera, null for not known, and what of the note still goes back.
    Object[][] starts={{"single",0,"off","DriveMode HDRMode "},{"bracket",0,"off","HDRMode "},{"single",10,"off","HDRMode "},{"single",0,"auto","DriveMode "},{null,null,null,"DriveMode HDRMode "}};
    for(final Object[] x:starts){
       java.util.List<Object[]> all=new java.util.ArrayList<Object[]>();all.add(new Object[]{"DriveMode",String.class,"burst"});all.add(new Object[]{"HDRMode",String.class,"on"});
       OwnSettings.since(all,new OwnSettings.Door(){
          public void set(Object[] b){check(false,"only a look");}
          public Object get(String n)throws Exception{Object o=x[n.equals("DriveMode")?0:n.equals("SelfTimer")?1:2];if(o==null)throw new Exception("not known");return o;}
          public void told(String s){}
       });
       String s="";for(Object[] b:all)s+=b[0]+" ";
       check(s.equals(x[3]),"what the user has set since stays, with "+x[0]+" "+x[1]+" "+x[2]+": "+s);
    }
 }
 private static void leftover(File root)throws Exception{
    check(Leftover.rows(false,false)==1500&&Leftover.rows(false,true)==1500&&Leftover.rows(true,false)==750&&Leftover.rows(true,true)==850,"rows");
    check(!Leftover.ends(false,false,false,"JPEG","JPEG"),"a normal end keeps the first process");
    check(Leftover.ends(true,false,false,"RAW-LUT","RAW-LUT"),"the second process stays");
    check(Leftover.ends(false,true,false,"JPEG","JPEG")&&Leftover.ends(false,false,true,"JPEG","JPEG")&&Leftover.ends(false,false,false,"JPEG","RAW-LUT"),"switched, failed or other mode");
    check(Leftover.verdict(0,true,false)==Leftover.END&&Leftover.verdict(0,true,true)==Leftover.WAIT&&Leftover.verdict(1,true,false)==Leftover.STAY&&Leftover.verdict(0,false,false)==Leftover.STAY,"verdict");
    check(Leftover.frees(true,1,false)&&!Leftover.frees(false,1,false),"the work memory goes back with the last screen");
    check(!Leftover.frees(true,2,false)&&!Leftover.frees(true,1,true),"the work memory of another screen");
    // Closing failed before some threads were ever made.
    Leftover.hold(null,new Thread());check(!Leftover.busy(),"a thread that does not run keeps the process");
    // A RAW that is still being written when the app has closed.
    final CountDownLatch card=new CountDownLatch(1);Thread writer=new Thread(){public void run(){try{card.await();}catch(InterruptedException e){}}};writer.start();
    ExecutorService pool=Executors.newSingleThreadExecutor();
    check(!Leftover.busy(),"busy at the start");Leftover.hold(writer,pool);check(Leftover.busy()&&Leftover.ends(false,false,false,"JPEG","JPEG"),"a photo is still being written");
    pool.shutdown();pool.awaitTermination(5,TimeUnit.SECONDS);check(Leftover.busy(),"the writer still runs");
    card.countDown();writer.join();check(!Leftover.busy()&&Leftover.ends(false,false,false,"JPEG","JPEG"),"done, but not to be used again");
    File proc=new File(root,"proc");String[][] all={{"12","cam.umbra.app\0","VmSize:\t9 kB\nVmRSS:\t   34000 kB\n"},{"13","cam.umbra.app:again\0","VmRSS:\t   21000 kB\n"},{"14","cam.umbra.apple\0","VmRSS:\t1 kB\n"},{"self","cam.umbra.app\0",""}};
    for(String[] x:all){File d=new File(proc,x[0]);d.mkdirs();Files.write(new File(d,"cmdline").toPath(),x[1].getBytes());Files.write(new File(d,"status").toPath(),x[2].getBytes());}
    String s=Leftover.census(proc,"cam.umbra.app");
    check(s.contains(" / 12 cam.umbra.app VmRSS: 34000 kB")&&s.contains(" / 13 cam.umbra.app:again VmRSS: 21000 kB")&&!s.contains("14")&&!s.contains("self"),"census"+s);
 }
}
