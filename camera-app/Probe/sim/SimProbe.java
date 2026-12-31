// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import android.app.Application;
import android.content.*;
import android.os.*;
import android.view.KeyEvent;

/** Presses the camera's buttons on request, in whichever process has the screen, and prints the screen's text under the tag PROBE:
 * am broadcast -a probe.sim --ei scan 108 --ei times 3 --ei hold 3500 --ez screen true --ez crash true
 * Scan codes: 103 up, 108 down, 232 centre, 514 MENU, 595 bin, 634 and 635 the control wheel. crash: an error on the screen's thread. */
public final class SimProbe extends Application {
 public void onCreate(){
   super.onCreate();
   registerReceiver(new BroadcastReceiver(){public void onReceive(Context c,Intent i){
     final ProbeScreen s=ProbeScreen.front;if(s==null)return;
     final int code=i.getIntExtra("scan",0),hold=i.getIntExtra("hold",0);
     if(code!=0)for(int n=i.getIntExtra("times",1);n>0;n--){
       press(s,code,KeyEvent.ACTION_DOWN);
       if(hold==0)press(s,code,KeyEvent.ACTION_UP);else s.ui.postDelayed(new Runnable(){public void run(){press(s,code,KeyEvent.ACTION_UP);}},hold);
     }
     if(i.hasExtra("screen"))s.ui.postDelayed(new Runnable(){public void run(){android.util.Log.i("PROBE",s.text());}},200);
     if(i.hasExtra("crash"))s.ui.post(new Runnable(){public void run(){throw new IllegalStateException("made by the simulation");}});
   }},new IntentFilter("probe.sim"));
 }
 private static void press(ProbeScreen s,int scan,int action){long t=SystemClock.uptimeMillis();s.dispatchKeyEvent(new KeyEvent(t,t,action,0,0,0,0,scan));}
}
