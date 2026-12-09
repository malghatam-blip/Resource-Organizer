# Resource Organizer

A client-side Fabric mod for Minecraft Java 26.2 that adds folder-oriented resource-pack organization tools.

## Target toolchain

- Minecraft Java: 26.2 (exact version)
- Fabric Loader: 0.19.3
- Fabric API: 0.161.1+26.2
- Java: 25
- Gradle: 9.5.1
- Fabric Loom: 1.17-SNAPSHOT

## Implemented in this development branch

- Adds a **Folders** button to the vanilla resource-pack selection screen.
- Registers a nested resource-pack repository source so packs in category folders can be discovered by Minecraft's real pack repository.
- Uses stable, path-based IDs for nested packs and skips symlinks and directory packs while traversing category folders.
- Browses nested category folders and supports recursive folder search.
- Creates, renames, and deletes folders with path validation and confirmation.
- Stores 13 folder color labels and displays the chosen color on folder labels.
- Sorts folders by name ascending/descending and modification date newest/oldest.
- Adds **Enable All** and **Disable All** actions that update the real resource-pack repository and request a resource reload.
- Provides persistent options for Hide Defaults, Hide Pack Warnings, and Search in Folders.
- Includes regression tests for nested folder search, pack counting, hidden folders, directory-pack boundaries, and root-path validation.

## Remaining work

These requested items are not yet complete or verified:

- Drag-and-drop pack movement, preview, folder hover highlight, and drop-on-Back behavior.
- Shift-click activation.
- Connecting Hide Defaults and Hide Pack Warnings to the vanilla Available/Selected pack lists.
- Rendering folder colors as actual folder backgrounds/icons rather than colored text labels.
- Full right-click context menu.
- Resourcify and Essential compatibility testing.
- In-game verification on a clean Minecraft 26.2 client.

## Build

Use JDK 25 and Gradle 9.5.1:

```bash
gradle build
```

The output JAR is written to `build/libs/`. GitHub Actions builds on every push and pull request and uploads the JAR if compilation succeeds.

## Install status

Treat this as a development build, not a release. CI compilation and unit tests do not replace a clean Minecraft 26.2 launch and interaction test.
