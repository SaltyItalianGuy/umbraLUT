// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.io.File;
import java.util.*;

/** F4: which of Sony's libraries there are, and which version of the one that leads to a photo's memory. */
final class FactsLibraries extends Test {
 static final File SEQUENCE=new File("/system/lib/libcameraseq.so");
 FactsLibraries(){super("F4","Sony's libraries",'R',FACTS,0,5);}
 String decides(){return "Whether this camera has the same library as the a7, a7R and a5000.";}
 void run(final Kit k)throws Throwable{
    String[] l=new File("/system/lib").list();
    if(l==null)k.put("/system/lib","cannot be listed");
    else{
       Arrays.sort(l);k.put("/system/lib","entries="+l.length);
       for(String n:l){String s=n.toLowerCase(Locale.US);if(s.contains("camera")||s.contains("scalar")||s.contains("gles"))k.put(n,"bytes="+new File("/system/lib",n).length());}
    }
    if(!SEQUENCE.canRead()){k.put("sha256","cannot be read");k.note(SEQUENCE.getName()+" cannot be read");return;}
    String s=Facts.sha(SEQUENCE,new Facts.Beat(){public void beat()throws Stopped{k.check();}});boolean same=s.startsWith("69a732e2");
    k.put("sha256",s);k.put("the same as a7 3.20",Facts.yes(same));
    k.note(SEQUENCE.getName()+" "+s.substring(0,8)+(same?", as on the a7 with 3.20":", another one than on the a7 with 3.20"));
 }
}
