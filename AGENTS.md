# Working on umbraLUT

For people and AI agents who want to change something. Read this page first, then only the page for your part.

## Know this first

1. **A mistake in the camera app can freeze a real camera** until the battery is taken out, and photos that weren't saved are lost. Passing tests do not show that a change is safe.
2. **It runs only on the original Sony a7 (ILCE-7).** The model checks protect other cameras. Never remove or loosen them just to see what happens. [Other cameras](docs/OTHER-CAMERAS.md) has the careful way.
3. **Nothing here changes the firmware**, and it must stay that way.

### Rules for AI agents

- Never install anything on a connected camera, and never run `desktop/installer/install.py`, `Umbra-Lab.exe` or `umbraLUT-Installer.exe` as a test. They act on whatever camera or card is plugged in. The automatic tests use a pretend one. The owner of the camera installs a build themself.
- Say exactly what you tested: on the PC, in the simulation, or on a real camera. "Works" without that is not an answer.
- Don't guess numbers. Mark every one as measured (which version, how many photos), calculated or estimated.
- Before a build for a real camera, write down what is new, what you expect, what could freeze, and how many photos the test needs. Keep that number small. Shutters wear out.
- When a note in this repository turns out wrong, correct it instead of working around it.
- Keep serial numbers, places, names and keys out of code, logs and pictures.

## Where things are

| You want to change | Look in | Read first |
|---|---|---|
| Colours, matching, the table for the camera | `desktop/engine.js`, the same again in `desktop/gpu.js` | [How it works](docs/HOW-IT-WORKS.md) |
| Opening LUTs and presets | `desktop/luts.js` | |
| Umbra Lab's window | `desktop/index.html`, `app.js`, `style.css` | [desktop](desktop/README.md) |
| The version for the browser | `web/` | [web](web/README.md) |
| The files on the card | `desktop/engine.js` writes, `camera-app/UmbraApp/engine/LookFile.java` and `RawLook.java` read | [The look file](docs/LOOK-FILE.md) |
| Shooting and saving | `camera-app/UmbraApp/app/Shooter.java`, `Five.java` (JPEG, RAW + JPEG), `Solo.java` (RAW-LUT) | [Notes about the a7](docs/CAMERA-NOTES.md), all of it |
| Memory of the image chip | `camera-app/UmbraApp/engine/Pieces.java`, `Direct.java`, `camera-app/UmbraApp/chip` | the same, and [chip](camera-app/UmbraApp/chip/README.md) |
| RAW files | `RawOut.java`, `Header.java`, `Dng.java` in `camera-app/UmbraApp/engine` | |
| The screen while shooting, buttons | `camera-app/CameraView`, `camera-app/UmbraApp/app/Main.java` | |
| The fast loops | `camera-app/CalProbe` (C) | |
| The looks inside the test apps | `camera-app/UmbraApp/test` | [Building](docs/BUILDING.md#camera-app) |
| Tests on the camera, other cameras | `camera-app/Probe` | its [README](camera-app/Probe/README.md), [Other cameras](docs/OTHER-CAMERAS.md) |
| Installing by USB | `desktop/installer`, `web/helper` | [Building](docs/BUILDING.md) |

The looks lie in the folder `UMBRA` on the card. The look files keep their endings `.ALT`, `.ALR` and `.ALD`, because saved looks depend on them.

`Umbra-Lab.html` is made by `web/build.js`. Change the parts, never that file.

## Hard limits of the camera app

Each one was learnt on a real a7, some by freezing it. The [notes](docs/CAMERA-NOTES.md) say more.

- One whole 48 MB area is free before and during **every** `storeImage`, also while closing and after an error.
- Exactly as many saves as the shot promised, at most 5, and all saves of an earlier shot before those of a later one.
- No new shot while the only copy of a photo lies in the camera's raw place.
- Never ask for image memory in a way that can be refused while shooting. A refusal blocks for 5 seconds.
- Java has 24 MB. Large normal memory is taken 1 MB at a time through `Spare.java`, which stops in time.
- No look on the live view while the camera reports Setting Effect OFF.
- The thread that hears the button does nothing else. Our goal is 0.1 s from press to exposure, 0.15 s at most.
- File names: 8 characters, a dot, 3 characters, capitals. Never overwrite a file.
- `Watch.java` closes the app after 20 seconds without progress. Every new step has to be covered by it.
- An error may cost one look, never a photo that is waiting.

## Build and test

[Building](docs/BUILDING.md) lists the tools. From the main folder:

| After changing | Run |
|---|---|
| Anything in `desktop` or `web` | `node --test desktop/test/*.test.js` |
| `engine.js` or `gpu.js` | also `node desktop/test/gpu.js` |
| `web`, or Umbra Lab's window | `node web/build.js`, then `node web/test/page.js photo.jpg folder file` |
| The installer | `node web/test/helper.js folder`, after a build with `-Test` (pretend camera) |
| The camera app | `./camera-app/UmbraApp/build.ps1` builds it and runs its tests on the PC |
| Shooting, saving, memory | also `./camera-app/UmbraApp/build.ps1 -Simulation`, in an Android 2.3.3 emulator, and `./camera-app/UmbraApp/host/harness/harness.ps1` |
| `camera-app/CalProbe` | also `./camera-app/Probe/native/test.ps1 -Zig folder -Jdk folder` |

**What the simulation can't tell you:** speed, colours, and whether the camera freezes. It contains only what we believed when we wrote it. Use it for the order of steps, for errors at bad moments, and for closing with photos waiting.

## A test on a real camera

1. Give your build its own name and package, so that it can sit beside the original.
2. Start with one photo. Then two quick ones, then the full six.
3. Look at the photos themselves at 100%. A file that opens can still have damaged rows. `node camera-app/tools/rawcheck.js --original SONY.ARW folder` finds many of them in RAW files and only reads.
4. Read the log on the card, `A7PROBE/APP....TXT`. It has a time for every step. `RESULT` near the end means that the app closed normally, `WATCH` that it got stuck.
5. Report the version, the mode, the number of photos, and what the screen showed. "It froze after photo 3" is a good report.

## Before you send it

- Short, simple English in the programs and in the documents.
- No code or files from Sony's apps or firmware, and nothing you may not share under a free licence.
- A changed version that you share needs its own name and logo, see [NOTICE.md](NOTICE.md).
- [Contributing](CONTRIBUTING.md) has the rest.

## Open work

| | State |
|---|---|
| Installer on a real camera | Never tried |
| RAW-LUT as ARW | Not run on a camera yet. 0.19.1 would have lost the front of every 8th RAW, fixed in 0.20.0 on the PC |
| LITTLE MEMORY after opening the app again | Fixed on the PC and in the emulator, the second process now ends itself. Not tried on a camera |
| Grain and halation on the camera | [The calculation](docs/GRAIN-AND-HALATION.md) is written down, 0.20.0 doesn't have it |
| Quick photos beyond 6 | On paper a 7th only fits with longer waits before it |
| Other cameras | [Nothing tried yet](docs/OTHER-CAMERAS.md) |
