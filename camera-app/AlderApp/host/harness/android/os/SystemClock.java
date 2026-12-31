// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package android.os;
public final class SystemClock {
 private static final long ZERO=System.nanoTime()-1000000000L;
 public static long elapsedRealtime(){return (System.nanoTime()-ZERO)/1000000;}
 public static long uptimeMillis(){return elapsedRealtime();}
 public static void sleep(long ms){long end=elapsedRealtime()+ms;for(long left;(left=end-elapsedRealtime())>0;)try{Thread.sleep(left);}catch(InterruptedException e){Thread.currentThread().interrupt();return;}}
}
