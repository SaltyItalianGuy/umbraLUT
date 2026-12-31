// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.view;

import java.util.Arrays;

final class HudTest {
 static int n;
 static void is(Object want,Object got){n++;if(!want.equals(got))throw new AssertionError("wanted "+want+" got "+got);}
 public static void main(String[] a){
   is("1/250",HudFormat.shutter(1,250));is("1/8000",HudFormat.shutter(1,8000));is("1/3",HudFormat.shutter(1,3));
   is("0.5\"",HudFormat.shutter(1,2));is("0.4\"",HudFormat.shutter(10,25));is("0.8\"",HudFormat.shutter(4,5));
   is("1\"",HudFormat.shutter(1,1));is("1.3\"",HudFormat.shutter(13,10));is("3.2\"",HudFormat.shutter(16,5));is("30\"",HudFormat.shutter(30,1));
   is("2\"",HudFormat.shutter(20,10));is("BULB",HudFormat.shutter(65535,1));is("--",HudFormat.shutter(0,0));
   is("F2.8",HudFormat.aperture(280));is("F1.8",HudFormat.aperture(180));is("F11",HudFormat.aperture(1100));is("F--",HudFormat.aperture(0));
   is("F9.0",HudFormat.aperture(900));is("AUTO",HudFormat.iso(0));is("25600",HudFormat.iso(25600));
   int[] bars=new int[64];short[] y=new short[256];
   is(false,HudFormat.bars(null,bars,40));is(false,HudFormat.bars(y,bars,40));
   y[0]=(short)60000;y[128]=100;y[132]=50;
   is(true,HudFormat.bars(y,bars,40));is(40,bars[0]);is(40,bars[32]);is(20,bars[33]);is(0,bars[34]);
   is(false,HudFormat.bars(y,bars,40));
   short[] white=new short[256];white[255]=(short)65535;
   is(true,HudFormat.bars(white,bars,40));is(40,bars[63]);is(0,bars[32]);
   is(true,HudFormat.bars(new short[256],bars,40));
   short[] small=new short[64];Arrays.fill(small,(short)7);is(true,HudFormat.bars(small,bars,40));is(40,bars[5]);
   is("[0, 26, 640, 453]",Arrays.toString(HudFormat.fit(640,480,4/3f,1.5f)));
   is("[50, 0, 590, 360]",Arrays.toString(HudFormat.fit(640,360,16/9f,1.5f)));
   is("[0, 0, 640, 480]",Arrays.toString(HudFormat.fit(640,480,1.5f,1.5f)));
   is(Wheels.APERTURE,Wheels.action(Wheels.M,Wheels.FRONT,false,0));is(Wheels.SHUTTER,Wheels.action(Wheels.M,Wheels.REAR,false,0));
   is(Wheels.SHUTTER,Wheels.action(Wheels.M,Wheels.FRONT,true,0));is(Wheels.APERTURE,Wheels.action(Wheels.M,Wheels.REAR,true,1));
   is(Wheels.APERTURE,Wheels.action(Wheels.A,Wheels.FRONT,false,0));is(Wheels.APERTURE,Wheels.action(Wheels.A,Wheels.REAR,true,0));
   is(Wheels.SHUTTER,Wheels.action(Wheels.S,Wheels.REAR,false,0));is(Wheels.SHIFT,Wheels.action(Wheels.P,Wheels.FRONT,false,0));
   is(Wheels.COMPENSATION,Wheels.action(Wheels.A,Wheels.REAR,false,2));is(Wheels.APERTURE,Wheels.action(Wheels.A,Wheels.FRONT,false,2));
   is(Wheels.ISO,Wheels.action(Wheels.P,Wheels.WHEEL,false,1));is(Wheels.NONE,Wheels.action(Wheels.OTHER,Wheels.WHEEL,false,0));
   is(Wheels.S,Wheels.mode("shutter-speed"));is(Wheels.OTHER,Wheels.mode("superior-auto"));
   is(0,Wheels.dialPosition(0));is(4,Wheels.dialPosition(4));is(-4,Wheels.dialPosition(516));
   is(Wheels.WHEEL,Wheels.wheel(634));is(1,Wheels.direction(635));is(-1,Wheels.direction(634));
   is("F--",HudFormat.aperture(65535));is("F--",HudFormat.aperture(-1));
   int[] isos={0,50,64,80,100,200};
   is(80,Wheels.step(isos,100,-1));is(200,Wheels.step(isos,100,5));is(0,Wheels.step(isos,50,-3));is(100,Wheels.step(isos,90,1));is(200,Wheels.step(isos,200,1));
   is(1,Wheels.direction(522));is(-1,Wheels.direction(529));is(true,Wheels.modeDial(539));is(false,Wheels.modeDial(532));
   is(-3,HudFormat.bar(0,3,false));is(0,HudFormat.bar(3,3,false));is(2,HudFormat.bar(-1,-3,false));is(4,HudFormat.bar(4,0,false));
   is(0,HudFormat.bar(0,3,true));is(0,HudFormat.bar(3,3,true));is(-6,HudFormat.bar(-6,0,true));
   System.out.println(n+" checks passed");
 }
}
