// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.alder.intercept;
final class SonyMap {
 static String detect(Trace log,String model){
    if(new java.io.File(android.os.Environment.getExternalStorageDirectory(),"A7PROBE/NOMAP").exists())return null;
    return "/android/system/etc/memmap/libILDCSC_MUSASHI8Gb24m_PictureEffectPlus_00_02.so";
 }
}
