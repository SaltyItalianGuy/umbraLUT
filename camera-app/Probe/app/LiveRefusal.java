// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.io.File;

/** L7. What the camera says when a setting takes several pictures for one photo, and whether it takes the app once that is off. */
final class LiveRefusal extends Live {
 private static final String NR="L7NR.TXT",HDR="L7HDR.TXT";
 LiveRefusal(){super("L7","Multi Frame NR and HDR",60,false,"Which settings umbraLUT has to switch off. Before the test: Multi Frame NR on, in the ISO menu. In a second run: HDR Auto. The app puts both back.","Little. umbraLUT does the same.","L1");}
 private static boolean on(String found,String name,String off){int i=found.indexOf(name+"=");return i>=0&&!found.startsWith(name+"="+off,i)&&!found.startsWith(name+"=?",i);}
 void run(final Kit k)throws Throwable{
    final String[] found=new String[2],said=new String[1];final boolean[] taken=new boolean[1];
    Shot.alone(k,false,new Shot.Use(){public void run(Shot s)throws Throwable{found[0]=s.found;said[0]=s.refused;taken[0]=s.taken;k.sleep(1000);}});
    boolean nr=on(found[0],"MultiShootNRMode","false"),hdr=on(found[0],"HDRMode","off");
    if(!nr&&!hdr){k.ask("Switch on Multi Frame NR in the ISO menu, or HDR Auto, then start this test again.");throw new Stopped();}
    k.put(nr&&hdr?"NR and HDR":nr?"NR":"HDR","refused="+(said[0]==null?"no":said[0])+" taken without="+taken[0]);
    // The next opening finds what the first one has put back.
    Shot.alone(k,false,new Shot.Use(){public void run(Shot s)throws Throwable{found[1]=s.found;}});
    k.put("before",found[0]);k.put("after",found[1]);
    k.need(found[0].equals(found[1]),"The settings are not the same as before. Check them in the menu");
    if(nr)new File(k.folder,NR).createNewFile();if(hdr)new File(k.folder,HDR).createNewFile();
    boolean a=new File(k.folder,NR).exists(),b=new File(k.folder,HDR).exists();
    if(!a||!b){k.ask("Good. Now switch that off, and "+(a?"HDR Auto":"Multi Frame NR")+" on. Then start this test again.");throw new Stopped();}
    k.ask("Done. Set Multi Frame NR and HDR as you like them.");
 }
}
