package dev.resourceorganizer;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * Safe filesystem discovery for folders and resource packs below the configured
 * resource-pack directory. Directory packs are treated as atomic packs: their
 * internal assets are never traversed as organizer folders or separate packs.
 */
final class PackFolderIndex {
    private static final int MAX_DEPTH = 32;

    private PackFolderIndex() {}

    static List<Path> findFolders(Path root, Path current, String query, boolean recursive, String sortMode) {
        if (root == null || current == null) return List.of();
        Path safeRoot = root.toAbsolutePath().normalize();
        Path safeCurrent = current.toAbsolutePath().normalize();
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        Path start = safeCurrent;
        if (!isSafeChildOrRoot(safeRoot, start) || !Files.isDirectory(start)
            || Files.isSymbolicLink(start)) return List.of();

        List<Path> candidates = recursive && !needle.isEmpty()
            ? searchFolders(start, needle)
            : directFolders(start);
        Map<Path, Long> modifiedTimes = new HashMap<>();
        Comparator<Path> comparator = switch (sortMode == null ? "NAME_ASC" : sortMode) {
            case "NAME_DESC" -> Comparator.comparing(
                p -> p.getFileName().toString().toLowerCase(Locale.ROOT), Comparator.reverseOrder());
            case "NEWEST" -> Comparator.comparingLong(
                (Path path) -> modifiedTimes.computeIfAbsent(path, PackFolderIndex::modified)).reversed();
            case "OLDEST" -> Comparator.comparingLong(
                (Path path) -> modifiedTimes.computeIfAbsent(path, PackFolderIndex::modified));
            default -> Comparator.comparing(p -> p.getFileName().toString().toLowerCase(Locale.ROOT));
        };

        return candidates.stream()
            .filter(path -> !recursive || needle.isEmpty()
                ? path.getParent().equals(start) && (needle.isEmpty()
                    || path.getFileName().toString().toLowerCase(Locale.ROOT).contains(needle))
                : true)
            .sorted(comparator)
            .toList();
    }

    static List<Path> allFolders(Path root) {
        if (root == null) return List.of();
        Path safeRoot = root.toAbsolutePath().normalize();
        if (!Files.isDirectory(safeRoot) || Files.isSymbolicLink(safeRoot)) return List.of();
        List<Path> result = new ArrayList<>();
        try {
            collectFolders(safeRoot, safeRoot, 0, result);
        } catch (IOException | UncheckedIOException | SecurityException exception) {
            return List.of();
        }
        return List.copyOf(result);
    }

    private static void collectFolders(Path folder, Path root, int depth, List<Path> result) throws IOException {
        if (depth >= MAX_DEPTH || Files.isSymbolicLink(folder)) return;
        try (Stream<Path> children = Files.list(folder)) {
            for (Path child : children.sorted(Comparator.comparing(
                path -> path.getFileName().toString().toLowerCase(Locale.ROOT))).toList()) {
                if (!Files.isDirectory(child) || Files.isSymbolicLink(child)
                    || child.getFileName().toString().startsWith(".")
                    || hasPackMetadata(child)
                    || !isSafeChildOrRoot(root, child)) continue;
                result.add(child);
                collectFolders(child, root, depth + 1, result);
            }
        }
    }

    private static List<Path> directFolders(Path folder) {
        try (Stream<Path> children = Files.list(folder)) {
            return children
                .filter(Files::isDirectory)
                .filter(path -> !Files.isSymbolicLink(path))
                .filter(path -> !path.getFileName().toString().startsWith("."))
                .filter(path -> !hasPackMetadata(path))
                .filter(path -> isSafeChildOrRoot(folder, path))
                .toList();
        } catch (IOException | UncheckedIOException | SecurityException exception) {
            return List.of();
        }
    }

    static List<String> rewriteNestedPackIds(List<String> selectedIds, Path root, Path source, Path destination) {
        if (selectedIds == null) return List.of();
        if (root == null || source == null || destination == null) return List.copyOf(selectedIds);
        Path normalizedRoot = root.toAbsolutePath().normalize();
        Path normalizedSource = source.toAbsolutePath().normalize();
        Path normalizedDestination = destination.toAbsolutePath().normalize();
        if (normalizedSource.equals(normalizedRoot) || normalizedDestination.equals(normalizedRoot)
            || !normalizedSource.startsWith(normalizedRoot) || !normalizedDestination.startsWith(normalizedRoot)) {
            return List.copyOf(selectedIds);
        }
        String oldPrefix = "resource-organizer/" + normalizedRoot.relativize(normalizedSource)
            .toString().replace(java.io.File.separatorChar, '/');
        String newPrefix = "resource-organizer/" + normalizedRoot.relativize(normalizedDestination)
            .toString().replace(java.io.File.separatorChar, '/');
        return selectedIds.stream().map(id -> {
            if (id.equals(oldPrefix)) return newPrefix;
            if (id.startsWith(oldPrefix + "/")) return newPrefix + id.substring(oldPrefix.length());
            return id;
        }).toList();
    }

    static int countPacks(Path folder, boolean recursive) {
        if (folder == null || !Files.isDirectory(folder) || Files.isSymbolicLink(folder)) return 0;
        try {
            return countPacksIn(folder, recursive, 0);
        } catch (IOException | UncheckedIOException | SecurityException exception) {
            return 0;
        }
    }

    private static int countPacksIn(Path folder, boolean recursive, int depth) throws IOException {
        if (depth > MAX_DEPTH || Files.isSymbolicLink(folder)) return 0;
        int count = 0;
        try (Stream<Path> children = Files.list(folder)) {
            for (Path child : children.toList()) {
                if (Files.isSymbolicLink(child) || child.getFileName().toString().startsWith(".")) continue;
                if (Files.isDirectory(child)) {
                    if (hasPackMetadata(child)) {
                        if (isDirectoryPack(child)) count++;
                    } else if (recursive) {
                        count += countPacksIn(child, true, depth + 1);
                    }
                } else if (Files.isRegularFile(child)
                    && child.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".zip")) {
                    count++;
                }
            }
        }
        return count;
    }

    private static List<Path> searchFolders(Path root, String needle) {
        List<Path> matches = new ArrayList<>();
        collectSearchMatches(root, root, needle, 0, matches);
        return List.copyOf(matches);
    }

    /**
     * Searches each directory once. The return value indicates whether this folder
     * contains a matching pack anywhere below it, allowing ancestors to be included
     * without repeatedly rescanning the same subtrees.
     */
    private static boolean collectSearchMatches(
        Path folder, Path root, String needle, int depth, List<Path> matches
    ) {
        if (depth > MAX_DEPTH || Files.isSymbolicLink(folder)) return false;

        boolean containsMatchingPack = false;
        try (Stream<Path> children = Files.list(folder)) {
            for (Path child : children.toList()) {
                if (Files.isSymbolicLink(child) || child.getFileName().toString().startsWith(".")
                    || !isSafeChildOrRoot(root, child)) continue;

                String fileName = child.getFileName().toString();
                String name = fileName.toLowerCase(Locale.ROOT);
                if (Files.isDirectory(child)) {
                    if (hasPackMetadata(child)) {
                        containsMatchingPack |= isDirectoryPack(child) && name.contains(needle);
                    } else {
                        containsMatchingPack |= collectSearchMatches(child, root, needle, depth + 1, matches);
                    }
                } else if (Files.isRegularFile(child) && name.endsWith(".zip") && name.contains(needle)) {
                    containsMatchingPack = true;
                }
            }
        } catch (IOException | UncheckedIOException | SecurityException exception) {
            return false;
        }

        if (!folder.equals(root)) {
            String relative = root.relativize(folder.toAbsolutePath().normalize())
                .toString().replace(java.io.File.separatorChar, '/').toLowerCase(Locale.ROOT);
            if (relative.contains(needle) || containsMatchingPack) matches.add(folder);
        }
        return containsMatchingPack;
    }

    static boolean hasPackMetadata(Path directory) {
        Path metadata = directory.resolve("pack.mcmeta");
        return Files.isSymbolicLink(metadata)
            || Files.isRegularFile(metadata, java.nio.file.LinkOption.NOFOLLOW_LINKS);
    }

    static boolean isDirectoryPack(Path directory) {
        return Files.isRegularFile(
            directory.resolve("pack.mcmeta"), java.nio.file.LinkOption.NOFOLLOW_LINKS
        );
    }

    static boolean isSafeSingleSegment(String value) {
        if (value == null || value.isBlank() || value.equals(".") || value.equals("..")
            || value.contains("/") || value.contains("\\") || value.indexOf('\0') >= 0
            || value.indexOf(':') >= 0 || value.startsWith(".")
            || value.endsWith(".") || value.endsWith(" ")
            || value.chars().anyMatch(Character::isISOControl)
            || isWindowsReservedName(value)) return false;
        try {
            Path segment = Path.of(value);
            return segment.getRoot() == null && !segment.isAbsolute()
                && segment.getNameCount() == 1 && segment.toString().equals(value);
        } catch (java.nio.file.InvalidPathException exception) {
            return false;
        }
    }

    private static boolean isWindowsReservedName(String value) {
        String baseName = value;
        int extension = baseName.indexOf('.');
        if (extension >= 0) baseName = baseName.substring(0, extension);
        String normalized = baseName.toUpperCase(Locale.ROOT);
        return normalized.equals("CON") || normalized.equals("PRN")
            || normalized.equals("AUX") || normalized.equals("NUL")
            || normalized.equals("CONIN$") || normalized.equals("CONOUT$")
            || normalized.matches("(COM|LPT)([1-9]|[¹²³])");
    }

    static boolean isSafeChildOrRoot(Path root, Path candidate) {
        if (root == null || candidate == null) return false;
        try {
            Path normalizedRoot = root.toAbsolutePath().normalize();
            Path normalizedCandidate = candidate.toAbsolutePath().normalize();
            if (!normalizedCandidate.startsWith(normalizedRoot)) return false;
            return normalizedCandidate.toRealPath().startsWith(normalizedRoot.toRealPath());
        } catch (IOException | SecurityException | java.nio.file.InvalidPathException exception) {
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
