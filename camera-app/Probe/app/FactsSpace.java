// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.io.*;
import java.util.List;

/** F8: what lies in this process, how large, and what the system allows it. */
final class FactsSpace extends Test {
 FactsSpace(){super("F8","The app's own space",'R',FACTS,0,3);}
 String decides(){return "Whether a whole photo can be reached in one piece.";}
 void run(Kit k)throws Throwable{
    try{
       BufferedReader in=new BufferedReader(new FileReader("/proc/self/maps"),4096);List<String> l;
       try{l=Facts.maps(in);}finally{in.close();}
       for(String s:l.subList(0,Math.min(l.size(),200)))k.put("maps",s);
       k.note(l.get(0));
    }catch(IOException e){k.put("maps","cannot be read, "+Trace.why(e));}
    FactsProcessor.show(k,"limits",Facts.lines("/proc/self/limits",40));
    FactsProcessor.show(k,"status",Facts.lines("/proc/self/status",60));
 }
}
