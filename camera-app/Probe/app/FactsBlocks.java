// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.io.*;
import java.util.List;

/** F16: whether Sony writes blocks that name one place for both their largest and their smallest value. Reads two RAWs of this camera. */
final class FactsBlocks extends Test {
 FactsBlocks(){super("F16","Blocks in a RAW",'R',FACTS,0,25);}
 String decides(){return "Whether RAW-LUT can meet a block that it reads wrongly today.";}
 boolean any(){return false;}
 void run(final Kit k)throws Throwable{
    File dir=Facts.newest(k.card.root);List<File> l=dir==null?null:Facts.last(dir,".ARW",2);
    k.need(l!=null&&!l.isEmpty(),"No RAW in the newest folder. Take one with the camera's own software.");
    for(File f:l){
       String s;long t=Shooter.now();
       try{long[] r=Facts.places(f,new Facts.Beat(){public void beat()throws Stopped{k.check();}});s="blocks="+r[0]+" one place="+r[1]+" of them not flat="+r[2]+" ms="+(Shooter.now()-t);}
       catch(IOException e){s=Trace.why(e);}
       k.put("photo "+Facts.number(f),s);k.note("Photo "+Facts.number(f)+": "+s);
    }
 }
}
