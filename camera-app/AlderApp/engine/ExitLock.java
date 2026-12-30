// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.alder.intercept;
final class ExitLock {
 private boolean closed;
 synchronized String close(Object sequence){
    if(closed)return "Already released";
    closed=true;
    if(sequence==null)return "No sequence";
    String result;
    try{
       sequence.getClass().getMethod("setReleaseLock",Boolean.TYPE).invoke(sequence,false);
       result="Release lock cleared";
    }catch(Throwable failure){result="Unlock failed "+failure.toString();}
    try{
       sequence.getClass().getMethod("release").invoke(sequence);
       result+=" / sequence released";
    }catch(Throwable failure){result+=" / sequence release failed "+failure.toString();}
    return result;
 }
}
