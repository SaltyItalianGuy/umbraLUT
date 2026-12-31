// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package com.sony.scalar.sysutil;
import java.io.*;
/** Answers like an a7. A file MODEL in the card's UPROBE folder names another camera. */
public class ScalarProperties {
 public static final String PROP_MODEL_NAME="model.name",PROP_VERSION_PLATFORM="version.platform",PROP_VERSION_FIRMWARE="version.firmware";
 public static String getString(String key){
   if(key.equals(PROP_MODEL_NAME))try{
     BufferedReader r=new BufferedReader(new FileReader(new File(android.os.Environment.getExternalStorageDirectory(),"UPROBE/MODEL")));
     try{return r.readLine();}finally{r.close();}
   }catch(IOException e){return "ILCE-7";}
   return key.equals(PROP_VERSION_PLATFORM)?"2.3":key.equals(PROP_VERSION_FIRMWARE)?"3.20":key.equals("device.memory")?"ILDCSC_MUSASHI8Gb":key.equals("mem.rawimage.size.in.mega.pixel")?"24":null;
 }
}
