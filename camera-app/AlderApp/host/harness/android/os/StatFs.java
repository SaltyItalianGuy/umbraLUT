// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package android.os;
public class StatFs {
 public static volatile int mb=20000;
 public StatFs(String path){}
 public int getAvailableBlocks(){return mb;}
 public int getBlockSize(){return 1<<20;}
}
