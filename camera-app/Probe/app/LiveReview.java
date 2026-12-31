// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.util.concurrent.Callable;

/** L6. The call that ends Sony's review of a photo, while there is no photo and nothing is held. */
final class LiveReview extends Live {
 LiveReview(){super("L6","End a review, without a photo",15,true,"Whether P5 may use this call after a photo.","A new call. Then: battery out.","L1");}
 void run(Kit k)throws Throwable{
    final Shot s=Shot.kept(k,false);
    k.step("end review");s.on(new Callable<Object>(){public Object call()throws Exception{s.endReview();return null;}});
    k.sleep(1500);s.settings();
    k.need(k.yes("Move the camera. Does the live view behind this text still move?"),"The live view stands still");
 }
}
