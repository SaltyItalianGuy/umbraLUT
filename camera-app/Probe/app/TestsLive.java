// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
/** L, live view, and D, chip memory. They open the camera and take no photo. */
final class TestsLive {
 static final Test[] ALL={new LiveOpen(),new LiveStart(),new LiveReports(),new LiveReview(),new LiveAgain(),new LiveDial(),new LiveScreen(),new LiveRefusal()};
 private TestsLive(){}
}
