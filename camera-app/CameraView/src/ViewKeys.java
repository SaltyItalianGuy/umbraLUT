// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.view;

import android.view.KeyEvent;

/**
 * The buttons that belong to the camera view. handle() returns false for the rest, so the app keeps the shutter and the bin.
 * MENU opens the side bar on the looks, Fn on the camera settings. While the bar is closed the arrows, the centre and the
 * custom buttons are the camera's, because Sony's focus magnifier may sit on any of them. Only after the focus area was set
 * to the flexible spot do the arrows move that spot, until the centre or a half press.
 * Looks: up, down and the wheel only look at them, the centre takes one and closes the bar. Closing it in another way changes nothing.
 * The bar opens on the names of the lists, whichever button opened it. There left, right and the rear dial go to another list,
 * and in a list they change a value. The centre means OK and closes the bar, it never changes a setting.
 * Up, down and the wheel move. The front dial goes to another list from anywhere.
 */
public final class ViewKeys {
 /** What the app itself has to say about the lists. */
 public interface App {HudMenu.Rows settings();HudMenu.Rows looks();void spot(boolean moving);}
 private final HudMenu menu;
 private final App app;
 private CameraControls controls;
 private boolean spot,had;
 public ViewKeys(HudMenu menu,App app){this.menu=menu;this.app=app;}
 /** The controls of the open camera, or null while there is none. */
 public void use(CameraControls c){controls=c;if(c==null){spot(false);menu.close();}}
 private void spot(boolean v){if(v!=spot){spot=v;app.spot(v);}}
 private static boolean either(KeyEvent e,int sony,int android){return e.getScanCode()==sony||e.getKeyCode()==android;}
 public boolean handle(KeyEvent e){
   int code=Wheels.wheel(e.getScanCode())>=0||Wheels.modeDial(e.getScanCode())||e.getScanCode()==620?e.getScanCode():e.getKeyCode();
   boolean down=e.getAction()==KeyEvent.ACTION_DOWN,once=down&&e.getRepeatCount()==0;
   if(controls!=null)controls.seen(e.getScanCode(),e.getKeyCode());
   int wheel=Wheels.wheel(code);
   // Left alone, the mode dial makes the system close the app.
   if(Wheels.modeDial(code)){if(down&&controls!=null)controls.modeTurned();return true;}
   if(code==620){if(controls!=null)controls.dialTurned();return true;}
   boolean list=either(e,514,KeyEvent.KEYCODE_MENU),fn=either(e,520,KeyEvent.KEYCODE_F);
   int across=either(e,105,KeyEvent.KEYCODE_DPAD_LEFT)?-1:either(e,106,KeyEvent.KEYCODE_DPAD_RIGHT)?1:0;
   int along=either(e,103,KeyEvent.KEYCODE_DPAD_UP)?-1:either(e,108,KeyEvent.KEYCODE_DPAD_DOWN)?1:0;
   boolean centre=either(e,232,KeyEvent.KEYCODE_DPAD_CENTER)||e.getKeyCode()==KeyEvent.KEYCODE_ENTER;
   boolean out=either(e,595,KeyEvent.KEYCODE_BACK)||e.getKeyCode()==KeyEvent.KEYCODE_DEL;
   if(controls==null)return wheel>=0||list||fn||across!=0||along!=0;
   if(wheel>=0){
     if(!down)return true;
     int by=Wheels.direction(code);
     if(!menu.open())controls.turn(wheel,by);
     else if(wheel==Wheels.WHEEL)menu.move(by);
     else if(wheel==Wheels.FRONT)menu.page(by);
     else menu.side(by);
     return true;
   }
   if(list||fn){
     if(once){spot(false);if(menu.open()&&(list||menu.shows(app.settings())))shut();else{if(!menu.open())had=controls.onSpot();menu.show(list?app.looks():app.settings());}}
     return true;
   }
   boolean shutter=e.getScanCode()==516||e.getScanCode()==518||e.getKeyCode()==KeyEvent.KEYCODE_FOCUS||e.getKeyCode()==KeyEvent.KEYCODE_CAMERA;
   if(shutter){if(down){spot(false);menu.close();}return false;}
   if(menu.open()){
     if(along==0&&across==0&&!centre&&!out)return false;
     if(down){if(along!=0)menu.move(along);else if(out)shut();else if(once){if(centre){menu.centre();if(!menu.open())shut();}else menu.side(across);}}
     return true;
   }
   if(spot){
     if(across==0&&along==0&&!centre&&!out)return false;
     if(down){if(out){if(once)controls.spotMiddle();}else if(centre){if(once)spot(false);}else controls.spot(across,along);}
     return true;
   }
   return false;
 }
 private void shut(){menu.close();if(!had&&controls.onSpot()){spot(true);controls.spot(0,0);}}
}
