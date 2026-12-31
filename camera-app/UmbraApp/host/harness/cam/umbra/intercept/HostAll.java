// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** Many runs, each in a process of its own, and a list of what was broken. Call: HostAll first-seed count jobs, or: HostAll one key=value ... */
final class HostAll {
 /** The known dangers. They run first when the seeds start at 1. */
 private static final String[] FIXED={
  "mode=JPEG photos=1 empty=1","mode=RAWJPEG photos=1 empty=1","mode=RAWLUT photos=1 dng=0","mode=RAWLUT photos=1 dng=1",
  "mode=JPEG photos=6","mode=RAWJPEG photos=6","mode=RAWLUT photos=6 dng=0","mode=RAWLUT photos=6 dng=1",
  "mode=JPEG photos=10 look=change","mode=RAWJPEG photos=10 look=change","mode=RAWLUT photos=10 dng=0 look=change","mode=RAWLUT photos=9 dng=1 gap=slow",
  "mode=JPEG photos=6 fault=save+fails:1","mode=JPEG photos=6 fault=save+fails:3","mode=RAWJPEG photos=4 fault=save+fails:2","mode=RAWLUT photos=4 fault=save+fails:2",
  "mode=JPEG photos=1 exposure=8000 end=power hook=3","mode=RAWLUT photos=1 exposure=8000 end=power hook=3",
  "mode=JPEG photos=4 fault=shot+refused:4","mode=RAWJPEG photos=4 fault=photo+missing:4",
  "mode=JPEG photos=4 fault=chip+error:1 direct=0","mode=JPEG photos=4 gap=slow fault=chip+error:3",
  "mode=JPEG photos=6 end=card+out hook=30","mode=RAWJPEG photos=6 end=card+out hook=30","mode=RAWLUT photos=6 end=card+out hook=25",
  "mode=RAWJPEG photos=2 fault=card+full:12","mode=RAWLUT photos=2 fault=card+full:12","mode=RAWLUT photos=2 dng=1 fault=RAW+not+closed:1","mode=RAWJPEG photos=2 fault=RAW+not+closed:1",
  "mode=JPEG photos=2 fault=save+hangs:2","mode=JPEG photos=2 gap=slow fault=JPEG+cut+off:1","mode=RAWJPEG photos=3 gap=slow fault=JPEG+cut+off:1",
  "mode=RAWJPEG photos=2 little=1","mode=RAWJPEG photos=1 little=1 end=power hook=3","mode=RAWJPEG photos=2 little=1 fault=ARW+missing:1",
  "mode=JPEG photos=4 fault=look+fails:20","mode=JPEG photos=6 closed=1","mode=RAWJPEG photos=6 closed=1","mode=RAWLUT photos=6 closed=1","mode=RAWLUT photos=3 fault=RAW+thread+dies:3","mode=JPEG photos=4 fault=buffer+refused:21","mode=JPEG photos=1 fault=late+open",
  "mode=JPEG photos=1 fault=slow+open end=power hook=1","mode=JPEG photos=5 look=change fault=bad+look"};
 private static final String[] USUAL={"gap=quick","look=same","fault=none","exposure=0","end=leave","hook=0","direct=1","drive=0","blind=0","dng=0","empty=0","closed=0","little=0"};
 private static String java;
 private static List<String> run(String name,String args,boolean keep)throws Exception{
    List<String> c=new ArrayList<String>(Arrays.asList(java,"-Xmx160m","-XX:MaxDirectMemorySize=700m","-XX:+UseSerialGC","-XX:TieredStopAtLevel=1","-cp","classes","cam.umbra.intercept.HostRun","runs/"+name));
    for(String a:args.split(" "))c.add(a.replace('+',' '));
    final Process p=new ProcessBuilder(c).redirectErrorStream(true).start();List<String> l=new ArrayList<String>();BufferedReader in=new BufferedReader(new InputStreamReader(p.getInputStream()));
    Timer t=new Timer(true);t.schedule(new TimerTask(){public void run(){p.destroyForcibly();}},300000);
    for(String s;(s=in.readLine())!=null;)l.add(s);int code=p.waitFor();t.cancel();
    boolean ended=false;for(String s:l)ended|=s.startsWith("END ");if(!ended)l.add("BROKEN HARNESS the run ended with code "+code);
    File d=new File("runs/"+name);if(!keep){delete(new File(d,"card"));if(code==0)delete(d);}return l;
 }
 private static void delete(File f){File[] l=f.listFiles();if(l!=null)for(File x:l)delete(x);f.delete();}
 private static String full(String x){for(String u:USUAL)if(!x.contains(u.substring(0,u.indexOf('=')+1)))x+=" "+u;return x;}
 public static void main(String[] a)throws Exception{
    java=System.getProperty("java.home")+"/bin/java";
    if(a[0].equals("one")){
       StringBuilder s=new StringBuilder(a[1]);for(int i=2;i<a.length;i++)s.append(" ").append(a[i]);delete(new File("runs/one"));boolean ok=true;
       for(String x:run("one",s.toString(),true)){ok&=!x.startsWith("BROKEN");System.out.println(x);}System.exit(ok?0:1);
    }
    long first=Long.parseLong(a[0]);int count=Integer.parseInt(a[1]);delete(new File("runs"));final List<String[]> jobs=new ArrayList<String[]>();
    if(first==1)for(int i=0;i<FIXED.length;i++)jobs.add(new String[]{"fixed"+(i+1),"seed="+(i+1)+" "+full(FIXED[i])});
    for(long s=first;s<first+count;s++)jobs.add(new String[]{"seed"+s,"seed="+s});
    final TreeMap<String,List<String>> wrong=new TreeMap<String,List<String>>();final int[] n=new int[2];ExecutorService pool=Executors.newFixedThreadPool(Integer.parseInt(a[2]));List<Future<Object>> all=new ArrayList<Future<Object>>();
    for(final String[] j:jobs)all.add(pool.submit(new Callable<Object>(){public Object call()throws Exception{
       List<String> l=run(j[0],j[1],false);boolean ok=true;
       synchronized(wrong){
          for(String s:l)if(s.startsWith("BROKEN ")){ok=false;String k=s.substring(7).replaceAll("[0-9]{3,}","N");if(!wrong.containsKey(k))wrong.put(k,new ArrayList<String>());wrong.get(k).add(j[0]);}
          n[ok?0:1]++;System.out.println((ok?"ok      ":"BROKEN  ")+j[0]+" ("+(n[0]+n[1])+" of "+jobs.size()+")");for(String s:l)System.out.println("   "+s);
       }
       return null;
    }}));
    for(Future<Object> f:all)f.get();pool.shutdown();
    System.out.println("\nRuns "+jobs.size()+", without a broken rule "+n[0]);
    for(Map.Entry<String,List<String>> e:wrong.entrySet())System.out.println(e.getKey()+"\n   "+e.getValue().size()+" x: "+e.getValue());
    System.exit(n[1]==0?0:1);
 }
}
