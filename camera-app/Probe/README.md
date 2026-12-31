# Umbra Probe

A test app of its own for the Sony a7. It answers open questions about the camera in one session. It installs beside umbraLUT as `cam.umbra.probe`.

State: built, and its journal, plan and lists tested on the PC. Never run on a camera. The rules in [AGENTS.md](../../AGENTS.md) hold here too: only the owner of a camera installs it.

## Build

From the main folder, after [Building](../../docs/BUILDING.md):

| Command | Makes |
|---|---|
| `./camera-app/Probe/build.ps1` | `build/release/Probe.apk` |
| `./camera-app/Probe/build.ps1 -Simulation` | `build/mock/Probe.apk` for an Android 2.3.3 emulator, `cam.umbra.probesim` |

Parameters are the same as for umbraLUT: `-Sdk`, `-Keystore`, `-Alias`, `-Password`. `../api10.jar` and `../CalProbe/lib/armeabi/libstrip.so` have to be there. Node.js makes the built-in look with Umbra Lab's own code. The first time that takes up to a minute, afterwards it is kept in `../UmbraApp/build/looks`.

The build takes umbraLUT's sources as they are (`UmbraApp/app`, `UmbraApp/engine`, `UmbraApp/test/Builtin.java`, `CameraView/src`) and changes nothing outside this folder. Only `Trace.java` is copied, with another folder and file name. New files are found by themselves:

| Put it in | It becomes |
|---|---|
| `app/*.java`, `src/**/*.java` | part of the app |
| `host/*Test.java` | a test on the PC, run with an empty folder as its argument |
| `lib/armeabi/*.so` | a library in the app |
| `sim/**/*.java` | part of the simulation only |

Buttons in the simulation, by scan code:

```
adb shell am broadcast -a probe.sim --ei scan 108 --ei times 3 --ez screen true
```

103 up, 108 down, 232 centre, 514 MENU, 595 bin. `--ei hold 3500` holds the button. `--ez screen true` prints the text of the screen under the log tag `PROBE`. `--ez crash true` makes an error. A file `UPROBE/MODEL` on the card with `ILCE-6000` in it makes it another camera.

## On the camera

Up, down and the dials choose, the centre button runs, MENU or the bin leaves. "Next test" and "Run all without photos" stand on top. A test with a photo always asks first.

P3 and P4 need a look. They take the first one in the folder `UMBRA` on the card. **When there is none that works, the Probe copies its own there**, Gold 200 with a fixed 5500 K (`GOLD55`, 4.4 MB). This happens before the camera opens, with a record in the journal and under the guard. A file that is there already is never changed. When the card is full, the test only says that it needs a look. The other tests write nothing outside `UPROBE`, except photos.

A test that froze is left out from then on. Holding MENU for 3 seconds on it unlocks it. After two freezes only the facts can run. The journal remembers this, and what has passed, until the `JOUR` files are taken off the card. On another camera than the ILCE-7 only the facts are there, and the code of the other tests is not even loaded.

| File in `UPROBE` | What |
|---|---|
| `JOUR0001.TXT` | The journal. A record is on the card **before** each step, so the last one says where it froze |
| `RUN00001.TXT` | All results of one part |
| `LOST001.TXT` | The spare log of a part that did not end normally |
| `REPORT01.TXT` | One line for each test, from "Write the report" |

## The facts

F1 to F19 open no camera and load none of our own libraries, so they may run on every Sony camera that installs apps. F16 and the odd names in F17 are only for the a7.

| Test | Writes down |
|---|---|
| F1, F2, F18 | Model, firmware, dials and zoom, as Sony's software reports them |
| F3 | Names and sizes of the memory tables, and whether each begins like one. Never their contents |
| F4, F5 | Sony's libraries, the checksum of `libcameraseq.so`, and whether the names that lead to a photo's memory stand in it. It is read as a file and never loaded |
| F6 | Methods and fields of Sony's classes. The classes are looked at and not started |
| F7, F8 | Processor, clock, memory, and what lies in the app's own space |
| F9 | Processes of umbraLUT and of the probe that are still there |
| F10 | Where the private folder and the card lie, and how much room they have |
| F11 | Whether Picture Effect+ is installed and lets others read its library folder. Nothing about other apps |
| F12, F13 | How exact the clocks are, and what a record in the journal costs |
| F14, F15, F16 | Of the photos in the newest folder: how long a list of them takes, their numbers and sizes, how often Sony enciphered their notes, and how two RAWs are built. No picture, date or place |
| F17 | Which names and moves the card allows, with files of its own that it removes |
| F19 | The code of every button |

Lines of the system with `serial`, `mac`, `ssid`, `gps`, `imei` or `user` in their name stay out, and so does the serial number of the card. The line `Media` at the top of each RUN file holds Sony's own id of the card. What it looks like on other cameras is not known, so look through a file before you share it.

`host/FactsTest.java` tests the reading and these filters. It needs `../UmbraApp/raw/FRONT.BIN`.

## Write a test

Extend `Test` and add it to one list. The order of the list is the order of "Next test".

| List | Tests | Stage |
|---|---|---|
| `TestsFacts` | F | `FACTS` |
| `TestsBench` | B | `BENCH` |
| `TestsLive` | L, D | `LIVE`, `SIX` |
| `TestsPhoto` | P, G, X | `ONE`, and `FACTS` for X |

```java
final class FactsMounts extends Test {
 FactsMounts(){super("F10","Folders and space",'R',FACTS,0,3,"F1");}   // id, title, class, stage, photos, seconds, needs
 String decides(){return "Where notes must lie.";}
 String freeze(){return "Nothing known.";}      // may be left out
 boolean any(){return true;}                    // false: only on the a7. Only counts for R and W
 boolean batch(){return true;}                  // false: not in "Run all without photos". Without it: no photos and not class X
 void run(Kit k)throws Throwable{...}           // on the stage's own thread
 void paused(Kit k){}                           // on the screen's thread, when the camera takes the screen away
}
```

Classes: `R` reads, `W` (shown as RW) also writes in `UPROBE`, `M` processor and memory, `C` opens the camera, `S` photo with known steps, `N` photo with one new step, `X` could freeze. Constructors and texts use no Android classes, because the PC test reads them. Texts are plain ASCII.

How `run` ends:

| | Journal | Afterwards |
|---|---|---|
| returns | `END` | passed |
| throws `Fail` | `FAIL` | failed, the next test goes on |
| throws `Stopped` | `SKIP STOPPED` | may run again, the stage closes |
| throws anything else | `SKIP APP ERROR` | left out, the stage closes |

What `Kit k` offers:

| | |
|---|---|
| `step(s)` | One record in the journal, on the card before it comes back. Before each `open`, `register`, `startPreview`, `request`, `map`, `look`, `chip`, `store`, `release`. Never while `storeImage` runs |
| `put(key,value)` | One result, into `RUN`. Waits half a second after each 30,000 characters, so not inside something that is timed |
| `note(s)` | One line on the screen and into `RUN` |
| `need(ok,why)` | `Fail` when it is not so |
| `beat()` | A sign of life. The guard ends the app after 20 s without one. `guard.extra` adds time, in ms |
| `check()`, `sleep(ms)` | Beat, and throw `Stopped` when the owner wants to leave. **Never between a shot and its save** |
| `stopped()` | The same as a question |
| `ask(text)`, `yes(question)` | Wait for the centre button. The bin is no, MENU throws `Stopped` |
| `keys(listener)` | Every button first, `null` ends it. Ends with the test too |
| `surface()` | The place for the live view, in `LIVE`, `ONE` and `SIX` |
| `atEnd(step,close)` | Something that stays open for the next tests of the stage. The last one is closed first, also after an error or a pause. `close` must not call `check()` |
| `log` | The `Trace` that umbraLUT's classes want. `mark` is a sign of life |
| `journal`, `card`, `folder`, `libs()`, `own()`, `screen`, `test` | The journal, the card, `UPROBE`, the folder of the `.so` files, the app's private folder, the activity, the test that runs |

Things to know:

- Each start of a stage is a new process. "Run all without photos" runs neighbours of the same stage in one process. Tests in one stage share objects through static fields.
- Before a test, the stage asks for a press when 45 s could pass without one. A test that takes longer asks by itself, because the camera sleeps after 60 s.
- When the camera takes the screen away, `stopped()` becomes true, and the camera has about 8 s to be closed.
- The closing of what `atEnd` kept has its own `BEGIN` under the name of the stage. If it froze, all tests of that stage are left out until the owner unlocks one.
- Opening the camera, the one-photo order and its save belong into a class of the camera tests, not into `ProbeStage`. Exactly one `storeImage` for each promised photo, also when a step before it failed.
