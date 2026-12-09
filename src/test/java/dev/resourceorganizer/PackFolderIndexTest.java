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
    void recursiveSearchStaysInsideTheCurrentFolder() throws IOException {
        Path root = Files.createDirectory(temporaryDirectory.resolve("resourcepacks"));
        Path current = Files.createDirectory(root.resolve("Current"));
        Path other = Files.createDirectory(root.resolve("Other"));
        Path currentMatch = Files.createDirectory(current.resolve("Blue"));
        Path otherMatch = Files.createDirectory(other.resolve("Blue"));
        Files.writeString(currentMatch.resolve("pack.zip"), "test");
        Files.writeString(otherMatch.resolve("pack.zip"), "test");

        List<Path> matches = PackFolderIndex.findFolders(root, current, "blue", true, "NAME_ASC");

        assertEquals(List.of(currentMatch), matches);
        assertFalse(matches.contains(otherMatch));
    }

    @Test
    void packCountingIgnoresHiddenPacksAndFolders() throws IOException {
        Path root = Files.createDirectory(temporaryDirectory.resolve("resourcepacks"));
        Path folder = Files.createDirectory(root.resolve("Category"));
        Files.writeString(folder.resolve("visible.zip"), "test");
        Files.writeString(folder.resolve(".hidden.zip"), "test");
        Path hiddenFolder = Files.createDirectory(folder.resolve(".hidden"));
        Path hiddenDirectoryPack = Files.createDirectory(hiddenFolder.resolve("HiddenPack"));
        Files.writeString(hiddenDirectoryPack.resolve("pack.mcmeta"), "{}");

        assertEquals(1, PackFolderIndex.countPacks(folder, true));
        assertEquals(1, PackFolderIndex.countPacks(folder, false));
    }

    @Test
    void unsafeIdRewritePathsLeaveSelectionsUnchanged() {
        Path root = temporaryDirectory.resolve("resourcepacks");
        List<String> selected = List.of("resource-organizer/Category/pack.zip");

        assertEquals(selected, PackFolderIndex.rewriteNestedPackIds(
            selected, root, root.resolve("../outside"), root.resolve("Moved")
        ));
    }

    @Test
    void rejectsDriveQualifiedRenameSegments() {
        assertFalse(PackFolderIndex.isSafeSingleSegment("C:outside"));
        assertFalse(PackFolderIndex.isSafeSingleSegment("../outside"));
        assertFalse(PackFolderIndex.isSafeSingleSegment("folder\\child"));
        assertTrue(PackFolderIndex.isSafeSingleSegment("Blue Packs"));
        assertFalse(PackFolderIndex.isSafeSingleSegment(".hidden"));
        assertFalse(PackFolderIndex.isSafeSingleSegment("trailing."));
        assertFalse(PackFolderIndex.isSafeSingleSegment("CON"));
        assertFalse(PackFolderIndex.isSafeSingleSegment("con.txt"));
        assertFalse(PackFolderIndex.isSafeSingleSegment("PRN"));
        assertFalse(PackFolderIndex.isSafeSingleSegment("AUX.log"));
        assertFalse(PackFolderIndex.isSafeSingleSegment("COM1"));
        assertFalse(PackFolderIndex.isSafeSingleSegment("LPT9.txt"));
        assertTrue(PackFolderIndex.isSafeSingleSegment("CONSOLE"));
    }


    @Test
    void handlesNullQueriesAndNullPathsSafely() throws IOException {
        Path root = Files.createDirectory(temporaryDirectory.resolve("resourcepacks"));
        Path folder = Files.createDirectory(root.resolve("Visible"));

        assertEquals(List.of(folder), PackFolderIndex.findFolders(root, root, null, false, null));
        assertTrue(PackFolderIndex.allFolders(null).isEmpty());
        assertEquals(0, PackFolderIndex.countPacks(null, true));
        assertFalse(PackFolderIndex.isSafeChildOrRoot(null, root));
        assertFalse(PackFolderIndex.isSafeChildOrRoot(root, null));
    }

    @Test
    void countsPacksAtTheMaximumSupportedDepth() throws IOException {
        Path root = Files.createDirectory(temporaryDirectory.resolve("resourcepacks"));
        Path deepest = root;
        for (int i = 0; i < 32; i++) {
            deepest = Files.createDirectory(deepest.resolve("level-" + i));
        }
        Files.writeString(deepest.resolve("deep-pack.zip"), "test");

        assertEquals(1, PackFolderIndex.countPacks(root, true));
        assertTrue(PackFolderIndex.findFolders(root, root, "deep-pack", true, "NAME_ASC").contains(deepest));
    }

    @Test
    void countsZipFilesWithoutDependingOnExtensionCase() throws IOException {
        Path root = Files.createDirectory(temporaryDirectory.resolve("resourcepacks"));
        Path folder = Files.createDirectory(root.resolve("Category"));
        Files.writeString(folder.resolve("Uppercase.ZIP"), "test");
        Files.writeString(folder.resolve("Mixed.Zip"), "test");

        assertEquals(2, PackFolderIndex.countPacks(folder, false));
        assertTrue(PackFolderIndex.findFolders(root, root, "uppercase.zip", true, "NAME_ASC")
            .contains(folder));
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
