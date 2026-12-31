// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
/** P1. The control for all others: develop, read the properties, save. */
final class PhotoPlain extends Photo {
 PhotoPlain(){super("P1","One plain photo",'S',1,60,"Whether the probe's way to take a photo works. All other photos need it.","Nothing new. umbraLUT does the same for one photo at a time.");}
 void shoot(Kit k,Shot s)throws Throwable{
    s.photo("untouched",null);
    k.need((Chip.USUAL+" even=true").equals(s.layout),"Another layout: "+s.layout);
 }
}
