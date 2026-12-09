# Resource Organizer

A client-side Fabric mod for Minecraft Java 26.2 that organizes resource packs into folders and adds pack-management tools.

## Target toolchain

- Minecraft Java: 26.2
- Fabric Loader: 0.19.3
- Fabric API: 0.161.1+26.2
- Java: 25
- Gradle: 9.6.1
- Fabric Loom: 1.17

## Implemented in this development branch

- Adds a **Folders** entry to the vanilla resource-pack screen without replacing the screen.
- Discovers resource packs recursively inside category folders and registers them with the client pack repository.
- Gives nested packs stable IDs based on their relative paths.
- Skips symbolic links, unsafe paths, directory-pack internals, and duplicate traversal.
- Browses and searches category folders; sorts by name and modified date.
- Creates, renames, deletes, and moves folders with collision checks and confirmation before deletion.
- Adds folder drag previews, folder drop targets, colored folder tiles, and folder icons.
- Adds a nested-pack manager with drag-to-folder movement and a visible drag preview.
- Shift-clicks a nested pack to activate or deactivate it; required packs cannot be disabled.
- Adds right-click actions for folders and packs.
- Adds **Enable All**, **Disable All**, and repository refresh actions.
- Connects **Hide Defaults** to Minecraft's selected and available pack lists, while preserving required packs.
- Connects **Hide Pack Warnings** to the pack-list warning decoration without changing the underlying compatibility check or confirmation logic.
- Persists folder colors, sort mode, and options.
- Includes regression tests for recursive search, pack counting, hidden folders, directory-pack boundaries, and root-path validation.
- Uses compact folder controls and a two-column pack manager layout for smaller screens.

## Compatibility status

The mod uses Fabric screen events and targeted mixins; it does not require Resourcify or Essential as hard dependencies. However, **Resourcify and Essential have not yet been runtime-tested together with this branch**. A clean Minecraft 26.2 launch and interaction test with each mod, then both together, is still required before declaring compatibility.

## Build and tests

Use JDK 25 and Gradle 9.6.1:

```bash
gradle build --no-daemon
```

The build runs the JUnit regression tests. GitHub Actions uploads the JAR only when the full build succeeds.

## Development status

This is a development branch, not a release. A successful CI build verifies compilation and automated tests; it does not replace an in-game Minecraft 26.2 test. Do not treat the mod as install-ready until the current branch has a successful build and the runtime checks above have been completed.
