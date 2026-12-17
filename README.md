# Kanban Board

## Overview

Kanban Board is a volumetric kanban for PICO OS 6. Notes are written or drawn on an **Ideas** board,
stuck onto three lane boards — **To Do**, **In Progress** and **Done** — and dragged between them as
the work moves forward. The four boards stand in an arc around the user and can be moved, resized
and tinted; notes and layout are saved on the device. The interface is available in English and
Chinese, and a getting-started guide explains what a kanban board is and how to use this one.

Kanban Board is made to be published on **PICO VibeLab**.

### Features

- **Write or draw** a note on Ideas, pick one of four colours and stick it: it lands on To Do.
- **Drag** a note to another board as the work moves forward. A note dropped over no board goes back
  to where it was.
- **Tap** a note to bring it up close and read it; tap anywhere to send it back.
- **Delete** a note by dropping it on the trash that appears under Ideas while a note is dragged.
- **Arrange the boards**: slide each one along the arc, resize it, and pick one of five tints. "Align
  sticky notes" tidies a lane, and "Reset general layout" puts every board back in its default place.
- **Switch language** between English and Chinese at any time. The first launch follows the device.
- **Spatial sound effects**, played from where each action happens.

## Tech Stack

### Platform

- **PICO OS 6**, shared space.
- One **volumetric WindowContainer** (declared in `AndroidManifest.xml`), hosting a `SpatialView`
  with the 3D scene: the boards, the sticky notes (3D models) and the lighting, authored in PICO
  Spatial Editor.
- **Panels** are 2D SpatialUI panels on glass: four boards (Ideas and three lanes), each board's
  options, the app toolbar (guide and language), the getting-started guide and the trash.
- **No special permissions**, and no network access.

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
- **PICO Spatial Editor** scene with the lighting, already packed and included in the app's assets
  (`editor-asset.bundle`), so building the app does not need Spatial Editor.

### Build

| Tool | Version |
|---|---|
| Gradle | 8.13 (wrapper included) |
| Android Gradle Plugin | 8.13.2 |
| Java | 11 (source and target compatibility) |
| compileSdk / minSdk / targetSdk | 35 / 35 / 35 |
| ABI | `arm64-v8a` |

### Content creation tools

ElevenLabs, Tripo AI, Figma Make, Weavy, Blender, OpenAI.

## AI Model

Claude Opus 5.5 (Anthropic).

## Requirements and Setup

- JDK 17 or newer, to run the Android Gradle Plugin 8.x (the code itself targets Java 11).
- Android SDK with API level 35.
- A PICO headset running PICO OS 6, or the PICO emulator.
- Recommended: the PICO CLI (`npm install -g @picoxr/pico-cli`), to run the PICO emulator and install
  the app on a headset or emulator.

The PICO Spatial SDK does not have to be installed: Gradle downloads it from PICO's public Maven
repository, which is already set up in `settings.gradle.kts`.

Create a `local.properties` file in the project root (it is per-machine and is not committed):

```properties
sdk.dir=/path/to/Android/sdk
```

## Build

For testing on a headset or the emulator:

```bash
./gradlew :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

For publishing:

```bash
./gradlew assembleRelease
```

The APK is written to `app/build/outputs/apk/release/app-release-unsigned.apk`. It is unsigned on
purpose: PICO signs it when the app is published, so the project has no signing configuration.

### The Spatial Editor scene

The packed scene, `editor-asset.bundle`, is already in `app/src/main/assets/`. The `editor-asset`
folder holds its Spatial Editor project and is not part of the build. Only if the scene is edited
does it have to be packed again, which does need Spatial Editor and the PICO CLI:

```bash
pico-cli editor pack --project editor-asset/src/main/res3d/SpatialPackContent --target-app-root .
```

## Project Structure

```
app/                     The application module
  src/main/java/…/       Kotlin sources: app entry point, theme, and the scene, boards, notes and panels
  src/main/assets/       Sticky note models, sound effects, the packed lighting scene and font licenses
  src/main/res/          Strings (English and Chinese), fonts, icons, themes
editor-asset/            Spatial Editor project of the lighting scene, not part of the build
gradle/                  Gradle wrapper and version catalog
```
