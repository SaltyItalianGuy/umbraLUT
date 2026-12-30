# Grain and halation, version 1.1

> Umbra Studio has this. The camera app 0.19.1 does not apply it yet, so the camera part below describes planned work, and its times are estimates.

Studio's code is [film.js](../desktop/film.js). `film.h`, the version for the camera, is not in this repository yet. [M] measured, [E] estimated. Nothing has run on an a7 yet.

## Order
Halation first (light is added to the photo), then the look, then grain by the brightness of the finished picture. Neither changes the look's table.

## Settings in a look: 16 bytes at 4864 of the ALT2 file
| Byte | Setting | Range | Start | Meaning |
|---|---|---|---|---|
| 0 | "FLM1" | | | anything else: no grain, no halation |
| 4 | Grain strength | 0-250 | 0 | tenths of a brightness level (rms) in the midtones |
| 5 | Grain size | 0-250 | 40 | blur of 0.35 to 3.5 pixels |
| 6 | Grain colour | 0-100 | 0 | 0 is grey |
| 7, 8 | Grain in shadows, highlights | 0-200 % | 70, 40 | share of the midtone strength |
| 9 | Halation strength | 0-250 | 0 | |
| 10 | Halation radius | 0-250 | 25 | 10 to 385 pixels |
| 11 | Halation threshold | 0-100 | 75 | from brightness 128 to 248 |
| 12-14 | Halation colour R, G, B | 0-255 | 255, 60, 15 | |
| 15 | zero | | | |

Where realistic ends [E, by eye]: grain strength 70, size 60, colour 50, shadows 100 %, highlights 70 %, halation strength 60, radius 40. For the threshold it is the other way round: below 60 is past realistic.

- These bytes are zero in the current looks, and the app only checks the fields it knows. So old looks have no effects, and older apps ignore the block.
- Make the ALT checksum (byte 12) after writing the block. **Then put it in byte 12 of the .ALR and renew the .ALR header checksum (byte 8, over 12 to 4095)**, or RAW-LUT refuses the look. The RAW tables themselves stay as they are.
- No block in the old .ALT ("ALT1") format.

Suggested start values [E, by eye; only the order of the films comes from Kodak's data]: Gold 200 grain 45, size 40, colour 30, halation 0-12. Portra 400 grain 38, size 38, colour 30. CineStill 50D grain 22, size 30, colour 25, halation 35. Tungsten 800-type films grain 65, size 50, halation 60, radius 35.

## Camera app
Per look, not on the photo thread: `film_tile` (scratch memory 4 MB while it runs), `film_lists`; for RAW-LUT also `film_raw`. `Film` is about 2.2 MB, `FilmRaw` about 48 KB. Remake the tile only when size or colour changes.

JPEG, per photo:
1. Only if halation is on: read rows 2, 6, 10, 14 of every 16 in bursts, `glow_take` into the row of cells `y>>4` (376 x 251 numbers, set to 0 first). Different 16-row groups can run on different threads. Copy the last column and last row of cells from their neighbours. Then `glow_map` on one thread. If it returns 0, use no glow.
2. In each 32-row job: `glow_line` per row, then `film_row` in place of `look_row`. Use `seed` = a random number per photo. `words` is a multiple of 8.
3. **All off, or the switch in settings is off: call today's `look_row`.** Nothing is computed or loaded.

RAW-LUT: `raw_take` for rows 2, 6, 10, 14 of every 16, `glow_map`, then `raw_film` in place of `raw_any`. `sensor` is SENSOR in engine.js, `shown` the brightness (0-255) of each step from the curve at 896 in the look. The wrong white balance gains would give the halation a wrong colour.

Small preview picture on the camera: leave both out at first. Grain is invisible at that size.

Settings: one switch, "Grain and halation", on by default. Proposal: also show in the look's details whether it has them.

## Studio
Whole photo at full size: `glowMap`, then per row `glowRow`, the look (`blueRow`), `grainRow`. This matches the camera's JPEG path byte for byte, apart from the grain's position (the camera moves it per photo).

Fitted preview at scale z: work on the reduced picture with a cell of 16*z pixels and the same radius times z. Do not run the full-size grain on a small picture, it looks far too strong: make the grain at full size and reduce it together with the picture, or show it only from 50% zoom on. That part has not been built.

## Tests
- Everything off gives today's bytes, JPEG (kinds 15 and 18) and RAW [M, a real 24 MP a7 photo and ARW].
- 32-row jobs in any order give the same photo as one pass, JPEG and RAW [M]. So no seams.
- C and JavaScript: identical bytes with 18 settings, including the maximum of everything [M, 1512 pairs x 703 rows].
- Grain up to 120 moves the average brightness of midtones by at most 0.1 levels; at 250 by up to 0.4, and near black by about 3 [M].
- Old range: 26 settings without grain give version 1's bytes, except 3 with other halation colours that version 1 cut off. Grain has the same strength and texture [M].
- RAW: grain 50 comes out at 4.4 to 5.7 levels in midtones and highlights after developing, 6.7 in deep shadows instead of 4 [M, LibRaw rather than darktable]. Shadows need tuning.
- Not tested: ARM build with the app's gcc 4.9, DNG output, the a7 itself.

## Time per photo, added [all E]
From counted ARM instructions (clang; grey grain 11 per pixel pair, colour 7 more, halation 23 where there is glow) and what similar small steps cost on the a7 before. Earlier estimates of this kind were sometimes too low.

| | 3 cores | 2 cores |
|---|---|---|
| Grey grain | 0.12-0.17 s | 0.18-0.25 s |
| Grain colour, extra | 0.08-0.11 s | 0.12-0.16 s |
| Halation: finding the glow | 0.06-0.10 s | 0.08-0.13 s |
| Halation: applying it, 5-25% of the photo | 0.02-0.08 s | 0.03-0.12 s |
| **All of it** | **0.3-0.45 s** | **0.4-0.65 s** |

**At the maximum:** grain costs the same at any strength and size. Halation at 250/250 reached 60% of the test photo (26% at 35/25), so applying it takes about 0.16-0.21 s on 3 cores, 0.25-0.31 s on 2. With the threshold at 0 as well it was 92%, about 0.1 s more. Making the grain tile takes about twice as long at size 250, once per look. JPEG and RAW + JPEG cost the same. RAW-LUT: grain 0.2-0.3 s, halation 0.1-0.2 s, probably partly hidden behind writing to the card.
On top: the JPEG gets bigger, so saving it takes longer. Test photo with Gold 200 [M, simulated with the a7's JPEG tables]: 3.8 MB without, 6.6 at grain 25, 8.5 at 45, 9.2 at 70 (size 60), 13.4 at 120, **18.5 at 250** with size 40, but only 8.0 at 250 with size 250. Colour is about 1.1 MB of the 8.5.

**Check on the a7 before shipping: does Sony's encoder save a JPEG of 18 to 20 MB?** The largest in the photos used here is 10.9 MB. The app's own check allows 64 MB. If it fails, limit the strength in the app, not in the format.

## Known at the extremes
On flat areas of a whole photo the 1024 x 512 grain can be seen to repeat, faintly, from about size 150 and strength 120. In RAW-LUT strength 250 comes out at 22 to 25 levels in the midtones, but weaker in the highlights (8 at brightness 200) [M].

## RAW-LUT limits
The effects are fixed in the RAW. Noise reduction in the RAW program can smear the grain. Grain is always grey there. The brightness follows the RAW program the look was made for.
