package dev.resourceorganizer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmScreen;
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
    private EditBox name;
    private int page;
    private List<Path> folders = List.of();

    public OrganizerScreen(Screen parent, Path resourcePackDirectory) {
        super(Component.literal("Resource Organizer"));
        this.parent = parent;
        this.root = resourcePackDirectory.toAbsolutePath().normalize();
        this.current = root;
        this.config = new OrganizerConfig(Minecraft.getInstance().gameDirectory.toPath());
    }

    @Override
    protected void init() {
        int left = Math.max(12, (width - 330) / 2);
        search = new EditBox(font, left, 34, 210, 20, Component.literal("Search folders"));
        search.setHint(Component.literal("Search folders..."));
        addRenderableWidget(search);
        addRenderableWidget(Button.builder(Component.literal("Sort: " + config.sortMode()), b -> cycleSort())
            .bounds(left + 216, 34, 114, 20).build());
        addRenderableWidget(Button.builder(Component.literal("+ New Folder"), b -> createFolder())
            .bounds(left, 60, 105, 20).build());
        addRenderableWidget(Button.builder(Component.literal("← Back"), b -> goBack())
            .bounds(left + 110, 60, 75, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Options"), b -> openOptions())
            .bounds(left + 190, 60, 140, 20).build());

        refreshFolders();
        int y = 92;
        for (Path folder : folders) {
            if (y > height - 54) break;
            String label = "📁 " + folder.getFileName() + "  (" + countDirectPacks(folder) + ")";
            int color = OrganizerConfig.COLOR_VALUES[config.colorIndex(folder)];
            addRenderableWidget(Button.builder(Component.literal(label), b -> openFolder(folder))
                .bounds(left, y, 230, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Color"), b ->
                config.setColor(folder, config.colorIndex(folder) + 1))
                .bounds(left + 236, y, 48, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Rename"), b -> renameFolder(folder))
                .bounds(left + 288, y, 64, 20).build());
            y += 24;
        }
        addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose())
            .bounds(width / 2 - 50, height - 30, 100, 20).build());
    }

    private void refreshFolders() {
        try (Stream<Path> stream = Files.list(current)) {
            Comparator<Path> comparator = switch (config.sortMode()) {
                case "NAME_DESC" -> Comparator.comparing(p -> p.getFileName().toString().toLowerCase(Locale.ROOT), Comparator.reverseOrder());
                case "NEWEST" -> Comparator.comparingLong(this::modified).reversed();
                case "OLDEST" -> Comparator.comparingLong(this::modified);
                default -> Comparator.comparing(p -> p.getFileName().toString().toLowerCase(Locale.ROOT));
            };
            folders = stream.filter(Files::isDirectory)
                .filter(p -> !p.getFileName().toString().startsWith("."))
                .filter(p -> search == null || search.getValue().isBlank()
                    || p.getFileName().toString().toLowerCase(Locale.ROOT).contains(search.getValue().toLowerCase(Locale.ROOT)))
                .sorted(comparator).toList();
        } catch (IOException exception) {
            folders = List.of();
        }
    }

    private long modified(Path path) {
        try { return Files.getLastModifiedTime(path).toMillis(); }
        catch (IOException ignored) { return 0L; }
    }

    private int countDirectPacks(Path folder) {
        try (Stream<Path> stream = Files.list(folder)) {
            return (int) stream.filter(Files::isDirectory)
                .filter(p -> Files.exists(p.resolve("pack.mcmeta"))).count();
        } catch (IOException ignored) { return 0; }
    }

    private void openFolder(Path folder) {
        current = folder.normalize();
        rebuildWidgets();
    }

    private void goBack() {
        if (!current.equals(root) && current.startsWith(root)) {
            current = current.getParent();
            rebuildWidgets();
        }
    }

    private void createFolder() {
        try {
            String base = "New Folder";
            Path candidate = current.resolve(base);
            int suffix = 2;
            while (Files.exists(candidate)) candidate = current.resolve(base + " " + suffix++);
            Files.createDirectory(candidate);
            current = candidate;
            rebuildWidgets();
        } catch (IOException exception) {
            System.err.println("[Resource Organizer] Create folder failed: " + exception.getMessage());
        }
    }

    private void renameFolder(Path folder) {
        Minecraft.getInstance().setScreen(new RenameScreen(this, folder));
    }

    private void cycleSort() {
        String[] modes = {"NAME_ASC", "NAME_DESC", "NEWEST", "OLDEST"};
        int next = (java.util.Arrays.asList(modes).indexOf(config.sortMode()) + 1) % modes.length;
        config.setSortMode(modes[next]);
        rebuildWidgets();
    }

    private void openOptions() {
        Minecraft.getInstance().setScreen(new OptionsScreen(this));
    }

    void rebuildWidgets() {
        clearWidgets();
        init();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        renderBackground(graphics, mouseX, mouseY, delta);
        graphics.drawCenteredString(font, Component.literal("Resource Organizer"), width / 2, 12, 0xFF55FF55);
        graphics.drawString(font, Component.literal(current.equals(root) ? "resourcepacks/" : root.relativize(current).toString()),
            Math.max(12, (width - 330) / 2), 22, 0xFFAAAAAA);
        super.render(graphics, mouseX, mouseY, delta);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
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
            addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> Minecraft.getInstance().setScreen(owner))
                .bounds(width / 2 + 4, height / 2 + 18, 96, 20).build());
        }

        private void saveName() {
            String value = field.getValue().trim();
            if (value.isBlank() || value.contains("/") || value.contains("\\") || value.equals(".") || value.equals("..")) return;
            Path destination = target.resolveSibling(value).normalize();
            if (!destination.startsWith(root) || Files.exists(destination)) return;
            try {
                Files.move(target, destination, StandardCopyOption.ATOMIC_MOVE);
                Minecraft.getInstance().setScreen(owner);
                owner.rebuildWidgets();
            } catch (IOException exception) {
                System.err.println("[Resource Organizer] Rename failed: " + exception.getMessage());
            }
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            renderBackground(graphics, mouseX, mouseY, delta);
            graphics.drawCenteredString(font, title, width / 2, height / 2 - 36, 0xFFFFFFFF);
            super.render(graphics, mouseX, mouseY, delta);
        }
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
            addRenderableWidget(Button.builder(Component.literal("Back"), b -> Minecraft.getInstance().setScreen(owner))
                .bounds(width / 2 - 50, y + 86, 100, 20).build());
        }
        private Button option(String label, String key, int y) {
            return Button.builder(Component.literal(label + "  [toggle]"), b -> {
                config.toggle(key);
                Minecraft.getInstance().setScreen(new OptionsScreen(owner));
            }).bounds(width / 2 - 105, y, 210, 20).build();
        }
        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            renderBackground(graphics, mouseX, mouseY, delta);
            graphics.drawCenteredString(font, title, width / 2, height / 2 - 72, 0xFF55FF55);
            super.render(graphics, mouseX, mouseY, delta);
        }
    }
}
