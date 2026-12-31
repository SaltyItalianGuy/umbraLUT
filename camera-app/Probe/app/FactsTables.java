// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.io.*;
import java.util.*;

/** F3: the tables with which Sony's own apps divide the image chip's memory. Names, sizes and whether each begins like a table. */
final class FactsTables extends Test {
 FactsTables(){super("F3","Memory tables",'R',FACTS,0,3);}
 String decides(){return "Whether this camera brings a memory table that an app may use.";}
 void run(Kit k)throws Throwable{
    HashMap<String,String> seen=new HashMap<String,String>();TreeSet<String> families=new TreeSet<String>();int all=0,good=0;
    for(String dir:new String[]{"/etc/memmap","/system/etc/memmap"}){
       File d=new File(dir);String same=seen.put(d.getCanonicalPath(),dir);
       if(same!=null){k.put(dir,"the same folder as "+same);continue;}
       String[] l=d.list();
       if(l==null){k.put(dir,"cannot be listed");continue;}
       Arrays.sort(l);k.put(dir,"entries="+l.length);
       for(String n:l){
          File f=new File(d,n);String t;boolean ok=false;if(!f.isFile())continue;
          try{ok=Facts.table(f);t=Facts.yes(ok);}catch(IOException e){t="cannot be read";}
          k.put(n,"bytes="+f.length()+" begins like a table: "+t);k.check();
          all++;if(ok)good++;String x=Facts.family(n);if(x!=null)families.add(x);
       }
    }
    k.note(all+" files, "+good+" begin like a table");
    k.note("Made for "+(families.isEmpty()?"unknown apps":families));
 }
}
