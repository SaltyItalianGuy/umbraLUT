// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package android.os;
public class Environment {
 public static final String MEDIA_MOUNTED="mounted",MEDIA_MOUNTED_READ_ONLY="mounted_ro";
 public static volatile java.io.File card;
 public static java.io.File getExternalStorageDirectory(){return card;}
 public static String getExternalStorageState(){return MEDIA_MOUNTED;}
 public static boolean isExternalStorageRemovable(){return true;}
}
