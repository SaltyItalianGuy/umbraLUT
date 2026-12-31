// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package com.sony.scalar.hardware;
/** What the test asks the simulated camera after the app has closed it. */
public final class Peek {
 public static int free(){return DSP.areas.free();}
 public static boolean empty(){return DSP.areas.empty();}
 public static int buffers(){return DSP.all.size();}
 public static int pictures(){return CameraSequence.held;}
 public static boolean open(){return CameraSequence.open!=null;}
}
