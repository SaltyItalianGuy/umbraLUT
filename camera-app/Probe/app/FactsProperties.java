// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.util.Arrays;

/** F2: what the camera's own software knows about its dials and its zoom. Each one is asked for in the only way that is known to work. */
final class FactsProperties extends Test {
 FactsProperties(){super("F2","Dials and zoom",'R',FACTS,0,2);}
 String decides(){return "Which dials and which zoom lever a port to this camera has to know.";}
 void run(Kit k)throws Throwable{
    for(String n:new String[]{"device.zoom.lever","ui.mf.operation","ui.preview.magnification"})show(k,"getInt",n);
    show(k,"getIntArray","input.mode.sw.mode.list");
 }
 private static void show(Kit k,String get,String key){
    String s;
    try{Object v=Shooter.cls("com.sony.scalar.sysutil.ScalarProperties").getMethod(get,String.class).invoke(null,key);s=v instanceof int[]?Arrays.toString((int[])v):String.valueOf(v);}
    catch(Throwable e){s="not there, "+Trace.why(e);}
    k.put(key,s);k.note(key+": "+s);
 }
}
