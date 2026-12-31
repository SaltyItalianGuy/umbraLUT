# What was found and changed for 0.20.0

31 December 2026. **Nothing here has run on a camera yet.** "Tested" means on the PC and in the Android 2.3.3 emulator, which can't show speed, colours or freezes. The code was partly written and reviewed with Claude.

## Camera app

| Found | Changed |
|---|---|
| Every 8th save of a session has its notes enciphered 8 times, which looks like not at all. The RAW of that photo lost its white balance and look | `Header.build` tries 1 to 8 layers, never 0 |
| LITTLE MEMORY after opening again: the second process stayed alive and kept its work memory | It ends itself once everything is saved and the camera is closed (`Leftover`, `Again`) |
| Closing with a fifth or sixth RAW-LUT photo on its way filled all three areas, so its save had no room | The small picture is made first, as in normal shooting |
| Closing in a hurry could save an older photo in place of the newest | The newest one goes back into Sony's place first |
| One failed save while closing made all later photos small | It costs its own photo, and the screen names it. We assume that a save that throws counts as made, nobody has seen it on an a7 |
| A JPEG counted as missing after 15 s, also when nobody had looked at the card | Only time spent looking counts |
| A full Java memory ended the RAW files of the whole session | It costs one RAW |
| The watch could close the app at the end of a 30 s exposure, in a tiny moment | The beat comes first, and the watch reads its limit first |

Most of these were in 0.19.1 too. The fast loops are the same machine code apart from the names, only `RawLook.pack` changed. A review of the merged code found no added work between the button and the exposure.

The card folder is `UMBRA` now, and `ALDER` is no longer read. The file endings stay.

## How it was tested

- **Harness** (`camera-app/UmbraApp/host/harness`): the real shooting code against a pretend camera, with 44 fixed failures. 35 break no rule. It ran shortly before the change for failed saves.
- **Emulator:** 15 of 15 scenarios passed on a build from before the last closing fixes: six quick photos, RAW, 9 RAW-LUT as ARW, 3 as DNG, seven changes of mode, opening five times, errors.

What the other 9 cases show, all known:

- After a chip or save error the waiting photos are saved in full, but without the look (5 cases).
- After a refused shot a photo is only saved small (2).
- A look that breaks off half way can leave rows with and without it in the photo (1).
- With the card pulled out during a RAW, some memory stays held after closing (1).

## Umbra Probe

One app with many tests, see its [README](../camera-app/Probe/README.md). It writes every step to the card before doing it, leaves out a test that froze, and allows only harmless ones after two freezes. The live view and photo tests are locked to the ILCE-7.

## Other cameras

From reading code, the research of Sony LUT Camera and Sony's tables. Not tried anywhere. The aim is the quick method of the a7, not one photo at a time.

- **Sony's Picture Effect+ tables don't fit the quick method.** The 24 MP one has two areas for a whole photo where we need three, and no store of small pieces. The 36 MP and 4 Gb ones don't fit either, the 16 MP one could not be read. Each memory type needs a table of our own, as `chip/areas.py` makes for the a7. Whether another body accepts one is the big unknown.
- **Two areas are too few on their own.** A save needs its photo in one area and the other one empty. If the third area may be used as 24 + 24 MB, two or three photos might queue (a guess).
- **An undeveloped 24 MP photo is about 24 MB**, and Sony's own raw place can't stand in for the free 48 MB.
- **Best candidates:** a6500, a6300 and a7 II, 24 MP with the same memory name as the a7. The a7S II, RX100 IV and V and RX10 II need other sizes. The a7R and a7R II need 72 to 84 MB for one photo.
- **The a6000 is risky.** Sony LUT Camera saw one restart while it saved scaled pictures, and the quick method saves scaled pictures.
- **Three questions decide it:** does the body accept the sharing mode, `INTERIM_PRE_REVIEW_ENABLED` and a divided table together? Can it save an enlarged picture? What does it say about its undeveloped data?
- Bodies from platform 2.10 on, and the a5100, a7S and RX100 III, report a finished file. Such a report can stay away, so keep the check of the card.

Fixed a7 numbers sit in `Pieces`, `Direct`, `BufferTest`, `FullLut`, `PackedLut`, `Modes`, `SonyMap`, `RawOut`, `RawLook`, `Dng`, and in `direct.c` and `rawlook.h`. For a second 24 MP body with 6000 x 4000 photos, `Five`, `Solo`, `Link` and the chip program could probably stay.

Sony's table files belong to Sony and are not in this repository.

## Still open

- The a7 test itself.
- Other cameras: the table generator, a memory test that finds out how many photos fit, an app and an installer of their own in one folder.
- Umbra Lab: the newer version from the website, merged with the fixes found here.
- More tests for the Probe: loops in chip memory, leaving and coming back, very large JPEGs. Written, not reviewed.
