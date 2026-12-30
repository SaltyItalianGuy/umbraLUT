// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.alder.intercept;
final class MountPolicy {
 static boolean rw(String flags){return (","+flags+",").contains(",rw,");}
 static boolean unsafe(String device,String type){
   return device.contains("loop")||device.contains("dm-")||device.contains("ram")||device.contains("mtd")
      ||device.contains("nfl")||type.matches("tmpfs|rootfs|ext[234]|yaffs2?|f2fs|overlay|proc|sysfs");
 }
 static boolean accept(String device,String type,String flags,boolean write){
    return device.startsWith("/dev/")&&!unsafe(device,type)&&!device.contains("fuse")
       &&type.matches("vfat|fat|msdos|exfat|texfat|sdfat|ufsd|tuxera_exfat|tntfs|exfatfs|tfat")
       &&(!write||rw(flags));
 }
 static boolean allowed(String device,String type,String flags,boolean write,
             boolean standard,boolean sonyCard,boolean sonyPath,boolean sdHardware){
    if(unsafe(device,type)||write&&!rw(flags))return false;
    if(standard&&accept(device,type,flags,write))return true;
    if(sdHardware&&device.startsWith("/dev/"))return true;
    return sonyCard&&sonyPath;
 }
}


