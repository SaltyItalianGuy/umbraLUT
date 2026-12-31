// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;

/** The owner left the test, or the camera took the screen away. The test may run again. */
final class Stopped extends Exception {
 Stopped(){super("Stopped");}
}