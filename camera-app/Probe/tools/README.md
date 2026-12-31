# Tools for a session with Umbra Probe

For the PC, after the session. They need Python 3.9 or newer and nothing else. They only read the card. Take a copy of it first anyway.

| Command, from the main folder | What it does |
|---|---|
| `python -B camera-app/Probe/tools/report.py CARD` | One table: test, verdict, value, pass rule, what it decides. `CARD` is the card, a copy of it, or its `UPROBE` folder |
| `python -B camera-app/Probe/tools/jpegcheck.py PHOTO.JPG` | Reads a JPEG, or all in a folder, to the last row |
| `python -B camera-app/Probe/tools/hide.py CARD/UPROBE NEW_FOLDER --word NAME` | Copies the logs for sharing, with x in the place of serial numbers and places |
| `python -B -m unittest discover -s camera-app/Probe/tools/test` | Tests all three with made-up files |

State: tested on the PC with made-up journals, logs and JPEGs, and with journals that `Journal.java` wrote in its PC test. Never with a card from a camera.

## The report

`--all` prints every result, `--no-photos` leaves the photos alone. The report also names what never ran, the photos of the probe, the answer about the new loop, and the line for [Other cameras](../../../docs/OTHER-CAMERAS.md). With the whole card it reads umbraLUT's logs in `A7PROBE` too.

| Verdict | Meaning |
|---|---|
| `pass`, `FAIL` | The test ran, and the answer was right or wrong. `FAIL` also when its photo is missing, damaged or another one |
| `run again` | Interrupted, stopped or unlocked. It counts as not run |
| `FROZE`, `HUNG`, `PROBABLY HUNG`, `APP DIED`, `APP ERROR` | As the app said it at its next start. The value names the step |
| `OPEN` | The card was taken out before the app was opened again, so nobody knows yet what it was |
| `partly`, `look at it` | Only for umbraLUT's logs: fewer photos than planned, or slower than expected |
| `climbs`, `not so` | Only for PC2: whether every save enciphers the notes once more |

- U1, U2, U4 and U5 count all logs of the newest version in `A7PROBE`. Give the test build a version of its own. U3, the long exposures, is not judged. Its logs are in the list.
- The rules stand in `TESTS` in `report.py`. A new test in the app needs a line there, and a test checks that.
- The new loop is only decided from times written as `smooth 12.34 ms, worst 13.00, 870 / photo ... / noisy ...`, as `Loops.race` does. 870 means 87.0% of today's loop. When D4 writes them in another way, the report only names the loop in `BESTnnn.TXT` and leaves the rule of 3% to you.

## What they can't do

- `jpegcheck.py` finds a cut file and missing or foreign bytes. **One wrong bit often stays unnoticed**: in a trial with made-up photos, 303 of 400. Look at the photos at 100% too.
- `hide.py` knows common forms only. Names of looks and photo numbers stay in. Look through the copies before you share them.
- Colours are not compared with Umbra Lab. RAW files have their own check, `camera-app/tools/rawcheck.js`.
