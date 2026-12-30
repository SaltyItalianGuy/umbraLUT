// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.alder.intercept;

/** What the setup and the menu tell about each choice: a title, then lines. "+" is good to have, "-" is a drawback. The numbers were
    measured on the a7 in Probe 0.92 to 0.95. */
final class About {
 static final int JPEG=0,BOTH=1,LUT=2;
 static final String[] MODES={"JPEG","RAW + JPEG","RAW-LUT"},TYPES={"ARW","DNG"},SEEN={"Look preview on","Look preview off"};
 private static final String[][] MODE={
  {"JPEG","Good for photos you want to share right away.",
   "+The finished photo with your look, ready to use",
   "+Small files, and the fastest to save",
   "+Auto white balance works",
   "-The look cannot be taken off later",
   "-Very bright and dark parts leave little room for editing"},
  {"RAW + JPEG","Good when you want a finished photo and still keep every option.",
   "+A JPEG with your look, and an untouched RAW of the same photo",
   "+Auto white balance works",
   "-After 6 quick photos you wait about 4 s for the next one",
   "-Needs the most room on the card, and longest until all is saved"},
  {"RAW-LUT","Good for editing with your look already in the RAW.",
   "+Bright parts can be brought back far better than in a JPEG",
   "+Ready again sooner: about 2 s after 6 quick photos",
   "+The look preview never slows the shutter",
   "-No auto white balance, you choose a fixed one",
   "-No untouched RAW is kept, so the look cannot be taken off",
   "-In the gallery you only see a small, soft picture"}};
 private static final String[][] TYPE={
  {"ARW","Sony's own RAW format, the kind the camera makes itself.",
   "+Smaller: about 24 MB per photo",
   "+Saved a little faster",
   "-Compressed again after the look is applied. In our tests this made no visible difference"},
  {"DNG","An open RAW format that many programs know.",
   "+Not compressed again after the look is applied",
   "-Larger: about 34 MB per photo",
   "-Takes about 0.3 s longer to save per photo",
   "-No visible gain over ARW in our tests"}};
 static int of(Shooter.Plan p){return !p.raw?JPEG:p.lut?LUT:BOTH;}
 static String[] mode(int m){return MODE[m];}
 static String[] type(boolean dng){return TYPE[dng?1:0];}
 static String[] preview(boolean on,int mode){
    if(!on)return new String[]{SEEN[1],"Sony's normal live view.","+The shutter never waits for the preview","-You only see the look in the saved photo"};
    return new String[]{SEEN[0],"Shows your look in the live view while you frame.",
       "+You see roughly how the photo will turn out",
       "-Only an approximation. The saved photo looks a little different",
       mode==LUT?"+No delay with RAW-LUT":"-Can delay the shutter by about 0.1 s if you press straight through. Half press first to avoid that"};
 }
 /** single: the camera has too little memory for more than one photo. */
 static String[] single(int m){
    return new String[]{"One at a time","The camera has too little free memory for quick photos"+(m==LUT?", so each one is saved as RAW + JPEG":"")+".","Take the battery out for a few seconds, then open umbraLUT again."};}
 static String[] white(int k){return new String[]{"White balance","This look has a fixed white balance of "+k+" K, set in Umbra Studio.","Your own setting comes back with a look without one, and when umbraLUT closes."};}
 static final String[] FIXED={"White balance","RAW-LUT needs a fixed white balance, because the look is made for each one ahead.","Your own setting comes back when you switch to another mode or leave umbraLUT."};
 static final String[] AGAIN={"First-time setup","Goes through the shooting mode and the live view again.","Press the centre button to open it."};
 static final String[] CREDITS={"About umbraLUT","GPL version 3, without any warranty.",
  "Film measurements: Paulo Cunha Martins - Alchemy Color (Athanor 2027), CC BY-SA 4.0, changed.",
  "https://github.com/alchemy-color/athanor","https://creativecommons.org/licenses/by-sa/4.0/",
  "Kodak Portra 400, Kodak Ektachrome E100 and CineStill 50D are based on them.",
  "Parts of the fast colour code: Sony LUT Camera by EnglandLobster, GPL version 3.","https://github.com/EnglandLobster/sony-lut-camera"};
}
