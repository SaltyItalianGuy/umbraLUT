// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import android.os.Debug;
import java.lang.reflect.*;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicInteger;

/** L3. What asking for the settings costs, how often the camera reports by itself, and how much Java has to clean up meanwhile. */
final class LiveReports extends Live {
 private static final String[] NAMES={"ShutterSpeedChangeListener","ApertureChangeListener","AutoISOSensitivityListener","SettingChangedListener","ProgramLineRangeOverListener","PreviewAnalizeListener"};
 private static final int TIMES=20,WATCH=20000;
 LiveReports(){super("L3","Reports of the camera",35,true,"How often umbraLUT may ask the camera without slowing itself down.","Nothing known. umbraLUT does the same.","L1");}
 void run(Kit k)throws Throwable{
    final Shot s=Shot.kept(k,false);
    long[] ns=s.on(new Callable<long[]>(){public long[] call(){
       long[] r=new long[TIMES];for(int i=0;i<TIMES;i++){long t=System.nanoTime();s.cam.getParameters();r[i]=System.nanoTime()-t;}return r;
    }});
    k.put("getParameters_ms","median="+Crew.ms(Crew.median(ns))+" worst="+Crew.ms(Crew.worst(ns)));
    final AtomicInteger[] heard=new AtomicInteger[NAMES.length];
    k.step("listen");Debug.startAllocCounting();
    try{
       for(int i=0;i<NAMES.length;i++){heard[i]=new AtomicInteger();set(k,s,NAMES[i],heard[i]);}
       k.sleep(WATCH);
    }finally{
       int made=Debug.getGlobalAllocSize(),sweeps=Debug.getGlobalGcInvocationCount();Debug.stopAllocCounting();k.put("garbage_kB",made/1024+" clean ups="+sweeps);
       for(int i=0;i<NAMES.length;i++)if(heard[i]!=null){set(k,s,NAMES[i],null);k.put(NAMES[i],heard[i].get()+" in "+WATCH/1000+" s");}
    }
 }
 private static void set(Kit k,final Shot s,final String name,final AtomicInteger count){
    try{s.on(new Callable<Object>(){public Object call()throws Exception{
       Class<?> type=Shooter.cls(Shooter.EX+"$"+name);
       Object l=count==null?null:Proxy.newProxyInstance(LiveReports.class.getClassLoader(),new Class<?>[]{type},new InvocationHandler(){
          public Object invoke(Object o,Method m,Object[] a){if(m.getDeclaringClass()==Object.class)return Shooter.identity(o,m,a);count.incrementAndGet();return null;}
       });
       s.ex.getClass().getMethod("set"+name,type).invoke(s.ex,new Object[]{l});return null;
    }});}catch(Exception e){k.put(name,Trace.why(e));}
 }
}
