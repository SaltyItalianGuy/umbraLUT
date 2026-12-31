// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;

/** One way to take quick photos on which the camera's thread works step by step: Five or Solo. open, soon and full may be asked from any thread. */
interface Order {
 /** Photos on their way. */
 int count();
 boolean full();
 /** A press fires at once. */
 boolean open();
 /** Not open, but in a moment, without anybody doing anything. */
 boolean soon();
 boolean idle();
 /** Work is about to happen that nothing should disturb, such as cleaning up Java's memory. */
 boolean tight();
 /** Closing has photos to save that no step will finish any more. */
 boolean stays();
 /** A press is taken. */
 void give()throws Exception;
 /** One step. Queues itself again. */
 void step()throws Exception;
 /** Closing: everything that still waits. */
 void rescue();
 /** Its threads that work beside the camera's, or null in their place. They may still run when closing went wrong. */
 Thread[] threads();
}
