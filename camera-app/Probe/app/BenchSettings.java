// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import android.content.SharedPreferences;

/** B9: what it costs to keep four settings, as the side bar does when it closes. */
final class BenchSettings extends Measure {
 private static final int TIMES=20,FILE=8<<20;
 private static final String[] NAMES={"commit, card idle","apply, card idle","commit while a file is written","apply while a file is written"};
 BenchSettings(){super("B9","Keeping settings",'W',30);}
 int cores(){return THREE;}
 String decides(){return "Whether the side bar may keep its settings on the thread that hears the button.";}
 void measure(final Kit k)throws Throwable{
    final CardFiles c=new CardFiles(k,FILE);final SharedPreferences s=k.screen.getSharedPreferences("bench",0);
    final boolean[] over=new boolean[1];final Throwable[] bad=new Throwable[1];Thread w=null;
    try{
       Times t=new Times(NAMES.length);
       keep(k,s,t,0);
       w=new Thread("ProbeCard"){public void run(){try{
          Bench.cores(THREE);java.io.File f=c.next();
          for(;;){synchronized(over){if(over[0])return;}c.write(f,FILE,1<<20);f.delete();}
       }catch(Throwable e){bad[0]=e;}}};
       w.start();Guard.nap(300);keep(k,s,t,2);
       for(int i=0;i<NAMES.length;i++){k.put(NAMES[i],t.text(i));k.note(NAMES[i]+": "+t.text(i));}
       if(bad[0]!=null)throw bad[0];
    }finally{
       synchronized(over){over[0]=true;}
       if(w!=null)w.join();
       s.edit().clear().commit();c.close();
    }
 }
 private void keep(Kit k,SharedPreferences s,Times t,int from)throws Exception{
    for(int n=0;n<TIMES;n++)for(int i=0;i<2;i++){
       int j=Times.order(n,i,2);pace(k);
       SharedPreferences.Editor e=s.edit().putInt("a",n).putInt("b",j).putBoolean("c",n%2==0).putString("d","look "+n);
       long at=System.nanoTime();boolean ok=true;if(j==0)ok=e.commit();else e.apply();
       t.add(from+j,System.nanoTime()-at);k.need(ok,"The settings were not kept");
       // What apply() left to do must not fall into the next measurement.
       if(j==1)s.edit().commit();
    }
 }
}
