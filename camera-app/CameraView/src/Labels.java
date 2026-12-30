// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.alder.view;

/** Sony's own menu words for the values its software uses. */
public final class Labels {
 private static final String[] T={
  "auto","Auto","daylight","Daylight","shade","Shade","cloudy-daylight","Cloudy","incandescent","Incandescent",
  "fluorescent","Fluorescent","warm-fluorescent","Fluor. warm white","fluorescent-warmwhite","Fluor. warm white","fluorescent-coolwhite","Fluor. cool white",
  "fluorescent-daywhite","Fluor. day white","fluorescent-daylight","Fluor. daylight","flash","Flash","color-temp","Colour temp.","custom","Custom",
  "underwater-auto","Underwater",
  "af-s","AF-S","af-a","AF-A","af-c","AF-C","dmf","DMF","manual","MF",
  "wide","Wide","multi","Multi","center","Center","center-spot","Spot","flex-spot","Flexible Spot","local","Zone",
  "center-weighted","Center","center-weighted-average","Center","spot","Spot"};
 private Labels(){}
 public static String of(String key){
   for(int i=0;i<T.length;i+=2)if(T[i].equals(key))return T[i+1];
   return key;
 }
}
