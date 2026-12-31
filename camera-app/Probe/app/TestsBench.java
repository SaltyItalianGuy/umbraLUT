// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;

/** B, the bench: processor and normal memory. B6 needs what B5 found, and so on. B0 is last, because the camera may fall asleep in it. */
final class TestsBench {
 static final Test[] ALL={new BenchCache(),new BenchCalls(),new BenchBytes(),new BenchSame(),new BenchLoops(),new BenchColumns(),new BenchTable(),
   new BenchThreads(),new BenchSettings(),new BenchCard(),new BenchGive(),new BenchJava(),new BenchRaw(),new BenchIdle()};
 private TestsBench(){}
}
