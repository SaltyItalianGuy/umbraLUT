# Umbra Studio for Windows

Makes a look from two photos of the same scene, opens LUTs and presets, lets you edit them, keeps all looks in a library, and copies them to the camera card. The browser version in [web](../web) is made from the same files.

This page is for people who want to change the code. [The guide](../docs/GUIDE.md) is for using it, [How it works](../docs/HOW-IT-WORKS.md) explains the idea, and [Building](../docs/BUILDING.md) has every command.

## The files

| File | What it does |
|---|---|
| `engine.js` | All colour work: matching, lining up, edits, .cube, the camera's tables. No page access |
| `luts.js` | Opens LUTs and presets of other programs |
| `liveview.js` | The matrix and curve for the live view |
| `looks.js` | The saved look format, imports, names on the card, and what the sync may do. No page access |
| `photo.js` | A photo at full size, graded and saved as the a7 does it |
| `film.js` | Grain and halation, see [its description](../docs/GRAIN-AND-HALATION.md) |
| `gpu.js` | The same calculations on the graphics card |
| `samples.js` | The pictures in the camera's look menu |
| `app.js`, `index.html`, `style.css` | The window. Only the `store` object in `app.js` talks to the program |
| `gold200.look.json`, `camera/` | The starter looks and the sample picture |
| `launcher/` | The program: opens the window with the Edge engine in Windows, writes to the card, ejects and installs |
| `installer/` | Puts the camera app on the camera |

To change the name: `APP_NAME` in `app.js`, the title in `index.html`, `launcher/Launcher.cs` and `build.ps1`.

## Files for the camera
`NAME.ALT` is the finished look, see [the look file](../docs/LOOK-FILE.md). The older layout is described in `LookFile.java` in the camera app. `NAME.ALD` is the live view profile. Both go in `ALDER` on the card.

## How edits work
Edits are applied after the match, both in the LUT and on the final image. That gives the same result as editing the final image first, without matching again after each change.

## The library
`Documents\Alder Studio\Looks` holds one `.look.json` file per look. Deleted looks move to `Deleted looks` next to it. `settings.json` holds the sync switch, whether the strip is folded (key L), and what was sent to the card, and `preview.jpg` the last plain photo.

A look file is JSON:

| Field | Meaning |
|---|---|
| `format` | `alder-look-2` (`alder-look-1`, from the first version, still opens) |
| `name` | up to 31 characters |
| `slot` | file name on the card once it has been sent, otherwise empty |
| `sync` | false leaves the look out of the sync |
| `builtin` | true for the starter looks: changes go into a copy |
| `kept` | true for imported looks: they stay as imported, and a change or a typed name makes a new look |
| `edits.hue` | per colour, in quarter degrees, -720 to 720. Up to 100 (25 degrees) the maths is the same as in older versions |
| `amount` | strength of the LUT, 0 to 1 |
| `kelvin` | Fixed white balance on the camera, 0 means none |
| `steps` | 64 or 128, only for camera apps that cannot read the new table. Missing means 64 |
| `editor` | the RAW program for this look, empty for the preferred one |
| `edits` | the sliders, as in `neutral()` in `engine.js` |
| `lut` | null, or `n` (steps per side) and `data`: base64 of 16-bit little endian values, 0 to 65535, in red, green, blue order with red changing fastest |
| `base` | what it is based on when that has terms of its own: `gold200`, `portra400`, `e100`, `cine50d`, or `table` for an opened camera table that only holds the credit. It stays through every change and copy, and stands in an exported .cube as `# umbraLUT-based-on:` |
| `uid` | 32 characters, made once when a look is first kept the same on several devices |
| `from`, `note`, `warn`, `created` | where it came from, the match result, and when it was made |

The finished look is the LUT at its strength, then the edits.

## Camera sync
- One way, library to card, 2.5 seconds after the last change or when a card appears. A camera card is a removable drive with `DCIM` and an `ALDER` or `A7PROBE` folder.
- Only `ALDER\NAME.ALT` and `ALDER\NAME.ALD` are written, never P01 to P32. Each file goes to `NAME.TMP`, is read back, and is then renamed.
- A file that this library did not write is never replaced without asking. Nothing is removed from the card without a press.
- Another program can pause sync with `Documents\Alder Studio\card-in-use.txt`. It counts for 10 minutes after its last change.
- Camera app 0.54 uses the first `.ALT` by file name for photos, so more than one look on the card changes which one it uses.

## Ejecting the camera
`launcher/Eject.cs`. The button shows while exactly one camera card is connected (with more, there is one for each in the sync panel). It finishes a waiting sync, then:

- The a7 by USB (`USB\VID_054C`, disk `Sony DSC`): Windows' own safe removal of that USB device, which also holds the camera's small PMHOME drive.
- A card in a reader: only that card, because a reader can hold others.
- Not certain which device it is, in use, or `card-in-use.txt` is fresh: nothing happens, and the reason is shown, with the program's name when Windows knows it. It is never forced.

After that the drive is ignored until it was really unplugged, or until "Use it again".

## Looks from other programs

`luts.js` reads them. Files are recognised by their content. Every format is checked in `test/luts.test.js` with one known look and one that changes nothing, in files the test makes itself, because no real files of other programs may be in here.

- Tables: .cube (Resolve and Adobe, 1D, 3D, both), .3dl, .look (Iridas), .csp, .spi1d, .spi3d, .vlt, .m3d and .mga, .dat, Truelight .cub, CLF and CTF (matrix, range, CDL and tables only), CDL, plain rows of numbers.
- Pictures: Hald CLUT, strips and squares of tiles, either way up, as PNG or TIFF.
- Adobe creative profiles (.xmp with a colour table): the table in its own colour space. The text form is described from published notes on Adobe's DNG SDK, and none of its code is in here.
- Camera profiles (.dcp): only the look table and the tone curve. They expect scene brightness, so a photo first goes back through a typical camera curve (`CAMERA`), which is an estimate.
- Presets (.xmp, .lrtemplate, .dng): the sliders are translated to Umbra Studio's own maths, which is an approximation. What a LUT cannot hold is listed in the look's note.
- Not read: .icc (describes a device), .zip.
- Where a format does not say whether red or blue counts fastest, `ordered` takes the order in which the table follows its own input.
- LUTs for flat log footage are noticed by their shape and name (`logOf`). The switch puts a conversion from photo to that footage in front (`adapt`), and keeps the untouched LUT in `raw`.

## Importing
An `.ALD` holds only the live view: one matrix and one curve. Across all colours it is about 5 off its look (CIEDE2000), and up to 17 on strong ones. So when its `.ALT` is picked too, or is in the same folder, the `.ALT` is opened instead. They are matched by the checksum inside the `.ALT`. A lone `.ALD` opens as "NAME live view" and is not kept on the camera. Live view is fitted again from the opened `.ALT`, on average within 0.25 of the original `.ALD`.

## The picture in the camera's look menu
`samples.js` makes them, `sync.pictures` in `app.js` copies them to `ALDER\SAMPLE` on the card. Camera app 0.8 and newer read them (`SampleFile.java` there). Without them, or with damaged ones, the camera makes its own.

- `BEFORE.SMP` is the plain picture. `XXXXXXXX.SMP` is the picture with one look, named after the checksum in that look's `.ALT` (offset 12). There is one for each look inside the camera app (`camera/`, keep these the same as in the camera app) and each look kept on the camera.
- Header, 32 bytes, little endian: `SMP1`, u16 width 428, u16 height 239, u32 picture id, u32 look checksum (0 in BEFORE), u32 CRC-32 and u32 length of what follows, 8 zero bytes.
- Then the finished pixels, R<<12 | G<<8 | B<<4 | 15 as u16, dithered as in the camera app. `BEFORE.SMP` also has the picture as U Y0 V Y1. The picture id is the CRC-32 of those bytes.
- `BEFORE.SMP` is copied last. The camera ignores pictures with another id, so a copy that stops halfway never mixes two pictures.
- The chosen picture is kept as `camera-picture.jpg` in the library folder. `camera/sample.yuv` is the landscape of the camera app.
- Deleting a look, or no longer keeping it on the camera, does not remove it from the card. The status says how many extra looks are there.

## Fixed white balance
`kelvin` in a look is 0 (the camera keeps its own white balance) or 2500 to 9900 in steps of 100. Studio only stores it, because a JPEG has its white balance baked in. In the `.ALT` it sits at byte 48: `W`, `B`, then the kelvin value as u16. These bytes held the checksum of the `.ALD`, which cameras ignore since 0.7, so older versions still open the look. Camera app 0.14 and newer follow it.

## The camera table
Every look uses one table: 64 steps for U, 64 for V and 128 for Y, at places that were searched for, read with void-and-cluster blue noise. Everything Studio shows and saves is made with it. The file for the camera and the exact calculation are in [the look file](../docs/LOOK-FILE.md).

The camera app says in `ALDER\APP.TXT` what it reads. Only with `look 2` in that line does the sync send the new files. Older versions leave a new file out of their list, so they keep getting `ALT1` with 64 even steps, or 128 for looks that had that chosen before (`steps`, no longer in the window) when the line has `steps 64 128`. With `look 3` every look also gets its finished RAW tables, `.ALR`, 2 MB for each white balance. Up to 8 workers (`crew` in app.js, at most half of the threads) share this work: each table in 8 pieces, and the JPEG files and menu pictures one look per worker. They end 20 seconds later. It changes by itself once the camera can read the new ones. If an older camera app is put back, delete `APP.TXT`.

## The RAW program
`editor` in `settings.json` is the preferred program, `editor` in a look overrides it, empty means the preferred one. `EDITORS` in `engine.js` has them. "No preference" uses darktable's normal setup (sigmoid), untested programs a general tuning, and the window says so. To add a measured one, add its numbers there and its line in `EDITOR_TEXT`.

## How a picture is drawn
`photo.js` grades the open photo at full size with the camera's own calculation, in a background worker. The planes come straight from the JPEG, without a detour through RGB.

- Whole: the finished full-size result, averaged in blocks of up to 4 x 4 pixels. The noise averages away as it does in the real photo.
- Zoom (wheel, pinch, + and -, drag to move): `state.zoom` is screen pixels for each photo pixel, 0 fits. The canvas is moved at once (`fit`), then the part on screen is made again: from 100% on with `Photo.region`, below that averaged as in the whole picture.
- 100% (key Z, double-click, or the button): the finished pixels after the a7's own JPEG compression, one per screen pixel.
- While a slider moves, the averaged plain photo goes through the LUT, about 70 ms per picture. It is within 0.5 of 255 of the exact picture on average.
- A photo smaller than its place on screen, the frames in the strip and the menu pictures show the average that the pattern has.
- "This photo with the look" saves the full-size JPEG with the a7's Extra fine tables.

Compared with three photos that an a7 saved twice from one exposure, plain and with a look (older table): 0.63 apart per pixel on average in CIELAB, 0.30 for colour alone. Without the look they are 4.4 apart. What stays comes from starting with a saved JPEG, where the camera grades before saving. Photos with a colour profile, such as phone pictures, are converted to sRGB first. The screen's own colours are not corrected.

## Grain and halation
They are not colours, so a look keeps them apart from its edits, in `film` (absent when off). `film.js` is the shared calculation from the camera's side, [this page](../docs/GRAIN-AND-HALATION.md) its description. To take over a new version, replace everything except the first and last lines, which turn it into a function so that the workers get it too. `MAX` and `REAL` in it are the ends of the sliders and the marks where realistic ends.

- **Camera files:** 16 bytes at 4864 of the .ALT, all zero without them, so other looks keep their files byte for byte. The .ALR carries the new checksum of the .ALT.
- **Elsewhere:** `.look.json` has them as `film`. A `.cube` has a line `# umbraLUT-film:` with the same 16 bytes, which other programs skip.
- **Picture at rest and saved photo:** halation, look and grain in rows at full size, the same bytes as the camera code, and only then made smaller. Any cut-out equals the same part of the whole photo.
- **While a slider moves:** the reduced photo gets the average of the same glow and the same grain (`glowSmall`, `grainSmall` in photo.js). In the tests that is within about 1 level (rms) of the finished picture.
- The small pictures of the looks and the camera's look menu leave them out. "film 1" in APP.TXT means that the camera app applies them. 0.19.1 does not say so yet, and Studio tells the user that an update is needed.

## Strong single colours

`sat` runs from -100 to 300, `lum` from -300 to 300, and `high` and `low` (highlights and shadows of one colour) from -100 to 100. Up to 100 the calculation is the old one, checked against `test/colours-before.json`. Beyond it, and for `high` and `low`: weak colours and near-blacks get less, because there noise decides the colour of a pixel. The change in brightness slows down towards .45, about what the camera's table can hold (127 of 255), and colours slow down before the edge of what sRGB can show. If the table still runs out of room, the picture on screen shows it, because it is made with the same table.

## Brightness masks

Three masks (shadows, midtones, highlights), each with four handles for its range and its own exposure, contrast, saturation, hue, warmth and tint. They depend only on the brightness of a colour, so they are part of the LUT and need nothing new on the camera. Brightness is taken after the tone sliders and the single colours, and before split toning. `maskCurve` keeps dark below light. The edges are never narrower than 8 of 100.

## The range of a single colour

`edits.range` in a look file, only there when a range was changed: `{band number: {hue, sat, lum}}`, each part four numbers in order (fades in from, full from, full to, fades out to). `hue` is in degrees from the band's own hue (`BANDS` in `engine.js`), `sat` and `lum` run from 0 to 100. Without it the old calculation runs, so older looks give the same files as before. What several bands do to one colour adds up. Greys are left alone as before.

The brightness range shows right under the colour range. Each colour has one range for all its sliders, so its dark and its bright part cannot get different settings yet.

No fade is narrower than 12 degrees, or 8 for saturation and brightness (`SOFTEST`). The table in between has 33 steps per colour, so a harder edge comes out about as soft anyway, only less evenly. With these limits no bands showed in smooth gradients and on a plain wall in a photo with 64 steps. `edits.show` (band number + 1) turns everything outside a range grey. It is only used for the picture on screen and never saved.

## The master of a look
A look is its source (`lut`), strength and sliders, kept apart. `master` in `engine.js` calculates the finished colour from them directly. The JPEG table (`tableFromLook`), the .cube exports (33, 65 or 129 steps) and the RAW look cube ask it at each of their own steps. Only these go through a 33-step copy: the picture while a slider moves, the thumbnails, the live view profile, and table entries far outside of what a screen shows.

- An opened LUT with an input range, a curve in front or more than 65 steps keeps those steps as they were in `lut.chain`, as 32-bit floats. `lut.data` is then a copy that older versions of Studio can read. Sources made of functions (Adobe sliders and profiles) are still sampled once, at 33 to 65 steps.
- A LUT made from two photos keeps its 32-bit values (`exact`) and its colour pairs with the settings of the fit (`fit`).
- A look opened from an .ALT only has what that table held.
- The RAW cube in the camera file has 33 steps, so looks with sliders are less exact in RAW than in JPEG. More needs a new file format in the camera app.

`test/master.test.js` checks it.

## The graphics card

`gpu.js` calculates the finished RAW tables, the menu pictures, the picture while a slider moves and the finished picture on the graphics card (WebGPU, which the Edge window has). 200 entries of every RAW table are compared with the processor before a file is made. When there is no card, or it fails, does not answer or calculates wrongly, the processor takes over by itself: `crew` for the camera files, the worker itself for pictures. The `.ALT` is always made by the processor, because its checksum says whether a card is up to date.

The colour calculation therefore exists twice, in `engine.js` and in the shader. After every change to one of them run `node test/gpu.js [folder with looks] [photo.jpg]`.

## Installing the camera app
Camera button, "Install on camera". It installs the camera app that is inside the exe.

- `installer/pmca`: ma1co's Sony-PMCA-RE (MIT, commit a82f5ba). Only the files for installing an app. From `usb/sony.py` the parts for firmware, service mode and camera settings were removed, `getModelName` was added (a short form of ma1co's `getCameraInfo`).
- `installer/install.py`: finds the camera, stops with any model but the ILCE-7, switches it to install mode, hands over the app, and prints one line per event. It waits up to 60 s for the switch and 180 s for a silent camera.
- `installer/pack.py`: makes `dist/installer.zip` with the signed Python from python.org, so no Python has to be installed.
- `launcher/Installer.cs`: unpacks that into the temporary folder, runs it, and deletes it again.

The looks go on the card first, while the camera is still a drive. Then the camera changes to install mode by itself:
1. `Camera.cs` finds the one Sony camera by its USB device and the name it gives itself, and its card by the same device. Only `ILCE-7` goes on. `install.py` asks the camera itself again before it switches anything. The serial number is never read out.
2. `sync.add` writes the kept looks that are not on the card. It never replaces or removes a file. A library that never installed anything gets the starter looks first, unless the card has looks.
3. `Eject.Release` has Windows write everything and close the card's file system. The drive letter stays, because the installer talks to the camera through it.

Without a usable card, "Install without the looks" goes on, and the sync copies them later.

**Never run `install.py` for a test:** it acts on whatever camera is connected. `test/camera.py` is a pretend a7 (USB messages, TLS 1.0, unpacking the app). It was written from ma1co's code, so it cannot show how a real a7 behaves. After a failure the details are in `Documents/Umbra Studio/last install problem.txt`.

## Starter looks
Kodak Gold 200, Kodak Portra 400, Kodak Ektachrome E100, CineStill 50D and Aerochrome style. The last one is a style, not a simulation: it guesses infrared from the colour. `camera/make-aerochrome.js` makes it from a .cube. [CREDITS.md](../CREDITS.md) says where the film measurements come from.

## Design
The only colour on screen belongs to the photos. The rest is neutral grey, with a mid grey around the photo, so nothing tints how a look is judged.
