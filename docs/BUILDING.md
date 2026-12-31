# Building

Everything is built on Windows with PowerShell. The parts are separate, so you only need the tools for the one you change.

| Part | You need |
|---|---|
| Umbra Lab in the browser | Node.js 22 or newer |
| Umbra Lab for Windows, installer | Node.js, Windows 10 or 11, Python 3.12 (64 bit), a finished camera app |
| Camera app | JDK 17, Python 3, Android build tools 34.0.0, Android platform 10, NDK r16b. For `-Test`, `-Simulation` and Umbra Probe also Node.js |

## Tests without building anything

```powershell
node --test desktop/test/*.test.js
```

They check the colour calculation, the file formats and the starter looks. They also run on Mac and Linux, and on GitHub for every change.

## Camera app

1. Copy `android.jar` of Android platform 10 to `camera-app/api10.jar`.
2. Build the fast loop, then the app. The second step also makes the two files for the image chip and runs the tests.

```powershell
./camera-app/CalProbe/native.ps1 -Ndk C:\path\to\android-ndk-r16b
```

```powershell
./camera-app/UmbraApp/build.ps1
```

The app is then `camera-app/UmbraApp/build/release/Umbra.apk`.

| Switch | What it does |
|---|---|
| `-Test` | The same app as **Umbra Test**, with a package of its own and two looks inside, in `build/test`. It can sit beside a released one |
| `-Simulation` | A version with a pretend camera for the Android 2.3.3 emulator, in `build/mock` |
| `-Sdk` | The folder of the Android SDK, when it isn't in the usual place |

**The looks inside the test apps.** With no usable look in the folder `UMBRA` on the card, Umbra Test copies Gold 200 at 5500 K (`GOLD55`) and Gold 200 (`GOLD200`) there when it starts, 25.6 MB, and chooses the first. Umbra Probe has only `GOLD55`, 4.4 MB. The simulations do the same. The camera opens after the copy, and the watch closes the app when the card hangs. A file that is there already is never changed. When the card is full, the app says NO LOOKS as usual, and a locked card is refused as before. The looks stay on the card, so other versions of the app and Umbra Lab see them too. The released app has none of this. `UmbraApp/test` holds the code, and `looks.js` in it makes the looks from `desktop` during the build. That can take more than a minute, and is kept in `build/looks`.

It is signed with Android's usual debug key. `-Keystore`, `-Alias` and `-Password` choose another one. **Your build cannot replace an installed original.** Remove that one first, or better, build with `-Test`.

> [!CAUTION]
> A changed app can freeze the camera until the battery is taken out. Read the [notes about the a7](CAMERA-NOTES.md) before you change anything about shooting, saving or memory.

`camera-app/UmbraApp/raw/FRONT.BIN` is the pattern for the RAW files the app writes: the front of an a7 RAW with grey pictures, without dates or a serial number. `neutral.py` next to it makes one from your own RAW.

### Tests of the shooting code

| Command | What it does |
|---|---|
| `python camera-app/UmbraApp/host/sim.py adb.exe --apk Umbra.apk --looks camera-app/UmbraApp/host/looks` | Presses the button in the emulator and compares the photos, the RAW files and the log with what should be there |
| `./camera-app/Probe/native/test.ps1 -Zig folder -Jdk folder` | Compares every way of writing the fast loops with the plain one. Run it after a change in `CalProbe` |

### Many runs with failures

```powershell
./camera-app/UmbraApp/host/harness/harness.ps1 -Seeds 60
```

This runs the real code for shooting and saving on the PC, without a camera or emulator, against the pretend camera in `mock`. Each run takes about half a minute. The seed decides the mode, the number of photos, what fails and when the app is closed. Then fixed rules are checked, such as the order of the saves, one free area during a save, the right look once on every row, the RAW data, and memory given back. It needs only the JDK, Python and Node.js.

| Parameter | What it does |
|---|---|
| `-Repo folder` | Tests the app in another copy of the project |
| `-Seeds 60 -From 1` | How many seeds and the first one. From 1 on, the known dangers run first |
| `-Jobs 2` | Runs at the same time, about 400 MB each |
| `-Seed 17` | One seed again. The log and the card stay in `camera-app/UmbraApp/build/harness/runs/one` |
| `-With 'photos=2 fault=save+fails:1'` | Changes that one run. `HostRun.java` has the names |

A seed repeats the plan of a run, not the exact timing. The menu, the screen, colours and real speed are not in it, and a run without a broken rule does not prove that a camera won't freeze.

### Umbra Probe

```powershell
./camera-app/Probe/build.ps1
```

An app with tests for the camera, see its [README](../camera-app/Probe/README.md). It uses the code of the camera app, so build it again after a change there.

## Umbra Lab for Windows

1. Make a Python environment for the installer part:

```powershell
py -3.12 -m venv .venv
```

```powershell
.venv\Scripts\python -m pip install -r desktop/installer/requirements.txt
```

2. Build it with a finished camera app inside:

```powershell
./desktop/build.ps1 -Apk C:\path\to\umbraLUT-A7-v0.19.1.apk
```

The result is `desktop/dist/Umbra Lab.exe`. With `-NoInstaller` it needs neither Python nor the camera app, and cannot install it.

## The small installer

After Umbra Lab, because it uses its parts:

```powershell
./web/helper/build.ps1 -Apk C:\path\to\umbraLUT-A7-v0.19.1.apk
```

This makes `web/dist/umbraLUT-Installer.exe` and the starter looks in `web/dist/umbraLUT-looks`. Looks in a folder of that name next to the program are used first. Otherwise it fetches them from the address in [web/helper/Downloads.cs](../web/helper/Downloads.cs), the only place with an address. **Change it in your own version.**

## Umbra Lab as one HTML file

Last, because it holds the size and checksum of the installer:

```powershell
node web/build.js
```

It makes `Umbra-Lab.html` in the main folder.

## Tests with windows

They use Edge without sound, with their own profile, library and pretend card, never your real ones.

| Command | What it tests |
|---|---|
| `node web/test/page.js photo.jpg folder file` | The HTML file. Instead of `file` also `site`, `zip`, `ald`, `get`, `mac` |
| `node web/test/cards.js looks "desktop/dist/Umbra Lab.exe"` | Browser and Windows program write the same files |
| `node desktop/test/gpu.js` | Graphics card and processor calculate the same |
| `node web/test/helper.js folder` | The installer with a pretend camera, after `web/helper/build.ps1 -Test` |

> [!CAUTION]
> Never run `desktop/installer/install.py` or the normal installer as a test. They act on whatever camera is connected.

## A release

1. Build in this order: camera app, Umbra Lab, installer, HTML file.
2. Set the release in `web/helper/Downloads.cs` before building the installer.
3. Upload the programs, the `.bin` files from `umbraLUT-looks`, and `SHA256SUMS.txt`. Installers that are already out there ask for their own release, so leave old ones online.
