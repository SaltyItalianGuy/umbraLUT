// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.util.*;

/** F7: processor, clock and memory. Without the serial number that stands beside them. */
final class FactsProcessor extends Test {
 private static final String CPU="/sys/devices/system/cpu/";
 FactsProcessor(){super("F7","Processor and memory",'R',FACTS,0,2);}
 String decides(){return "How many cores there are, and whether the fast loops could run here.";}
 void run(Kit k)throws Throwable{
    List<String> cpu=Facts.lines("/proc/cpuinfo",80);
    show(k,"cpuinfo",cpu);show(k,"meminfo",Facts.lines("/proc/meminfo",60));show(k,"version",Facts.lines("/proc/version",2));
    for(String n:new String[]{"possible","present","online"})k.put("cpu "+n,Sd.read(CPU+n));
    int cores=0;
    for(int c=0;c<8;c++){
       StringBuilder s=new StringBuilder();
       for(String n:new String[]{"online","cpufreq/scaling_governor","cpufreq/scaling_cur_freq","cpufreq/cpuinfo_min_freq","cpufreq/cpuinfo_max_freq"}){
          String v=Sd.read(CPU+"cpu"+c+"/"+n);if(v!=null)s.append(n.substring(n.lastIndexOf('/')+1)).append('=').append(v).append(' ');
       }
       if(new java.io.File(CPU+"cpu"+c).isDirectory()){cores++;k.put("cpu"+c,s.length()==0?"tells nothing":s.toString().trim());}
    }
    String f=" "+Facts.value(cpu,"Features")+" ",a=Facts.value(cpu,"CPU architecture");
    boolean seven=a!=null&&a.startsWith("7"),vfp=f.contains(" vfpv3");
    k.put("armv7",Facts.yes(seven));k.put("vfpv3",Facts.yes(vfp));k.put("neon",Facts.yes(f.contains(" neon ")));
    k.put("availableProcessors",Runtime.getRuntime().availableProcessors());k.put("java heap MB",Runtime.getRuntime().maxMemory()>>20);
    k.note(cores+" cores, "+Runtime.getRuntime().availableProcessors()+" of them awake");
    k.note("ARMv7: "+Facts.yes(seven)+", VFPv3: "+Facts.yes(vfp)+", NEON: "+Facts.yes(f.contains(" neon ")));
    k.note("Memory: "+Facts.value(Facts.lines("/proc/meminfo",1),"MemTotal"));
 }
 static void show(Kit k,String key,List<String> lines){
    if(lines==null)k.put(key,"cannot be read");else for(String s:lines)k.put(key,s);
 }
}
