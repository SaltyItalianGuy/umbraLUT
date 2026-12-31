// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.alder.intercept;

import android.content.*;
import android.graphics.*;
import android.graphics.drawable.BitmapDrawable;
import android.os.*;
import android.util.Log;
import android.view.View;
import android.widget.*;
import com.sony.scalar.hardware.CameraEx;
import com.sony.scalar.meta.Histogram;

/** Puts a test picture where the live view would be and feeds readings on request:
 * am broadcast -a alder.sim --es scene PATH --ei n 1 --ei d 250 --ei f 280 --ei auto 1600 --es mode manual-exposure --ei dial 3 --ei turn 525 --ei times 5 --ez busy true --ei ev 2 --ei bat 70 --es look NAME --ez full true
 * For closing and for the second process, also while no camera is open:
 * --ei way 2 changes the shooting mode (0 JPEG, 1 RAW + JPEG, 2 RAW-LUT) as closing the menu does, with --ez menu true the menu stays open instead,
 * --ez leave true is the bin, --ez state true writes a line to logcat, tag SIM. A7PROBE/NOSETUP on the card skips the first-time setup. */
public class SimMain extends Main {
 protected Class<?> twin(){return SimAgain.class;}
 boolean simulated(){return true;}
 {CardCheck.FULL=1;}
 /** A7PROBE/WHOLE: one photo at a time through Whole, with the size in A7PROBE/FRAME. */
 {if(new java.io.File(Environment.getExternalStorageDirectory(),"A7PROBE/WHOLE").exists()){Shooter.whole=true;simple=true;}}
 private ImageView scene;
 private final BroadcastReceiver in=new BroadcastReceiver(){public void onReceive(Context c,Intent i){
   CameraEx x=CameraEx.live;
   if(i.hasExtra("stall"))SystemClock.sleep(i.getIntExtra("stall",0));
   if(i.hasExtra("room"))PackedLut.roomForTest=i.getIntExtra("room",0);
   if(i.hasExtra("way"))way(i.getIntExtra("way",0),i.getBooleanExtra("menu",false));
   if(i.hasExtra("state"))state("STATE");
   if(i.hasExtra("leave"))onBackPressed();
   if(i.hasExtra("scene"))show(i.getStringExtra("scene"));
   if(x!=null){
     if(i.hasExtra("n")){CameraEx.ShutterSpeedInfo s=new CameraEx.ShutterSpeedInfo();s.currentShutterSpeed_n=i.getIntExtra("n",1);s.currentShutterSpeed_d=i.getIntExtra("d",1);x.shutter.onShutterSpeedChange(s,x);}
     if(i.hasExtra("f")){CameraEx.ApertureInfo a=new CameraEx.ApertureInfo();a.currentAperture=i.getIntExtra("f",0);x.aperture.onApertureChange(a,x);}
     if(i.hasExtra("auto"))x.iso.onChanged(i.getIntExtra("auto",0),x);
     if(i.hasExtra("mode")){x.scene(i.getStringExtra("mode"));press(572);}
     if(i.hasExtra("dial")){com.sony.scalar.sysutil.ScalarInput.dial=i.getIntExtra("dial",0);press(620);}
     
     if(i.hasExtra("turn"))for(int k=i.getIntExtra("times",1);k>0;k--)press(i.getIntExtra("turn",0));
     if(i.hasExtra("report"))if(log!=null)log.mark("REPORT calls="+CameraEx.calls+" compensation="+x.getNormalCamera().getParameters().getExposureCompensation()+" frames="+hud.frames()+" "+hud.describe());
     if(i.hasExtra("ev"))x.ev.onEVRange(i.getIntExtra("ev",0),x);
   }
   if(i.hasExtra("eye")){
     boolean v=i.getBooleanExtra("eye",false);
     scene.setPadding(0,v?26:0,0,0);
     com.sony.scalar.hardware.avio.DisplayManager.eye(v);
   }
   if(i.hasExtra("bat"))hud.setBattery(i.getIntExtra("bat",-1));
   if(i.hasExtra("look"))hud.setLook(i.getStringExtra("look"));
   if(i.hasExtra("full"))hud.setFull(i.getBooleanExtra("full",false));
   log.mark("Sim done");
 }};
 private void way(int to,boolean open){
   if(open)menu.toggle(settings());
   for(int k=0;k<3&&!settings().value(0).equals(About.MODES[to]);k++)settings().change(0,1);
   if(!open)planned();
 }
 /** rows is 0 until the looks are read. They have to fit the mode, see Leftover.rows(). */
 private void state(String what){
   Shooter s=shooter;
   Log.i("SIM",what+" pid="+android.os.Process.myPid()+" screen="+getClass().getSimpleName()+" mode="+(s==null?"none":s.plan+"")+" rows="+PackedLut.use+" armed="+(s!=null&&s.armed)+" one="+(s!=null&&s.single())+" photos="+(s==null?0:s.shots)+" waiting="+(s==null?0:s.waiting)+" processes"+Leftover.census(new java.io.File("/proc"),getPackageName()));
 }
 private void press(int scan){long t=SystemClock.uptimeMillis();for(int a=0;a<2;a++)dispatchKeyEvent(new android.view.KeyEvent(t,t,a,0,0,0,0,scan));}
  byte[] front()throws java.io.IOException{
   java.io.File f=new java.io.File(Environment.getExternalStorageDirectory(),"A7PROBE/LOWMEM");Spare.less=0;
   if(f.exists())Spare.less=Math.max(0,Spare.room()-(int)f.length());return super.front();
 }
 protected void waits(){if(new java.io.File(Environment.getExternalStorageDirectory(),"A7PROBE/SLOWLOOKS").exists())SystemClock.sleep(4000);}
 protected void backdrop(FrameLayout root){
   root.setBackgroundColor(Color.BLACK);
   scene=new ImageView(this);scene.setScaleType(ImageView.ScaleType.FIT_START);scene.setBackgroundColor(Color.BLACK);
   root.addView(scene,new FrameLayout.LayoutParams(-1,-1));
 }
 private void show(String path){
   Bitmap b=BitmapFactory.decodeFile(path);
   scene.setImageDrawable(new BitmapDrawable(getResources(),b));
   short[] y=new short[256];int w=b.getWidth(),h=b.getHeight();int[] row=new int[w];
   for(int j=0;j<h;j+=4){b.getPixels(row,0,w,0,j,w,1);for(int k=0;k<w;k+=4){int v=row[k];y[(54*(v>>16&255)+183*(v>>8&255)+19*(v&255))>>8]++;}}
   Histogram g=new Histogram();g.Y=y;final CameraEx.AnalizedData d=new CameraEx.AnalizedData();d.hist=g;
   new Handler().postDelayed(new Runnable(){public void run(){CameraEx x=CameraEx.live;if(x!=null&&x.graph!=null)x.graph.onAnalizedData(d,x);}},400);
 }
 protected void onCreate(Bundle b){
   if(new java.io.File(Environment.getExternalStorageDirectory(),"A7PROBE/NOSETUP").exists())getSharedPreferences("alder",MODE_PRIVATE).edit().putBoolean("setup",true).commit();
   super.onCreate(b);registerReceiver(in,new IntentFilter("alder.sim"));state("CREATED");
 }
 protected void onDestroy(){state("DESTROYED");unregisterReceiver(in);super.onDestroy();}
}
