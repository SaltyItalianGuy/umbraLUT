# Contributing

Thank you for looking at umbraLUT. Every kind of help counts, and you don't have to write code.

## Try it and tell what happened

The most useful thing right now is a report from a **real Sony a7**, also when everything worked. [Open an issue](../../issues/new/choose) and choose "Camera report".

Please look at files before you attach them. RAW files contain the serial number of your camera, and photos can show private things.

## Ideas

Open an issue before you start on something big, so that nobody works for nothing.

## Changing the code

1. Read [AGENTS.md](AGENTS.md) first. It has the map of the code, the hard limits and the tests, for people and for AI agents. [Building](docs/BUILDING.md) says what you need for each part.
2. Run `node --test desktop/test/*.test.js` before you send a pull request.
3. For the camera app, read the [notes about the a7](docs/CAMERA-NOTES.md) first. Say in the pull request whether you ran it on a real camera or only in the simulation.
4. The colour calculation exists twice, in `engine.js` and on the graphics card in `gpu.js`. After changing one, run `node desktop/test/gpu.js`.

Texts in the programs are short, simple English.

For another camera than the a7, start with [Other cameras](docs/OTHER-CAMERAS.md).

## What can't go in

- Files or code from Sony's apps or firmware.
- LUTs, photos or code that you don't have the right to share under a free licence. Say where something comes from.
- Private data: serial numbers, photos with location, names, keys.

## Licence

What you send in is under the same licence as the rest: GPL-3.0-only with the terms in [NOTICE.md](NOTICE.md). Looks made from the film measurements are under CC BY-SA 4.0.
