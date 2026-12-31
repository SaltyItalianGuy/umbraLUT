// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import android.content.pm.*;
import java.io.File;
import java.util.*;

/** F11: whether Sony's Picture Effect+ is installed and lets others read its memory tables. Says nothing about any other app. */
final class FactsOtherApp extends Test {
 FactsOtherApp(){super("F11","Picture Effect+",'R',FACTS,0,4);}
 String decides(){return "Another place for a memory table, if the camera has none of its own.";}
 void run(Kit k)throws Throwable{
    int n=0;
    for(PackageInfo i:k.screen.getPackageManager().getInstalledPackages(0)){
       // Its real name is not known, only what it is called.
       if(i.applicationInfo==null||!i.packageName.toLowerCase(Locale.US).contains("pictureeffect"))continue;
       n++;String dir=i.applicationInfo.nativeLibraryDir;String[] l=dir==null?null:new File(dir).list();
       k.put(i.packageName,"library folder can be read: "+Facts.yes(l!=null));k.note(i.packageName+", library folder can be read: "+Facts.yes(l!=null));
       if(l!=null){Arrays.sort(l);for(String s:l)k.put(s,"bytes="+new File(dir,s).length());}
    }
    k.put("installed",n);if(n==0)k.note("No app has pictureeffect in its name");
 }
}
