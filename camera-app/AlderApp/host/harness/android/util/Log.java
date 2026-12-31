// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package android.util;
public class Log {
 public interface Tap{void line(String tag,String s);}
 public static volatile Tap tap;
 public static int i(String tag,String s){tap.line(tag,s);return 0;}
 public static int e(String tag,String s){tap.line(tag,s);return 0;}
}
