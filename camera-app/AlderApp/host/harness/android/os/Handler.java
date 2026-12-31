// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package android.os;
public class Handler {
 private final Looper l;
 public Handler(){this(Looper.myLooper());}
 public Handler(Looper l){if(l==null)throw new RuntimeException("Can't create handler inside thread that has not called Looper.prepare()");this.l=l;}
 public Looper getLooper(){return l;}
 public boolean post(Runnable r){return postDelayed(r,0);}
 public boolean postDelayed(Runnable r,long ms){return l.add(new Looper.Task(this,r,SystemClock.uptimeMillis()+Math.max(0,ms)));}
 public boolean postAtFrontOfQueue(Runnable r){return l.add(new Looper.Task(this,r,0));}
 public void removeCallbacks(Runnable r){l.remove(this,r);}
 public void removeCallbacksAndMessages(Object token){l.remove(this,null);}
}
