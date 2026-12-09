package dev.resourceorganizer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PackFolderIndexTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void findsNestedFoldersWhenRecursiveSearchIsEnabled() throws IOException {
        Path root = Files.createDirectory(temporaryDirectory.resolve("resourcepacks"));
        Path parent = Files.createDirectory(root.resolve("PvP"));
        Path nested = Files.createDirectory(parent.resolve("Blue"));
        Files.writeString(nested.resolve("blue-pack.zip"), "test");

        List<Path> matches = PackFolderIndex.findFolders(root, root, "blue", true, "NAME_ASC");

        assertTrue(matches.contains(parent), "Parent folder should match a descendant pack name");
        assertTrue(matches.contains(nested), "Nested folder should match its own name");
    }

    @Test
    void nonRecursiveSearchOnlyReturnsDirectChildren() throws IOException {
        Path root = Files.createDirectory(temporaryDirectory.resolve("resourcepacks"));
        Path parent = Files.createDirectory(root.resolve("PvP"));
        Files.createDirectory(parent.resolve("Blue"));

        List<Path> matches = PackFolderIndex.findFolders(root, root, "", false, "NAME_ASC");

        assertEquals(List.of(parent), matches);
    }

    @Test
    void countsZipAndDirectoryPacksRecursively() throws IOException {
        Path root = Files.createDirectory(temporaryDirectory.resolve("resourcepacks"));
        Path folder = Files.createDirectory(root.resolve("PvP"));
        Path directoryPack = Files.createDirectory(folder.resolve("DirectoryPack"));
        Files.writeString(directoryPack.resolve("pack.mcmeta"), "{}");
        Files.writeString(folder.resolve("Archive.zip"), "test");
        Files.createDirectory(folder.resolve("NotAPack"));

        assertEquals(2, PackFolderIndex.countPacks(folder, true));
        assertEquals(2, PackFolderIndex.countPacks(folder, false));
    }

    @Test
    void refusesPathsOutsideTheResourcePackRoot() throws IOException {
        Path root = Files.createDirectory(temporaryDirectory.resolve("resourcepacks"));
        Path outside = Files.createDirectory(temporaryDirectory.resolve("outside"));

        assertTrue(PackFolderIndex.findFolders(root, outside, "", true, "NAME_ASC").isEmpty());
    }


    @Test
    void doesNotTreatDirectoryPacksAsOrganizerFolders() throws IOException {
        Path root = Files.createDirectory(temporaryDirectory.resolve("resourcepacks"));
        Path directoryPack = Files.createDirectory(root.resolve("DirectoryPack"));
        Files.writeString(directoryPack.resolve("pack.mcmeta"), "{}");
        Files.createDirectory(root.resolve("Category"));

        List<Path> matches = PackFolderIndex.findFolders(root, root, "", false, "NAME_ASC");

        assertEquals(1, matches.size());
        assertEquals("Category", matches.getFirst().getFileName().toString());
    }


    @Test
    void rewritesSelectedNestedPackIdsAfterFolderMove() {
        Path root = temporaryDirectory.resolve("resourcepacks");
        Path source = root.resolve("OldCategory");
        Path destination = root.resolve("NewCategory");
        List<String> selected = List.of(
            "resource-organizer/OldCategory/pack.zip",
            "resource-organizer/OldCategory/Nested/other.zip",
            "resource-organizer/Unchanged/pack.zip"
        );

        assertEquals(List.of(
            "resource-organizer/NewCategory/pack.zip",
            "resource-organizer/NewCategory/Nested/other.zip",
            "resource-organizer/Unchanged/pack.zip"
        ), PackFolderIndex.rewriteNestedPackIds(selected, root, source, destination));
    }

    @Test
    void ignoresHiddenFolders() throws IOException {
        Path root = Files.createDirectory(temporaryDirectory.resolve("resourcepacks"));
        Files.createDirectory(root.resolve(".private"));
        Files.createDirectory(root.resolve("Visible"));

        List<Path> matches = PackFolderIndex.findFolders(root, root, "", false, "NAME_ASC");

        assertEquals(1, matches.size());
        assertEquals("Visible", matches.getFirst().getFileName().toString());
    }
}
