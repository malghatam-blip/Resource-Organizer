package dev.resourceorganizer;

import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.StandardCopyOption;
import java.nio.file.Path;
import java.util.Properties;
import java.util.List;

public final class OrganizerConfig {
    static final String[] COLORS = {
        "Default", "Red", "Blue", "Green", "Purple", "White", "Orange",
        "Cyan", "Pink", "Lime", "Silver", "Brown", "Black"
    };
    static final int[] COLOR_VALUES = {
        0xFFAAAAAA, 0xFFE34B4B, 0xFF4779E8, 0xFF38A852, 0xFF9A45C7,
        0xFFF2F2F2, 0xFFE58A32, 0xFF39C6D6, 0xFFE77EBD, 0xFF9AD83A,
        0xFFB8BEC8, 0xFF8A5A3C, 0xFF252525
    };

    private static OrganizerConfig instance;

    public static synchronized OrganizerConfig getInstance() {
        if (instance == null) {
            instance = new OrganizerConfig(Minecraft.getInstance().gameDirectory.toPath());
        }
        return instance;
    }

    private final Path file;
    private final Properties values = new Properties();

    OrganizerConfig(Path gameDirectory) {
        this.file = gameDirectory.resolve("config").resolve("resource-organizer.properties");
        try {
            Files.createDirectories(file.getParent());
            if (Files.exists(file)) {
                try (InputStream in = Files.newInputStream(file)) { values.load(in); }
            }
        } catch (IOException | IllegalArgumentException | SecurityException exception) {
            System.err.println("[Resource Organizer] Could not load settings: " + exception.getMessage());
            values.clear();
        }
    }

    int colorIndex(Path folder) {
        try {
            int index = Integer.parseInt(values.getProperty(key(folder), "0"));
            return Math.max(0, Math.min(COLORS.length - 1, index));
        } catch (NumberFormatException exception) {
            return 0;
        }
    }

    void setColor(Path folder, int index) {
        values.setProperty(key(folder), Integer.toString(Math.floorMod(index, COLORS.length)));
        save();
    }

    String sortMode() {
        String mode = values.getProperty("sort", "NAME_ASC");
        return switch (mode) {
            case "NAME_ASC", "NAME_DESC", "NEWEST", "OLDEST" -> mode;
            default -> "NAME_ASC";
        };
    }

    String sortLabel() {
        return switch (sortMode()) {
            case "NAME_DESC" -> "Name Z-A";
            case "NEWEST" -> "Date Newest";
            case "OLDEST" -> "Date Oldest";
            default -> "Name A-Z";
        };
    }

    void setSortMode(String mode) {
        if (mode.equals("NAME_ASC") || mode.equals("NAME_DESC") || mode.equals("NEWEST") || mode.equals("OLDEST")) {
            values.setProperty("sort", mode);
            save();
        }
    }

    public boolean hideDefaults() { return getBoolean("hideDefaults"); }
    public boolean hideWarnings() { return getBoolean("hideWarnings"); }
    boolean searchFolders() { return getBoolean("searchFolders"); }

    boolean getBoolean(String key) {
        String fallback = key.equals("searchFolders") ? "true" : "false";
        return Boolean.parseBoolean(values.getProperty(key, fallback));
    }

    void toggle(String key) {
        if (!key.equals("hideDefaults") && !key.equals("hideWarnings") && !key.equals("searchFolders")) return;
        values.setProperty(key, Boolean.toString(!getBoolean(key)));
        save();
    }

    void moveFolderSettings(Path source, Path destination) {
        String oldKey = key(source);
        String newKey = key(destination);
        String descendantPrefix = oldKey + "/";
        String newDescendantPrefix = newKey + "/";
        List<String> staleDestinationSettings = values.stringPropertyNames().stream()
            .filter(property -> property.equals(newKey) || property.startsWith(newDescendantPrefix))
            .toList();
        staleDestinationSettings.forEach(values::remove);
        java.util.Map<String, String> moved = new java.util.LinkedHashMap<>();
        for (String property : values.stringPropertyNames()) {
            if (property.equals(oldKey)) moved.put(newKey, values.getProperty(property));
            else if (property.startsWith(descendantPrefix)) {
                moved.put(newKey + property.substring(oldKey.length()), values.getProperty(property));
            }
        }
        for (String property : moved.keySet()) {
            String oldProperty = property.equals(newKey) ? oldKey : oldKey + property.substring(newKey.length());
            values.remove(oldProperty);
        }
        moved.forEach(values::setProperty);
        if (!moved.isEmpty() || !staleDestinationSettings.isEmpty()) save();
    }

    void removeFolderSettings(Path folder) {
        String prefix = key(folder);
        String descendantPrefix = prefix + "/";
        List<String> remove = values.stringPropertyNames().stream()
            .filter(property -> property.equals(prefix) || property.startsWith(descendantPrefix))
            .toList();
        remove.forEach(values::remove);
        if (!remove.isEmpty()) save();
    }

    private String key(Path path) {
        Path normalized = path.toAbsolutePath().normalize();
        return "folder." + normalized.toString().replace('\\', '/').replace(':', '_');
    }

    private void save() {
        Path temporary = null;
        try {
            Files.createDirectories(file.getParent());
            temporary = Files.createTempFile(file.getParent(), "resource-organizer-", ".tmp");
            try (OutputStream out = Files.newOutputStream(temporary)) {
                values.store(out, "Resource Organizer settings");
            }
            try {
                Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException | SecurityException exception) {
            System.err.println("[Resource Organizer] Could not save settings: " + exception.getMessage());
        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException | SecurityException exception) {
                    System.err.println("[Resource Organizer] Could not clean temporary settings file: "
                        + exception.getMessage());
                }
            }
        }
    }
}
