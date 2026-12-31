// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;

/** The life of one photo that was asked for. Sony's side is behind an interface, so that every order of events can be tried on the PC.
    Rules: once the shot was asked for, the photo is developed and saved exactly once, whatever the step between does. A save that
    failed is not made again, because nobody knows whether it counted. Developing, the step and the save run on the camera's thread. */
final class Promise {
 interface Sony {
    /** The undeveloped photo can still be used. */
    boolean valid(Object raw);
    Object develop(Object raw)throws Throwable;
    /** One storeImage. Gives the photo back, also after an error. */
    void store(Object image)throws Throwable;
    /** Gives an undeveloped photo back. */
    void drop(Object raw);
 }
 /** What a test does with the developed photo. Everything it opened must be closed when it comes back. */
 interface Step {void run(Object image)throws Throwable;}
 /** FLYING: asked for, not here yet. HERE: until the save is over. LOST: no save, or one that failed. */
 enum State{NEW,FLYING,HERE,SAVED,LOST}
 private final Sony sony;private final Step step;
 private State state=State.NEW;private boolean over;
 /** What went wrong in the step. The photo was saved all the same. */
 volatile Throwable wrong;
 /** Why there is no save. */
 volatile Throwable lost;
 Promise(Sony sony,Step step){this.sony=sony;this.step=step;}
 synchronized State state(){return state;}
 synchronized boolean flying(){return state==State.FLYING;}
 synchronized void ask(){if(state!=State.NEW||over)throw new IllegalStateException("Asked twice");state=State.FLYING;}
 private synchronized void end(State s){state=s;notifyAll();}
 /** Sony's callback with the photo. */
 void arrived(Object raw){
    if(raw==null)return;
    boolean mine;synchronized(this){mine=state==State.FLYING&&!over;if(mine){state=State.HERE;notifyAll();}}
    if(!mine){sony.drop(raw);return;}
    Object image=null;Throwable why=null;
    // A second try only when Sony has not taken the undeveloped photo back.
    for(int i=0;i<2&&image==null&&(i==0||sony.valid(raw));i++)
       try{image=sony.develop(raw);if(image==null)throw new IllegalStateException("No developed photo");}catch(Throwable t){if(why==null)why=t;}
    if(image==null){lost=why;sony.drop(raw);end(State.LOST);return;}
    try{if(step!=null)step.run(image);}catch(Throwable t){wrong=t;}
    try{sony.store(image);}catch(Throwable t){lost=t;end(State.LOST);return;}
    end(State.SAVED);
 }
 /** Waits until the photo is here, or for this long. */
 synchronized void await(long ms){if(state==State.FLYING)try{wait(ms);}catch(InterruptedException ignored){}}
 /** From now on a photo that comes is given back without a save. Only when the camera closes and has waited for it. */
 synchronized void giveUp(){over=true;if(state==State.FLYING)state=State.LOST;}
 /** Waits until the save is over. Without a limit and without a sign of life, so the guard sees a save that hangs. */
 synchronized void finish(){while(state==State.HERE)try{wait();}catch(InterruptedException ignored){}}
}