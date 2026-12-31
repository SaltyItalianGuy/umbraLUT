// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;

/** What the camera says about itself. */
final class Body {
 static final String A7="ILCE-7";
 private static final String PROPERTIES="com.sony.scalar.sysutil.ScalarProperties";
 private Body(){}
 /** A property by the name of its field in Sony's class, or null. */
 static String named(String field){
    try{return property((String)Shooter.cls(PROPERTIES).getField(field).get(null));}catch(Throwable e){return null;}
 }
 static String property(String key){
    try{Object v=Shooter.cls(PROPERTIES).getMethod("getString",String.class).invoke(null,key);return v==null?null:v.toString();}catch(Throwable e){return null;}
 }
 /** The real name. Build.MODEL is no help, most bodies call themselves ScalarA there. Null when it is not known. */
 static String model(){return named("PROP_MODEL_NAME");}
 static boolean a7(){return A7.equals(model());}
}