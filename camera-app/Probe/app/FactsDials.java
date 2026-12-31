// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.lang.reflect.Method;

/** F18: which dials and buttons the camera says it has, and where they stand. */
final class FactsDials extends Test {
 private static final int[] CODES={516,521,524,527,572,597,620,633,647};
 private static final String[] NAMES={"half press","control wheel","dial 1","dial 2","mode dial","focus mode dial","compensation dial","dial 3","lens ring"};
 FactsDials(){super("F18","Dials that exist",'R',FACTS,0,2);}
 String decides(){return "Which wheel can do what on this camera.";}
 void run(Kit k)throws Throwable{
    k.step("getKeyStatus");
    Method m;
    try{m=Shooter.cls("com.sony.scalar.sysutil.ScalarInput").getMethod("getKeyStatus",Integer.TYPE);}
    catch(Throwable e){k.put("getKeyStatus","not there, "+Trace.why(e));k.note("The camera cannot be asked");return;}
    StringBuilder s=new StringBuilder();
    for(int i=0;i<CODES.length;i++){
       k.check();String key=CODES[i]+" "+NAMES[i];
       try{
          Object o=m.invoke(null,CODES[i]);if(o==null){k.put(key,"no answer");continue;}
          int valid=o.getClass().getField("valid").getInt(o),status=o.getClass().getField("status").getInt(o);
          k.put(key,"valid="+valid+" status="+status);if(valid==1)s.append(s.length()>0?", ":"").append(NAMES[i]);
       }catch(Throwable e){k.put(key,Trace.why(e));}
    }
    k.note("Has: "+(s.length()==0?"nothing it would name":s));
 }
}
