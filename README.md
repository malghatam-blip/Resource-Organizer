# Resource Organizer

A client-side **Fabric mod** for Minecraft Java 1.21.11. It adds folder-oriented resource-pack organization tools to the resource-pack screen.

> Install the extracted mod **JAR** in the Fabric instance's `mods` folder. This is not a resource pack: do not put it in `resourcepacks` and do not import the ZIP as a pack.

## Target toolchain

- Minecraft Java: 1.21.11
- Fabric Loader: 0.19.3
- Fabric API: 0.141.7+1.21.11
- Java: 21
- Fabric Loom Remap: 1.14.1
- Gradle: 9.2.1

## Current feature scope

- Adds a **Folders** button to the vanilla resource-pack selection screen.
- Browses folders under the resource-pack directory and supports nested navigation.
- Creates folders and opens rename mode.
- Renames folders with validation and an atomic-move fallback.
- Confirms before recursively deleting a folder.
- Stores folder color labels and sorting preferences.
- Counts direct-child directory packs containing `pack.mcmeta` and ZIP packs.
- Provides settings for Hide Defaults, Hide Pack Warnings, and Search in Folders.
- Validates folder paths and filters symbolic links.

## Known implementation gaps

The following features still require code-level implementation and in-game verification; do not assume they work merely because the project builds:

- Registering nested packs with Minecraft's available/selected resource-pack repository.
- Enable All / Disable All.
- Drag-and-drop movement with preview and drop targets.
- Shift-click activation.
- Connecting Hide Defaults and Hide Pack Warnings to vanilla pack-list behavior.
- Recursive search through nested pack names.
- Full context menu and actual colored folder rendering.
- Compatibility testing with Dawn Client, Resourcify, and Essential.

## Build

Use JDK 21 and Gradle 9.2.1:

```bash
gradle build --no-daemon
```

The remapped, installable Fabric JAR is produced under `build/libs/`. CI verifies that the JAR contains `fabric.mod.json`, declares Minecraft 1.21.11, and does not contain resource-pack metadata (`pack.mcmeta`).

## Installation

1. Download the GitHub Actions artifact named `resource-organizer-fabric-mod-1.21.11`.
2. Extract the ZIP.
3. Put the JAR inside the `mods` folder of a Minecraft 1.21.11 Fabric profile.
4. Launch that profile and check the Mods list.

For Dawn Client, use its **Mods** installation/import flow or the mods folder belonging to the selected Fabric 1.21.11 profile. If Dawn still labels the JAR as a resource pack, that is a launcher-side classification issue to diagnose from its exact import screen and log; changing the archive filename alone cannot fix it.

## Verification status

A successful CI build proves compilation and packaging checks only. A clean Minecraft 1.21.11 launch and feature-by-feature in-game testing are still required before calling this release ready.
