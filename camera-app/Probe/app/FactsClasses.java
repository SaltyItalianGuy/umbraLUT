// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.util.*;

/** F6: the lists of Sony's classes. Loaded without starting them, so none of Sony's code runs. */
final class FactsClasses extends Test {
 private static final String HW="com.sony.scalar.hardware.",G="com.sony.scalar.graphics.",U="com.sony.scalar.sysutil.",EX=HW+"CameraEx",SEQ=HW+"CameraSequence";
 private static final String[] NAMES={EX,SEQ,HW+"DSP",HW+"DeviceMemory",HW+"DeviceBuffer",HW+"MemoryMapConfig",HW+"avio.DisplayManager",
   G+"OptimizedImage",G+"OptimizedImageFactory",G+"JpegExporter",G+"imagefilter.ScaleImageFilter",G+"imagefilter.CropImageFilter",G+"imagefilter.RotateImageFilter",
   G+"imagefilter.LutImageFilter",G+"imagefilter.ColorCorrectionImageFilter",U+"ScalarInput",U+"KeyStatus",U+"ScalarProperties",
   // Not every system names the inner classes itself.
   EX+"$StoreImageCompleteListener",EX+"$OpenOptions",EX+"$ShutterListener",EX+"$PreviewStartListener",EX+"$GammaTable",EX+"$ParametersModifier",
   SEQ+"$RawData",SEQ+"$Options",SEQ+"$ShutterSequenceCallback",SEQ+"$DefaultDevelopFilter"};
 FactsClasses(){super("F6","Sony's classes",'R',FACTS,0,12);}
 String decides(){return "How saving is reported on this camera, and which calls exist.";}
 void run(Kit k)throws Throwable{
    ArrayDeque<String> left=new ArrayDeque<String>(Arrays.asList(NAMES));HashSet<String> done=new HashSet<String>();String camera="";int found=0;boolean notice=false;
    while(!left.isEmpty()){
       String n=left.poll(),s=n.substring(n.lastIndexOf('.')+1);if(!done.add(n))continue;
       k.check();Class<?> c;
       try{c=Shooter.cls(n);}catch(Throwable e){k.put(s,"not there");continue;}
       found++;if(n.equals(EX+"$StoreImageCompleteListener"))notice=true;
       // Each list by itself: a class that one of them needs may be missing.
       try{String m=Facts.methods(c);if(n.equals(EX))camera=m;k.put(s,m);}catch(Throwable e){k.put(s,"methods cannot be listed, "+Trace.why(e));}
       try{k.put(s+" fields",Facts.fields(c));}catch(Throwable e){k.put(s+" fields","cannot be listed, "+Trace.why(e));}
       try{for(Class<?> x:c.getDeclaredClasses())left.add(x.getName());}catch(Throwable e){k.put(s+" inner","cannot be listed, "+Trace.why(e));}
    }
    k.note(found+" classes found");
    k.put("StoreImageCompleteListener",Facts.yes(notice));k.note("Reports a finished save: "+Facts.yes(notice)+(notice?"":", as on the a7"));
    for(String m:new String[]{"setStoreImageCompleteListener","native_cancelAutoPictureReview","setPreviewStartListener"}){
       boolean is=camera.contains(m+"(");k.put("has "+m,Facts.yes(is));k.note(m+": "+Facts.yes(is));
    }
 }
}
