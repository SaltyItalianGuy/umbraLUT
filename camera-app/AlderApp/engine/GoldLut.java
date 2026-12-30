// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.alder.intercept;
/** ARM code for the older tables. The name is fixed by libstrip.so. */
final class GoldLut {
 static {System.loadLibrary("strip");}
 static native boolean transform(byte[] data,int[] table);
 static native boolean build(int[] lut,int[] cache);
 static native boolean fast(byte[] data,int[] cache);
 static native boolean slice(byte[] data,int from,int count,int[] cache);
 static native boolean direct(java.nio.ByteBuffer data,int from,int count,java.nio.ByteBuffer table);
}
