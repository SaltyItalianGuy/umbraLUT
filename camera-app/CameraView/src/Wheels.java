// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.alder.view;

/** What each wheel does, as on the a7 itself. No Android classes, so it can be tested on the PC. */
public final class Wheels {
 static final int OTHER=0,P=1,A=2,S=3,M=4;
 static final int NONE=0,APERTURE=1,SHUTTER=2,SHIFT=3,COMPENSATION=4,ISO=5;
 static final int FRONT=0,REAR=1,WHEEL=2;
 private Wheels(){}
 static int mode(String scene){
   if("program-auto".equals(scene))return P;
   if("aperture-priority".equals(scene))return A;
   if("shutter-speed".equals(scene)||"shutter-priority".equals(scene))return S;
   if("manual-exposure".equals(scene))return M;
   return OTHER;
 }
 /**
  * swapped: Dial Setup puts shutter speed on the front dial in M.
  * evDial: Dial Ev Comp, 0 off, 1 front, 2 rear. Like Sony, it does nothing in M.
  */
 static int action(int mode,int wheel,boolean swapped,int evDial){
   if(mode==OTHER)return NONE;
   if(wheel==WHEEL)return ISO;
   if(mode==M)return (wheel==FRONT)!=swapped?APERTURE:SHUTTER;
   if(evDial==wheel+1)return COMPENSATION;
   return mode==A?APERTURE:mode==S?SHUTTER:SHIFT;
 }
 /** Sony's scan codes. */
 static int wheel(int code){
   switch(code){
     case 525:case 526:return FRONT;
     case 528:case 529:return REAR;
     // The a7's control wheel sends 635 and 634. Other Sony bodies use 522 and 523.
     case 522:case 523:case 634:case 635:return WHEEL;
     default:return -1;
   }
 }
 /** One step of any wheel, or 0 for another button. */
 public static int turned(int code){return wheel(code)<0?0:direction(code);}
 static int direction(int code){return code==525||code==528||code==522||code==635?1:-1;}
 public static boolean modeDial(int code){return code==572||code==624||code>=534&&code<=551||code>=628&&code<=631;}
 /** The compensation dial reports thirds of a stop, with bit 9 as the minus sign. */
 static int dialPosition(int raw){return (raw&512)!=0?-(raw-512):raw;}
 /** Stays inside the list, as Sony's ISO does. An unknown value moves to the nearest known one below. */
 static int step(int[] list,int now,int by){
   if(list.length==0)return now;
   int at=0;
   for(int i=0;i<list.length;i++)if(list[i]<=now)at=i;
   return list[Math.max(0,Math.min(list.length-1,at+by))];
 }
}
