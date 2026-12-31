// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import android.os.SystemClock;

/** The app as Umbra Test. It brings looks along for a card that has none. */
public class TestMain extends Main {
 private volatile boolean looked;
 protected Class<?> twin(){return TestAgain.class;}
 protected void before(Sd.Session card){
    try{
       if(card.root==null||!Builtin.none(card.root))return;
       notice("COPYING THE BUILT-IN LOOKS TO THE CARD");
       if(!Builtin.put(getAssets(),card,log,new Builtin.App(){public boolean ends(){return exiting();}}))return;
       getSharedPreferences("umbra",MODE_PRIVATE).edit().putString("look",Builtin.FIRST).commit();
       notice("THE BUILT-IN LOOKS ARE ON THE CARD NOW");
    }finally{looked=true;}
 }
 /** The camera waits for the copy. The watch runs already, and closes the app when the card hangs. */
 protected void opens(){
    if(looked)return;
    shooter.stage="Copying the built-in looks";while(!looked&&!exiting())SystemClock.sleep(10);
 }
}
