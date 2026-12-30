# Our own files for the image chip

Two files that umbraLUT needs beside its Java code, both made from the scripts here:

- `copyrows.py` makes `libumbracopy.so`, a program for the image chip that copies rows of a picture.
- `areas.py` makes `libumbramap.so`, the table that tells the camera how to divide the image memory.

They end in .so only because Android unpacks nothing else into the app's library folder.

## What the copy program has to do
The app gives it one block of eight 32 bit numbers: source, target, width in pixels of two bytes, rows, 0, row step of the source,
row step of the target (both in pixels), address of a status byte. It copies the rows and then sets the status byte. 0 is good.
Rows are at most 16384 bytes, and all addresses and row lengths are multiples of 8. Otherwise the status is 1 and nothing is copied.
The byte after the status is set to 0x55, so that a test can tell this program from another one.

## How the chip works
Found by watching what a working program asks of the chip, in a simulation on the PC. The instruction set is the one published in
github.com/ma1co/SA-DSP. That project has no licence, so nothing of it is in here. Names are ours.

File: 512 bytes of header, then the start block, up to a multiple of 256 bytes, then one 32 bit number: the sum of all numbers before it.
The chip starts at the first byte of the start block, in the camera's memory. The program has its own 96 KB of fast memory from 0.

| Address | Meaning |
|---|---|
| 48004, 48024 | bits 103 switched on at the start |
| 48008, 48240 | set to FFFF and 0 at the start |
| 481C0 | address of the app's block |
| 481C4 | address of a table of 22 address windows, or 0 |
| 49D30 to 49D3C | opens a view at 5FFFFE00 on that table: 0, table, FFFFFFFF, 5FFFFE00, then 1 |
| 49E00 | the 22 windows in use: on, base, length, begin as the app sees it. Each is switched off, filled and switched on |
| 49C80 | where the camera's memory begins |
| 48234, 48230, 48208 | list for the copy unit, 1 to start, 10000 to be woken when it is ready |
| 48200 | FFFEFFFF takes back the wake-up |
| 4825C | 1 when the program itself runs |
| 48170, 48100 | not 0 while written bytes are still in the cache, and where 8 KB can be read to push them out |
| 49804 | not 0 while the chip is still busy |
| 48020, 48024, 48000, 48004, 48208, 48030, 48258 | the way to say that all is done: 0, 2, 0, 2, 0, bits, bits |
| 48174, 49C00 | if one is not 0, bit 20 belongs to these bits |

An entry in the list for the copy unit is four numbers: outside address, inside address / 4, (bytes - 1) << 16, 0. Reading has 3FF80000 added
to the second number, writing 80000000 + ((bytes - 8) << 16). The list ends with 1, 40000000, 0, 0.

The old program also wrote about 235 characters to a serial port for every copy, and waited for each one. Ours does not.

## Checking on the PC
`sim.py` is a small model of the chip: `python copyrows.py x.bin`, then `python sim.py x.bin`. It lists every step on the hardware and says
whether the rows arrived. It only knows what is written above, so it cannot prove that the real chip agrees.
