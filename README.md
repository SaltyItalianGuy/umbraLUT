![A Sony a7 next to the umbraLUT name](docs/images/banner.jpg)

# umbraLUT

**Real 3D LUTs on the Sony a7, faster and better.**

### 🌐 [umbralut.com](https://umbralut.com)

[Open Umbra Studio](https://umbralut.com/studio/) · [Looks from the community](https://umbralut.com/community/)

Film looks for the original Sony a7, applied inside the camera. You press the shutter, and the JPEG on the card already has the colours of Kodak Gold 200, Portra 400 or a look you made yourself.

umbraLUT is three free programs that work together:

| Program | What it does | Where |
|---|---|---|
| **umbraLUT** for the camera | Puts a look on every photo while you shoot, up to 6 quick ones in a row. Can write the look into RAW files too. | [camera-app](camera-app) |
| **Umbra Studio** | Makes, edits and collects looks, and copies them to the camera. For Windows, or as one HTML file for the browser. | [desktop](desktop), [web](web) |
| **umbraLUT Installer** | One small Windows program that puts the app and the first five looks on the camera. | [web/helper](web/helper) |

> [!WARNING]
> The camera app is only for the original **Sony a7 (ILCE-7)**, and you use it at your own risk. So far it has run on one a7. If the camera freezes, only taking the battery out helps, and photos that weren't saved yet are lost. [How well tested is it?](#how-well-tested-is-it)

## What the camera app does

| | umbraLUT 0.19.1 |
|---|---|
| Camera | Original Sony a7 (ILCE-7) only. [What other cameras would need](docs/OTHER-CAMERAS.md) |
| Photos | JPEG, 6000 x 4000 (size L, 3:2). Other sizes are saved without the look |
| Modes | **JPEG** with the look, **RAW + JPEG** (look in the JPEG, untouched ARW), **RAW-LUT** (look inside an ARW or DNG, plus a small JPEG) |
| The look | A real 3D table with 64 x 64 x 128 steps for the camera's own colours, applied to every pixel |
| Quick shooting | 6 photos in a row, then the next one when a place is free |
| While shooting | Aperture, shutter speed, ISO, white balance, focus, look menu, photo viewer |
| Not in it yet | Grain, halation, automatic exposure by the app, zooming into photos, deleting photos |

### How fast it is

Measured on **one** a7 from the app's own logs, with one short series per mode. Another card, scene or look can change the numbers.

| | JPEG | RAW + JPEG | RAW-LUT, DNG |
|---|---|---|---|
| Measured in version | 0.19 | 0.18.1, not published | **0.19.1** |
| Photos in the series | 7 | 8 | 4 |
| Press to exposure, half press held | 0.04 to 0.12 s | 0.03 to 0.11 s | 0.04 to 0.07 s, once 0.27 s |
| Ready again, photos 1 to 5 | 0.6 to 0.9 s | 0.6 to 0.9 s | 0.6 to 0.9 s (4 photos) |
| Ready again after photo 6 | 3.6 s | 4.2 s | 3.9 s (in 0.16) |
| The look on 24 megapixels | 0.8 to 1.4 s | 1.1 to 2.2 s | 1.4 to 2.7 s |
| Everything saved, counted from the first photo | 20.5 s for 7 | about 30 s for 8 | 16 s for 4 |
| Size of a photo | about 4 MB | about 4 + 25 MB | 33.5 MB + 0.3 MB |

- The app is ready about 1.4 to 2 seconds after it starts in JPEG, and about 3.4 seconds in RAW-LUT. The one RAW + JPEG start in these logs took 9 seconds.
- RAW-LUT as ARW took about 2.2 seconds per file in a test app, against 2.6 for DNG. ARW hasn't been run in 0.19 or 0.19.1 yet.
- **Photos wait in memory until they are saved.** If the camera freezes or loses power, the waiting ones are lost. Wait for ALL SAVED before you switch off.
- Battery use and heat haven't been measured.

## The looks

![The same landscape without a look and with Kodak Gold 200, Kodak Portra 400, Kodak Ektachrome E100 and CineStill 50D](docs/images/looks.jpg)

Portra 400, Ektachrome E100 and CineStill 50D are based on [published film measurements](CREDITS.md#film-measurements-by-alchemy-color). Aerochrome style, the fifth look, is a free imitation of infrared film. They change colours and leave the contrast of the film out.

## Try it in two minutes, without a camera

Open [Umbra Studio on umbralut.com](https://umbralut.com/studio/) in Edge or Chrome and drop a photo into it. Or keep your own copy:

1. Download [`Umbra-Studio.html`](Umbra-Studio.html) (the "Download raw file" button on its page).
2. Open it with Edge or Chrome.
3. Drop a photo into it.

Your photos stay on your computer. Your own copy also works without internet.

![Umbra Studio with a photo before and after Kodak Gold 200](docs/images/studio.jpg)

In Umbra Studio you can

- make a look from **two pictures** of the same thing, one plain and one graded,
- open LUTs and presets from other programs: `.cube`, `.3dl`, Hald pictures, Adobe `.xmp` and more,
- change single colours, tones, shadows, midtones and highlights,
- add grain and halation (saved photos only for now, the camera app doesn't apply them yet),
- see the photo exactly as the camera would save it,
- export a look as `.cube` for other programs.

## Install it on the camera

You need an original Sony a7, its USB cable and a Windows PC.

1. Download `umbraLUT-Installer.exe` from the [releases](../../releases).
2. Switch the camera on, connect it by USB and open the program.
3. Follow what it says. It checks that it is really an ILCE-7 before it changes anything.
4. On the camera, open the app list and choose **Umbra**.

The program isn't signed, so Windows may warn about it. You can compare its checksum with the one in the release, or [build it yourself](docs/BUILDING.md).

**[The full guide](docs/GUIDE.md)** explains the buttons, the menu, RAW, and what to do when something goes wrong.

## How well tested is it?

| Part | State |
|---|---|
| Camera app 0.19 | Ran on one real a7: 7 of 7 JPEGs good, no freeze. One of two DNG files was damaged. |
| Camera app 0.19.1, this version | Fixes the damaged DNG. Ran on one real a7: 4 of 4 quick DNGs good, no freeze. |
| Installer | Tested with a pretend camera only, **not yet with a real one**. |
| Umbra Studio for Windows | In use, with automatic tests for the colours. |
| Umbra Studio in the browser | Tested in Edge. Other browsers are untested. |

Known problems are listed [in the guide](docs/GUIDE.md#known-problems). If you try it, please [tell what happened](../../issues/new/choose), also when everything went well.

## Documentation

| | |
|---|---|
| [Guide](docs/GUIDE.md) | Install it, shoot with it, make looks, solve problems |
| [How it works](docs/HOW-IT-WORKS.md) | From two pictures to a photo with the look, and why it is built this way |
| [Building](docs/BUILDING.md) | Build and test every program yourself |
| [Notes about the a7](docs/CAMERA-NOTES.md) | What makes this camera freeze, and what is safe |
| [Other cameras](docs/OTHER-CAMERAS.md) | What only fits the a7, and how to try another Sony camera |
| [Working on the code](AGENTS.md) | Start here if you want to change something, as a person or as an AI agent |
| [The look file](docs/LOOK-FILE.md) | The files on the card, byte by byte |
| [Grain and halation](docs/GRAIN-AND-HALATION.md) | The shared calculation |
| [Changes](CHANGELOG.md) · [Contributing](CONTRIBUTING.md) · [Security](SECURITY.md) | |

## Licence

Copyright (C) 2026 SaltyItalianGuy. The code is free software under the [GNU GPL, version 3 only](LICENSE), with [a rule about the name](NOTICE.md): you may change and share it, but a changed version needs its own name and logo.

Portra 400, Ektachrome E100 and CineStill 50D are under [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/).

umbraLUT stands on the work of others, above all [Sony LUT Camera](https://github.com/EnglandLobster/sony-lut-camera), [Sony-PMCA-RE](https://github.com/ma1co/Sony-PMCA-RE) and [Alchemy Color](https://github.com/alchemy-color/athanor). [All credits](CREDITS.md).

umbraLUT is not made, approved or supported by Sony, Kodak or CineStill. Their names only say which camera and which films are meant.
