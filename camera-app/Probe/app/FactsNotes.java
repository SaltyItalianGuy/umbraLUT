// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.io.*;
import java.util.List;

/** F15: how often Sony enciphered the notes of the last photos. Of a photo only its number, its size and this count are written down. */
final class FactsNotes extends Test {
 private static final int MOST=40;
 FactsNotes(){super("F15","Notes in the photos",'R',FACTS,0,12);}
 String decides(){return "Whether every eighth photo of a session loses its notes in a RAW of umbraLUT. Best with 9 photos of one session on the card.";}
 void run(Kit k)throws Throwable{
    File dir=Facts.newest(k.card.root);List<File> l=dir==null?null:Facts.last(dir,".JPG",MOST);
    k.need(l!=null&&!l.isEmpty(),"No JPEG in the newest folder");
    boolean a7=Body.a7();byte[] b=a7?new byte[131072]:null;long largest=0;int none=0,eight=0,pairs=0,climbs=0,before=-1;
    for(File f:l){
       long n=f.length();largest=Math.max(largest,n);String s="bytes="+n;
       if(a7){
          int x=-1;
          try{x=Facts.layers(f,b);s+=" enciphered="+(x<0?"no such notes":x==0?"0 or 8":String.valueOf(x));}catch(IOException e){s+=" cannot be read, "+Trace.why(e);}
          if(x<0)none++;else{if(x==0)eight++;if(before>=0){pairs++;if(x==(before+1)%8)climbs++;}}
          before=x;
       }
       k.put("photo "+Facts.number(f),s);k.check();
    }
    k.note(l.size()+" photos, the largest has "+largest+" bytes");
    if(!a7)return;
    k.put("climbs by one",climbs+" of "+pairs+" neighbours, 0 or 8 times="+eight+", without notes="+none);
    k.note("The number climbs by one in "+climbs+" of "+pairs+" neighbours");k.note("0 or 8 times: "+eight+" photos, without notes: "+none);
 }
}
