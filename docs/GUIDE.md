# Guide

- [Before you start](#before-you-start)
- [Install](#install)
- [Shoot](#shoot)
- [The menu](#the-menu)
- [RAW](#raw)
- [Make and change looks](#make-and-change-looks)
- [Known problems](#known-problems)
- [When something goes wrong](#when-something-goes-wrong)

## Before you start

- Only the original **Sony a7 (ILCE-7)** works. The installer refuses every other model.
- You use it at your own risk. It has run on one a7 so far, and a freeze can cost the photos that weren't saved yet. Try it at home before you take photos you can't repeat.
- The app is a normal camera app. It doesn't change the camera's firmware.
- In Sony's own menu, set JPEG to size **L** and **3:2**. Other sizes are saved without the look.
- Set **Live View Display** to **Setting Effect ON** if you want to see the look before the photo. With Setting Effect OFF the app leaves the look off the live view, because that froze the a7. Your photos get it either way.

## Install

### With the small installer (Windows)

1. Download `umbraLUT-Installer.exe` from the [releases](../../../releases).
2. Switch the camera on and connect it by USB.
3. Open the program and follow its steps.

It first copies the five starter looks to the card, if the card has none, and then installs the app. It fetches the looks (23 MB) from the release. **Without internet:** download `umbraLUT-Installer-with-looks.zip` beforehand, unpack it, and leave the folder `umbraLUT-looks` next to the program.

### With Umbra Lab for Windows

Download `Umbra-Lab.exe`, open it, and press the camera button, then "Install on camera".

### Windows warns about the program

The programs aren't signed, because a certificate costs money every year. SmartScreen shows "Windows protected your PC". "More info" and "Run anyway" opens it. A PC with Smart App Control can block it completely.

To make sure that you have the right file, compare its checksum with `SHA256SUMS.txt` in the release:

```powershell
Get-FileHash .\umbraLUT-Installer.exe
```

### Remove it

Remove **Umbra** in the camera's own app management, like any other app. The looks are in the folder `UMBRA` on the card.

## Shoot

Open **Umbra** in the camera's app list. The first time, it asks for the shooting mode, the RAW type and the live view, each with what is good and bad about it. The screen is grey for a moment, and a press is ignored until it shows the picture.

| Control | What it does |
|---|---|
| Shutter button | Takes a photo with the look, 6 quick ones in a row |
| Front and rear dial | Aperture and shutter speed, as usual |
| Wheel | ISO |
| Arrows and centre | Left to the camera, for example for the focus magnifier |
| MENU | The looks |
| Fn | The camera settings |
| PLAY | The photo viewer |
| Bin | Closes the app. Photos still in memory are saved first |

- **WAIT** means that a press takes no photo right now. When it goes, shoot again.
- **SAVING 2** shows while the app closes, and in the viewer. Two more photos are on their way to the card then.
- **ALL SAVED** means that you can switch off. **Never take the card out before that.** Photos that wait in memory are lost then.

While the app is open it uses single shooting without the self-timer. Your own setting comes back when it closes.

### The photo viewer

Left, right and the wheel go to older and newer photos, the front dial skips 10. PLAY closes it, and a half press goes straight back to shooting. It cannot delete anything.

## The menu

- On the row of pages, left, right or the rear dial goes to another page. Down, the wheel or centre goes into it.
- Inside a page, up, down and the wheel move, and left, right and the rear dial change a setting.
- The front dial goes to another page from anywhere.
- Under **Looks**, up, down and the wheel only show another look. Centre takes it.
- MENU or a half press closes the menu.

## RAW

**RAW-LUT** writes a RAW file whose colours already carry the look. It opens in a normal RAW program, and you can still change exposure and white balance.

- Choose **ARW**. The other choice, DNG, was damaged once in 0.19. Version 0.19.1 fixes that: 4 of 4 quick DNGs were good on a real a7. That was one short test, so ARW stays the safer choice.
- It can't use auto white balance. If yours is on auto and the look has none of its own, the app asks you. Your own setting comes back when it closes.
- The look is calculated for one RAW program with its normal settings. Choose yours in Umbra Lab under "RAW program". The tuning was measured with darktable, for other programs it is general.

## Make and change looks

Everything happens in **Umbra Lab**, as a Windows program or as [`Umbra-Lab.html`](../Umbra-Lab.html) in the browser. "Tutorial" in the top bar shows it step by step.

### From two pictures

Drop a plain photo and the same photo with the look you want. They have to show the same thing, for example a colour chart or a scene you graded in another program. Umbra Lab lines them up and calculates the look.

Many different colours make a better look. Umbra Lab says how close it got, and warns when the pictures don't fit together.

### From a LUT or preset

"Import" opens `.cube`, `.3dl`, `.look`, `.csp`, `.spi1d`, `.spi3d`, `.vlt`, `.m3d`, `.dat`, `.clf`, CDL, Hald pictures, and Adobe's `.xmp`, `.lrtemplate` and `.dcp`. Presets with sliders are translated, which is an approximation.

### Onto the camera

- **Windows program:** connect the camera or put the card into the PC. Looks with "Keep on the camera" are copied by themselves.
- **Browser on a computer (Edge, Chrome):** press "Choose the camera card" once.
- **Other browsers:** Umbra Lab makes a .zip. Copy the folder `UMBRA` in it to the card.

Eject the camera before you unplug it. The Windows program has a button for it.

### Keep your looks

The Windows program keeps them in `Documents\Umbra Lab\Looks`. The browser keeps them in its own storage, and **clearing the browser's data deletes them**. "About", then "Save all looks" makes a copy.

## Known problems

- With JPEG, the wait after photo 5 can be about 2.6 seconds.
- In the photo viewer a photo can show "This photo cannot be shown" when memory is full. The photo itself is fine.
- After opening the app again you can see **LITTLE MEMORY**. RAW-LUT then takes one photo at a time. Taking the battery out briefly helps. Version 0.20.0 should fix this, but nobody has tried it on a camera yet.
- RAW files of 0.19.1 and older: every 8th photo of a session lost its white balance, date and look. 0.20.0 fixes that on the PC, not tried on a camera yet.
- DNG files from 0.16 to 0.19 can have a damaged stripe. JPEG and ARW were never affected.
- Grain and halation from Umbra Lab aren't applied by the camera app yet.

## When something goes wrong

**The camera doesn't react any more.** Wait 20 seconds, the app closes itself when the camera stops answering. If nothing happens, switch the camera off, take the battery out for a few seconds and put it back. Photos that weren't saved yet are lost.

**The installer doesn't find the camera.** Set "USB Connection" to Mass Storage in the camera's menu, try another cable or port, and close programs that use the card.

**No looks in the app.** Connect the camera to Umbra Lab, or run the installer again. The looks must be in the folder `UMBRA` on the card.

**Something else.** [Open an issue](../../../issues/new/choose) and say what you pressed and what the screen showed. Look at logs and photos before you attach them: they can show private things.
