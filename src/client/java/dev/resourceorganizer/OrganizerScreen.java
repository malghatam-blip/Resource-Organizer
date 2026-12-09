package dev.resourceorganizer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.repository.Pack;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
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
    private final Map<Path, FolderBounds> folderBounds = new LinkedHashMap<>();
    private Path dragCandidate;
    private Path draggedFolder;
    private Path dropTarget;
    private double dragStartX;
    private double dragStartY;

    public OrganizerScreen(Screen parent, Path resourcePackDirectory) {
        super(Component.literal("Resource Organizer"));
        this.parent = parent;
        Path resolvedDirectory = resourcePackDirectory != null
            ? resourcePackDirectory
            : Minecraft.getInstance().gameDirectory.toPath().resolve("resourcepacks");
        this.root = resolvedDirectory.toAbsolutePath().normalize();
        this.current = root;
        try { Files.createDirectories(root); } catch (IOException | SecurityException exception) {
            System.err.println("[Resource Organizer] Could not create resource-pack directory: " + exception.getMessage());
        }
        this.config = OrganizerConfig.getInstance();
    }

    @Override
    protected void init() {
        boolean compact = width < 360;
        int rowWidth = Math.max(1, Math.min(390, width - 16));
        int left = Math.max(8, (width - rowWidth) / 2);
        int sortWidth = compact ? 96 : 140;
        int searchWidth = Math.max(60, rowWidth - sortWidth - 4);

        search = new EditBox(font, left, 34, searchWidth, 20, Component.literal("Search folders"));
        search.setHint(Component.literal("Search folders and packs..."));
        search.setValue(searchQuery);
        search.setResponder(value -> {
            if (!value.equals(searchQuery)) {
                searchQuery = value;
                scrollOffset = 0;
                refreshUi();
                setFocused(search);
            }
        });
        addRenderableWidget(search);
        addRenderableWidget(Button.builder(Component.literal(compact ? "Sort" : "Sort: " + config.sortLabel()), b -> cycleSort())
            .bounds(left + rowWidth - sortWidth, 34, sortWidth, 20).build());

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
        addRenderableWidget(Button.builder(Component.literal(compact ? "Go" : "Search"), b -> {
            scrollOffset = 0;
            refreshUi();
        }).bounds(controlsLeft + createWidth + backWidth + optionsWidth + gap * 3,
            controlsY, searchButtonWidth, 20).build());

        int actionY = 84;
        int actionGap = 4;
        int actionWidth = (rowWidth - actionGap * 3) / 4;
        addRenderableWidget(Button.builder(Component.literal(compact ? "On" : "Enable All"), b -> enableAllPacks())
            .bounds(left, actionY, actionWidth, 20).build());
        addRenderableWidget(Button.builder(Component.literal(compact ? "Off" : "Disable All"), b -> disableAllPacks())
            .bounds(left + actionWidth + actionGap, actionY, actionWidth, 20).build());
        addRenderableWidget(Button.builder(Component.literal(compact ? "Reload" : "Refresh"), b -> refreshPackRepository())
            .bounds(left + (actionWidth + actionGap) * 2, actionY, actionWidth, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Packs"), b ->
                Minecraft.getInstance().gui.setScreen(new PackManagerScreen(this, root)))
            .bounds(left + (actionWidth + actionGap) * 3, actionY, actionWidth, 20).build());

        refreshFolders();
        int rowHeight = 24;
        int listTop = 116;
        int listBottom = Math.max(listTop + rowHeight, height - 48);
        int visibleRows = Math.max(1, (listBottom - listTop) / rowHeight);
        int maxScroll = Math.max(0, folders.size() - visibleRows);
        scrollOffset = Math.max(0, Math.min(scrollOffset, maxScroll));

        int folderWidth = compact ? Math.max(64, rowWidth - 94) : Math.max(80, rowWidth - 170);
        int colorButtonWidth = compact ? 24 : 48;
        int renameButtonWidth = compact ? 24 : 52;
        int deleteButtonWidth = compact ? 24 : 52;
        int y = listTop;
        folderBounds.clear();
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
            folderBounds.put(folder, new FolderBounds(left, y, folderWidth, 20));
            addRenderableWidget(Button.builder(Component.literal(compact ? "●" : "Color"), b -> {
                    config.setColor(folder, config.colorIndex(folder) + 1);
                    refreshUi();
                }).bounds(left + folderWidth + 4, y, colorButtonWidth, 20).build());
            addRenderableWidget(Button.builder(Component.literal(compact ? "R" : "Rename"), b -> renameFolder(folder))
                .bounds(left + folderWidth + colorButtonWidth + 8, y, renameButtonWidth, 20).build());
            addRenderableWidget(Button.builder(Component.literal(compact ? "×" : "Delete"), b -> deleteFolder(folder))
                .bounds(left + folderWidth + colorButtonWidth + renameButtonWidth + 12, y, deleteButtonWidth, 20).build());
            y += rowHeight;
        }

    }


    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        Path hovered = folderAt(event.x(), event.y());
        if (event.isRight() && hovered != null) {
            Minecraft.getInstance().gui.setScreen(new FolderContextMenuScreen(this, hovered));
            return true;
        }
        if (event.isLeft() && hovered != null) {
            dragCandidate = hovered;
            dragStartX = event.x();
            dragStartY = event.y();
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (event.isLeft() && dragCandidate != null) {
            if (draggedFolder == null && Math.hypot(event.x() - dragStartX, event.y() - dragStartY) >= 5.0) {
                draggedFolder = dragCandidate;
            }
            if (draggedFolder != null) {
                dropTarget = folderAt(event.x(), event.y());
                if (dropTarget != null && (dropTarget.equals(draggedFolder)
                    || dropTarget.startsWith(draggedFolder))) dropTarget = null;
                return true;
            }
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (event.isLeft() && dragCandidate != null) {
            boolean wasDragging = draggedFolder != null;
            Path clickedFolder = dragCandidate;
            Path source = draggedFolder;
            Path destination = dropTarget;
            dragCandidate = null;
            draggedFolder = null;
            dropTarget = null;
            if (wasDragging) {
                if (source != null && destination != null) moveFolderInto(source, destination);
                refreshUi();
                return true;
            }
            if (clickedFolder != null) openFolder(clickedFolder);
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        for (Map.Entry<Path, FolderBounds> entry : folderBounds.entrySet()) {
            FolderBounds bounds = entry.getValue();
            int color = OrganizerConfig.COLOR_VALUES[config.colorIndex(entry.getKey())];
            graphics.fill(bounds.x, bounds.y, bounds.x + bounds.width, bounds.y + bounds.height,
                (color & 0x00FFFFFF) | 0x33000000);
            graphics.fill(bounds.x, bounds.y, bounds.x + 3, bounds.y + bounds.height, color);
            graphics.fill(bounds.x + 6, bounds.y + 5, bounds.x + 16, bounds.y + 15, color);
            if (entry.getKey().equals(dropTarget)) {
                int border = 0xFF65D68A;
                graphics.fill(bounds.x, bounds.y, bounds.x + bounds.width, bounds.y + 2, border);
                graphics.fill(bounds.x, bounds.y + bounds.height - 2, bounds.x + bounds.width, bounds.y + bounds.height, border);
                graphics.fill(bounds.x, bounds.y, bounds.x + 2, bounds.y + bounds.height, border);
                graphics.fill(bounds.x + bounds.width - 2, bounds.y, bounds.x + bounds.width, bounds.y + bounds.height, border);
            }
        }
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        if (draggedFolder != null) {
            String name = draggedFolder.getFileName().toString();
            int boxWidth = Math.min(220, font.width(name) + 28);
            graphics.fill(mouseX + 10, mouseY + 10, mouseX + 10 + boxWidth, mouseY + 34, 0xEE20242B);
            graphics.fill(mouseX + 10, mouseY + 10, mouseX + 14, mouseY + 34, 0xFF65D68A);
            graphics.text(font, "▰ " + name, mouseX + 20, mouseY + 18, 0xFFFFFFFF);
        }
    }

    private Path folderAt(double mouseX, double mouseY) {
        for (Map.Entry<Path, FolderBounds> entry : folderBounds.entrySet()) {
            if (entry.getValue().contains(mouseX, mouseY)) return entry.getKey();
        }
        return null;
    }

    private void moveFolderInto(Path source, Path destinationFolder) {
        if (!isInsideRoot(source) || !isInsideRoot(destinationFolder)
            || !Files.isDirectory(source) || !Files.isDirectory(destinationFolder)
            || Files.isSymbolicLink(source) || Files.isSymbolicLink(destinationFolder)
            || destinationFolder.startsWith(source)) return;
        Path destination = destinationFolder.resolve(source.getFileName()).normalize();
        if (!destination.startsWith(root) || Files.exists(destination, java.nio.file.LinkOption.NOFOLLOW_LINKS)) return;
        List<String> selectedBeforeMove = new java.util.ArrayList<>(
            Minecraft.getInstance().getResourcePackRepository().getSelectedIds()
        );
        try {
            try {
                Files.move(source, destination, StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException ignored) {
                Files.move(source, destination);
            }
            config.moveFolderSettings(source, destination);
            refreshNestedPackIds(selectedBeforeMove, source, destination);
            if (current.startsWith(source)) current = destination.resolve(source.relativize(current)).normalize();
        } catch (IOException | SecurityException exception) {
            System.err.println("[Resource Organizer] Move folder failed: " + exception.getMessage());
        }
    }

    private record FolderBounds(int x, int y, int width, int height) {
        boolean contains(double mouseX, double mouseY) {
            return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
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

    private void refreshRepositoryAfterDelete(List<String> selectedBeforeDelete) {
        var repository = Minecraft.getInstance().getResourcePackRepository();
        repository.reload();
        java.util.Set<String> available = repository.getAvailablePacks().stream()
            .map(Pack::getId).collect(java.util.stream.Collectors.toSet());
        List<String> retained = selectedBeforeDelete.stream().filter(available::contains).toList();
        repository.setSelected(retained);
        if (!retained.equals(selectedBeforeDelete)) Minecraft.getInstance().reloadResourcePacks();
    }

    private void refreshNestedPackIds(List<String> selectedBeforeMove, Path source, Path destination) {
        var repository = Minecraft.getInstance().getResourcePackRepository();
        repository.reload();
        java.util.Set<String> available = repository.getAvailablePacks().stream()
            .map(Pack::getId).collect(java.util.stream.Collectors.toSet());
        List<String> rewritten = PackFolderIndex.rewriteNestedPackIds(selectedBeforeMove, root, source, destination)
            .stream().filter(available::contains).toList();
        repository.setSelected(rewritten);
        if (!rewritten.equals(selectedBeforeMove)) Minecraft.getInstance().reloadResourcePacks();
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

    int folderColor(Path folder) {
        return OrganizerConfig.COLOR_VALUES[config.colorIndex(folder)];
    }

    private boolean isInsideRoot(Path path) {
        Path normalized = path.toAbsolutePath().normalize();
        return !normalized.equals(root) && PackFolderIndex.isSafeChildOrRoot(root, normalized);
    }

    void openFolder(Path folder) {
        Path normalized = folder.toAbsolutePath().normalize();
        if (!(normalized.equals(root) || isInsideRoot(normalized))
            || !Files.isDirectory(normalized) || Files.isSymbolicLink(normalized)) return;
        try {
            if (!normalized.toRealPath().startsWith(root.toRealPath())) return;
            current = normalized;
            refreshUi();
        } catch (IOException | SecurityException exception) {
            System.err.println("[Resource Organizer] Could not open folder: " + exception.getMessage());
        }
    }

    private void goBack() {
        if (!current.equals(root) && current.startsWith(root)) {
            current = current.getParent();
            refreshUi();
        }
    }

    private void createFolder() {
        if (!PackFolderIndex.isSafeChildOrRoot(root, current) || Files.isSymbolicLink(current)) return;
        try {
            String base = "New Folder";
            Path candidate = current.resolve(base);
            int suffix = 2;
            while (Files.exists(candidate, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
                candidate = current.resolve(base + " " + suffix++);
            }
            Files.createDirectory(candidate);
            Minecraft.getInstance().gui.setScreen(new RenameScreen(this, candidate));
        } catch (IOException | SecurityException exception) {
            System.err.println("[Resource Organizer] Create folder failed: " + exception.getMessage());
        }
    }

    private void renameFolder(Path folder) {
        if (isInsideRoot(folder) && Files.isDirectory(folder) && !Files.isSymbolicLink(folder)) {
            Minecraft.getInstance().gui.setScreen(new RenameScreen(this, folder));
        }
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


    private final class FolderContextMenuScreen extends Screen {
        private final OrganizerScreen owner;
        private final Path target;

        FolderContextMenuScreen(OrganizerScreen owner, Path target) {
            super(Component.literal("Folder actions"));
            this.owner = owner;
            this.target = target;
        }

        @Override
        protected void init() {
            int x = width / 2 - 100;
            int y = height / 2 - 58;
            addRenderableWidget(Button.builder(Component.literal("Open folder"), b -> {
                Minecraft.getInstance().gui.setScreen(owner);
                owner.openFolder(target);
            }).bounds(x, y, 200, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Change folder color"), b -> {
                if (!owner.isInsideRoot(target) || !Files.isDirectory(target) || Files.isSymbolicLink(target)) {
                    Minecraft.getInstance().gui.setScreen(owner);
                    return;
                }
                owner.config.setColor(target, owner.config.colorIndex(target) + 1);
                Minecraft.getInstance().gui.setScreen(owner);
                owner.refreshUi();
            }).bounds(x, y + 24, 200, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Rename folder"), b -> owner.renameFolder(target))
                .bounds(x, y + 48, 200, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Delete folder"), b -> owner.deleteFolder(target))
                .bounds(x, y + 72, 200, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> Minecraft.getInstance().gui.setScreen(owner))
                .bounds(x, y + 96, 200, 20).build());
        }

        @Override
        public void onClose() { Minecraft.getInstance().gui.setScreen(owner); }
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
            field.setMaxLength(255);
            field.setValue(target.getFileName().toString());
            addRenderableWidget(field);
            addRenderableWidget(Button.builder(Component.literal("Save"), b -> saveName())
                .bounds(width / 2 - 100, height / 2 + 18, 96, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> Minecraft.getInstance().gui.setScreen(owner))
                .bounds(width / 2 + 4, height / 2 + 18, 96, 20).build());
            setInitialFocus(field);
        }

        private void saveName() {
            if (!Files.isDirectory(target) || Files.isSymbolicLink(target)) return;
            String value = field.getValue().trim();
            if (!PackFolderIndex.isSafeSingleSegment(value)) return;
            Path destination = target.resolveSibling(value).toAbsolutePath().normalize();
            if (!owner.isInsideRoot(target) || !destination.startsWith(root)
                || Files.exists(destination, java.nio.file.LinkOption.NOFOLLOW_LINKS)) return;
            try {
                List<String> selectedBeforeMove = new java.util.ArrayList<>(
                    Minecraft.getInstance().getResourcePackRepository().getSelectedIds()
                );
                try {
                    Files.move(target, destination, StandardCopyOption.ATOMIC_MOVE);
                } catch (java.nio.file.AtomicMoveNotSupportedException ignored) {
                    Files.move(target, destination);
                }
                owner.config.moveFolderSettings(target, destination);
                owner.refreshNestedPackIds(selectedBeforeMove, target, destination);
                Minecraft.getInstance().gui.setScreen(owner);
                owner.refreshUi();
            } catch (IOException | SecurityException | IllegalArgumentException exception) {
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
            if (!owner.isInsideRoot(target) || !Files.isDirectory(target) || Files.isSymbolicLink(target)) return;
            List<String> selectedBeforeDelete = new ArrayList<>(
                Minecraft.getInstance().getResourcePackRepository().getSelectedIds()
            );
            try (Stream<Path> walk = Files.walk(target)) {
                for (Path path : walk.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
                owner.config.removeFolderSettings(target);
                owner.refreshRepositoryAfterDelete(selectedBeforeDelete);
                Minecraft.getInstance().gui.setScreen(owner);
                owner.refreshUi();
            } catch (IOException | SecurityException exception) {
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
