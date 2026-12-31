// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;

/** What the B tests share: a thread of their own that stays off core 0, which is Sony's, and a press in time when a test takes longer
    than it said. They use no image memory and call nothing of Sony's. */
abstract class Measure extends Test {
 /** Cores, one bit each: one of the two that do the look, both, all three with the one that hears the button, and that one alone. */
 static final int ONE=4,TWO=6,THREE=14,BUTTON=8;
 private static final int AWAKE=40000;
 private long until;
 Measure(String id,String title,char risk,int seconds,String... needs){super(id,title,risk,BENCH,0,seconds,needs);}
 String freeze(){return "The app could end by itself. The camera should go on.";}
 int cores(){return ONE;}
 abstract void measure(Kit k)throws Throwable;
 final void run(final Kit k)throws Throwable{
    // The stage has made sure that the camera stays awake for the seconds the test asked for.
    until=Shooter.now()+Math.min(seconds*1000,AWAKE);
    final Throwable[] bad=new Throwable[1];
    Thread t=new Thread("ProbeMeasure"){public void run(){
       try{int has=Bench.cores(cores());k.put("cores","asked "+cores()+" got "+has+", "+Spare.text());measure(k);}catch(Throwable e){bad[0]=e;}
    }};
    // Without a limit: nothing may still use the memory when the next test begins. The guard ends a thread that hangs.
    t.start();t.join();
    if(bad[0]!=null)throw bad[0];
 }
 /** Between two runs, never inside one. */
 final void pace(Kit k)throws Stopped{
    k.check();
    if(Shooter.now()>until){k.ask("This takes longer than planned. Press the centre button to go on.");until=Shooter.now()+AWAKE;}
 }
 /** Every result of the benchmark library below 0 is an error and no time. */
 static long good(long r,String what)throws Fail{if(r<0)throw new Fail(what+": "+Bench.error(r));return r;}
 static long memory(Kit k,int bytes)throws Exception{
    long p=Spare.take(bytes,k.log);k.need(p!=0,"The camera has too little free memory for "+(bytes>>20)+" MB more");return p;
 }
}
