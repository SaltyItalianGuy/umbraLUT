// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.util.concurrent.Callable;

/** Opens something that nobody may wait for any more when it is there at last. It is given back at once then. */
abstract class Late implements Callable<Object> {
 private boolean back,left;
 abstract Object open()throws Exception;
 abstract void undo(Object o);
 public final Object call()throws Exception{
    Object o=null;
    try{return o=open();}
    finally{boolean l;synchronized(this){back=true;l=left;}if(l&&o!=null)undo(o);}
 }
 /** The caller stops waiting. False when it is there by now, and then it belongs to the caller. */
 synchronized boolean leave(){left=!back;return left;}
}
