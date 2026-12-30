// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.alder.intercept;

import android.hardware.Camera;
import java.io.*;
import java.util.*;

/** The look in the live view: Sony's colour matrix and gamma curve. One of these lives as long as the camera is open.
    The camera goes on reading a curve's memory while it is set, and maybe a moment longer. Giving that memory back
    early is the likely cause of the wild colours in 0.2, so all of it is kept until close(). */
final class NativeLook {
 private static final int[] NEUTRAL={1024,0,0,0,1024,0,0,0,1024};
 private final Object ex;private final Camera camera;private final Trace log;private final Class<?> ce;
 private final Map<Profile,Object> tables=new HashMap<Profile,Object>();
 private final List<Object> all=new ArrayList<Object>();
 private final Set<Profile> proven=new HashSet<Profile>();
 private boolean asked,gammas,matrices,gammaOn,matrixOn;
 private int[] start=NEUTRAL;
 /** Whether the camera hands back a curve while one is set. Learned the first time, because no paper says so. */
 private Boolean tells;
 Profile shown;
 NativeLook(Object ex,Camera camera,Trace log){this.ex=ex;this.camera=camera;this.log=log;ce=ex.getClass();}
 private Object mod(Camera.Parameters p)throws Exception{return ce.getMethod("createParametersModifier",Camera.Parameters.class).invoke(ex,p);}
 private int[] matrix()throws Exception{return (int[])Shooter.call(mod(camera.getParameters()),"getRGBMatrix");}
 private void matrix(int[] values)throws Exception{
    Camera.Parameters p=(Camera.Parameters)Shooter.call(ex,"createEmptyParameters");
    Object m=mod(p);
    m.getClass().getMethod("setRGBMatrix",int[].class).invoke(m,(Object)values);
    camera.setParameters(p);
 }
 private void gamma(Object g)throws Exception{ce.getMethod("setExtendedGammaTable",Shooter.cls(Shooter.EX+"$GammaTable")).invoke(ex,new Object[]{g});}
 private boolean flag(Object m,String name){
    try{Object v=Shooter.call(m,name);log.line(name+"="+v);return Boolean.TRUE.equals(v);}
    catch(Throwable e){log.line(name+" "+Trace.why(e));return false;}
 }
 private static byte[] bytes(Profile p){
    byte[] b=new byte[2048];
    for(int i=0;i<1024;i++){b[i*2]=(byte)p.g[i];b[i*2+1]=(byte)(p.g[i]>>8);}
    return b;
 }
 private static boolean whole(Object n){return Integer.valueOf(2048).equals(n)||Integer.valueOf(0).equals(n);}
 private static byte[] read(Object table)throws Exception{
    byte[] b=new byte[2048];Object n=table.getClass().getMethod("read",byte[].class).invoke(table,(Object)b);
    if(!whole(n))throw new IOException("Gamma read "+n);return b;
 }
 private Object table(Profile p)throws Exception{
    Object t=tables.get(p);if(t!=null)return t;
    t=Shooter.call(ex,"createGammaTable");all.add(t);
    int size=(Integer)Shooter.call(t,"getSize");if(size!=2048)throw new IOException("Unexpected gamma buffer size "+size);
    byte[] b=bytes(p);
    t.getClass().getMethod("setPictureEffectGammaForceOff",Boolean.TYPE).invoke(t,true);
    if(!whole(t.getClass().getMethod("write",InputStream.class).invoke(t,new ByteArrayInputStream(b))))throw new IOException("Gamma write incomplete");
    if(!Arrays.equals(read(t),b))throw new IOException("Gamma readback mismatch");
    tables.put(p,t);return t;
 }
 static final String PLAIN="Setting Effect is OFF";
 /** Live View Display on Setting Effect OFF. A look on that live view froze the a7 (Probe 0.96). When it cannot be read, nothing is put on either. */
 private String plain(){
    try{Object v=Shooter.call(mod(camera.getParameters()),"getOVFPreviewMode");return Boolean.FALSE.equals(v)?null:Boolean.TRUE.equals(v)?PLAIN:"Setting Effect reads "+v;}
    catch(Throwable e){return "Setting Effect cannot be read, "+Trace.why(e);}
 }
 /** Puts a look on, also straight over another one. */
 String on(Profile p)throws Exception{
    String no=plain();if(no!=null){off();return no;}
    if(!asked){
       Object m=mod(camera.getParameters());
       gammas=flag(m,"isExtendedGammaTableSupported");matrices=flag(m,"isRGBMatrixSupported");
       int[] now=matrix();log.line("Initial matrix "+Arrays.toString(now));if(now!=null&&now.length==9)start=now.clone();
       asked=true;
    }
    shown=p;
    if(gammas)try{Object t=table(p);gammaOn=true;gamma(t);}
    catch(Throwable t){log.line("Gamma skipped "+Trace.why(t));if(gammaOn){gamma(null);gammaOn=false;}}
    if(matrices)try{
       matrixOn=true;matrix(p.m);
       if(!proven.contains(p)){
          int[] now=matrix();if(!Arrays.equals(now,p.m))throw new IOException("RGB readback differs "+Arrays.toString(now));
          proven.add(p);
          if(gammaOn&&tells==null){tells=told();log.line("Camera tells its curve="+tells);}
       }
    }catch(Throwable e){log.line("Matrix skipped "+Trace.why(e));matrix(start);matrixOn=false;}
    if(!gammaOn&&!matrixOn)shown=null;
    return gammaOn?matrixOn?"Gamma + matrix":"Gamma only":matrixOn?"Matrix only":"Unavailable";
 }
 private boolean told()throws Exception{
    Object g=Shooter.call(ex,"getExtendedGammaTable");if(g==null)return false;
    // The camera's own copy. It is kept like ours: whether it shares our memory is unknown.
    if(!all.contains(g))all.add(g);
    return true;
 }
 /** Takes the look off. False when the camera refused, and then no photo may be developed. */
 boolean off(){
    if(matrixOn)try{matrix(start);matrixOn=false;}catch(Throwable e){log.line("Matrix restore error "+Trace.why(e));}
    if(gammaOn)try{gamma(null);gammaOn=false;}catch(Throwable e){log.line("Gamma restore error "+Trace.why(e));}
    if(matrixOn||gammaOn)return false;
    shown=null;return true;
 }
 /** What is wrong with the look that should be on, or null. The curve's memory is quick to read, the rest takes about 40 ms. */
 String check(boolean full){
    Profile p=shown;if(p==null)return null;
    try{
       if(gammaOn){
          byte[] is=read(tables.get(p)),want=bytes(p);int n=0;for(int i=0;i<2048;i++)if(is[i]!=want[i])n++;
          if(n>0)return "curve memory changed in "+n+" of 2048 bytes";
       }
       if(!full)return null;
       if(matrixOn){int[] now=matrix();if(!Arrays.equals(now,p.m))return "matrix is "+Arrays.toString(now);}
       if(gammaOn&&Boolean.TRUE.equals(tells)&&all.size()<200&&!told())return "the camera has no curve any more";
       return null;
    }catch(Throwable e){return "check failed "+Trace.why(e);}
 }
 /** Before a repair: the next on() writes the curve into new memory. */
 void renew(){tables.remove(shown);}
 /** Off, and only then all memory back. */
 boolean close(){
    if(!off())return false;
    for(Object t:all)try{Shooter.call(t,"release");}catch(Throwable e){log.line("Release gamma "+Trace.why(e));}
    all.clear();tables.clear();return true;
 }
}
