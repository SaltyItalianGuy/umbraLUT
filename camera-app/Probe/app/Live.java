// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.util.concurrent.Callable;

/** What the tests with live view share. No photo is asked for, so nothing is promised. L1, L7 and L8 open the camera themselves, the
    others share one opening. */
abstract class Live extends Test {
 private final String decides,freeze;private final boolean batch;
 /** batch: the owner only has to watch and answer, not to turn or set anything. */
 Live(String id,String title,int seconds,boolean batch,String decides,String freeze,String... needs){
    super(id,title,'C',LIVE,0,seconds,needs);this.batch=batch;this.decides=decides;this.freeze=freeze;
 }
 String decides(){return decides;}
 String freeze(){return freeze;}
 boolean batch(){return batch;}
 /** The live view stops and starts again. Gives the time until Sony says that it runs, or -1. */
 static long again(Kit k,final Shot s)throws Exception{
    k.step("stopPreview");s.on(new Callable<Object>(){public Object call(){s.cam.stopPreview();return null;}});k.sleep(300);
    k.step("startPreview");s.on(new Callable<Object>(){public Object call(){s.live();return null;}});
    return s.started(5000)?s.previewMs():-1;
 }
}
