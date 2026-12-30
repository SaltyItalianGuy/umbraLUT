// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.alder.intercept;

import java.io.File;
import java.util.Arrays;

final class SonyMap {
 static final String[] families={"PictureEffectPlus","LightShaft","MyBestPortrait"};
 static String select(String device,String pixels,String[] names){
    if(device==null||!device.matches("[A-Za-z0-9_]+")||!"24".equals(pixels)||names==null)return null;
    for(String family:families){
       String prefix="lib"+device+pixels+"m_"+family+"_00_";
       String best=null;
       for(String n:names){
          if(n.startsWith(prefix)&&n.substring(prefix.length()).matches("[0-9][0-9]\\.so")
             &&(best==null||best.compareTo(n)<0))best=n;
       }
       if(best!=null)return best;
    }
    return null;
 }
 static String detect(Trace log,String model){
    try{
       Class<?> p=Class.forName("com.sony.scalar.sysutil.ScalarProperties");
       java.lang.reflect.Method get=p.getMethod("getString",String.class);
       String device=(String)get.invoke(null,"device.memory");
       String pixels=(String)get.invoke(null,"mem.rawimage.size.in.mega.pixel");
       log.line("device.memory="+device+" mem.rawimage.size.in.mega.pixel="+pixels);
       if(!"ILCE-7".equals(model)){log.line("Expected ILCE-7");return null;}
       String[] dirs={"/etc/memmap","/system/etc/memmap"};
       for(String dir:dirs){
          File base=new File(dir);
          String[] names=base.list();
          if(names==null){log.line(dir+" not listable");continue;}
          Arrays.sort(names);
          log.line(dir+" entries="+names.length);
          int count=0;
          for(String n:names)if(n.startsWith("lib"+device+pixels+"m_")&&count++<80)log.line("On-board "+n);
          String best=select(device,pixels,names);
          if(best==null)continue;
          File f=new File(base,best);
          if(!f.isFile()||!f.canRead()||f.length()==0||!f.getCanonicalFile().getParentFile().equals(base.getCanonicalFile())){
             log.line("Map cannot be verified "+best);continue;
          }
          log.line("Matched "+best+" bytes="+f.length());
          return "/android/system/etc/memmap/"+best;
       }
    }catch(Throwable e){log.line("Map lookup "+Trace.why(e));}
    return null;
 }
}
