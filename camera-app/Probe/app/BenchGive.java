// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;

/** B11: whether normal memory that the app gives back is free at once. */
final class BenchGive extends Measure {
 private static final int MB=18;
 BenchGive(){super("B11","Giving memory back",'M',10);}
 String decides(){return "Whether RAW-LUT can open again right after the old screen gave its rows back, or LITTLE MEMORY comes from there.";}
 void measure(Kit k)throws Throwable{
    int before=Spare.now()[0];
    k.need(Spare.room()>=MB,"The app may only take "+Spare.room()+" MB now, so this was not tried");
    long p=memory(k,MB<<20);int taken=Spare.now()[0];PackedLut.drop(p);
    StringBuilder s=new StringBuilder("Free kB before "+before+", with it "+taken);int now=0;
    for(int ms:new int[]{0,50,450}){k.sleep(ms);now=Spare.now()[0];s.append(", ").append(ms).append(" ms later ").append(now);}
    k.put("memory",s);k.note(s.toString());
    k.need(now-taken>(MB-2)*1024,"Only "+(now-taken)/1024+" of "+MB+" MB came back");
 }
}
