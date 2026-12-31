// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** Android keeps the process of an app that was closed, with all memory it still holds. Two of them next to each other leave too little for
    a RAW. Here is decided when a process has to end after its screen is gone. Nothing in here runs while photos are taken. */
final class Leftover {
 /** Rows of work memory for one way of shooting. A DNG needs a little more than a look on JPEGs. */
 static int rows(boolean raw,boolean lut){return !raw?1500:lut?850:750;}
 private static final ArrayList<Object> held=new ArrayList<Object>();
 /** Threads that still ran when everything was given back. They may be writing a photo, so nothing they use is given back and the process
     does not end before them. The same for a camera that is still being opened. null: a thread that was never made. Anything else counts as
     never finished. */
 static synchronized void hold(Object... o){for(Object x:o)if(x!=null)held.add(x);}
 static synchronized boolean busy(){
    for(Object o:held)if(!(o instanceof Thread?!((Thread)o).isAlive():o instanceof ExecutorService?((ExecutorService)o).isTerminated():o instanceof Future&&((Future<?>)o).isDone()))return true;
    return false;
 }
 private static synchronized boolean clean(){return held.isEmpty();}
 /** This process must not be used again. second: it is the one only for a session after a change of mode. made: what its memory was taken for. */
 static boolean ends(boolean second,boolean switching,boolean failed,String made,String plan){return second||switching||failed||!plan.equals(made)||!clean();}
 static final int STAY=0,WAIT=1,END=2;
 /** screens: those that are not gone or have not finished closing. busy: something of this process still runs that must not be cut off. */
 static int verdict(int screens,boolean ends,boolean busy){return screens>0||!ends?STAY:busy?WAIT:END;}
 /** The work memory for photos may be given back. Not when another screen of this process is there: it found that memory and uses it. hung: this
     screen does not count any more, so one that does is another. */
 static boolean frees(boolean ends,int screens,boolean hung){return ends&&screens<2&&!hung;}
 /** For the log, on closing: every process of the app and its memory. More than one is one too many. */
 static String census(File proc,String app){
    StringBuilder b=new StringBuilder();String[] all=proc.list();
    if(all!=null)for(String n:all)if(n.length()>0&&Character.isDigit(n.charAt(0)))try{
       String name=first(new File(proc,n+"/cmdline"),"").replace((char)0,' ').trim();
       if(name.equals(app)||name.startsWith(app+":"))b.append(" / ").append(n).append(' ').append(name).append(' ').append(first(new File(proc,n+"/status"),"VmRSS:").replaceAll("\\s+"," "));
    }catch(IOException gone){}
    return b.toString();
 }
 private static String first(File f,String with)throws IOException{
    BufferedReader r=new BufferedReader(new FileReader(f),1024);
    try{String s;while((s=r.readLine())!=null)if(s.startsWith(with))return s;return "";}finally{r.close();}
 }
}
