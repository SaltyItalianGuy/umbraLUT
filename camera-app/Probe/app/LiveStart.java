// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.util.concurrent.Callable;

/** L2. Sony tells when the live view has started. */
final class LiveStart extends Live {
 LiveStart(){super("L2","When the live view is back",25,true,"Whether the camera tells when its live view runs. P5 measures with it.","A new call. Little risk, others have used it on an a7.","L1");}
 void run(Kit k)throws Throwable{
    final Shot s=Shot.kept(k,false);
    k.step("listen");s.on(new Callable<Object>(){public Object call()throws Exception{s.listen();return null;}});
    long[] ms=new long[3];
    for(int i=0;i<3;i++){int before=s.previews;ms[i]=again(k,s);k.put("start_ms "+(i+1),ms[i]+" answers="+(s.previews-before));k.sleep(1000);}
    for(long x:ms)k.need(x>=0,"The camera did not tell that its live view runs");
 }
}
