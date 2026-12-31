// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;

/** B0: whether the camera stays awake on request while no camera is open. The last of its part, because it may let the camera fall asleep. */
final class BenchIdle extends Measure {
 private static final int WAIT=75;
 /** The camera's sleep comes after 60 s. A pause before this was the owner. */
 private static final int SLEEP=50000;
 private volatile boolean paused;
 BenchIdle(){super("B0","Staying awake",'M',WAIT);}
 String decides(){return "Whether a test may take longer than 45 seconds without a press. Do not touch the camera for "+WAIT+" seconds.";}
 int cores(){return THREE;}
 void measure(Kit k)throws Throwable{
    paused=false;k.step("waiting, a sleeping camera is an answer here");
    long start=Shooter.now(),last=start,gap=0;
    try{
       for(int i=1;i<=WAIT;i++){
          k.sleep(1000);long now=Shooter.now();gap=Math.max(gap,now-last);last=now;
          if(i%15==0)k.note(i+" of "+WAIT+" seconds");
       }
    }catch(Stopped e){
       // The sleep of the camera is an answer, so the test must not be offered again. paused() comes a little later than the stop.
       long at=Shooter.now()-start;for(int i=0;i<40&&!paused&&at>=SLEEP;i++)Guard.nap(100);
       if(paused&&at>=SLEEP)throw new Fail("The camera fell asleep after "+at/1000+" s");
       throw e;
    }
    k.put("longest gap between two seconds","ms "+gap);k.need(gap<5000,"The camera stood still for "+gap/1000+" s");k.note("Awake for "+WAIT+" seconds");
 }
 void paused(Kit k){paused=true;}
}
