// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package android.os;
public class HandlerThread extends Thread {
 private Looper l;
 public HandlerThread(String name){super(name);setDaemon(true);}
 public HandlerThread(String name,int priority){this(name);}
 public void run(){Looper.prepare();synchronized(this){l=Looper.myLooper();notifyAll();}Looper.loop();}
 public synchronized Looper getLooper(){
    if(!isAlive())return null;
    while(isAlive()&&l==null)try{wait(100);}catch(InterruptedException e){}return l;
 }
 public boolean quit(){Looper x=getLooper();if(x==null)return false;x.quit();return true;}
}
