// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import android.os.StatFs;
import java.util.List;

/** F10: where the app's private folder and the card lie, and how much room they have. */
final class FactsFolders extends Test {
 FactsFolders(){super("F10","Folders and space",'R',FACTS,0,2);}
 String decides(){return "Where a note about the owner's settings has to lie so that it survives the battery.";}
 void run(Kit k)throws Throwable{
    List<String> m=Facts.lines("/proc/mounts",80);if(m==null)k.put("mounts","cannot be read");
    for(String p:new String[]{"/data/data","/data","/system",k.card.root.getCanonicalPath()}){
       String[] a=Facts.mount(m,p);String s=a==null?"no line in mounts":a[2]+" at "+a[1]+" from "+a[0]+" options="+a[3];
       try{StatFs f=new StatFs(p);long b=f.getBlockSize();s+=" MB="+(b*f.getBlockCount()>>20)+" free MB="+(b*f.getAvailableBlocks()>>20);}catch(RuntimeException e){s+=" size not known";}
       k.put(p,s);if(!p.equals("/system"))k.note(p+": "+s);
    }
    boolean id=Sd.read("/proc/sys/kernel/random/boot_id")!=null;
    k.put("boot_id can be read",Facts.yes(id));k.note("Knows when it was started anew: "+Facts.yes(id));
 }
}
