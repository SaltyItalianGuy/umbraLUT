# How it works

```mermaid
flowchart LR
  A[Plain picture] --> C[Umbra Studio]
  B[Picture with the look] --> C
  L[LUT or preset] --> C
  C --> D["Look files on the card<br>.ALT .ALR .ALD"]
  C --> E[".cube for other programs"]
  D --> F[umbraLUT on the a7]
  F --> G["JPEG with the look"]
  F --> H["RAW with the look"]
```

## 1. A look from two pictures

Studio lines the two pictures up, averages flat areas into pairs of matching colours, and looks for a smooth change that passes close to all of them. It uses radial functions (Matern 5/2) with a straight-line part. How far each colour reaches is chosen by hiding a fifth of the colours at a time and predicting them.

We compared 32 methods and variants before choosing this one. Average error on colours the method was **not** shown (CIEDE2000, lower is better):

| Method | Real film chart | Known looks | Known looks, strong colours |
|---|---|---|---|
| **Umbra Studio** | 2.26 | **1.06** | **2.41** |
| Gaussian radial functions | 2.35 | 1.08 | 3.77 |
| Smooth grid | 2.39 | 1.29 | 3.88 |
| Thin plate in CIELAB | **2.14** | 1.59 | 3.48 |
| Polynomial, 20 terms | 2.29 | 2.35 | 6.21 |
| Curves and matrix | 5.29 | 2.39 | 3.86 |
| Matrix | 5.49 | 7.98 | 7.15 |

There was one real film chart, so small differences in that column mean little. The others are our own versions of each kind of method, not other programs.

## 2. The table for the camera

A normal LUT with 33 steps per colour is too slow to interpolate on the a7 for 24 million pixels. So the camera gets a finished table for its own colour format: 64 steps for U, 64 for V and 128 for Y, each entry holding only the *change*. The steps sit closer together where errors are visible.

Reading the nearest entry alone would show bands in a smooth sky. So each pixel picks the step above or below with the help of a fixed noise pattern (blue noise), and the average comes out right.

Studio does exactly the same calculation. What you see at 100% is what the camera would save.

## 3. On the camera

The a7 can run small Android apps. umbraLUT takes the developed picture out of the memory of the image chip, sends every pixel through the table on three processor cores, puts it back, and lets the camera make the JPEG.

Measured in our test apps:

| Step | Time |
|---|---|
| Developing by the camera | about 0.35 s |
| The look on 24 million pixels | about 0.7 to 1 s |
| Saving the JPEG | about 0.6 to 0.75 s |

The hard part is shooting on while older photos wait. The camera's memory has room for few of them, and it freezes when a save finds no free area. [Notes about the a7](CAMERA-NOTES.md) has what we learnt.

## 4. The look in a RAW file

For RAW-LUT the change is calculated backwards. Studio works out which sensor values give the look *after* the RAW program has developed them, for the program you chose. That becomes a second table per white balance. The camera applies it to the sensor values and writes the RAW file itself.

It fits the program's normal settings. With very different ones, the look shifts.

## 5. Checks

- Every file on the card carries a checksum. Studio reads each one back after writing.
- When the graphics card calculates tables, 200 entries of each are compared with the processor first.
- The installer checks each download, and asks the camera twice which model it is.

## Where to find it in the code

| Topic | File |
|---|---|
| Matching, sliders, tables | [desktop/engine.js](../desktop/engine.js) |
| Opening other formats | [desktop/luts.js](../desktop/luts.js) |
| A photo as the a7 saves it | [desktop/photo.js](../desktop/photo.js) |
| Grain and halation | [desktop/film.js](../desktop/film.js) |
| Shooting and saving | [camera-app/AlderApp/app/Shooter.java](../camera-app/AlderApp/app/Shooter.java) |
| The fast loop on the camera | [camera-app/CalProbe](../camera-app/CalProbe) |
| Copying inside the image chip | [camera-app/AlderApp/chip](../camera-app/AlderApp/chip) |
| Installing by USB | [desktop/installer](../desktop/installer) |

Some names still say **Alder**, the project's first name: the package `cam.alder.app`, the folder `ALDER`, the look format `alder-look-2`. They stay, because saved looks and installed apps depend on them.
