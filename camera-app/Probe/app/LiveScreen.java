// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.util.*;

/** L5. Sizes of the screen and the finder, and how long the change between them takes. Only asks. */
final class LiveScreen extends Live {
 private static final String MANAGER=Shooter.HW+"avio.DisplayManager";
 private static final int MOST=40000,EVERY=20;private static final long CALM=700;
 LiveScreen(){super("L5","Screen and finder",45,false,"Where umbraLUT may draw on the screen and in the finder.","Nothing known. umbraLUT asks the same.","L1");}
 void run(final Kit k)throws Throwable{
    Shot.kept(k,false);
    // On the screen's thread, as in umbraLUT.
    final List<Object[]> seen=Collections.synchronizedList(new ArrayList<Object[]>());final boolean[] end=new boolean[1];
    k.screen.ui.post(new Runnable(){Object display;String last="";public void run(){
       try{
          if(end[0]){if(display!=null)Shooter.call(display,"finish");return;}
          if(display==null)display=Shooter.cls(MANAGER).newInstance();
          String s=state(display);if(!s.equals(last)){last=s;seen.add(new Object[]{Shooter.now(),s});}
          k.screen.ui.postDelayed(this,EVERY);
       }catch(Throwable e){seen.add(new Object[]{Shooter.now(),"error "+Trace.why(e)});}
    }});
    k.note("Look into the finder, then take the camera away from your eye. Do this three times, slowly.");
    try{for(long t=Shooter.now();Shooter.now()-t<MOST;)k.sleep(500);}finally{end[0]=true;}
    Object[][] all;synchronized(seen){all=seen.toArray(new Object[0][]);}
    long first=0,before=0;int changes=0,sets=0;HashSet<String> states=new HashSet<String>();
    for(Object[] x:all){
       long t=(Long)x[0];if(states.add((String)x[1]))k.put("display",x[1]);
       if(t-before>CALM){if(before>first)k.put("settled_ms",before-first+" steps="+changes);first=t;changes=0;sets++;}
       before=t;changes++;
    }
    if(before>first)k.put("settled_ms",before-first+" steps="+changes);
    k.put("changes",sets-1);
    for(String s:states)k.need(!s.startsWith("error"),s);
    k.need(states.size()>1,"No change between screen and finder was seen");
 }
 private static String state(Object d)throws Exception{
    Object r=Shooter.call(d,"getDisplayedVideoRect"),device=Shooter.call(d,"getActiveDevice"),i=d.getClass().getMethod("getDeviceInfo",String.class).invoke(d,device);
    return device+" size="+number(i,"res_w")+"x"+number(i,"res_h")+" shape="+number(i,"aspect")+" picture="+number(r,"pxLeft")+","+number(r,"pxTop")+","+number(r,"pxRight")+","+number(r,"pxBottom");
 }
 private static String number(Object o,String field)throws Exception{return o==null?"?":""+o.getClass().getField(field).getInt(o);}
}
