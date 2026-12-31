// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
/** L8. Closes the camera and opens it again three times with the same memory table, in one process. */
final class LiveAgain extends Live {
 LiveAgain(){super("L8","Open three times",25,true,"Whether umbraLUT may simply try again after an error.","Low to medium. Then: battery out.","L1");}
 void run(final Kit k)throws Throwable{
    for(int i=1;i<=3;i++){
       long t=Shooter.now();final long[] open=new long[1];
       Shot.alone(k,false,new Shot.Use(){public void run(Shot s)throws Throwable{open[0]=Shooter.now();k.sleep(2000);}});
       k.put("time "+i,"open_ms="+(open[0]-t)+" close_ms="+(Shooter.now()-open[0]-2000));k.sleep(500);
    }
 }
}
