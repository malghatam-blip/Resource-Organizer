package dev.resourceorganizer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

final class OrganizerConfig {
    static final String[] COLORS = {
        "Default", "Red", "Blue", "Green", "Purple", "White", "Orange",
        "Cyan", "Pink", "Lime", "Silver", "Brown", "Black"
    };
    static final int[] COLOR_VALUES = {
        0xFFAAAAAA, 0xFFE34B4B, 0xFF4779E8, 0xFF38A852, 0xFF9A45C7,
        0xFFF2F2F2, 0xFFE58A32, 0xFF39C6D6, 0xFFE77EBD, 0xFF9AD83A,
        0xFFB8BEC8, 0xFF8A5A3C, 0xFF252525
    };

    private final Path file;
    private final Properties values = new Properties();

    OrganizerConfig(Path gameDirectory) {
        this.file = gameDirectory.resolve("config").resolve("resource-organizer.properties");
        try {
            Files.createDirectories(file.getParent());
            if (Files.exists(file)) {
                try (InputStream in = Files.newInputStream(file)) {
                    values.load(in);
                }
            }
        } catch (IOException exception) {
            System.err.println("[Resource Organizer] Could not load settings: " + exception.getMessage());
        }
    }

    int colorIndex(Path folder) {
        return Math.max(0, Math.min(COLORS.length - 1,
            Integer.parseInt(values.getProperty(key(folder), "0"))));
    }

    void setColor(Path folder, int index) {
        values.setProperty(key(folder), Integer.toString(Math.floorMod(index, COLORS.length)));
        save();
    }

    String sortMode() {
        return values.getProperty("sort", "NAME_ASC");
    }

    void setSortMode(String mode) {
        values.setProperty("sort", mode);
        save();
    }

    boolean hideDefaults() { return Boolean.parseBoolean(values.getProperty("hideDefaults", "false")); }
    boolean hideWarnings() { return Boolean.parseBoolean(values.getProperty("hideWarnings", "false")); }
    boolean searchFolders() { return Boolean.parseBoolean(values.getProperty("searchFolders", "true")); }

    void toggle(String key) {
        values.setProperty(key, Boolean.toString(!Boolean.parseBoolean(values.getProperty(key, "false"))));
        save();
    }

    private String key(Path path) {
        return "folder." + file.getParent().getParent().relativize(path.toAbsolutePath().normalize())
            .toString().replace('\\', '/');
    }

    private void save() {
        try (OutputStream out = Files.newOutputStream(file)) {
            values.store(out, "Resource Organizer settings");
        } catch (IOException exception) {
            System.err.println("[Resource Organizer] Could not save settings: " + exception.getMessage());
        }
    }
}
