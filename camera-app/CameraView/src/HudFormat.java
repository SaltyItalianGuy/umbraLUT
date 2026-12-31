// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.view;

/** Numbers and shapes for the camera view. No Android classes, so it can be tested on the PC. */
public final class HudFormat {
 /**
  * Where the meter's bar stands: how far the exposure is from what the compensation dial asks for, in thirds.
  * raw is Sony's reading. In M it is plain metering, as Sony's own compensation is kept at 0 there.
  * With an automatic mode the camera follows the dial itself. It is not known yet whether raw then counts from
  * plain metering or from the dial's target, so both 0 and the dial's own value mean on target.
  */
 static int bar(int raw,int dial,boolean automatic){return automatic&&(raw==0||raw==dial)?0:raw-dial;}
 static final int BARS=64;
 private HudFormat(){}
 /** As Sony writes it: 1/250, 0.4", 2", BULB. */
 public static String shutter(int n,int d){
   if(n<=0||d<=0)return "--";
   if(n==65535)return "BULB";
   if(n==1&&d>2)return "1/"+d;
   if(n%d==0)return n/d+"\"";
   long tenths=Math.round(10.*n/d);
   if(tenths<=0)return "1/"+Math.round(d/(double)n);
   return tenths/10+"."+tenths%10+"\"";
 }
 /** Hundredths of an f-number. Zero means a lens that reports nothing. */
 public static String aperture(int v){
   // 0, or a value no lens has: the lens has no electronics.
   if(v<=0||v>9900)return "F--";
   if(v>=1000)return "F"+Math.round(v/100.);
   long tenths=Math.round(v/10.);
   return "F"+tenths/10+"."+tenths%10;
 }
 static String iso(int v){return v<=0?"AUTO":Integer.toString(v);}
 /**
  * Folds Sony's counts into bar heights from 0 to height. The tallest inner bar sets the scale,
  * so a spike of pure black or white cannot flatten the rest. Returns false when nothing changed.
  */
 static boolean bars(short[] y,int[] out,int height){
   long[] sum=new long[BARS];long peak=0,all=0;
   if(y==null||y.length<BARS)return clear(out);
   for(int i=0;i<y.length;i++)sum[(int)((long)i*BARS/y.length)]+=y[i]&65535;
   for(int i=0;i<BARS;i++){all+=sum[i];if(i>0&&i<BARS-1)peak=Math.max(peak,sum[i]);}
   if(all==0)return clear(out);
   if(peak==0)peak=all;
   boolean changed=false;
   for(int i=0;i<BARS;i++){
     int h=(int)Math.min(height,(sum[i]*height+peak-1)/peak);
     if(out[i]!=h){out[i]=h;changed=true;}
   }
   return changed;
 }
 static boolean clear(int[] out){
   boolean changed=false;
   for(int i=0;i<BARS;i++)if(out[i]!=0){out[i]=0;changed=true;}
   return changed;
 }
 /** The picture inside a screen of w by h pixels whose glass has the shape screenAspect. */
 static int[] fit(int w,int h,float screenAspect,float pictureAspect){
   int pw=w,ph=h;
   if(screenAspect>pictureAspect)pw=Math.round(w*pictureAspect/screenAspect);
   else ph=Math.round(h*screenAspect/pictureAspect);
   int x=(w-pw)/2,y=(h-ph)/2;
   return new int[]{x,y,x+pw,y+ph};
 }
}
