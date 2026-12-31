// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.util.*;

/** L1. The way umbraLUT opens and closes the camera, with the time of each step and the settings of the camera. */
final class LiveOpen extends Live {
 LiveOpen(){super("L1","Open, live view, close",15,true,"Whether the camera opens and closes as in umbraLUT. All other tests with the camera need it.","Opening has hung once, in Probe 0.79. Then: battery out.");}
 void run(final Kit k)throws Throwable{
    final long[] at=new long[1];
    Shot.alone(k,false,new Shot.Use(){public void run(Shot s)throws Throwable{
       k.sleep(5000);
       TreeMap<String,String> all=s.settings();for(Map.Entry<String,String> e:all.entrySet())k.put("p "+e.getKey(),e.getValue());
       k.put("settings",all.size());k.need(!all.isEmpty(),"The camera gave no settings");
       k.need(k.yes("Do you see the live view behind this text?"),"No live view");at[0]=Shooter.now();
    }});
    k.put("close_ms",Shooter.now()-at[0]);
 }
}
