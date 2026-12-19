# Watermarker

A lightweight Android app to batch-watermark images with an overlay image and EXIF-based date/time stamp.

## Features

- Choose any image as a watermark overlay
- Process individual images or an entire folder
- Adjust watermark **opacity** (0–100%), **size** (0–100% of image), and **position** (TL/TR/BR/BL/C)
- Independent **timestamp text size** control (1–20% of image)
- Date/time extracted from EXIF (`DateTimeOriginal` → `DateTime` → `DateTimeDigitized`)
- Dark mode (follows system theme)
- Cancel button during batch processing
- Settings persist across app restarts
- Output saved to `Pictures/Watermarker/`

## Build Requirements

- Android SDK (platform 33)
- `aapt2`, `javac`, `dx`, `apksigner` — all available in Termux

## Build

```bash
./build.sh
```

The signed APK will be at `build/apk/app.apk`.

## Minimum Requirements

- Android 8.0 (API 26) or higher
- No Google Play Services required
