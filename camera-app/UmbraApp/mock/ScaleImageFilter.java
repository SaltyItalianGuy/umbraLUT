// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package com.sony.scalar.graphics.imagefilter;
import com.sony.scalar.graphics.OptimizedImage;
public class ScaleImageFilter{
 static boolean has(String f){return new java.io.File(android.os.Environment.getExternalStorageDirectory(),"A7PROBE/"+f).exists();}
 OptimizedImage src;int w,h;
 public boolean isSupported(){return !has("NOSCALE");}
 public void setDestSize(int a,int b){w=a;h=b;}
 public void setSource(OptimizedImage i,boolean own){if(own||!i.isValid())throw new IllegalArgumentException();src=i;}
 static int made,made2,small;
 public boolean execute(){com.sony.scalar.hardware.Hooks.pause(w>700?"enlarge":"shrink");if(com.sony.scalar.hardware.Hooks.bad(w>700?"enlarge fails":"shrink fails"))throw new IllegalStateException("scaling fails once");if(w>700&&new java.io.File(android.os.Environment.getExternalStorageDirectory(),"A7PROBE/FAILPOUR").delete())throw new IllegalStateException("enlarging fails once");if(has("NOSCALE"))throw new IllegalStateException("no image memory");if(has("TWOFIT")&&++made>1)throw new IllegalStateException("no image memory");return src!=null&&w>0&&h>0;}
 public OptimizedImage getOutput(){OptimizedImage o=new OptimizedImage();if(w<700){if(w<11&&has("SMALLSCALE"))return null;int c=(w+31)&~31;o.base=0x7000000+(made2++&7)*0x100000;o.px=new byte[c*h*2];if(src.px!=null)for(int i=0;i<o.px.length;i++)o.px[i]=src.px[i&3];else java.util.Arrays.fill(o.px,(byte)99);}if(w>700&&has("NOGROW"))return null;if(w>700){o.w=640;o.h=480;}else{o.w=w;o.h=h;}o.from=src.from;
   final int a=com.sony.scalar.hardware.DSP.takeArea(w<700?3145728:50331648);if(a<0||w<700&&has("THREEFIT")&&small>=3){com.sony.scalar.hardware.DSP.giveArea(a);android.util.Log.e("MOCK","scaler finds no memory");return null;}
   o.base=com.sony.scalar.hardware.DSP.addressOf(a);if(w<700)small++;final boolean t=w<700;o.give=new Runnable(){public void run(){if(t)small--;com.sony.scalar.hardware.DSP.giveArea(a);}};
   o.odd=w>700;if(com.sony.scalar.hardware.Hooks.now!=null)com.sony.scalar.hardware.Hooks.now.scaled(src,o);return o;}
 public void release(){}
}
