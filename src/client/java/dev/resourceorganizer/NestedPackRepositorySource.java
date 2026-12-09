package dev.resourceorganizer;

import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.FolderRepositorySource;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.repository.RepositorySource;
import net.minecraft.world.level.validation.DirectoryValidator;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Optional;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * Adds packs stored one or more folders below the normal resourcepacks directory
 * to Minecraft's actual PackRepository. Top-level packs remain owned by vanilla.
 */
public final class NestedPackRepositorySource implements RepositorySource {
    private static final int MAX_DEPTH = 32;
    private static final String ID_PREFIX = "resource-organizer/";

    private final Path root;
    private final DirectoryValidator validator = new DirectoryValidator(path -> false);

    public NestedPackRepositorySource(Path resourcePackDirectory) {
        this.root = resourcePackDirectory.toAbsolutePath().normalize();
    }

    @Override
    public void loadPacks(Consumer<Pack> result) {
        if (Files.isSymbolicLink(root)) return;
        try {
            Files.createDirectories(root);
            if (!Files.isDirectory(root) || !PackFolderIndex.isSafeChildOrRoot(root, root)) return;
        } catch (IOException | RuntimeException exception) {
            System.err.println("[Resource Organizer] Could not prepare resource-pack folder: "
                + exception.getMessage());
            return;
        }

        try (Stream<Path> entries = Files.list(root)) {
            entries.filter(Files::isDirectory)
                .filter(path -> !Files.isSymbolicLink(path))
                .filter(path -> !path.getFileName().toString().startsWith("."))
                .filter(path -> !Files.isRegularFile(path.resolve("pack.mcmeta")))
                .sorted(Comparator.comparing(path -> path.getFileName().toString().toLowerCase(Locale.ROOT)))
                .forEach(folder -> scanContainer(folder, result, 1));
        } catch (IOException | RuntimeException exception) {
            System.err.println("[Resource Organizer] Could not scan nested packs: " + exception.getMessage());
        }
    }

    private void scanContainer(Path folder, Consumer<Pack> result, int depth) {
        if (depth > MAX_DEPTH || Files.isSymbolicLink(folder)
            || !Files.isDirectory(folder) || Files.isRegularFile(folder.resolve("pack.mcmeta"))
            || !PackFolderIndex.isSafeChildOrRoot(root, folder)) return;

        try {
            FolderRepositorySource.discoverPacks(folder, validator, (packPath, resources) -> {
                Path normalized = packPath.toAbsolutePath().normalize();
                if (!normalized.startsWith(root) || Files.isSymbolicLink(normalized)
                    || hasHiddenSegment(normalized)
                    || !PackFolderIndex.isSafeChildOrRoot(root, normalized)) return;

                String relative = root.relativize(normalized).toString()
                    .replace(java.io.File.separatorChar, '/');
                String id = ID_PREFIX + relative;
                PackLocationInfo location = new PackLocationInfo(
                    id,
                    Component.literal(normalized.getFileName().toString()),
                    PackSource.DEFAULT,
                    Optional.empty()
                );
                PackSelectionConfig selection = new PackSelectionConfig(
                    false, Pack.Position.TOP, false
                );
                try {
                    Pack pack = Pack.readMetaAndCreate(
                        location, resources, PackType.CLIENT_RESOURCES, selection
                    );
                    if (pack != null) result.accept(pack);
                } catch (RuntimeException exception) {
                    System.err.println("[Resource Organizer] Skipping invalid nested pack "
                        + relative + ": " + exception.getMessage());
                }
            });

            try (Stream<Path> children = Files.list(folder)) {
                children.filter(Files::isDirectory)
                    .filter(path -> !Files.isSymbolicLink(path))
                    .filter(path -> !path.getFileName().toString().startsWith("."))
                    .filter(path -> !Files.isRegularFile(path.resolve("pack.mcmeta")))
                    .sorted(Comparator.comparing(path -> path.getFileName().toString().toLowerCase(Locale.ROOT)))
                    .forEach(child -> scanContainer(child, result, depth + 1));
            }
        } catch (IOException | RuntimeException exception) {
            System.err.println("[Resource Organizer] Could not scan folder "
                + folder + ": " + exception.getMessage());
        }
    }

    private boolean hasHiddenSegment(Path path) {
        Path relative = root.relativize(path);
        for (Path segment : relative) {
            if (segment.toString().startsWith(".")) return true;
        }
        return false;
    }
}
