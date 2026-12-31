// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;

import android.hardware.Camera;
import java.util.*;

/**
 * The app opens with the camera's own settings. Anything that takes several photos for one press makes the a7 refuse
 * the app ("setShutterSequenceCallbackMode failed"). Seen with continuous shooting on 2026-12-25, taking the battery out
 * did not help and Single Shooting did. So drive mode and self-timer are changed while the app is open and put back on closing.
 * HDR and multi frame noise reduction are only changed when the camera refuses. That they can block it is a guess.
 */
final class OwnSettings {
 private final Object ex;private final Camera camera;private final Trace log;
 /** What has to go back, latest first: setter, type, value. */
 private final ArrayList<Object[]> back=new ArrayList<Object[]>();
 OwnSettings(Object ex,Camera camera,Trace log){this.ex=ex;this.camera=camera;this.log=log;}
 private Object mod(Camera.Parameters p)throws Exception{return ex.getClass().getMethod("createParametersModifier",Camera.Parameters.class).invoke(ex,p);}
 private Object get(String name)throws Exception{return Shooter.call(now!=null?now:mod(camera.getParameters()),"get"+name);}
 private void set(String name,Class<?> type,Object v)throws Exception{
    Camera.Parameters p=(Camera.Parameters)Shooter.call(ex,"createEmptyParameters");
    Object m=mod(p);m.getClass().getMethod("set"+name,type).invoke(m,v);
    camera.setParameters(p);
 }
 /** Asking the camera takes about 35 ms, and 0.6 did it for every single value: 0.4 s of every start. So it is asked once. */
 String all(){
    Camera.Parameters p;Object m;
    try{p=camera.getParameters();m=mod(p);}catch(Throwable e){return " unknown "+Trace.why(e);}
    StringBuilder s=new StringBuilder();
    for(String n:new String[]{"DriveMode","SelfTimer","BracketMode","BurstDriveSpeed","HDRMode","DROMode","MultiShootNRMode","LongExposureNR","PictureStorageFormat","PictureEffect","RemoteControlMode"})
       try{s.append(' ').append(n).append('=').append(Shooter.call(m,"get"+n));}catch(Throwable e){s.append(' ').append(n).append("=?");}
    try{Camera.Size z=p.getPictureSize();s.append(" size=").append(z.width).append('x').append(z.height).append(" focus=").append(p.getFocusMode());}catch(Throwable e){s.append(" size=?");}
    try{s.append(" SceneMode=").append(p.getSceneMode());}catch(Throwable e){s.append(" SceneMode=?");}
    return s.toString();
 }
 /** One answer for all of single(), and for a look at what an earlier run left. */
 private Object now;
 private void ask(){try{now=mod(camera.getParameters());}catch(Throwable e){now=null;}}
 /** Before the camera is asked for photos. */
 void single(){ask();want("DriveMode",String.class);want("SelfTimer",Integer.TYPE);now=null;}
 /** After a refusal. True when something was changed, so that asking again makes sense. */
 boolean plain(){return want("HDRMode",String.class)|want("MultiShootNRMode",Boolean.TYPE);}
 /** What the app needs while it is open. */
 private static Object ours(String name){return name.equals("DriveMode")?"single":name.equals("SelfTimer")?(Object)0:name.equals("HDRMode")?"off":(Object)false;}
 private boolean want(String name,Class<?> type){
    try{
       Object old=get(name),v=ours(name);
       if(old==null||old.equals(v))return false;
       back.add(0,new Object[]{name,type,old});note();
       set(name,type,v);
       log.mark("OWN "+name+" "+old+" to "+v);
       return true;
    }catch(Throwable e){log.mark("OWN "+name+" not changed "+Trace.why(e));return false;}
 }
 private static final String TEMP="color-temp",KEY="white2";
 /** Written down before anything is changed, for the case that the app never gets to put it back: the user's mode, then for each mode
     that was used its kelvin and shifts, then the ISO. */
 android.content.SharedPreferences store;private String mode;private final LinkedHashMap<String,int[]> kept=new LinkedHashMap<String,int[]>();private Integer iso;
 private void keep(){StringBuilder b=new StringBuilder(mode==null?"":mode);b.append(";").append(iso==null?"":iso);for(Map.Entry<String,int[]> e:kept.entrySet())b.append(";").append(e.getKey()).append(",").append(e.getValue()[0]).append(",").append(e.getValue()[1]).append(",").append(e.getValue()[2]);store.edit().putString(KEY,b.toString()).commit();}
 private static final String[] NUMBERS={"ColorTemperature","LightBalance","ColorCompensation"};
 private int[] numbers()throws Exception{Object m=mod(camera.getParameters());int[] r=new int[3];for(int i=0;i<3;i++)r[i]=(Integer)Shooter.call(m,"get"+NUMBERS[i]+"ForWhiteBalance");return r;}
 private void put(String v,int[] n)throws Exception{
    Camera.Parameters p=(Camera.Parameters)Shooter.call(ex,"createEmptyParameters");Object m=mod(p);p.setWhiteBalance(v);
    // Kelvin only counts for one mode.
    if(n!=null)for(int i=v.equals(TEMP)?0:1;i<3;i++)m.getClass().getMethod("set"+NUMBERS[i]+"ForWhiteBalance",Integer.TYPE).invoke(m,n[i]);
    camera.setParameters(p);
 }
 /** A preset without any fine tuning, or kelvin. False when the camera did not take it. The user's own fine tuning of it comes back later. */
 boolean white(String v,int kelvin){
    long t=Shooter.now();
    try{
       Camera.Parameters now=camera.getParameters();List<String> can=now.getSupportedWhiteBalance();
       if(can!=null&&!can.contains(v)){log.mark("WHITE "+v+" is not one of "+can);if(!simulated)return false;}
       if(mode==null){mode=now.getWhiteBalance();log.mark("WHITE own "+mode+" "+Arrays.toString(numbers())+" can be "+can);keep();}
       if(!kept.containsKey(v)){put(v,null);kept.put(v,numbers());keep();}
       int[] want={kelvin,0,0};put(v,want);int[] is=numbers();String m=camera.getParameters().getWhiteBalance();
       // Sony may take the numbers only once the mode is set.
       if(is[1]!=0||is[2]!=0||kelvin>0&&is[0]!=kelvin){put(v,want);is=numbers();}
       boolean ok=v.equals(m)&&is[1]==0&&is[2]==0&&(kelvin==0||is[0]==kelvin);
       log.mark("WHITE "+v+" "+kelvin+(ok?"":" REFUSED")+", now "+m+" "+Arrays.toString(is)+" own fine tuning "+Arrays.toString(kept.get(v))+" ms="+(Shooter.now()-t));return ok||simulated;
    }catch(Throwable e){log.mark("WHITE "+v+" not set "+Trace.why(e));return false;}
 }
 boolean simulated;
 boolean iso(int v){
    try{
       if(iso==null){iso=(Integer)get("ISOSensitivity");if(mode==null)mode=camera.getParameters().getWhiteBalance();keep();}
       set("ISOSensitivity",Integer.TYPE,v);Object is=get("ISOSensitivity");log.mark("ISO "+v+", now "+is+", own "+iso);return is.equals(v);
    }catch(Throwable e){log.mark("ISO "+v+" not set "+Trace.why(e));return false;}
 }
 /** What an earlier run could not put back. */
 void left(android.content.SharedPreferences s){
    store=s;String k=s.getString(KEY,null),o=s.getString(BACK,null);
    if(o!=null){
       log.mark("OWN left behind: "+o);
       try{for(String x:o.split(";")){String[] a=x.split(",",3);back.add(a[1].equals("S")?new Object[]{a[0],String.class,a[2]}:a[1].equals("I")?new Object[]{a[0],Integer.TYPE,Integer.valueOf(a[2])}:new Object[]{a[0],Boolean.TYPE,Boolean.valueOf(a[2])});}}catch(RuntimeException e){log.mark("OWN "+Trace.why(e));}
       ask();since(back,door);now=null;others();
       // Once is enough here too, see below.
       if(!back.isEmpty()){back.clear();note();}
    }
    if(k==null)return;log.mark("WHITE left behind: "+k);
    try{String[] a=k.split(";",-1);if(a[0].length()>0)mode=a[0];if(a[1].length()>0)iso=Integer.valueOf(a[1]);
       for(int i=2;i<a.length;i++){String[] b=a[i].split(",");kept.put(b[0],new int[]{Integer.parseInt(b[1]),Integer.parseInt(b[2]),Integer.parseInt(b[3])});}
    }catch(RuntimeException e){log.mark("WHITE "+Trace.why(e));}
    colours();
    // Once is enough. A second time could undo what the user has set since.
    store.edit().remove(KEY).commit();mode=null;iso=null;kept.clear();problem=false;
 }
 /** Sony has one kelvin number for all modes. Comparing it for the others kept the note alive, and the next start of 0.93 put old settings back. */
 private static boolean same(String v,int[] a,int[] b){return a[1]==b[1]&&a[2]==b[2]&&(!v.equals(TEMP)||a[0]==b[0]);}
 private static final String BACK="back";
 private void note(){if(store==null)return;
    StringBuilder b=new StringBuilder();for(Object[] x:back)b.append(b.length()==0?"":";").append(x[0]).append(",").append(x[1]==String.class?"S":x[1]==Integer.TYPE?"I":"B").append(",").append(x[2]);
    if(back.isEmpty())store.edit().remove(BACK).commit();else store.edit().putString(BACK,b.toString()).commit();
 }
 /** The camera, or a pretend one in the tests. */
 interface Door{void set(Object[] b)throws Exception;Object get(String name)throws Exception;void told(String s);}
 /** Takes out what the user has set anew since the last run: only what is still as the app had set it goes back. Sony's menu has drive mode
     and self-timer as one choice, so a new one of either counts for both. */
 static void since(List<Object[]> all,Door d){
    for(Iterator<Object[]> l=all.iterator();l.hasNext();){
       String name=(String)l.next()[0];
       for(String n:name.equals("DriveMode")||name.equals("SelfTimer")?new String[]{"DriveMode","SelfTimer"}:new String[]{name})
          try{Object is=d.get(n);if(is!=null&&!is.equals(ours(n))){d.told("OWN "+n+" is "+is+" by now, so "+name+" is left alone");l.remove();break;}}
          catch(Throwable e){d.told("OWN "+n+" not known "+Trace.why(e));}
    }
 }
 /** Puts settings back, in this order, and once more what the camera did not take. Returns what is still different then. */
 static ArrayList<Object[]> back(List<Object[]> all,Door d){
    ArrayList<Object[]> left=new ArrayList<Object[]>(all);
    for(int i=0;i<2&&!left.isEmpty();i++){
       for(Object[] b:left)try{d.set(b);}catch(Throwable e){d.told("OWN "+b[0]+" not put back to "+b[2]+" "+Trace.why(e));}
       for(Iterator<Object[]> l=left.iterator();l.hasNext();){
          Object[] b=l.next();
          try{Object is=d.get((String)b[0]);d.told("OWN "+b[0]+" back to "+b[2]+", now "+is);if(b[2].equals(is))l.remove();}
          catch(Throwable e){d.told("OWN "+b[0]+" not known "+Trace.why(e));}
       }
    }
    return left;
 }
 /** The drive mode, the self-timer or what plain() changed is not as the user had it. */
 boolean drive;
 private final Door door=new Door(){
    public void set(Object[] b)throws Exception{OwnSettings.this.set((String)b[0],(Class<?>)b[1],b[2]);}
    public Object get(String name)throws Exception{return OwnSettings.this.get(name);}
    public void told(String s){log.mark(s);}
 };
 /** What does not go back stays written down for the next start. */
 private void others(){
    ArrayList<Object[]> left=back(back,door);
    back.clear();back.addAll(left);drive=!left.isEmpty();note();
 }
 private void colours(){
    if(mode==null&&iso==null){kept.clear();return;}boolean ok=true;
    for(Map.Entry<String,int[]> e:kept.entrySet())try{put(e.getKey(),e.getValue());if(!same(e.getKey(),numbers(),e.getValue())){put(e.getKey(),e.getValue());int[] n=numbers();if(!same(e.getKey(),n,e.getValue())){ok=false;log.mark("WHITE "+e.getKey()+" is "+Arrays.toString(n)+" instead of "+Arrays.toString(e.getValue()));}}}catch(Throwable t){ok=false;log.mark("WHITE "+e.getKey()+" not put back "+Trace.why(t));}
    try{if(mode!=null){put(mode,null);String m=camera.getParameters().getWhiteBalance();log.mark("WHITE back to "+mode+", now "+m+" "+Arrays.toString(numbers()));ok&=mode.equals(m);}}catch(Throwable t){ok=false;log.mark("WHITE not put back "+Trace.why(t));}
    try{if(iso!=null){set("ISOSensitivity",Integer.TYPE,iso);Object i=get("ISOSensitivity");log.mark("ISO back to "+iso+", now "+i);ok&=iso.equals(i);}}catch(Throwable t){ok=false;log.mark("ISO not put back "+Trace.why(t));}
    if(ok){store.edit().remove(KEY).commit();mode=null;iso=null;kept.clear();}else problem=true;
 }
 /** Something of the user's could not be put back. */
 boolean problem;
 /** The user's own white balance again, while the app stays open. False when the camera did not take it. */
 boolean own(){problem=false;colours();return !problem;}
 /** What the user has set: Sony's name of the mode, and kelvin when it counts. */
 String mode()throws Exception{return mode!=null?mode:camera.getParameters().getWhiteBalance();}
 int kelvin()throws Exception{int[] k=kept.get(TEMP);return k!=null?k[0]:numbers()[0];}
 /** For the log, when live view runs. */
 void report(){log.line("OWN settings"+all());}
 /** Before the camera is released. */
 void restore(){
    colours();others();
 }
}
