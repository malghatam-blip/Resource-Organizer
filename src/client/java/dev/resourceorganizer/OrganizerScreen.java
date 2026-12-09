package dev.resourceorganizer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.repository.Pack;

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
    private int scrollOffset = 0;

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
        int rowWidth = Math.max(240, Math.min(390, width - 16));
        int left = Math.max(8, (width - rowWidth) / 2);
        int searchWidth = Math.max(90, rowWidth - 148);

        search = new EditBox(font, left, 34, searchWidth, 20, Component.literal("Search folders"));
        search.setHint(Component.literal("Search folders and packs..."));
        search.setValue(searchQuery);
        search.setResponder(value -> searchQuery = value);
        addRenderableWidget(search);
        addRenderableWidget(Button.builder(Component.literal("Sort: " + config.sortLabel()), b -> cycleSort())
            .bounds(left + rowWidth - 140, 34, 140, 20).build());

        int controlsY = 60;
        int gap = 4;
        int createWidth = rowWidth * 30 / 100;
        int backWidth = rowWidth * 22 / 100;
        int optionsWidth = rowWidth * 24 / 100;
        int searchButtonWidth = rowWidth - createWidth - backWidth - optionsWidth - gap * 3;
        int controlsLeft = left;
        addRenderableWidget(Button.builder(Component.literal("+ Folder"), b -> createFolder())
            .bounds(controlsLeft, controlsY, createWidth, 20).build());
        addRenderableWidget(Button.builder(Component.literal("← Back"), b -> goBack())
            .bounds(controlsLeft + createWidth + gap, controlsY, backWidth, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Options"), b -> openOptions())
            .bounds(controlsLeft + createWidth + backWidth + gap * 2, controlsY, optionsWidth, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Search"), b -> {
            scrollOffset = 0;
            refreshUi();
        }).bounds(controlsLeft + createWidth + backWidth + optionsWidth + gap * 3,
            controlsY, searchButtonWidth, 20).build());

        int actionY = 84;
        int actionGap = 4;
        int enableWidth = (rowWidth - actionGap * 2) / 3;
        int disableWidth = enableWidth;
        int applyWidth = rowWidth - enableWidth - disableWidth - actionGap * 2;
        addRenderableWidget(Button.builder(Component.literal("Enable All"), b -> enableAllPacks())
            .bounds(left, actionY, enableWidth, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Disable All"), b -> disableAllPacks())
            .bounds(left + enableWidth + actionGap, actionY, disableWidth, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Refresh Packs"), b -> refreshPackRepository())
            .bounds(left + enableWidth + disableWidth + actionGap * 2, actionY, applyWidth, 20).build());

        refreshFolders();
        int rowHeight = 24;
        int listTop = 116;
        int listBottom = Math.max(listTop + rowHeight, height - 48);
        int visibleRows = Math.max(1, (listBottom - listTop) / rowHeight);
        int maxScroll = Math.max(0, folders.size() - visibleRows);
        scrollOffset = Math.max(0, Math.min(scrollOffset, maxScroll));

        int folderWidth = Math.max(80, rowWidth - 170);
        int y = listTop;
        for (int i = scrollOffset; i < folders.size() && i < scrollOffset + visibleRows; i++) {
            Path folder = folders.get(i);
            String relativeName = root.relativize(folder.toAbsolutePath().normalize()).toString()
                .replace(java.io.File.separatorChar, '/');
            if (relativeName.length() > 32) relativeName = "…" + relativeName.substring(relativeName.length() - 31);
            String label = "Folder: " + relativeName + " (" + countPacks(folder) + ")";
            int color = OrganizerConfig.COLOR_VALUES[config.colorIndex(folder)];
            addRenderableWidget(Button.builder(Component.literal(label).withStyle(style -> style.withColor(color)),
                    b -> openFolder(folder))
                .bounds(left, y, folderWidth, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Color"), b -> {
                    config.setColor(folder, config.colorIndex(folder) + 1);
                    refreshUi();
                }).bounds(left + folderWidth + 4, y, 48, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Rename"), b -> renameFolder(folder))
                .bounds(left + folderWidth + 56, y, 52, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Delete"), b -> deleteFolder(folder))
                .bounds(left + folderWidth + 112, y, 52, 20).build());
            y += rowHeight;
        }

    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (folders.isEmpty()) return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
        int rowHeight = 24;
        int listTop = 116;
        int listBottom = Math.max(listTop + rowHeight, height - 48);
        int visibleRows = Math.max(1, (listBottom - listTop) / rowHeight);
        int maxScroll = Math.max(0, folders.size() - visibleRows);
        int next = Math.max(0, Math.min(maxScroll, scrollOffset - (int) Math.signum(verticalAmount) * 3));
        if (next == scrollOffset) return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
        scrollOffset = next;
        refreshUi();
        return true;
    }

    private void refreshFolders() {
        folders = PackFolderIndex.findFolders(
            root, current, searchQuery, config.searchFolders(), config.sortMode()
        );
    }

    private int countPacks(Path folder) {
        return PackFolderIndex.countPacks(folder, true);
    }

    private void enableAllPacks() {
        var repository = Minecraft.getInstance().getResourcePackRepository();
        List<String> ids = repository.getAvailablePacks().stream()
            .map(Pack::getId)
            .toList();
        repository.setSelected(ids);
        Minecraft.getInstance().reloadResourcePacks();
    }

    private void disableAllPacks() {
        var repository = Minecraft.getInstance().getResourcePackRepository();
        List<String> required = repository.getAvailablePacks().stream()
            .filter(Pack::isRequired)
            .map(Pack::getId)
            .toList();
        repository.setSelected(required);
        Minecraft.getInstance().reloadResourcePacks();
    }

    private void refreshPackRepository() {
        Minecraft.getInstance().getResourcePackRepository().reload();
        refreshUi();
    }

    private boolean isInsideRoot(Path path) {
        Path normalized = path.toAbsolutePath().normalize();
        return normalized.startsWith(root) && !normalized.equals(root);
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
