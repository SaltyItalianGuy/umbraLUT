# Umbra Studio in the browser, and the small installer

## Umbra Studio as one HTML file

`node web/build.js` makes [`Umbra-Studio.html`](../Umbra-Studio.html) from the files in [desktop](../desktop), which stay the only copy of the colour code and the window. It is one file, loads nothing else and sends nothing anywhere.

| File here | What it is |
|---|---|
| `build.js` | Puts everything together |
| `element.js` | Studio as an HTML element, the camera panel's texts, and "About" |
| `store.js` | Files in a browser, in place of the Windows program |
| `web.css` | What differs from the Windows program |

### What differs from the Windows program

| | Chrome, Edge on a computer | Firefox, Safari, phones |
|---|---|---|
| Looks onto the card | yes, after choosing the card once, while the page is open | as a .zip to copy by hand |
| Ejecting the camera | no | no |
| Installing the camera app | with the small installer (Windows) | with the small installer (Windows) |
| Graphics card | yes | depends, else the processor |

- **Library:** in the browser's database (`alder-studio`) on this computer. Clearing the browser's data deletes it, so "About" saves all looks as a .zip and opens it again. The files inside also open in the Windows program.
- **Card:** the same rules as in `Launcher.cs`. A card has `DCIM` and `ALDER` or `A7PROBE`, only umbraLUT's own files are changed, and each is read back.
- **Two tabs:** only one works at a time, the other one can take over.

Tested in Edge, with a pretend card. Not tried: a real card, Chrome, Firefox and Safari. Their JavaScript could round differently, which would give another checksum for the same look.

### In a page of your own

The build also makes `web/dist/alder-studio.js`, the same Studio as an element:

```html
<script src="alder-studio.js" defer></script>
<alder-studio style="height: calc(100vh - 70px)"></alder-studio>
```

- Styles, ids and scripts of the page and Studio cannot reach each other (shadow root).
- Without a height it is as high as the window. Below 820 pixels wide it becomes one long column.
- `helper="address"` gives the address of the small installer. `desktop-app="address"` shows a link to the Windows program.
- No element around it may have a CSS `transform` or `filter`, or the tutorial's ring lands in the wrong place.
- The page needs HTTPS. Without it browsers switch off the card, the graphics card and the lock between tabs.
- With a Content-Security-Policy: `worker-src blob:`, `img-src blob: data:` and the script's own address in `script-src`.
- In a frame of another website the browser refuses to open the card.

## The small installer

A page cannot install the camera app by itself: WebUSB refuses every Mass Storage device. So there is `umbraLUT-Installer.exe`, one portable file in [helper](helper). It uses the desktop's `Installer.cs`, `Camera.cs` and `Eject.cs`, needs no administrator rights, and leaves nothing behind but itself.

It puts the five starter looks on the card first when the card has none (`Starter.cs`). `looks.js` makes their finished files with Studio's own code and packs 105 MB into 23 MB. The program looks for them

1. in a folder `umbraLUT-looks` next to itself,
2. in the GitHub release, at the address in `Downloads.cs`.

It loads all of them into memory first, and checks the SHA-256 of each download and the CRC-32 of every unpacked file. Without them it still installs the app, says so, and offers "Copy looks" at the end.

The file names contain checksums. When looks change, a new release gets new files and the old release keeps its own, because installers that are already out there ask for the old names.

The program isn't signed, so SmartScreen warns, and PCs with Smart App Control can block it completely. Only a code signing certificate helps with that.

[Building](../docs/BUILDING.md) has the commands and the tests.
