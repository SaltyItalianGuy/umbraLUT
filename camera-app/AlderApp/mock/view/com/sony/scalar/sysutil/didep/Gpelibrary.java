// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package com.sony.scalar.sysutil.didep;
/** On the a7 the screen hung for about 30 s after this was called with the live view running (0.2). */
public class Gpelibrary {
 public enum GS_FRAMEBUFFER_TYPE {ABGR8888,RGBA4444}
 public static void changeFrameBufferPixel(GS_FRAMEBUFFER_TYPE t){
   if(t!=GS_FRAMEBUFFER_TYPE.ABGR8888)return;
   System.out.println("MOCK screen format changed, the screen hangs");
   new android.os.Handler(android.os.Looper.getMainLooper()).post(new Runnable(){public void run(){android.os.SystemClock.sleep(8000);}});
 }
}
