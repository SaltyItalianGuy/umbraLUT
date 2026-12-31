// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package android.os;
import java.util.ArrayList;
/** Android's queue of one thread: by time, then first in first out. */
public final class Looper {
 static final class Task{final Handler h;final Runnable r;final long at;Task(Handler h,Runnable r,long at){this.h=h;this.r=r;this.at=at;}}
 private static final ThreadLocal<Looper> MINE=new ThreadLocal<Looper>();
 private static volatile Looper main;
 private final ArrayList<Task> tasks=new ArrayList<Task>();private boolean ended;final Thread thread=Thread.currentThread();
 private Looper(){}
 public static void prepare(){MINE.set(new Looper());}
 public static void prepareMainLooper(){prepare();main=myLooper();}
 public static Looper myLooper(){return MINE.get();}
 public static Looper getMainLooper(){return main;}
 public Thread getThread(){return thread;}
 /** at 0: before everything else. */
 synchronized boolean add(Task t){
    if(ended)return false;int i=0;if(t.at>0)while(i<tasks.size()&&tasks.get(i).at<=t.at)i++;tasks.add(i,t);notifyAll();return true;
 }
 synchronized void remove(Handler h,Runnable r){for(int i=tasks.size()-1;i>=0;i--)if(tasks.get(i).h==h&&(r==null||tasks.get(i).r==r))tasks.remove(i);}
 public synchronized void quit(){ended=true;tasks.clear();notifyAll();}
 private synchronized Task next()throws InterruptedException{
    for(;;){
       if(ended)return null;
       long left=tasks.isEmpty()?0:tasks.get(0).at-SystemClock.uptimeMillis();
       if(tasks.isEmpty())wait();else if(left>0)wait(left);else return tasks.remove(0);
    }
 }
 public static void loop(){
    Looper l=myLooper();
    for(;;){Task t;try{t=l.next();}catch(InterruptedException e){continue;}if(t==null)return;t.r.run();}
 }
}
