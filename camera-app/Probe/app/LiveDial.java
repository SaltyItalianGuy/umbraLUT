// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import android.view.KeyEvent;
import cam.umbra.view.Wheels;
import java.util.concurrent.Callable;

/** L4. How long after the mode dial has turned the camera knows its new mode, while the app changes nothing. */
final class LiveDial extends Live {
 private static final int ENOUGH=6;private static final long MOST=60000;
 LiveDial(){super("L4","Mode dial",60,false,"Whether umbraLUT has to help the camera to notice the mode dial.","Nothing known.","L1");}
 void run(final Kit k)throws Throwable{
    final Shot s=Shot.kept(k,false);final long[] at=new long[2];
    k.keys(new Kit.Keys(){public boolean key(KeyEvent e){
       if(!Wheels.modeDial(e.getScanCode()))return false;
       if(e.getAction()==KeyEvent.ACTION_DOWN)synchronized(at){at[0]=Shooter.now();at[1]++;k.log.line("DIAL scan="+e.getScanCode());}
       return true;
    }});
    k.note("Turn the mode dial slowly through P, A, S and M, one step every 3 seconds.");
    int changes=0;String last=mode(s);k.put("mode",last);
    for(long end=Shooter.now()+MOST;changes<ENOUGH&&Shooter.now()<end;){
       k.sleep(10);String now=mode(s);if(now==null||now.equals(last))continue;
       long t;synchronized(at){t=at[0];}
       changes++;last=now;k.put("mode",now+" ms after the dial="+(t==0?"no sign of the dial":""+(Shooter.now()-t)));k.note(now);
    }
    k.keys(null);long turned;synchronized(at){turned=at[1];}
    if(turned==0&&changes==0)s.later("The dial was not turned. Start the test again.");
    k.put("changes",changes+" signs of the dial="+turned);
    k.need(changes>0,"The dial turned, but the mode of the camera did not change");
 }
 private static String mode(final Shot s)throws Exception{return s.on(new Callable<String>(){public String call(){return s.cam.getParameters().getSceneMode();}});}
}
