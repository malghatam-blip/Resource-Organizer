# Resource Organizer

A client-side **Fabric mod** for Minecraft Java 1.21.11. It organizes resource packs into folders and adds pack-management tools to the vanilla resource-pack screen.

> **This is a Fabric MOD, not a resource pack.** Install the remapped JAR in the Fabric instance's `mods` folder. Do not put the JAR or the GitHub Actions ZIP in `resourcepacks`.

## Install in Dawn Client

1. Download the GitHub Actions artifact named **resource-organizer-fabric-mod-1.21.11** and extract the ZIP.
2. Use the JAR inside: **resource-organizer-fabric-mod-1.21.11-0.3.0.jar**. Do not import the outer ZIP as a pack.
3. Open the Dawn profile's folder.
4. Put the JAR in that profile's `mods` folder.
5. Make sure the profile is Minecraft **1.21.11 with Fabric Loader**.
6. Restart Dawn and check its **Mods** section.

If Dawn still categorizes a manually imported JAR as a resource pack, remove that incorrect import and install the JAR into the actual profile's `mods` directory. The launcher should discover it through Fabric Loader at startup.

## Target toolchain

- Minecraft Java: 1.21.11
- Fabric Loader: 0.19.3
- Fabric API: 0.141.7+1.21.11
- Java: 21
- Fabric Loom Remap: 1.14.1
- Gradle: 9.2.1

## Features in the ported codebase

- Adds a **Folders** entry to the vanilla resource-pack screen.
- Discovers resource packs recursively inside category folders and registers nested packs with the client repository.
- Gives nested packs stable IDs based on relative paths.
- Skips symbolic links, unsafe paths, directory-pack internals, and duplicate traversal.
- Browses and searches category folders; sorts by name and modified date.
- Creates, renames, deletes, and moves folders with collision checks and confirmation before deletion.
- Adds folder drag previews, folder drop targets, colored folder tiles, and folder icons.
- Adds a nested-pack manager with drag-to-folder movement and a visible drag preview.
- Shift-clicks a nested pack to activate or deactivate it; required packs cannot be disabled.
- Adds right-click actions for folders and packs.
- Adds **Enable All**, **Disable All**, and repository refresh actions.
- Connects **Hide Defaults** to Minecraft's selected and available pack lists, while preserving required packs.
- Connects **Hide Pack Warnings** to pack-list warning decoration without changing compatibility checks or confirmation logic.
- Persists folder colors, sort mode, and options.
- Includes regression tests for recursive search, pack counting, hidden folders, directory-pack boundaries, and root-path validation.
- Uses compact folder controls and a two-column pack manager layout for smaller screens.

## Compatibility and testing

The code was originally developed against Minecraft 26.2. This branch ports it to the obfuscated 1.21.11 toolchain. The GUI, resource-pack repository integration, and mixin targets must all compile and then be tested in a real 1.21.11 client. Dawn Client, Resourcify, and Essential compatibility must also be tested at runtime before being declared supported.

## Build

Use JDK 21 and Gradle 9.2.1:

```bash
gradle build --no-daemon
```

CI checks that the remapped JAR contains `fabric.mod.json`, declares Minecraft 1.21.11, and does not contain resource-pack metadata (`pack.mcmeta`). The installable JAR is uploaded in a ZIP artifact named **resource-organizer-fabric-mod-1.21.11**.

A successful build verifies compilation and packaging only; it does not replace in-game testing.
