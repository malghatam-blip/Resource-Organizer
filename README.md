# Resource Organizer

A client-side Fabric mod for Minecraft Java 26.3 that adds folder-oriented resource-pack organization tools.

## Target toolchain

- Minecraft Java: 26.3
- Fabric Loader: 0.20.1
- Fabric API: 0.169.0+26.3
- Java: 25
- Gradle: 9.6.0
- Fabric Loom: 1.19-SNAPSHOT

These versions are configured in the project and must be confirmed by the CI build before a release is considered install-ready.

## Current implementation milestone

- Adds a **Folders** entry point to the vanilla resource-pack selection screen.
- Browses real directories beneath `resourcepacks/`.
- Creates folders and navigates into and out of subfolders.
- Renames folders with path validation.
- Cycles through 13 persistent folder color labels.
- Sorts folders by name ascending/descending and modification date newest/oldest.
- Provides persistent option toggles for Hide Defaults, Hide Pack Warnings, and Search in Folders.
- Stores settings in `.minecraft/config/resource-organizer.properties`.

## Not implemented yet

The following requested features are still planned and are not advertised as working:

- Detecting and displaying nested resource packs in the vanilla Available/Selected lists.
- Enable All / Disable All for packs directly inside a folder.
- Drag-and-drop pack movement and Shift-click activation.
- Folder deletion with confirmation and safe handling of non-empty folders.
- Applying Hide Defaults, Hide Pack Warnings, and recursive Search to the vanilla pack list.
- Full context-menu integration matching the supplied screenshots.

## Build

Use JDK 25 and run:

```bash
gradle build
```

The output JAR is written to `build/libs/`. GitHub Actions attempts this build on every push and pull request and uploads the JAR as an artifact if successful.

## Install

Do not treat the JAR as ready for gameplay until the GitHub Actions build passes and the mod has been tested in a clean Minecraft 26.3 Fabric instance.

## Safety

Folder creation and rename operations are restricted to the resource-pack directory. No files are uploaded or sent anywhere.
