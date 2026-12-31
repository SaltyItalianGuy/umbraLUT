// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package com.sony.scalar.sysutil;
public class ScalarInput {
 public static int dial;
 public static KeyStatus getKeyStatus(int code){KeyStatus k=new KeyStatus();k.valid=1;k.status=code==620?dial:0;return k;}
}
