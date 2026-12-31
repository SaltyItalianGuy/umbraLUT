# Changes

The camera app gives the versions their number.

## 0.20.0, a test version

Not tried on a camera yet. Checked on the PC and in the Android 2.3.3 emulator.

**The name is Umbra everywhere**
- The camera app reads its looks from the folder `UMBRA` on the card. It no longer reads a folder with the old name: move the files, or send the looks again.
- The package is `cam.umbra.app`. It sits beside an older version and starts with its own settings. Remove the older one yourself.
- Umbra Studio is now **Umbra Lab**.

**Photos and saving**
- RAW: every 8th photo of a session lost its white balance, date and look. Fixed.
- A RAW whose JPEG didn't come is saved as an ARW that opens. If a RAW can't be written at all, the photo is saved as a full JPEG.
- A look that failed on one photo no longer switches the look off for all later ones.
- A save that failed no longer stops the RAW and the photos behind it, and one at a time keeps its promise to the camera after an error.
- A JPEG that can't be confirmed no longer holds up the ones after it.
- Closing during a long exposure waits for that photo. Closing also says which photo could not be saved.
- The camera stays awake until the last photo is saved.

**Memory and closing**
- LITTLE MEMORY after opening again: the second process of the app now ends itself when its screen is gone and everything is saved.
- A change of the shooting mode is never lost, and a camera that opens too late is given back.
- The divided memory is only used on the model ILCE-7 with the right table on board.

**Screen**
- The photo viewer reads the card only while it is open, gives back most of its memory, and tries again after a list that failed.
- Less drawing and less garbage in normal use, so fewer pauses.

**For testing**
- [Umbra Probe](camera-app/Probe), an app of its own that measures the camera and shows what each test found.
- Umbra Test and Umbra Probe bring looks along. They copy them to the card when it has none that works.
- A harness that runs the real shooting code on the PC with failures at every step, and a script for the emulator.

## 0.19.1

The first version in this repository.

**Camera app**
- RAW-LUT with DNG: a photo taken while another DNG was being written could put a damaged stripe into that DNG. Fixed. JPEG and ARW were never affected.
- RAW-LUT: the small picture in the photo viewer has the look again, also when it isn't shown in live view.

**Umbra Lab and installer**
- The installer takes the looks from a folder next to it or from the GitHub release.

## Before that

Not published. The most important steps:

- **0.19:** photo 6 of a quick series can't stop the app any more. The look stays off the live view with Setting Effect OFF, because that froze the a7. Our own copy program for the image chip.
- **0.17:** the name umbraLUT.
- **0.16:** six quick photos in every mode, looks on the card instead of in the app, the look in live view, RAW-LUT with finished tables, ARW or DNG.
