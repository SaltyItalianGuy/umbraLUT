# Notes about the a7

What we learnt about the original a7 (ILCE-7) from many test apps. Most of it was found on **one** camera, some by freezing it. Take the notes as predictions, not as law.

If the camera freezes, only taking the battery out helps.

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

## Everything else

- The camera falls asleep 60 seconds after the last press, also during a save. `FLAG_KEEP_SCREEN_ON` doesn't prevent that.
- Keep the 20 second limit that closes the app when the camera stops answering, and start it before the camera is opened.
- The simulated camera in `camera-app/AlderApp/mock` checks many of these rules. It proves logic only and says nothing about freezes, speed or colours.
