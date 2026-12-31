# Notes about the a7

What we learnt about the original a7 (ILCE-7) from many test apps. Most of it was found on **one** camera, some by freezing it. Take the notes as predictions, not as law.

If the camera freezes, only taking the battery out helps.

## The camera

| | |
|---|---|
| Processor | Sony CXD90014, 4 ARM Cortex-A5 cores (ARMv7, no NEON listed) |
| System | Android 2.3.7 (API 10), Sony's app platform 2.3 |
| Normal memory | 204 MB in all. The Java part of an app gets 24 MB, half a developed photo |
| Developed photo | 6000 x 4000, 2 bytes per pixel (U Y V Y), rows of 6064 pixels, takes 48 MB |
| Undeveloped photo | 6048 x 4024, 1 byte per pixel, already in Sony's compressed form |
| Screen | 640 x 480 |

## Times to plan with

| Step | Time |
|---|---|
| Request to exposure, half press held | 25 to 50 ms, sometimes about 100 |
| Exposure to undeveloped photo | 0.2 to 0.3 s and more with long exposures |
| Developing | 0.33 to 0.37 s |
| The look on a whole photo | 0.8 to 1.4 s with 2 or 3 cores |
| `storeImage` | 0.55 to 0.65 s, 1.1 s in one 0.16 series |
| Copying an undeveloped photo aside | 0.05 to 0.23 s |
| Card | about 13.5 MB/s |

## Photos in memory

- The image chip has three areas of 48 MB for photos. **One whole area must be free before and during every `storeImage`**, also while the app closes. Otherwise the camera freezes.
- Any small buffer can take up a whole area.
- A `createBuffer` that is refused blocks for 5 seconds. Never try sizes while shooting.
- The memory can only be divided once per process.
- Of 204 MB normal memory only 12 to 48 MB are free. Take large pieces 1 MB at a time, and only while enough is left.

## Saving

- The number of saves is fixed at the shot, at most 5 for each. **Save exactly that many.** Fewer leaves the live view blank or frozen, one more hangs the camera, and one added later loses the photo without an error.
- Do all saves of an earlier shot before any of a later one.
- `storeImage` coming back is no proof of a file. The JPEG is complete 0.3 to 1.5 seconds later.
- Don't list or read the photo folder during a save.

## Shooting

- The shutter doesn't fire while an undeveloped photo lies in the camera's only raw place.
- A photo developed after a later shot gets the white balance of the **later** shot.
- The button is heard late when its processor core is busy. Keep one core free.
- Set the drive mode to single before `setShutterSequenceCallback`, and put it back at the end.

## Live view

- A look on the live view while Live View Display is on **Setting Effect OFF** freezes the camera.
- Never call `Gpelibrary.changeFrameBufferPixel` while live view runs. It blocks for 30 seconds.

## Card and files

- File names have at most 8 characters, a dot and 3, in capitals.
- Renaming never moves a file to another folder.
- The card writes about 13.5 MB/s.

## What the camera refuses

- Continuous drive mode, or `EXPOSURE_COUNT` above 1: `setShutterSequenceCallback` fails.
- `CameraSequence` without `MEMORY_MAP_FILE`: the shutter never fires.
- `LutImageFilter` and `ColorCorrectionImageFilter` don't exist on this camera.

## What froze it

So that nobody has to try it again.

| What we did | What happened |
|---|---|
| Saved while all three 48 MB areas were in use | Frozen, every time (more than 5) |
| Saved a later photo while an earlier shot still had a save to come | Frozen, 2 of 2 |
| Saved three photos through the last shot, each shot with one promised save | Frozen at the second |
| Saved twice from a shot with one promised save | The camera restarted |
| Left out a promised save | The app was fine, then Sony's own live view stayed blank |
| Saved a picture of 12 x 8 pixels | Frozen. 156 x 104 and more worked |
| Took 50 MB of normal memory at once with 14 MB free | Frozen once. We suspect the memory, but have no proof |
| Put a look on the live view with Setting Effect OFF | Frozen, tried once |

Closing the app doesn't end such a freeze, because the block is inside Sony's software.

## Everything else

- The camera falls asleep 60 seconds after the last press, also during a save. `FLAG_KEEP_SCREEN_ON` doesn't prevent that.
- Keep the 20 second limit that closes the app when the camera stops answering, and start it before the camera is opened.
- The simulated camera in `camera-app/UmbraApp/mock` checks many of these rules. It proves logic only and says nothing about freezes, speed or colours.
