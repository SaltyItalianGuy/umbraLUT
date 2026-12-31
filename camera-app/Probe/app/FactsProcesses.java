// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.io.File;
import java.util.List;

/** F9: which processes of umbraLUT and of this app are there, and how much memory they hold. */
final class FactsProcesses extends Test {
 FactsProcesses(){super("F9","Apps left behind",'R',FACTS,0,3);}
 String decides(){return "Whether an old process of umbraLUT keeps memory. Open and close umbraLUT first.";}
 void run(Kit k)throws Throwable{census(k);}
 /** Also for the tests about leaving an app. */
 static void census(Kit k)throws Stopped{
    String[] l=new File("/proc").list();int n=0;
    if(l!=null)for(String p:l)if(p.matches("[0-9]+")){
       k.check();String s=Sd.read("/proc/"+p+"/cmdline");if(s==null)continue;
       int end=s.indexOf('\0');if(end>=0)s=s.substring(0,end);
       if(!s.startsWith("cam.umbra")&&!s.startsWith("cam.umbra"))continue;
       List<String> x=Facts.lines("/proc/"+p+"/status",60);String size=Facts.value(x,"VmRSS");
       n++;k.put("process",s+" pid="+p+" VmRSS="+size+" threads="+Facts.value(x,"Threads"));k.note(s+": "+size);
    }
    k.put("processes",n);String free=Spare.text();k.put("memory",free);k.note(free);
 }
}
