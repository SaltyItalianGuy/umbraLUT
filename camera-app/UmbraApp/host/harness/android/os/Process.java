// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package android.os;
public class Process {
 public static final int THREAD_PRIORITY_DEFAULT=0,THREAD_PRIORITY_BACKGROUND=10,THREAD_PRIORITY_URGENT_DISPLAY=-8;
 public static void setThreadPriority(int v){}
 public static int myPid(){return 1;}
 /** What the test does when the app ends itself. */
 public static volatile Runnable onKill;
 public static void killProcess(int pid){onKill.run();for(;;)SystemClock.sleep(1000);}
}
