// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import android.os.Build;

/** F1: which camera this is. */
final class FactsBody extends Test {
 FactsBody(){super("F1","Camera and versions",'R',FACTS,0,2);}
 String decides(){return "Whether this is the camera that the other tests are for.";}
 void run(Kit k)throws Throwable{
    String model=Body.model(),memory=Body.property("device.memory"),pixels=Body.property("mem.rawimage.size.in.mega.pixel");
    k.put("model",model);
    for(String n:new String[]{"PROP_VERSION_PLATFORM","PROP_VERSION_FIRMWARE"})k.put(n,Body.named(n));
    k.put("device.memory",memory);k.put("mem.rawimage.size.in.mega.pixel",pixels);
    k.put("Build","model="+Build.MODEL+" maker="+Build.MANUFACTURER+" device="+Build.DEVICE+" android="+Build.VERSION.RELEASE+" api="+Build.VERSION.SDK_INT);
    k.note(model+", firmware "+Body.named("PROP_VERSION_FIRMWARE"));
    if(!Body.A7.equals(model))return;
    k.need(Build.VERSION.SDK_INT==10,"Android API "+Build.VERSION.SDK_INT+" instead of 10");
    k.need("ILDCSC_MUSASHI8Gb".equals(memory),"device.memory is "+memory);
    k.need("24".equals(pixels),"The size of a raw picture is "+pixels);
 }
}