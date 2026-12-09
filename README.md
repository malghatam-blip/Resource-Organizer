# Resource Organizer

A client-side Fabric mod for Minecraft Java 26.3 that adds folder-oriented resource-pack organization tools.

## Target toolchain

- Minecraft Java: 26.3
- Fabric Loader: 0.20.1
- Fabric API: 0.169.0+26.3
- Java: 25
- Gradle: 9.8.0
- Fabric Loom: 1.19-SNAPSHOT

## Implemented in the current development build

- Adds a **Folders** button to the vanilla resource-pack selection screen.
- Browses folders under the resource-pack directory and supports nested navigation.
- Creates folders and immediately opens rename mode.
- Renames folders with validation and an atomic-move fallback.
- Provides confirmation before recursively deleting a folder.
- Stores 13 folder color labels and displays the selected label.
- Sorts folders by name ascending/descending and modification date newest/oldest.
- Counts direct-child directory packs containing `pack.mcmeta` and direct-child ZIP packs.
- Provides persistent option settings for Hide Defaults, Hide Pack Warnings, and Search in Folders.
- Handles malformed settings values without crashing.
- Filters symbolic-link folders and validates paths stay within the resource-pack root.

## Still not implemented

These features from the requested specification are not yet connected to Minecraft's actual resource-pack repository/list:

- Displaying nested packs inside vanilla Available/Selected lists.
- Enable All / Disable All for packs in a folder.
- Drag-and-drop pack movement, ghost preview, folder hover highlight, and dropping on Back.
- Shift-left-click activation.
- Applying Hide Defaults and Hide Pack Warnings to the vanilla pack list.
- Recursive search through pack names inside folders.
- A full right-click context menu with all folder actions and actual colored folder rendering.
- Resourcify and Essential compatibility testing.

Folder browsing and file management are a separate screen at this stage; the above list controls activation and visual integration with Minecraft's pack-selection UI, and must not be assumed to work yet.

## Build

Use JDK 25 and Gradle 9.8.0:

```bash
gradle build
```

The output JAR is written to `build/libs/`. GitHub Actions builds on every push and pull request and uploads the JAR if compilation succeeds.

## Install status

Do not install this development build into a main game instance yet. A successful CI build verifies compilation only; a clean Minecraft 26.3 client launch and interaction test are still required.
