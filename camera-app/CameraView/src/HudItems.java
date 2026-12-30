// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.alder.view;

import android.content.*;

/** What can be switched on and off, one by one. The choices survive a restart. */
public final class HudItems implements HudMenu.Rows {
 public static final int LOOK=0,BATTERY=1,GRID=2,SHUTTER=3,APERTURE=4,ISO=5,METER=6,HISTOGRAM=7,WAIT=8,BELOW=9,COUNT=10;
 static final String[] KEYS={"look","battery","grid","shutter","aperture","iso","meter","histogram","wait","below"};
 static final String[] NAMES={"Film look name","Battery","Grid","Shutter speed","Aperture","ISO","Exposure meter","Histogram","Wait, all saved","Values below"};
 private final SharedPreferences store;
 private HudView hud;
 private final boolean[] on=new boolean[COUNT];
 public HudItems(Context c){
   store=c.getSharedPreferences("camera_view",Context.MODE_PRIVATE);
   for(int i=0;i<COUNT;i++)on[i]=store.getBoolean(KEYS[i],true);
 }
 void attach(HudView v){hud=v;}
 public int first(){return 0;}
 public boolean picks(){return false;}
 public void at(int row){}
 public String title(){return "Screen";}
 public int count(){return COUNT;}
 public String name(int row){return NAMES[row];}
 public String value(int row){return on[row]?"ON":"OFF";}
 public boolean lit(int row){return on[row];}
 public boolean changes(int row){return true;}
 public void change(int row,int by){set(row,!on[row]);if(hud!=null)hud.itemsChanged();}
 public boolean on(int item){return on[item];}
 public void set(int item,boolean value){
   on[item]=value;store.edit().putBoolean(KEYS[item],value).commit();
 }
}
