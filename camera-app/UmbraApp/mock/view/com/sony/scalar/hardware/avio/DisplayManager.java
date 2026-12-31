// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package com.sony.scalar.hardware.avio;
/** The sizes the a7 reported: 640x480 at 4:3, the picture on top on the screen and in the middle in the finder. */
public class DisplayManager {
 public static class VideoRect {public int pxLeft,pxTop,pxRight,pxBottom;}
 public static class DeviceInfo {public int aspect,res_w,res_h;}
 public interface DisplayEventListener {void onDeviceStatusChanged(int event);}
 public interface VideoLayoutStatusListener {void onLayoutChanged(DisplayManager m);}
 public static boolean finder;
 public static DisplayManager live;
 private DisplayEventListener listener;
 public DisplayManager(){live=this;}
 public static void eye(boolean v){finder=v;if(live!=null&&live.listener!=null)live.listener.onDeviceStatusChanged(4096);}
 public void setDisplayStatusListener(DisplayEventListener l){listener=l;}
 public void releaseDisplayStatusListener(){listener=null;}
 public void setLayoutStatusListener(VideoLayoutStatusListener l){}
 public void releaseLayoutStatusListener(){}
 public VideoRect getDisplayedVideoRect(){VideoRect r=new VideoRect();r.pxTop=finder?26:0;r.pxRight=640;r.pxBottom=finder?454:428;return r;}
 public String getActiveDevice(){return finder?"DEVICE_ID_FINDER":"DEVICE_ID_PANEL";}
 public DeviceInfo getDeviceInfo(String id){DeviceInfo d=new DeviceInfo();d.aspect=3;d.res_w=640;d.res_h=480;return d;}
 public void finish(){live=null;}
}
