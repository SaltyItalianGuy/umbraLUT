// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.io.*;
import java.util.*;
import android.os.*;

/** The log on the card, A7PROBE/APPnnnn.TXT. Its own thread writes it, so the shutter never waits for the card. A file gets
    its full size first and is closed, and the text is then written inside it: after a freeze the camera otherwise shows an
    empty file (0.34). The last fraction of a second before a freeze can be missing. A second copy stays in the app's folder. */
final class Trace {
 static final int SIZE=262144;
 static final byte[] END="\r\nEND OF LOG\r\n".getBytes();
 private RandomAccessFile out;
 private FileOutputStream spare;
 private int at;
 private File dir;
 volatile String path="Screen only";
 final long start=SystemClock.elapsedRealtime();
 private final StringBuilder notes=new StringBuilder();
 private boolean urgent,closed;
 private Thread writer;
 /** own: the app's private folder. */
 void open(Sd.Session sd,File own){
    try{dir=Sd.folder(sd.root,sd.volume,0,"A7PROBE");next();}catch(Exception e){path="Screen only / SD log unavailable";}
    line(Main.NAME+" "+Main.VERSION);
    try{
       File last=new File(own,"last.txt");
       if(dir!=null&&last.length()>0)rescue(last);
       spare=new FileOutputStream(last);
    }catch(Exception e){line("Spare log "+why(e));}
    line(Build.MANUFACTURER+" "+Build.MODEL+" / "+Build.DEVICE+" / Android "+Build.VERSION.RELEASE+" API "+Build.VERSION.SDK_INT);
    line("Media "+sd.mediaId+" / "+sd.error+" / log "+path);
    writer=new Thread("UmbraLog"){public void run(){
       android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
       while(pause())write();
    }};
    writer.setDaemon(true);writer.start();
 }
 private void next()throws IOException{
    for(int n=1;n<10000;n++){
       String name=String.format(Locale.US,"APP%04d.TXT",n);
       File f=new File(dir,name);
       if(!f.createNewFile())continue;
       byte[] blank=new byte[8192];Arrays.fill(blank,(byte)' ');
       FileOutputStream o=new FileOutputStream(f);
       try{for(int i=0;i<SIZE;i+=blank.length)o.write(blank);o.getFD().sync();}finally{o.close();}
       out=new RandomAccessFile(f,"rw");at=0;path="A7PROBE/"+name;return;
    }
    throw new IOException("No free log name");
 }
 /** A spare log is removed on a normal exit. One that is still there belongs to a run that froze or was cut off. */
 private void rescue(File last)throws IOException{
    for(int n=1;n<1000;n++){
       File f=new File(dir,String.format(Locale.US,"LOST%03d.TXT",n));
       if(!f.createNewFile())continue;
       FileInputStream in=new FileInputStream(last);FileOutputStream o=new FileOutputStream(f);
       try{byte[] b=new byte[8192];int k;while((k=in.read(b))>0)o.write(b,0,k);o.getFD().sync();}finally{in.close();o.close();}
       line("The last run did not end normally. Its log is saved as A7PROBE/"+f.getName());return;
    }
 }
 /** Waits up to a second for more text, or less when a line has to reach the card soon. */
 private synchronized boolean pause(){
    try{while(notes.length()==0&&!closed)wait();if(!urgent&&!closed)wait(1000);}catch(InterruptedException e){return false;}
    urgent=false;return !closed;
 }
 synchronized void line(String s){
    if(notes.length()<62000){
       boolean first=notes.length()==0;
       notes.append(SystemClock.elapsedRealtime()-start).append(" ms  ").append(s).append("\r\n");
       if(first)notify();
    }
 }
 /** When the app last made progress. The watch closes an app that has been quiet for too long. */
 private volatile long alive=System.nanoTime();
 void beat(){alive=System.nanoTime();}
 long quiet(){return (System.nanoTime()-alive)/1000000;}
 /** A line that should survive a freeze. */
 void mark(String s){beat();line(s);flush();}
 synchronized void flush(){urgent=true;notify();}
 private final Object disk=new Object();
 private void write(){
    synchronized(disk){
       byte[] b;
       synchronized(this){b=notes.toString().getBytes();notes.setLength(0);}
       if(b.length==0)return;
       if(spare!=null)try{
          if(spare.getChannel().size()>2*SIZE){spare.getChannel().truncate(0);spare.getChannel().position(0);}
          spare.write(b);spare.getFD().sync();
       }catch(Exception e){spare=null;}
       if(out==null)return;
       try{
          if(at+b.length+END.length>SIZE){out.setLength(at);out.close();out=null;next();}
          out.seek(at);out.write(b);at+=b.length;out.write(END);out.getFD().sync();
       }catch(Exception e){path="SD log incomplete";out=null;}
    }
 }
 /** Also cuts the reserved space off, so a finished log is only as long as its text. */
 void close(File own){
    synchronized(this){closed=true;notify();}
    write();
    synchronized(disk){
       if(out!=null)try{out.setLength(at);out.close();}catch(Exception ignored){}
       out=null;
       if(spare!=null)try{spare.close();}catch(Exception ignored){}
       spare=null;
    }
    new File(own,"last.txt").delete();
 }
 static String why(Throwable t){
    while(t.getCause()!=null&&t.getCause()!=t)t=t.getCause();
    String s=t.getMessage();
    return t.getClass().getSimpleName()+(s==null?"":" / "+s);
 }
}
