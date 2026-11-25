# Kanban Board

## Overview

Kanban Board is a volumetric kanban for PICO OS 6. Notes are written or drawn on an **Ideas** board,
stuck onto three lane boards — **To Do**, **In Progress** and **Done** — and dragged between them as
the work moves forward. The four boards stand in an arc around the user and can be moved, resized
and tinted; notes and layout are saved on the device. The interface is available in English and
Chinese, and a getting-started guide explains what a kanban board is and how to use this one.

## Tech Stack

### Platform

- **PICO OS 6**, shared space.
- One **volumetric WindowContainer** (declared in `AndroidManifest.xml`), hosting a `SpatialView`
  with the 3D scene: the boards, the sticky notes (3D models) and the lighting authored in the
  Spatial Editor.
- **Panels** are 2D SpatialUI panels on glass: four boards (Ideas and three lanes), each board's
  options, the app toolbar (guide and language), the getting-started guide and the trash.

### Language and SDK

- **Kotlin** 2.0.0
- **Jetpack Compose**, through SpatialUI's Compose-based UI toolkit
- **PICO Spatial SDK** 6.2.8 (BOM `com.pico.spatial:bom`):
  - `com.pico.spatial.core:core` — entities, components and systems (ECS), math, 3D model and
    asset-bundle loading, spatial audio.
  - `com.pico.spatial.ui:platform` — window container platform, materials and physical length units.
  - `com.pico.spatial.ui:foundation` — `SpatialView`, attachment panels, spatial gestures, hover
    effects, frosted-glass backgrounds and haptics.
  - `com.pico.spatial.ui:design` — `PicoTheme` and the SpatialUI components (text, text field, icons).
- **PICO Spatial Editor** scene in the `editor-asset` module, packaged at build time by the
  `com.pico.spatial.tools` Gradle plugin 6.2.2.

### Build

| Tool | Version |
|---|---|
| Gradle | 8.13 (wrapper included) |
| Android Gradle Plugin | 8.11.2 |
| Java | 11 (source and target compatibility) |
| compileSdk / minSdk / targetSdk | 35 / 35 / 35 |
| ABI | `arm64-v8a` |

### Content creation tools

ElevenLabs, Tripo AI, Figma Make, Weavy, Blender, OpenAI.

## AI Model

Claude Opus 5.5 (Anthropic).

## Requirements and Setup

- PICO Spatial SDK 6.2 installed, including the Spatial Editor 6.2.
- JDK 17 or newer, to run the Android Gradle Plugin 8.x (the code itself targets Java 11).
- Android SDK with API level 35.
- A PICO headset running PICO OS 6, or the PICO emulator.
- Recommended: the PICO CLI (`npm install -g @picoxr/pico-cli`), to run the PICO emulator and install
  the app on a headset or emulator.

Create a `local.properties` file in the project root (it is per-machine and is not committed):

```properties
sdk.dir=/path/to/Android/sdk
spatial.tools.dir=/path/to/PICO/sdk
```

`sdk.dir` is the Android SDK. `spatial.tools.dir` is the root of the PICO SDK installation (for
example `~/Library/PICO/sdk` on macOS); the `editor-asset` module needs it to package the Spatial
Editor scene.

## Build

```bash
./gradlew :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. A release build needs its own
signing configuration.

## Project Structure

```
app/                     The application module
  src/main/java/…/       Kotlin sources: app entry point, theme, and the scene, boards, notes and panels
  src/main/assets/       Sticky note models and sound effects
  src/main/res/          Strings (English and Chinese), fonts, icons, themes
editor-asset/            Spatial Editor project, packaged into editor-asset.bundle at build time
gradle/                  Gradle wrapper and version catalog
```
