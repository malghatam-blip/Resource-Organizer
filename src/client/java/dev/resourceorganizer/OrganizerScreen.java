package dev.resourceorganizer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

public final class OrganizerScreen extends Screen {
    private final Screen parent;
    private final Path root;
    private final OrganizerConfig config;
    private Path current;
    private EditBox search;
    private String searchQuery = "";
    private List<Path> folders = List.of();

    public OrganizerScreen(Screen parent, Path resourcePackDirectory) {
        super(Component.literal("Resource Organizer"));
        this.parent = parent;
        this.root = resourcePackDirectory.toAbsolutePath().normalize();
        this.current = root;
        try { Files.createDirectories(root); } catch (IOException exception) {
            System.err.println("[Resource Organizer] Could not create resource-pack directory: " + exception.getMessage());
        }
        this.config = new OrganizerConfig(Minecraft.getInstance().gameDirectory.toPath());
    }

    @Override
    protected void init() {
        int left = Math.max(12, (width - 390) / 2);
        search = new EditBox(font, left, 34, 210, 20, Component.literal("Search folders"));
        search.setHint(Component.literal("Search folders..."));
        search.setValue(searchQuery);
        search.setResponder(value -> searchQuery = value);
        addRenderableWidget(search);
        addRenderableWidget(Button.builder(Component.literal("Search"), b -> refreshUi())
            .bounds(left + 276, 60, 64, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Sort: " + config.sortLabel()), b -> cycleSort())
            .bounds(left + 246, 34, 144, 20).build());
        addRenderableWidget(Button.builder(Component.literal("+ New Folder"), b -> createFolder())
            .bounds(left, 60, 105, 20).build());
        addRenderableWidget(Button.builder(Component.literal("← Back"), b -> goBack())
            .bounds(left + 110, 60, 75, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Options"), b -> openOptions())
            .bounds(left + 190, 60, 80, 20).build());

        refreshFolders();
        int y = 92;
        for (Path folder : folders) {
            if (y > height - 54) break;
            String label = "Folder: " + folder.getFileName() + " (" + countDirectPacks(folder) + ")";
            addRenderableWidget(Button.builder(Component.literal(label), b -> openFolder(folder))
                .bounds(left, y, 174, 20).build());
            addRenderableWidget(Button.builder(Component.literal(OrganizerConfig.COLORS[config.colorIndex(folder)]),
                    b -> { config.setColor(folder, config.colorIndex(folder) + 1); refreshUi(); })
                .bounds(left + 180, y, 64, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Rename"), b -> renameFolder(folder))
                .bounds(left + 250, y, 68, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Delete"), b -> deleteFolder(folder))
                .bounds(left + 324, y, 66, 20).build());
            y += 24;
        }
        addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose())
            .bounds(width / 2 - 50, height - 30, 100, 20).build());
    }

    private void refreshFolders() {
        if (!Files.isDirectory(current) || !current.toAbsolutePath().normalize().startsWith(root)) {
            current = root;
        }
        String query = searchQuery.trim().toLowerCase(Locale.ROOT);
        try (Stream<Path> stream = Files.list(current)) {
            Comparator<Path> comparator = switch (config.sortMode()) {
                case "NAME_DESC" -> Comparator.comparing(p -> p.getFileName().toString().toLowerCase(Locale.ROOT), Comparator.reverseOrder());
                case "NEWEST" -> Comparator.comparingLong(this::modified).reversed();
                case "OLDEST" -> Comparator.comparingLong(this::modified);
                default -> Comparator.comparing(p -> p.getFileName().toString().toLowerCase(Locale.ROOT));
            };
            folders = stream.filter(Files::isDirectory)
                .filter(p -> !Files.isSymbolicLink(p))
                .filter(p -> !p.getFileName().toString().startsWith("."))
                .filter(p -> query.isEmpty() || p.getFileName().toString().toLowerCase(Locale.ROOT).contains(query))
                .filter(this::isInsideRoot)
                .sorted(comparator).toList();
        } catch (IOException exception) {
            folders = List.of();
            System.err.println("[Resource Organizer] Could not list folders: " + exception.getMessage());
        }
    }

    private boolean isInsideRoot(Path path) {
        Path normalized = path.toAbsolutePath().normalize();
        return normalized.startsWith(root) && !normalized.equals(root);
    }

    private long modified(Path path) {
        try { return Files.getLastModifiedTime(path).toMillis(); }
        catch (IOException ignored) { return 0L; }
    }

    private int countDirectPacks(Path folder) {
        try (Stream<Path> stream = Files.list(folder)) {
            return (int) stream.filter(p -> !Files.isSymbolicLink(p))
                .filter(p -> (Files.isDirectory(p) && Files.isRegularFile(p.resolve("pack.mcmeta")))
                    || (Files.isRegularFile(p) && p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".zip")))
                .count();
        } catch (IOException ignored) { return 0; }
    }

    private void openFolder(Path folder) {
        if (isInsideRoot(folder) && Files.isDirectory(folder) && !Files.isSymbolicLink(folder)) {
            current = folder.toAbsolutePath().normalize();
            refreshUi();
        }
    }

    private void goBack() {
        if (!current.equals(root) && current.startsWith(root)) {
            current = current.getParent();
            refreshUi();
        }
    }

    private void createFolder() {
        try {
            String base = "New Folder";
            Path candidate = current.resolve(base);
            int suffix = 2;
            while (Files.exists(candidate)) candidate = current.resolve(base + " " + suffix++);
            Files.createDirectory(candidate);
            Minecraft.getInstance().gui.setScreen(new RenameScreen(this, candidate));
        } catch (IOException exception) {
            System.err.println("[Resource Organizer] Create folder failed: " + exception.getMessage());
        }
    }

    private void renameFolder(Path folder) {
        if (isInsideRoot(folder)) Minecraft.getInstance().gui.setScreen(new RenameScreen(this, folder));
    }

    private void deleteFolder(Path folder) {
        if (!isInsideRoot(folder) || !Files.isDirectory(folder) || Files.isSymbolicLink(folder)) return;
        Minecraft.getInstance().gui.setScreen(new DeleteScreen(this, folder));
    }

    private void cycleSort() {
        String[] modes = {"NAME_ASC", "NAME_DESC", "NEWEST", "OLDEST"};
        int index = java.util.Arrays.asList(modes).indexOf(config.sortMode());
        config.setSortMode(modes[(index + 1 + modes.length) % modes.length]);
        refreshUi();
    }

    private void openOptions() {
        Minecraft.getInstance().gui.setScreen(new OptionsScreen(this));
    }

    private void refreshUi() {
        clearWidgets();
        init();
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(parent);
    }

    private final class RenameScreen extends Screen {
        private final OrganizerScreen owner;
        private final Path target;
        private EditBox field;

        RenameScreen(OrganizerScreen owner, Path target) {
            super(Component.literal("Rename folder"));
            this.owner = owner;
            this.target = target;
        }

        @Override
        protected void init() {
            field = new EditBox(font, width / 2 - 100, height / 2 - 10, 200, 20, Component.literal("Folder name"));
            field.setValue(target.getFileName().toString());
            addRenderableWidget(field);
            addRenderableWidget(Button.builder(Component.literal("Save"), b -> saveName())
                .bounds(width / 2 - 100, height / 2 + 18, 96, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> Minecraft.getInstance().gui.setScreen(owner))
                .bounds(width / 2 + 4, height / 2 + 18, 96, 20).build());
            setInitialFocus(field);
        }

        private void saveName() {
            String value = field.getValue().trim();
            if (value.isBlank() || value.contains("/") || value.contains("\\") || value.equals(".") || value.equals("..")) return;
            Path destination = target.resolveSibling(value).toAbsolutePath().normalize();
            if (!owner.isInsideRoot(target) || !destination.startsWith(root) || Files.exists(destination)) return;
            try {
                try {
                    Files.move(target, destination, StandardCopyOption.ATOMIC_MOVE);
                } catch (java.nio.file.AtomicMoveNotSupportedException ignored) {
                    Files.move(target, destination);
                }
                Minecraft.getInstance().gui.setScreen(owner);
                owner.refreshUi();
            } catch (IOException exception) {
                System.err.println("[Resource Organizer] Rename failed: " + exception.getMessage());
            }
        }

        @Override
        public void onClose() { Minecraft.getInstance().gui.setScreen(owner); }
    }

    private final class DeleteScreen extends Screen {
        private final OrganizerScreen owner;
        private final Path target;
        DeleteScreen(OrganizerScreen owner, Path target) {
            super(Component.literal("Delete folder?"));
            this.owner = owner;
            this.target = target;
        }
        @Override
        protected void init() {
            addRenderableWidget(Button.builder(Component.literal("Delete permanently"), b -> confirmDelete())
                .bounds(width / 2 - 105, height / 2, 130, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> Minecraft.getInstance().gui.setScreen(owner))
                .bounds(width / 2 + 30, height / 2, 75, 20).build());
        }
        private void confirmDelete() {
            if (!owner.isInsideRoot(target) || Files.isSymbolicLink(target)) return;
            try (Stream<Path> walk = Files.walk(target)) {
                for (Path path : walk.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
                Minecraft.getInstance().gui.setScreen(owner);
                owner.refreshUi();
            } catch (IOException exception) {
                System.err.println("[Resource Organizer] Delete failed: " + exception.getMessage());
            }
        }
        @Override
        public void onClose() { Minecraft.getInstance().gui.setScreen(owner); }
    }

    private final class OptionsScreen extends Screen {
        private final OrganizerScreen owner;
        OptionsScreen(OrganizerScreen owner) {
            super(Component.literal("Resource Organizer Options"));
            this.owner = owner;
        }
        @Override
        protected void init() {
            int y = height / 2 - 45;
            addRenderableWidget(option("Hide Defaults", "hideDefaults", y));
            addRenderableWidget(option("Hide Pack Warnings", "hideWarnings", y + 26));
            addRenderableWidget(option("Search in Folders", "searchFolders", y + 52));
            addRenderableWidget(Button.builder(Component.literal("Back"), b -> Minecraft.getInstance().gui.setScreen(owner))
                .bounds(width / 2 - 50, y + 86, 100, 20).build());
        }
        private Button option(String label, String key, int y) {
            boolean enabled = config.getBoolean(key);
            return Button.builder(Component.literal(label + ": " + (enabled ? "ON" : "OFF")), b -> {
                config.toggle(key);
                Minecraft.getInstance().gui.setScreen(new OptionsScreen(owner));
            }).bounds(width / 2 - 105, y, 210, 20).build();
        }
        @Override
        public void onClose() { Minecraft.getInstance().gui.setScreen(owner); }
    }
}
