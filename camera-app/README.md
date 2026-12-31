# umbraLUT for the camera

The app that runs on the Sony a7 (ILCE-7), version 0.19.1. In the camera's app list it is called **Umbra**.

[Building](../docs/BUILDING.md#camera-app) says how to build it, [Notes about the a7](../docs/CAMERA-NOTES.md) what can freeze it.

| Folder | What is in it |
|---|---|
| `UmbraApp/app` | The app: shooting, menu, looks, photo viewer |
| `UmbraApp/engine` | Look files, RAW files, memory of the image chip, saving, safety limits |
| `UmbraApp/chip` | Scripts that make the two files for the image chip, see [their page](UmbraApp/chip/README.md) |
| `UmbraApp/raw` | The pattern for the RAW files the app writes |
| `UmbraApp/sample` | The landscape in the look menu, and the script that makes it from any photo |
| `UmbraApp/host` | The tests on the PC |
| `UmbraApp/mock` | The simulated camera |
| `UmbraApp/test` | Only in the test build and the simulation: looks for a card that has none |
| `CalProbe` | The fast loops in C |
| `CameraView` | The screen while shooting |

Some folders still carry the names of earlier test apps.
