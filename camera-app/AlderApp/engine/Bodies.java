// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.alder.intercept;
/** What is known about other bodies, and which of them could work one photo at a time. Only for tests: the app itself runs on the ILCE-7. */
final class Bodies {
 /** Counts for every line but the a7. The sizes of a photo are Sony's published ones. */
 static final String SOURCE="from Sony LUT Camera research, not checked on a camera";
 /** revision: the highest Picture Effect+ table on the camera. */
 private static final int NONE=-1,UNKNOWN=-2;
 static final class Body{
    /** firmware: the version whose files were looked at. memory: device.memory. Both null when nobody looked. */
    final String model,firmware,memory;final int pixels,width,height,revision;
    Body(String model,String firmware,String memory,int pixels,int width,int height,int revision){this.model=model;this.firmware=firmware;this.memory=memory;this.pixels=pixels;this.width=width;this.height=height;this.revision=revision;}
    /** Why it can't work with this firmware, or "" when it could. */
    String why(String now){
       if(revision==UNKNOWN)return "Nobody has looked at its files";
       if(revision<BodyMap.lowest(memory,pixels))return revision==NONE?"No Picture Effect+ map on this camera":"Its Picture Effect+ map is an old one that can stall";
       if(2*width>Frame.ROW||2L*width*height>Frame.MOST)return "Photos of "+width+"x"+height+" are too large for this version";
       return older(now,firmware)?"Firmware older than "+firmware:"";
    }
 }
 private static final String ILC8="ILDCSC_MUSASHI8Gb",DSC8="DSCSC_MUSASHI8Gb",HX="DSCSC_KOJIRO4Gb";
 static final Body[] ALL={
    new Body("ILCE-7","3.20",ILC8,24,6000,4000,2),
    new Body("ILCE-7R","3.20",ILC8,36,7360,4912,2),
    new Body("ILCE-7S","3.20",ILC8,12,4240,2832,0),
    new Body("ILCE-7M2","4.01",ILC8,24,6000,4000,NONE),
    new Body("ILCE-7RM2","4.01",ILC8,42,7952,5304,0),
    new Body("ILCE-7SM2","3.01",ILC8,12,4240,2832,0),
    new Body("ILCE-5000","1.10","ILDCSC_MUSASHI4Gb",20,5456,3632,NONE),
    new Body("ILCE-5100","3.10",ILC8,24,6000,4000,NONE),
    new Body("ILCE-6000","3.21",ILC8,24,6000,4000,NONE),
    new Body("ILCE-6300","2.01",ILC8,24,6000,4000,0),
    new Body("ILCE-6500","1.06",ILC8,24,6000,4000,1),
    new Body("DSC-RX100M3","2.00",DSC8,20,5472,3648,0),
    new Body("DSC-RX100M4","2.00",DSC8,20,5472,3648,0),
    new Body("DSC-RX100M5","2.00",DSC8,20,5472,3648,0),
    new Body("DSC-RX10M2","1.30",DSC8,20,5472,3648,0),
    new Body("DSC-HX60V","2.10",HX,20,5184,3888,NONE),
    new Body("DSC-HX400V","2.10",HX,20,5184,3888,0),
    new Body("NEX-5R","1.03","unknown",16,4912,3264,NONE),
    new Body("NEX-5T","1.01","unknown",16,4912,3264,NONE),
    new Body("NEX-6","1.03","unknown",16,4912,3264,NONE),
    new Body("DSC-RX1RM2",null,null,42,7952,5304,UNKNOWN),
    new Body("DSC-RX10M3",null,null,20,5472,3648,UNKNOWN),
    new Body("DSC-HX90",null,null,18,4896,3672,UNKNOWN),
    new Body("DSC-HX90V",null,null,18,4896,3672,UNKNOWN),
    new Body("DSC-WX500",null,null,18,4896,3672,UNKNOWN),
    new Body("DSC-HX60",null,null,20,5184,3888,UNKNOWN),
    new Body("DSC-HX400",null,null,20,5184,3888,UNKNOWN)};
 /** Null: not a body of the list. */
 static Body find(String model){for(Body b:ALL)if(b.model.equals(model))return b;return null;}
 /** 2.4 is older than 2.10. What can't be read counts as old. */
 static boolean older(String version,String than){
    String form="[0-9]{1,4}\\.[0-9]{1,4}";if(version==null||!version.matches(form))return true;
    String[] a=version.split("\\."),b=than.split("\\.");int x=Integer.parseInt(a[0]),y=Integer.parseInt(b[0]);
    return x!=y?x<y:Integer.parseInt(a[1])<Integer.parseInt(b[1]);
 }
 /** The largest whole photo in the camera's own list of sizes ("6000x4000,6000x3376"): 3:2 or 4:3, at most a tenth off the megapixels. Null: none. */
 static int[] size(String values,int pixels){
    int[] best=null;if(values==null)return null;
    for(String s:values.split(",")){
       s=s.trim();if(!s.matches("[1-9][0-9]{1,4}x[1-9][0-9]{1,4}"))continue;
       int at=s.indexOf('x'),w=Integer.parseInt(s.substring(0,at)),h=Integer.parseInt(s.substring(at+1));long all=(long)w*h;
       boolean shape=Math.abs(2L*w-3L*h)*50<=3L*h||Math.abs(3L*w-4L*h)*50<=4L*h;
       if(shape&&all>=pixels*900000L&&all<=pixels*1100000L&&(best==null||all>(long)best[0]*best[1]))best=new int[]{w,h};
    }
    return best;
 }
}