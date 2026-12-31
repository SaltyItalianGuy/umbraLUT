// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package com.sony.scalar.hardware;
public class DeviceMemory {
 public int base=0x1000000;
 /** The whole memory of a photo, once direct access was asked for. */
 public java.nio.ByteBuffer real;public long realAt;
 public boolean isValid(){return true;}
 public void release(){}
}
