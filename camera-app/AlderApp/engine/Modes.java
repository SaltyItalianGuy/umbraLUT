// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.alder.intercept;

/** The memory layout for shooting while photos wait. */
final class Modes {
 /** How the image memory is divided, made by chip/areas.py for this camera's memory type. */
 static final String LAYOUT="libumbramap.so",LAYOUT_SHA="45688bddfb266dd327a9e8c5302f141420735a75b048922e3f68a9a72b0f69d3";
 private static String checked;
 /** The path for Sony's software, or an exception when the file or the camera is not the expected one. */
 static synchronized String layout(String model,String onBoard,String dir)throws Exception{
    // The a6300 and the a6500 have a map with the same beginning.
    if(!"ILCE-7".equals(model)||onBoard==null||!onBoard.contains("/libILDCSC_MUSASHI8Gb24m_"))throw new java.io.IOException("The layout is not for this camera");
    java.io.File f=new java.io.File(dir,LAYOUT);
    String path="/android"+f.getPath();
    if(path.equals(checked))return path;
    java.security.MessageDigest d=java.security.MessageDigest.getInstance("SHA-256");
    java.io.InputStream in=new java.io.FileInputStream(f);
    try{byte[] b=new byte[8192];int n;while((n=in.read(b))>0)d.update(b,0,n);}finally{in.close();}
    StringBuilder s=new StringBuilder();for(byte x:d.digest())s.append(Integer.toHexString((x&255)|256).substring(1));
    if(!LAYOUT_SHA.equals(s.toString()))throw new java.io.IOException("The layout file is damaged");
    return checked=path;
 }
}
