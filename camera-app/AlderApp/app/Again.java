// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.alder.intercept;

/** The same screen in a second process, see AndroidManifest.xml. RAW needs another memory layout, and inside one running app
    the live view did not start with it (0.4, 2 of 2), while a new start of the app worked. So the app starts itself anew. This process is
    only for one session: left behind, it kept memory that the next RAW needed (LITTLE MEMORY in 0.19.1). */
public final class Again extends Main {
 protected Class<?> twin(){return Main.class;}
 protected boolean second(){return true;}
}
