// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;

/** One test. The four lists TestsFacts, TestsBench, TestsLive and TestsPhoto name them all. No Android classes in a constructor,
    because the lists are checked on the PC. */
abstract class Test {
 /** The processes, see AndroidManifest.xml. */
 static final String FACTS="facts",BENCH="bench",LIVE="live",ONE="one",SIX="six";
 /** Short and in capitals, F1. The journal knows the test by it, so it never changes. */
 final String id;
 final String title;
 /** One letter of Plan.RISKS: R reads, W also writes in UPROBE, M processor and memory, C opens the camera, S photo with known
     steps, N photo with one new step, X could freeze. */
 final char risk;
 /** The process it runs in. */
 final String stage;
 /** Photos it takes, and about how many seconds it needs. */
 final int photos,seconds;
 /** The tests that must have passed before. */
 final String[] needs;
 Test(String id,String title,char risk,String stage,int photos,int seconds,String... needs){
    this.id=id;this.title=title;this.risk=risk;this.stage=stage;this.photos=photos;this.seconds=seconds;this.needs=needs;
 }
 /** What the answer is good for, and what could freeze. Shown before the owner says yes. */
 abstract String decides();
 String freeze(){return "Nothing known.";}
 /** May run on every camera, not only on the a7. Only for R and W. */
 boolean any(){return true;}
 /** Part of "Run all without photos". */
 boolean batch(){return photos==0&&risk!='X';}
 /** On the stage's own thread. Fail when the answer is wrong, Stopped when the owner left. Anything else thrown is an error of the app. */
 abstract void run(Kit k)throws Throwable;
 /** The camera takes the screen away while this test runs. On the screen's thread, after PAUSE is in the journal. */
 void paused(Kit k){}
}