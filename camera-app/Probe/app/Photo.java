// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.util.TreeMap;

/** What the tests with a photo share: open the camera, look at the settings, take the photo, close the camera. Each test runs in a
    process of its own. */
abstract class Photo extends Test {
 private final String decides,freeze;
 Photo(String id,String title,char risk,int photos,int seconds,String decides,String freeze,String... needs){
    super(id,title,risk,ONE,photos,seconds,needs);this.decides=decides;this.freeze=freeze;
 }
 String decides(){return decides;}
 String freeze(){return freeze;}
 /** Before the camera opens. */
 void prepare(Kit k)throws Throwable{}
 /** With live view. Takes the photos. */
 abstract void shoot(Kit k,Shot s)throws Throwable;
 /** After the camera has closed, also after an error. */
 void clean(){}
 /** Whether the settings of the camera suit the test. Null: they do. Otherwise what the owner should do. Not asked in the simulation,
     which has sizes of its own. */
 String wants(Kit k,TreeMap<String,String> now)throws Stopped{
    return size(now).equals("6000x4000")?null:"This test needs JPEG size L and 3:2. The camera now has "+size(now)+". Set it, then start the test again.";
 }
 static String size(TreeMap<String,String> now){String s=now.get("picture-size");return s==null?"an unknown size":s;}
 final void run(final Kit k)throws Throwable{
    // The one new call of L2 is only used once L2 has shown that it works.
    final boolean listen=risk!='S'&&new Plan(Plan.tests(true),k.journal.read()).of("L2").state==Plan.State.PASS;
    try{
       prepare(k);
       Shot.alone(k,listen,new Shot.Use(){public void run(Shot s)throws Throwable{
          TreeMap<String,String> now=s.settings();for(String x:now.keySet())if(x.startsWith("picture-")||x.startsWith("image-")||x.startsWith("jpeg-quality")||x.contains("apsc"))k.put(x,now.get(x));
          String no=Mapped.simulated()?null:wants(k,now);if(no!=null)s.later(no);
          if(listen)s.started(3000);else k.sleep(1500);
          shoot(k,s);
       }});
    }finally{clean();}
 }
}