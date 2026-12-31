// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
/** P5. Ends Sony's own review of the photo, so that the live view is back sooner. The second photo is the comparison, and shows that the
    camera goes on normally. */
final class PhotoReview extends Photo {
 PhotoReview(){super("P5","End the review early",'N',2,90,"Whether umbraLUT can be ready sooner after each photo. Auto Review in the menu must be on, 2 s or more.",
    "The call was only tried without a photo until now.","P1","L2","L6");}
 void shoot(Kit k,Shot s)throws Throwable{
    s.endReview=true;s.photo("review ended by the app",null);long with=s.previewMs();
    s.endReview=false;k.check();s.photo("review left alone",null);long without=s.previewMs();
    k.put("live_view_ms","ended="+with+" left alone="+without);
    k.need(with>=0,"The live view did not say that it is back");
    k.need(without<0||with+30<without,"Not sooner: "+with+" ms, left alone "+without+" ms. Is Auto Review on?");
 }
}
