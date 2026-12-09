package dev.resourceorganizer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * Safe filesystem discovery for folders and resource packs below the configured
 * resource-pack directory. This class deliberately does not follow symbolic links.
 */
final class PackFolderIndex {
    private static final int MAX_DEPTH = 32;

    private PackFolderIndex() {}

    static List<Path> findFolders(Path root, Path current, String query, boolean recursive, String sortMode) {
        Path safeRoot = root.toAbsolutePath().normalize();
        Path safeCurrent = current.toAbsolutePath().normalize();
        Path start = recursive && !query.isBlank() ? safeRoot : safeCurrent;
        if (!isSafeChildOrRoot(safeRoot, start) || !Files.isDirectory(start)
            || Files.isSymbolicLink(start)) return List.of();

        String needle = query.trim().toLowerCase(Locale.ROOT);
        try (Stream<Path> paths = Files.walk(start, MAX_DEPTH)) {
            Comparator<Path> comparator = switch (sortMode) {
                case "NAME_DESC" -> Comparator.comparing(
                    p -> p.getFileName().toString().toLowerCase(Locale.ROOT), Comparator.reverseOrder());
                case "NEWEST" -> Comparator.comparingLong(PackFolderIndex::modified).reversed();
                case "OLDEST" -> Comparator.comparingLong(PackFolderIndex::modified);
                default -> Comparator.comparing(p -> p.getFileName().toString().toLowerCase(Locale.ROOT));
            };
            return paths.filter(path -> !path.equals(start))
                .filter(Files::isDirectory)
                .filter(path -> !Files.isSymbolicLink(path))
                .filter(path -> !path.getFileName().toString().startsWith("."))
                .filter(path -> !Files.isRegularFile(path.resolve("pack.mcmeta")))
                .filter(path -> !isInsideDirectoryPack(safeRoot, path))
                .filter(path -> isSafeChildOrRoot(safeRoot, path))
                .filter(path -> recursive && !needle.isEmpty()
                    ? matchesFolderOrPack(path, safeRoot, needle)
                    : path.getParent().equals(start) && (needle.isEmpty()
                        || path.getFileName().toString().toLowerCase(Locale.ROOT).contains(needle)))
                .sorted(comparator)
                .toList();
        } catch (IOException | SecurityException exception) {
            return List.of();
        }
    }

    static int countPacks(Path folder, boolean recursive) {
        if (!Files.isDirectory(folder) || Files.isSymbolicLink(folder)) return 0;
        try (Stream<Path> paths = recursive
                ? Files.walk(folder, MAX_DEPTH)
                : Files.list(folder)) {
            return (int) paths
                .filter(path -> !path.equals(folder))
                .filter(path -> !Files.isSymbolicLink(path))
                .filter(path -> !isInsideDirectoryPack(folder.toAbsolutePath().normalize(), path))
                .filter(path -> (Files.isDirectory(path) && Files.isRegularFile(path.resolve("pack.mcmeta")))
                    || (Files.isRegularFile(path)
                        && path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".zip")))
                .count();
        } catch (IOException | SecurityException exception) {
            return 0;
        }
    }

    private static boolean matchesFolderOrPack(Path folder, Path root, String needle) {
        String relative = root.relativize(folder.toAbsolutePath().normalize())
            .toString().replace(java.io.File.separatorChar, '/').toLowerCase(Locale.ROOT);
        if (relative.contains(needle)) return true;
        try (Stream<Path> paths = Files.walk(folder, MAX_DEPTH)) {
            return paths.filter(path -> !Files.isSymbolicLink(path))
                .filter(path -> !isInsideDirectoryPack(folder, path))
                .filter(Files::isRegularFile)
                .anyMatch(path -> {
                    String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
                    return (name.endsWith(".zip") || name.equals("pack.mcmeta"))
                        && path.toString().toLowerCase(Locale.ROOT).contains(needle);
                });
        } catch (IOException | SecurityException exception) {
            return false;
        }
    }

    private static boolean isInsideDirectoryPack(Path root, Path candidate) {
        Path parent = candidate.toAbsolutePath().normalize().getParent();
        while (parent != null && parent.startsWith(root.toAbsolutePath().normalize())) {
            if (Files.isRegularFile(parent.resolve("pack.mcmeta"))) return true;
            if (parent.equals(root.toAbsolutePath().normalize())) break;
            parent = parent.getParent();
        }
        return false;
    }

    private static boolean isSafeChildOrRoot(Path root, Path candidate) {
        Path normalizedRoot = root.toAbsolutePath().normalize();
        Path normalizedCandidate = candidate.toAbsolutePath().normalize();
        if (!normalizedCandidate.startsWith(normalizedRoot)) return false;
        try {
            return normalizedCandidate.toRealPath().startsWith(normalizedRoot.toRealPath());
        } catch (IOException | SecurityException exception) {
            return false;
        }
    }

    private static long modified(Path path) {
        try {
            return Files.getLastModifiedTime(path).toMillis();
        } catch (IOException | SecurityException exception) {
            return 0L;
        }
    }
}
