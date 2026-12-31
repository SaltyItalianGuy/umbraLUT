# The look files on the card

For people who want to read or write them in their own program.

## The look, ALT2

`UMBRA\NAME.ALT`, 2317894 bytes, all numbers little endian. Written by `writeLook2` in `engine.js`. Camera apps before 0.15 refuse it, so Studio sends it only when `UMBRA\APP.TXT` contains `look 2`.

| Byte | Content |
|---|---|
| 0 | `ALT2` |
| 4 | u16 5120, header bytes |
| 6 | u8 1, the noise pattern (1 = the 64 x 64 void-and-cluster pattern below) |
| 7 | u8 4, bytes per table entry |
| 8 | u32 2312774, bytes after the header |
| 12 | u32 CRC-32 of everything from byte 16 to the end |
| 16 | name, UTF-8, 1 to 31 bytes, zeros up to 32 |
| 48 | `WB` and u16 kelvin (2500 to 9900 in hundreds), or zeros: no fixed white balance |
| 52 | u8 64, 64, 128: number of steps for U, V, Y. 55 is zero |
| 56 | u8 64, 128, 64: number of steps for red, green, blue in the RAW table. 59 is zero |
| 60 | u8 33, side of the RAW look cube. 61 to 63 are zero |
| 64 | 256 bytes: the places of the U, V and Y steps, 0 to 255 |
| 320 | 256 u16: the places of the red, green and blue RAW steps, 0 to 2047 |
| 832 | RAW program, 8 characters filled with zeros: `STANDARD` (no preference), `DTSIGMOI`, `DTAGX`, `DTFILMIC`, `DTLEGACY`, `DARKTABL`, ... Only for showing: the numbers below are always complete |
| 840 | u32 version of its tuning |
| 844 | float fade from, fade to, white, keep |
| 860 | 9 floats: M, row by row |
| 896 | 897 floats: the tone curve Tl, light to linear light, 64 per octave from 1/4096 (light `2^o*(1+j/64)`, o = -12 to 1, then 4). Straight line from 0 to the first |
| 4484 | 9 floats: M2, row by row |
| 4520 | u32 light, 0 or 1 |
| 4524 | float norm, -1 for "on each channel". 0 is a real value |
| 4528 | zeros |
| 4608 | credit, UTF-8, zeros up to 4864. Show it with the look's details |
| 4864 | 16 bytes for [grain and halation](GRAIN-AND-HALATION.md), or zeros. Zeros up to 5120 |
| 5120 | 524288 entries `[~dU, ~dY, ~dV, ~dY]`, order U, V, Y (Y fastest): index `u<<13 or v<<7 or y` |
| 2102272 | 33 x 33 x 33 x 3 u16, 0 to 65535: the look for RAW, sRGB in and out, red fastest, then green, then blue |

## JPEG calculation
`blueRow` in [engine.js](../desktop/engine.js) is Studio's version, `look_row` in [direct.h](../camera-app/CalProbe/direct.h) the camera's.

For a value x with step below n[i] and step above n[i+1]: at or below the first step, or at or past the last one, take that step. Otherwise `w = n[i+1]-n[i]`, `f = floor((32*(x-n[i])+w)/(2*w))`. If f is 16, take the upper step with f = 0. The upper step is taken when `noise + f > 15`.

Noise: `BLUE16` in engine.js, 64 x 64, row = picture row & 63, column = pixel pair & 63. Each u32 has four values from 0 to 15, lowest byte first: U, Y0, V, Y1.

Both pixels of a pair use the same U and V step and their own Y step. With A and C the stored (inverted) U bytes of the two entries, signed, and `up = (row + pair) & 1`: `U += ~((min(127, A+up) + C) >> 1)`. V the same. `Y += ~stored` for each pixel. Everything is limited to 0 to 255.

## RAW calculation
Studio does this in `rawTable` in [engine.js](../desktop/engine.js). The camera app does not calculate any of it since 0.16, it reads the finished tables below.

Once per white balance, w = (red gain, 1, blue gain): the front matrix F is M when light is 0. When light is 1, F = M x A, only 3 x 3 work:

- `r = d65_gains / w`
- `W = srgb_to_xyz x sensor_to_srgb x r`, scaled so that its middle value is 1
- `CAT = inv(cat16) x diag(cat16 x white_xyz / (cat16 x W)) x cat16`
- `A = inv(srgb_to_xyz) x CAT x srgb_to_xyz x sensor_to_srgb x diag(r)`

These constants belong to the a7:

- sensor_to_srgb [[2.0125154030019154, -0.9049987380673133, -0.10751666493460224], [-0.11958248578343304, 1.564074772460691, -0.44449228667725793], [0.04015676726889446, -0.46065230623060816, 1.4204955389617135]]
- d65_gains [2.758395875994909, 1.0, 1.2386811554272552]
- srgb_to_xyz [[0.4124564, 0.3575761, 0.1804375], [0.2126729, 0.7151522, 0.072175], [0.0193339, 0.119192, 0.9503041]]
- cat16 [[0.401288, 0.650173, -0.051461], [-0.250268, 1.204414, 0.045854], [-0.002079, 0.048952, 0.953127]]
- white_xyz [0.95047, 1.0000001, 1.08883]

For each entry of the table:

1. Steps to light (black off, 0 to 1), white balance (w), then `x = F x light`. Do not normalise the matrix rows.
2. `pos = max(x, 0)` for each colour. The rest, `x - pos`, is kept for step 8. `s = max(1, largest of pos / white)`, `u = pos / s`.
3. tone(u): with norm -1, Tl on each channel. Otherwise `n = norm * brightness + (1 - norm) * largest channel` and `u * Tl(n) / n`. Then M2, nothing below 0, the sRGB curve, limited to 0 to 1. That is the picture e.
4. The look cube on e gives z.
5. back(c): sRGB to linear, inverse of M2, nothing below 0, inverse of the tone step (with a norm: `v * Tl^-1(n) / n`, with n taken from v in the same way). `t = max(u + back(z) - back(e), 0)`. Not back(z) alone.
6. keep: Y and Z are the brightness (.2126, .7152, .0722) of u and t, both divided by white. `Zn` = Z limited to between `keep*Y` and `1 - keep*(1-Y)`. If Zn > Z, add `(Zn-Z)*white` to all three colours, otherwise multiply all three by `Zn/Z`. Then multiply by s.
7. Fade back to pos between "fade from" and "fade to" (smoothstep) on the largest of the three sensor values BEFORE white balance. Never leave the fade out: blown areas turn coloured.
8. Add `x - pos`, then the inverse of F, the white balance taken off again, and back to steps, rounded.

The RAW places at 320 are 64 for red, 128 for green and 64 for blue.

## Finished RAW tables ("ALR1", look 3)
With `look 3` in `APP.TXT` (camera app 0.16 and newer) Studio sends `UMBRA\NAME.ALR` too. The app ignores the look cube and the tuning numbers in the `.ALT`; Studio still needs the cube to open such a file again. "RAW calculation" above is what Studio does (`rawTable` in `engine.js`), straight from the look, without the 33-step cube.

| Byte | Content |
|---|---|
| 0 | `ALR1` |
| 4 | u16 4096, header bytes |
| 6 | u8 number of tables, 1 to 64. 7 is zero |
| 8 | u32 CRC-32 of bytes 12 to 4095 |
| 12 | u32 the checksum at byte 12 of the `.ALT` it belongs to. If it differs, the two do not belong together |
| 16 | u8 64, 128, 64: steps for red, green, blue. 19 is zero |
| 64 | 256 u16: their places, 0 to 2047, as at 320 in the `.ALT` |
| 1024 | 32 bytes for each table: 24 bytes Sony mode name filled with zeros, u16 kelvin (0 for presets), u16 red gain, u16 blue gain (of 1024, green is 1024), u16 0 |
| 3072 | u32 CRC-32 for each table |
| 4096 | the tables, 2097152 bytes each, without gaps |

A table has red fastest, then green, then blue: index `b*8192 + g*64 + r`. One entry is a u32 with the change in sensor steps: red (11 bits, signed) << 21, green / 2 (10 bits, signed) << 11, blue (11 bits, signed).

A look without its own white balance has the nine presets (18878464 bytes), one with its own kelvin has only that `color-temp` table (2101248 bytes). Kelvin values between the measured ones come from a smooth line of log(gain) over 1/K. Tint is always 0. Every further white balance costs 2 MB per look.

Order on the card: the old `.ALD` and `.ALR` are removed, then `.ALR`, `.ALT`, `.ALD` are written.

## The live view, ALD

One matrix and one curve, which is all the live view can do. `liveview.js` makes it. It is only close to the look.
