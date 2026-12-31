// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;

import java.io.*;
import java.util.*;

/** The JPEGs on the card, newest first. Read once in the background; after that only the newest folder is looked at. */
final class Photos {
 private final File dcim;
 private final List<String> folders=new ArrayList<String>();
 private final Map<String,String[]> names=new HashMap<String,String[]>();
 private List<String> all=new ArrayList<String>();
 Photos(File root){dcim=new File(root,"DCIM");}
 static boolean folder(String n){
    if(n.length()!=8)return false;
    for(int i=0;i<3;i++)if(n.charAt(i)<'0'||n.charAt(i)>'9')return false;
    return true;
 }
 private static String[] photos(File dir){
    String[] l=dir.list();if(l==null)return new String[0];
    int n=0;for(String s:l){int k=s.length();if(k>4&&s.charAt(0)!='.'&&s.regionMatches(true,k-4,".JPG",0,4))l[n++]=s;}
    l=Arrays.copyOf(l,n);Arrays.sort(l,Collections.reverseOrder());return l;
 }
 /** True when the list changed. */
 boolean refresh(){
    String[] l=dcim.list();
    List<String> now=new ArrayList<String>();
    if(l!=null)for(String s:l)if(folder(s))now.add(s);
    Collections.sort(now,Collections.reverseOrder());
    boolean changed=!now.equals(folders);
    // Filled again once the list is complete: one cut short by full memory is made anew the next time.
    folders.clear();names.keySet().retainAll(now);
    // Sony adds photos to the newest folder only.
    for(int i=0;i<now.size();i++){
       String f=now.get(i);String[] old=names.get(f);
       if(i>0&&old!=null)continue;
       String[] p=photos(new File(dcim,f));
       if(!Arrays.equals(p,old)){names.put(f,p);changed=true;}
    }
    if(changed){
       List<String> x=new ArrayList<String>();
       for(String f:now)for(String s:names.get(f))x.add(f+"/"+s);
       all=x;
    }
    folders.addAll(now);return changed;
 }
 List<String> all(){return all;}
 File file(String key){return new File(dcim,key);}
}
