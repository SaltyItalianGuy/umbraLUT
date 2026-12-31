// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package com.sony.scalar.hardware;
public class MemoryMapConfig {
 public static int policy;static int tries;
 static java.io.File flag(String n){return new java.io.File(android.os.Environment.getExternalStorageDirectory(),"A7PROBE/"+n);}
 public static void setAllocationPolicy(int p){if(p==0&&flag("TAKEN").exists()&&policy==1&&tries++<2)throw new RuntimeException("Unknown Error");policy=p;tries=0;System.out.println("MOCK policy="+p);}
}
