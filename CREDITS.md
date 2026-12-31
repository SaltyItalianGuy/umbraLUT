# Credits

## Sony LUT Camera, by EnglandLobster

Copyright (C) 2026 EnglandLobster. GPL-3.0-only. https://github.com/EnglandLobster/sony-lut-camera,
revision ebe1a81c27d2cc409cc122378be847472cbfe8d3, and 8cde9d1 where the table says so.

| File here | What comes from it |
|---|---|
| camera-app/CalProbe/direct.h | The two fast copy loops `burst_in` and `burst_out` are adapted from `copyFromDevice` and `copyToDevice` in native/uyvy.cpp. Changed on 2026-12-28: plain C, whole blocks of 128 or 64 bytes only. |
| camera-app/CalProbe/direct.c | Opening the memory of a picture follows native/device_memory*.hpp: the same Sony functions, in the same order. Changed on 2026-12-28: written new in C. |
| camera-app/CalProbe/direct.h | Fetching table entries early, and a table sorted by neighbouring colours, are its ideas. The code is new. |
| camera-app/Probe/native/bench7.c | The copies with VLDM follow `copyFromDevice` and `copyToDevice` in native/uyvy.cpp, through direct.h above. |
| camera-app/Probe/app/Bodies.java, BodyMap.java | The list of other cameras, the rule for choosing a memory table and the rule for the picture size come from its compatibility research, revision 8cde9d1. The code is new. |
| camera-app/UmbraApp/app/Shooter.java | The idea of saving a picture that is still held when an error comes between developing and saving, counted before the call (`completeDeclaredRecords`), revision 8cde9d1. The code is new. |

These parts are under the GPL version 3 alone. The name rule in NOTICE.md does not cover them.

## Sony-PMCA-RE, by ma1co

MIT licence, in desktop/installer/pmca/LICENSE.txt. https://github.com/ma1co/Sony-PMCA-RE, commit a82f5ba.

The folder desktop/installer/pmca puts the app on the camera. Changed: only the parts for installing an app are left, the
parts for firmware, service mode and camera settings were removed, and `getModelName` was added to usb/sony.py.

desktop/installer/certs/localtest.me.pem comes from the same project. It holds a certificate **and its private key** for
localtest.me, a name that always points to your own computer. Both have been public in Sony-PMCA-RE for years. The camera
needs them to talk to the installer over USB. They protect nothing and belong to nobody's account.

## Film measurements, by Alchemy Color

Paulo Cunha Martins, Alchemy Color (Athanor 2027), https://github.com/alchemy-color/athanor, folder data/film_patches.
Creative Commons Attribution-ShareAlike 4.0, https://creativecommons.org/licenses/by-sa/4.0/

They are the basis of three looks: **Kodak Portra 400, Kodak Ektachrome E100 and CineStill 50D**.
Changed: the measured densities were converted to positive colours, and a colour table was calculated from them.

| File | Look |
|---|---|
| desktop/camera/kodak-portra-400.look.json | Kodak Portra 400 |
| desktop/camera/kodak-ektachrome-e100.look.json | Kodak Ektachrome E100 |
| desktop/camera/cinestill-50d.look.json | CineStill 50D |

The same looks are inside Umbra-Lab.html, Umbra Lab for Windows, and the files `umbraLUT-looks` of the installer.

These looks are under **CC BY-SA 4.0**, not under the code licence. Whoever passes them on, also as .cube, .ALT, .ALR or .ALD
files, has to keep this credit and the same licence. Umbra Lab writes the credit into the .cube and .ALT files it exports.

The other two looks, Kodak Gold 200 and Aerochrome style, are not based on these measurements and are not under CC BY-SA.

The film names belong to their owners and only say which film was measured or imitated. umbraLUT is not made, approved or
supported by Kodak or CineStill.

## The finished Windows programs

They hold Python (PSF licence), PyCryptodome, tlslite-ng, ecdsa, six, comtypes and pywin32. Their licence texts are inside the
programs, under "Licences". The versions are in desktop/installer/requirements.txt.

## Build tools

The finished native library of the camera app contains a few helper functions of GCC (libgcc), which the GCC Runtime Library
Exception allows. The Android SDK and NDK are needed for building and are not in this repository.

## Sony

umbraLUT is not made, approved or supported by Sony. The app holds no program of Sony's.

- **Copy program for the image chip** (camera-app/UmbraApp/chip/copyrows.py): written new. How the chip is spoken to was found by
  watching, in a simulation on the PC, what a working program asks of it. The instruction set is the one published in
  github.com/ma1co/SA-DSP, nothing of that project is in here.
- **Memory layout** (camera-app/UmbraApp/chip/areas.py): made from the numbers that describe the camera's image memory. The numbers
  were read from the layout file of Sony's app Light Graffiti, and the finished file is byte for byte the same as that one,
  because the camera expects them so.

## Pictures

The landscape in the look menu and in the pictures of the documentation, and the photos of the camera, were taken by the author
of umbraLUT.
