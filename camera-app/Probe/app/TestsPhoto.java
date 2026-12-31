// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
/** P, one photo each, then G and X, the riskiest at the end. */
final class TestsPhoto {
 static final Test[] ALL={new PhotoPlain(),new PhotoMap(),new PhotoLook(),new PhotoTime(),new PhotoReview(),
   new PhotoSize(PhotoSize.CROP),new PhotoSize(PhotoSize.MEDIUM),new PhotoSize(PhotoSize.WIDE)};
 private TestsPhoto(){}
}
