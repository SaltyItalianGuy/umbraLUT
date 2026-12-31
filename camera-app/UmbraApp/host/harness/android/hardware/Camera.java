// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package android.hardware;
import android.os.*;
import java.util.*;
/** Sony's normal camera object. Settings that were not touched in a set of parameters do not change anything. */
public class Camera {
 public static class Size{public int width=6000,height=4000;}
 public interface AutoFocusCallback{void onAutoFocus(boolean ok,Camera c);}
 public interface ErrorCallback{void onError(int code,Camera c);}
 public class Parameters {
    private final HashMap<String,String> all=new HashMap<String,String>(),touched=new HashMap<String,String>();
    public String get(String k){return all.get(k);}
    public int getInt(String k){return Integer.parseInt(all.get(k));}
    public void set(String k,String v){all.put(k,v);touched.put(k,v);}
    public void set(String k,int v){set(k,""+v);}
    public void remove(String k){all.remove(k);touched.remove(k);}
    public String getWhiteBalance(){return get("whitebalance");}
    public void setWhiteBalance(String v){set("whitebalance",v);}
    public List<String> getSupportedWhiteBalance(){return Arrays.asList(get("whitebalance-values").split(","));}
    public Size getPictureSize(){return new Size();}
    public String getFocusMode(){return get("focus-mode");}
    public String getSceneMode(){return get("scene-mode");}
    public void setPreviewFrameRate(int v){set("preview-frame-rate",v);}
 }
 private final HashMap<String,String> now=new HashMap<String,String>();private boolean gone;
 private final Handler events=new Handler(Looper.myLooper()!=null?Looper.myLooper():Looper.getMainLooper());
 public static Camera open(int id){return new Camera();}
 private void here(){if(gone)throw new RuntimeException("Method called after release()");}
 public synchronized Parameters getParameters(){here();Parameters p=new Parameters();p.all.putAll(now);return p;}
 public synchronized void setParameters(Parameters p){here();now.putAll(p.touched);}
 public synchronized void release(){gone=true;}
 public void setPreviewDisplay(android.view.SurfaceHolder h){here();}
 public void startPreview(){here();}
 public void stopPreview(){here();}
 public void autoFocus(final AutoFocusCallback c){here();events.postDelayed(new Runnable(){public void run(){c.onAutoFocus(true,Camera.this);}},60);}
 public void cancelAutoFocus(){here();}
 public void setErrorCallback(ErrorCallback c){here();}
}
