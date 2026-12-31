// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.util.*;

/** P7 to P9. Photos of another size: what the camera gives, saved as it is. Nothing is opened or changed in them. */
final class PhotoSize extends Photo {
 static final int CROP=0,MEDIUM=1,WIDE=2;
 private static final String[] TITLES={"APS-C size","JPEG size M","Shape 16:9"},
   SET={"Switch APS-C Size Capture on in the menu","Set JPEG size M and 3:2 in the menu","Set JPEG size L and 16:9 in the menu"};
 private final int kind;
 PhotoSize(int kind){
    super("P"+(7+kind),TITLES[kind],'N',1,120,SET[kind]+" first, and set it back afterwards. Shows what umbraLUT gets with this size.","Another size than L in 3:2. umbraLUT has saved such photos without a look.","P1");
    this.kind=kind;
 }
 String wants(Kit k,TreeMap<String,String> now)throws Stopped{
    String no=SET[kind]+", then start the test again.",crop=null;int w=0,h=0;
    for(String x:now.keySet())if(x.contains("apsc")&&!x.endsWith("-values")&&!x.endsWith("-supported"))crop=now.get(x);
    try{String[] s=size(now).split("x");w=Integer.parseInt(s[0]);h=Integer.parseInt(s[1]);}catch(RuntimeException ignored){}
    if(kind==CROP){
       if("on".equals(crop))return null;
       return !"off".equals(crop)&&k.yes("Is APS-C Size Capture switched on? The app cannot read it.")?null:no;
    }
    if("on".equals(crop))return "Switch APS-C Size Capture off. "+no;
    if(kind==MEDIUM)return w>3000&&w<5000&&Math.abs(2*w-3*h)<100?null:no;
    return w>5000&&Math.abs(9*w-16*h)<1000?null:no;
 }
 void shoot(Kit k,Shot s)throws Throwable{s.photo(TITLES[kind],null);k.need(s.layout!=null,"Its properties could not be read");}
}
