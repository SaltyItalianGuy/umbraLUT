# Other cameras

**umbraLUT has only ever run on the original Sony a7 (ILCE-7).** Nothing on this page was tried on another camera. It says what would have to change, and in which order to try it.

You may find useful information for a port to another camera in [Sony LUT Camera](https://github.com/EnglandLobster/sony-lut-camera). Check out their application too! and they support pretty much all PlayMemories sony cameras. I created umbraLUT because their application makes you wait for images to be developed before taking a new one, and I'm impatient.

> [!CAUTION]
> Don't remove the model check and install the app on another camera without modifying the way the application works first! It works directly with memory of the image chip, at sizes that only fit the a7.

## Which cameras come into question

The camera has to accept apps (PlayMemories Camera Apps). The [device list of fwtool](https://github.com/ma1co/fwtool.py/blob/master/devices.yml) says which do. Newer cameras such as the a7 III have no such apps, so umbraLUT can't run there at all.

| Camera | App platform | Photo | How far away it looks (our guess) |
|---|---|---|---|
| **a7** | 2.3 | 24 MP | Works |
| a6500 | 2.17 | 24 MP | Has a memory table on board that an app can use, and photos of our size. Newer Sony software with another way of saving |
| a7S | 2.6 | 12 MP | Table on board, smaller photos, other way of saving |
| a7S II, RX100 III to V, RX10 II | 2.6 to 2.16 | 12 to 20 MP | Table on board, much else would be new |
| a7R, a7R II | 2.3, 2.15 | 36 and 42 MP | Table on board, but one photo needs about 72 MB and more, and our areas have 48 |
| a6000 | 2.4 | 24 MP | Same chip family and same size of photo, but **no usable table on board** |
| a5100, a7 II, a6300 | 2.7 to 2.17 | 24 MP | The same: no usable table on board |
| a5000 | 2.3 | 20 MP | Less image memory |
| NEX-5R, 5T, 6 | 1.1 | 16 MP | Older chip, probably a different app |

Platforms come from the fwtool list. What it says about memory and saving comes from the [research of Sony LUT Camera](https://github.com/EnglandLobster/sony-lut-camera/tree/main/docs/compatibility) (in Chinese), which read it from Sony's firmware. We checked none of it on a camera.

**The memory table decides.** Sony's `CameraSequence` needs a file that says how the image memory is divided (`MEMORY_MAP_FILE`). Without one the shutter never fires. Some cameras have a suitable file in `/etc/memmap`, others only came with it inside a Sony app. Those files belong to Sony, so we don't pass them on. A camera without its own needs a table made from numbers, as `chip/areas.py` does for the a7.

### What already exists here

[Umbra Probe](../camera-app/Probe) can help with step 1 below on any camera with app support: its FACTS tests only read. It also holds a way to take **one photo at a time with a look, for photos of any size** (`Whole`, `Frame`, `Bodies` and `BodyMap` in `camera-app/Probe/app`). It asks the camera for the size and the row length instead of assuming the a7's. It was tested on the PC with pretend photos of other sizes, and its tests with the camera are locked to the ILCE-7. The normal app doesn't contain it, so the a7 loses nothing.

## What only fits the a7

### In the camera app

| What | Where | What to find out |
|---|---|---|
| Model check | `engine/SonyMap.java`, `engine/Modes.java`, `app/Shooter.java` | Add a model, never switch the check off |
| Size of a developed photo: 6000 x 4000, rows of 6064, 50,331,648 bytes | `engine/BufferTest.java`, `FullLut.java`, `PackedLut.java`, `app/Shooter.java`, `Five.java` | What the camera reports for its own photo |
| Largest piece of memory that may be opened | `CalProbe/direct.c` | The size of one photo |
| Size of an undeveloped photo: 6048 x 4024, 24,337,152 bytes | `engine/Pieces.java`, `RawOut.java`, `RawLook.java`, `Dng.java`, `CardCheck.java` | The same, and whether it is compressed the same way |
| How the image memory is divided | `chip/areas.py`, made for 8 Gb and 24 megapixels | The camera's memory type and size. A wrong division can freeze it |
| The copy program for the image chip | `chip/copyrows.py` | Whether the chip is the same. The addresses were only checked on the a7 |
| 6 quick photos, and where each one waits | `app/Five.java`, `Solo.java` | How many photos fit. Start with one |
| Which processor core does what | `engine/PackedLut.java`, `Pieces.java` | How many cores there are, and which one hears the button |
| Free memory to leave for the camera: 50 MB | `engine/Spare.java` | How much is free while Sony's own app runs |
| How saving works | `app/Shooter.java` | Newer cameras report a finished file, the a7 doesn't |
| The front of a RAW file, and the name in a DNG | `raw/FRONT.BIN`, `engine/Header.java`, `Dng.java` | A RAW of that camera, cleaned with `raw/neutral.py`, which expects the a7's layout |
| Buttons, dials and the size of the screen | `CameraView`, `app/Main.java` | The numbers of the keys. Many cameras have fewer dials |

Paths are inside `camera-app/UmbraApp`, except `CalProbe` and `CameraView`, which are beside it.

### In Umbra Lab and the installers

| What | Where |
|---|---|
| Red and blue strength of each white balance, measured on one a7 | `PRESETS` and `KELVINS` in `desktop/engine.js` |
| How RAW numbers become light | `SENSOR` in `desktop/engine.js` |
| The camera's JPEG compression, for the 100% view | `desktop/photo.js` |
| The model check | `desktop/installer/install.py`, `desktop/launcher/Camera.cs`, and the texts in `desktop/app.js` and `web/helper/Helper.cs` |

**JPEG looks** work on finished colours, so an existing look should give a similar result on another camera. That is an expectation, not a test. **RAW-LUT** depends on the sensor and needs its own measurements for every model.

## A careful order

Each step is its own small app or build. Go on only when the one before worked several times. Take the battery out after a freeze, and stop if you don't know why it happened.

1. **Only read.** An app that takes no photo and asks for no image memory. It writes to the card: the model, `device.memory` and `mem.rawimage.size.in.mega.pixel` from `ScalarProperties`, the file names in `/etc/memmap`, `/proc/cpuinfo`, `/proc/meminfo`, the picture sizes, and which of Sony's classes exist.
2. **One photo, no look**, with the camera's own division of the memory. Log the size, the row length and the memory size of the developed photo.
3. **One photo with a look**, still one at a time. Compare it with the same look in Umbra Lab.
4. **Saving**: how long after `storeImage` the file is complete, and what happens with an error in between.
5. **The live view and the settings**: do the camera's own settings come back after closing?
6. **Quick photos last.** They need the divided memory, the chip program and the promised saves. This is where the a7 froze most often.
7. **RAW-LUT** after that, with your own measurements for the sensor and the white balance.

If you own one of these cameras and want to try, [open an issue](../../../issues/new/choose) first. The log of step 1 alone would already help a lot. Look through it before you attach it.
