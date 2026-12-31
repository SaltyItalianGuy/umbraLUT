// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package com.sony.scalar.hardware;
import com.sony.scalar.graphics.OptimizedImage;
import java.nio.ByteBuffer;
/** Where the tests on the PC (host/harness) take hold of the simulated camera: how long a step takes, which call of it goes wrong, and
    what is in every photo. In the emulator nobody sets now, and only the flag files in A7PROBE count. */
public abstract class Hooks {
 public static volatile Hooks now;
 /** How long this step takes, in ms. */
 public abstract int ms(String step);
 /** This call of the step goes wrong. */
 public abstract boolean fails(String step);
 /** Writes photo id into the place for undeveloped photos. The first two bytes of every MB are its number and the photo's. */
 public abstract void fill(ByteBuffer place,int id);
 /** All of photo id is in there, and nothing else. */
 public abstract boolean whole(ByteBuffer place,int id);
 /** A new developed picture of photo id. */
 public abstract void paint(OptimizedImage i,int id);
 /** A new picture with another size, made from another one. */
 public abstract void scaled(OptimizedImage from,OptimizedImage i);
 /** Looks at a picture that is saved on the promise of photo id. The answer goes into the JPEG. */
 public abstract String saved(OptimizedImage i,int id);
 /** Sony's notes for the JPEG of the n-th save, as whole segments. */
 public abstract byte[] notes(int n);
 static int time(String step,int usual){Hooks h=now;return h==null?usual:h.ms(step);}
 public static boolean bad(String step){Hooks h=now;return h!=null&&h.fails(step);}
 public static void pause(String step){int n=time(step,0);if(n>0)android.os.SystemClock.sleep(n);}
}
