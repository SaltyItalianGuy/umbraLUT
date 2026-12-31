// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import android.content.res.AssetManager;
import android.os.StatFs;
import java.io.*;
import java.util.*;
import java.util.zip.*;

/** The looks inside the test apps, for a card without any. They are copied to the folder UMBRA once, before the camera opens, and are then
    normal looks. Not in the released app. test/looks.js makes them. */
final class Builtin {
 /** The one with a white balance of its own, so RAW-LUT has nothing to ask. */
 static final String FIRST="GOLD55.ALT";
 /** Only this file is ever replaced. A file gets its real name when it is complete, so one that was cut off is never taken for a look. */
 static final String PART="BUILTIN.TMP";
 /** What stays free on the card. */
 static final long SPARE=16<<20;
 private static final int BLOCK=65536,SYNC=16;
 abstract static class Source {
    abstract InputStream open(String name)throws IOException;
    /** The app closes. */
    abstract boolean ends();
    void beat(){}
 }
 interface App{boolean ends();}
 private Builtin(){}
 static boolean none(File root){return LookFile.list(new File(root,"UMBRA"),null,new ArrayList<String[]>()).isEmpty();}
 /** After trouble the card has none of them and the app shows its usual message. True when there is a look now. */
 static boolean put(final AssetManager from,Sd.Session card,final Trace log,final App app){
    long t=Shooter.now();
    try{
       log.mark("BUILT-IN looks, the card has none that works");
       File dir=Sd.folder(card.root,card.volume,0,"UMBRA");StatFs f=new StatFs(card.root.getPath());
       String done=copy(new Source(){
          InputStream open(String name)throws IOException{return from.open("looks/"+name,AssetManager.ACCESS_STREAMING);}
          boolean ends(){return app.ends();}
          void beat(){log.beat();}
       },dir,(long)f.getAvailableBlocks()*f.getBlockSize());
       log.mark("BUILT-IN looks copied:"+done+" ms="+(Shooter.now()-t));
    }catch(Throwable e){log.mark("BUILT-IN looks not copied "+Trace.why(e)+" ms="+(Shooter.now()-t));}
    return !none(card.root);
 }
 /** A look whose .ALT is there already is left alone, whatever is in it. free: bytes on the card. Returns the names of the new files. */
 static String copy(Source from,File dir,long free)throws IOException{
    ArrayList<String[]> files=new ArrayList<String[]>();long need=SPARE;
    BufferedReader r=new BufferedReader(new InputStreamReader(from.open("LIST.TXT"),"US-ASCII"),1024);
    try{String s;while((s=r.readLine())!=null){
       String[] a=s.split(" ");
       if(new File(dir,a[0]).exists()||new File(dir,a[0].substring(0,a[0].indexOf('.'))+".ALT").exists())continue;
       files.add(a);need+=Long.parseLong(a[1]);
    }}finally{r.close();}
    if(free<need)throw new IOException("The card has only MB="+(free>>20));
    StringBuilder done=new StringBuilder();
    for(String[] a:files){write(from,a[0],new File(dir,PART),new File(dir,a[0]),Long.parseLong(a[1]),Long.parseLong(a[2],16));done.append(' ').append(a[0]);}
    return done.toString();
 }
 private static void write(Source from,String name,File part,File to,long bytes,long crc)throws IOException{
    boolean ok=false;byte[] b=new byte[BLOCK];int k;
    try{
       InputStream in=new GZIPInputStream(from.open(name+".PACK"),8192);
       try{
          FileOutputStream o=new FileOutputStream(part);
          // Onto the card after each megabyte, so that a sign of life means that the card still answers.
          try{for(int i=1;(k=in.read(b))>0;i++){alive(from);o.write(b,0,k);if(i%SYNC==0)o.getFD().sync();}o.getFD().sync();}finally{o.close();}
       }finally{in.close();}
       CRC32 c=new CRC32();FileInputStream back=new FileInputStream(part);
       try{while((k=back.read(b))>0){alive(from);c.update(b,0,k);}}finally{back.close();}
       if(part.length()!=bytes||c.getValue()!=crc)throw new IOException(name+" is not right on the card");
       if(to.exists()||!part.renameTo(to)||to.length()!=bytes)throw new IOException(name+" did not get its name");
       ok=true;
    }finally{if(!ok)part.delete();}
 }
 private static void alive(Source from)throws IOException{if(from.ends())throw new IOException("Stopped");from.beat();}
}
