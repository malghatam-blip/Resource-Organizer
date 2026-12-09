package dev.resourceorganizer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.repository.Pack;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/** Dedicated nested-pack view with shift-click activation and drag-to-folder moves. */
final class PackManagerScreen extends Screen {
    private static final String ID_PREFIX = "resource-organizer/";
    private final OrganizerScreen owner;
    private final Path root;
    private final Map<Path, Rect> packRects = new LinkedHashMap<>();
    private final Map<Path, Rect> folderRects = new LinkedHashMap<>();
    private List<PackEntry> packs = List.of();
    private List<Path> folders = List.of();
    private Path dragCandidate;
    private Path draggedPack;
    private Path dropTarget;
    private double dragStartX;
    private double dragStartY;
    private int scrollOffset;

    PackManagerScreen(OrganizerScreen owner, Path root) {
        super(Component.literal("Resource Organizer — Packs"));
        this.owner = owner;
        this.root = root.toAbsolutePath().normalize();
    }

    @Override
    protected void init() {
        packRects.clear();
        folderRects.clear();
        refreshData();
        Set<String> selectedIds = new HashSet<>(
            Minecraft.getInstance().getResourcePackRepository().getSelectedIds()
        );
        addRenderableWidget(Button.builder(Component.literal("Back"), b -> Minecraft.getInstance().gui.setScreen(owner))
            .bounds(8, 8, 72, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Refresh"), b -> {
            Minecraft.getInstance().getResourcePackRepository().reload();
            refreshScreen();
        }).bounds(width - 80, 8, 72, 20).build());

        int panelGap = 8;
        int panelWidth = Math.max(72, (width - 3 * panelGap) / 2);
        int leftX = panelGap;
        int rightX = leftX + panelWidth + panelGap;
        int top = 48;
        int rowHeight = 24;
        int visibleRows = Math.max(1, (height - top - 16) / rowHeight);
        int maxScroll = Math.max(0, Math.max(packs.size(), folders.size()) - visibleRows);
        scrollOffset = Math.max(0, Math.min(scrollOffset, maxScroll));

        for (int i = scrollOffset; i < Math.min(packs.size(), scrollOffset + visibleRows); i++) {
            PackEntry entry = packs.get(i);
            int y = top + (i - scrollOffset) * rowHeight;
            Rect rect = new Rect(leftX, y, panelWidth, 20);
            packRects.put(entry.path, rect);
            boolean active = selectedIds.contains(entry.id);
            String label = (active ? "✓ " : "○ ") + entry.path.getFileName();
            if (entry.required) label += " [Required]";
            addRenderableWidget(Button.builder(Component.literal(label), b -> {})
                .bounds(rect.x, rect.y, rect.width, rect.height).build());
        }

        for (int i = scrollOffset; i < Math.min(folders.size(), scrollOffset + visibleRows); i++) {
            Path folder = folders.get(i);
            int y = top + (i - scrollOffset) * rowHeight;
            Rect rect = new Rect(rightX, y, panelWidth, 20);
            folderRects.put(folder, rect);
            String relative = root.relativize(folder).toString().replace(java.io.File.separatorChar, '/');
            addRenderableWidget(Button.builder(Component.literal("▰ " + relative), b -> {})
                .bounds(rect.x, rect.y, rect.width, rect.height).build());
        }
    }

    private void refreshData() {
        var repository = Minecraft.getInstance().getResourcePackRepository();
        List<PackEntry> found = new ArrayList<>();
        for (Pack pack : repository.getAvailablePacks()) {
            String id = pack.getId();
            if (!id.startsWith(ID_PREFIX)) continue;
            String relative = id.substring(ID_PREFIX.length()).replace('/', java.io.File.separatorChar);
            Path relativePath;
            Path path;
            try {
                relativePath = Path.of(relative);
                if (relative.isBlank() || relativePath.isAbsolute() || relativePath.getNameCount() == 0) continue;
                boolean unsafeSegment = false;
                for (Path segment : relativePath) {
                    String name = segment.toString();
                    if (name.isBlank() || name.equals(".") || name.equals("..") || name.startsWith(".")) {
                        unsafeSegment = true;
                        break;
                    }
                }
                if (unsafeSegment) continue;
                path = root.resolve(relativePath).toAbsolutePath().normalize();
            } catch (java.nio.file.InvalidPathException | SecurityException exception) {
                continue;
            }
            if (path.equals(root) || !path.startsWith(root)
                || !Files.exists(path, java.nio.file.LinkOption.NOFOLLOW_LINKS)
                || Files.isSymbolicLink(path) || !safePath(path)) continue;
            found.add(new PackEntry(id, path, pack.isRequired()));
        }
        found.sort(Comparator.comparing(entry -> entry.path.toString().toLowerCase(Locale.ROOT)));
        packs = List.copyOf(found);

        folders = PackFolderIndex.allFolders(root).stream()
            .filter(this::safePath)
            .sorted(Comparator.comparing(path -> root.relativize(path).toString().toLowerCase(Locale.ROOT)))
            .toList();
    }

    private boolean safePath(Path path) {
        return PackFolderIndex.isSafeChildOrRoot(root, path);
    }

    private void refreshScreen() {
        clearWidgets();
        init();
    }

    private void togglePack(Path path) {
        PackEntry entry = packs.stream().filter(item -> item.path.equals(path)).findFirst().orElse(null);
        if (entry == null || entry.required) return;
        var repository = Minecraft.getInstance().getResourcePackRepository();
        List<String> selected = new ArrayList<>(repository.getSelectedIds());
        if (selected.contains(entry.id)) selected.remove(entry.id);
        else selected.add(entry.id);
        repository.setSelected(selected);
        Minecraft.getInstance().reloadResourcePacks();
        refreshScreen();
    }

    private void movePack(Path source, Path destinationFolder) {
        if (!safePath(source) || !safePath(destinationFolder)
            || !Files.exists(source) || !Files.isDirectory(destinationFolder)
            || Files.isSymbolicLink(source) || Files.isSymbolicLink(destinationFolder)) return;
        Path destination = destinationFolder.resolve(source.getFileName()).toAbsolutePath().normalize();
        if (!destination.startsWith(root) || Files.exists(destination, java.nio.file.LinkOption.NOFOLLOW_LINKS)) return;

        PackEntry entry = packs.stream().filter(item -> item.path.equals(source)).findFirst().orElse(null);
        if (entry == null || entry.required) return;
        var repository = Minecraft.getInstance().getResourcePackRepository();
        List<String> oldSelection = new ArrayList<>(repository.getSelectedIds());
        try {
            try {
                Files.move(source, destination, StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException ignored) {
                Files.move(source, destination);
            }
            repository.reload();
            Set<String> available = repository.getAvailablePacks().stream()
                .map(Pack::getId).collect(java.util.stream.Collectors.toSet());
            List<String> selected = PackFolderIndex.rewriteNestedPackIds(oldSelection, root, source, destination)
                .stream().filter(available::contains).toList();
            boolean wasSelected = oldSelection.contains(entry.id);
            repository.setSelected(selected);
            if (wasSelected) Minecraft.getInstance().reloadResourcePacks();
            refreshScreen();
        } catch (IOException | SecurityException exception) {
            System.err.println("[Resource Organizer] Move pack failed: " + exception.getMessage());
        }
    }

    private Path packAt(double x, double y) {
        for (Map.Entry<Path, Rect> entry : packRects.entrySet()) {
            if (entry.getValue().contains(x, y)) return entry.getKey();
        }
        return null;
    }

    private Path folderAt(double x, double y) {
        for (Map.Entry<Path, Rect> entry : folderRects.entrySet()) {
            if (entry.getValue().contains(x, y)) return entry.getKey();
        }
        return null;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        Path pack = packAt(event.x(), event.y());
        if (event.isRight() && pack != null) {
            Minecraft.getInstance().gui.setScreen(new PackContextMenu(this, pack));
            return true;
        }
        if (event.isLeft() && pack != null && event.hasShiftDown()) {
            togglePack(pack);
            return true;
        }
        if (event.isLeft() && pack != null) {
            dragCandidate = pack;
            dragStartX = event.x();
            dragStartY = event.y();
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (event.isLeft() && dragCandidate != null) {
            if (draggedPack == null && Math.hypot(event.x() - dragStartX, event.y() - dragStartY) >= 5.0) {
                draggedPack = dragCandidate;
            }
            if (draggedPack != null) {
                dropTarget = folderAt(event.x(), event.y());
                return true;
            }
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (event.isLeft() && dragCandidate != null) {
            boolean wasDragging = draggedPack != null;
            Path source = draggedPack;
            Path destination = dropTarget;
            dragCandidate = null;
            draggedPack = null;
            dropTarget = null;
            if (wasDragging && source != null && destination != null) movePack(source, destination);
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        for (Map.Entry<Path, Rect> entry : folderRects.entrySet()) {
            Rect rect = entry.getValue();
            int color = owner.folderColor(entry.getKey());
            graphics.fill(rect.x, rect.y, rect.x + rect.width, rect.y + rect.height, (color & 0x00FFFFFF) | 0x33000000);
            graphics.fill(rect.x, rect.y, rect.x + 3, rect.y + rect.height, color);
            graphics.fill(rect.x + 6, rect.y + 5, rect.x + 16, rect.y + 15, color);
            if (entry.getKey().equals(dropTarget)) {
                int border = 0xFF65D68A;
                graphics.fill(rect.x, rect.y, rect.x + rect.width, rect.y + 2, border);
                graphics.fill(rect.x, rect.y + rect.height - 2, rect.x + rect.width, rect.y + rect.height, border);
                graphics.fill(rect.x, rect.y, rect.x + 2, rect.y + rect.height, border);
                graphics.fill(rect.x + rect.width - 2, rect.y, rect.x + rect.width, rect.y + rect.height, border);
            }
        }
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.text(font, "Nested resource packs", 12, 34, 0xFFFFFFFF);
        graphics.text(font, "Folders — drop a pack here to move it", Math.max(140, width / 2 + 6), 34, 0xFFB8BEC8);
        if (packs.isEmpty()) graphics.text(font, "No nested packs found", 16, 58, 0xFFB8BEC8);
        if (folders.isEmpty()) graphics.text(font, "No folder drop targets", Math.max(140, width / 2 + 12), 58, 0xFFB8BEC8);
        if (draggedPack != null) {
            String name = draggedPack.getFileName().toString();
            int boxWidth = Math.min(240, font.width(name) + 32);
            graphics.fill(mouseX + 10, mouseY + 10, mouseX + 10 + boxWidth, mouseY + 34, 0xEE20242B);
            graphics.fill(mouseX + 10, mouseY + 10, mouseX + 14, mouseY + 34, 0xFF65D68A);
            graphics.text(font, "▣ " + name, mouseX + 20, mouseY + 18, 0xFFFFFFFF);
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        int visibleRows = Math.max(1, (height - 64) / 24);
        int maxScroll = Math.max(0, Math.max(packs.size(), folders.size()) - visibleRows);
        int next = Math.max(0, Math.min(maxScroll, scrollOffset - (int) Math.signum(verticalAmount) * 3));
        if (next == scrollOffset) return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
        scrollOffset = next;
        refreshScreen();
        return true;
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(owner);
    }

    private record PackEntry(String id, Path path, boolean required) {}
    private record Rect(int x, int y, int width, int height) {
        boolean contains(double mouseX, double mouseY) {
            return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
        }
    }

    private final class PackContextMenu extends Screen {
        private final PackManagerScreen ownerScreen;
        private final Path target;

        PackContextMenu(PackManagerScreen ownerScreen, Path target) {
            super(Component.literal("Pack actions"));
            this.ownerScreen = ownerScreen;
            this.target = target;
        }

        @Override
        protected void init() {
            PackEntry entry = ownerScreen.packs.stream().filter(item -> item.path.equals(target)).findFirst().orElse(null);
            if (entry == null) {
                Minecraft.getInstance().gui.setScreen(ownerScreen);
                return;
            }
            int x = width / 2 - 105;
            int y = Math.max(8, height / 2 - 76);
            String toggleLabel = entry.required ? "Required pack (locked)"
                : (Minecraft.getInstance().getResourcePackRepository().getSelectedIds().contains(entry.id)
                    ? "Disable pack" : "Enable pack");
            addRenderableWidget(Button.builder(Component.literal(toggleLabel), b -> {
                if (!entry.required) {
                    Minecraft.getInstance().gui.setScreen(ownerScreen);
                    ownerScreen.togglePack(target);
                }
            }).bounds(x, y, 210, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Move to folder"), b ->
                Minecraft.getInstance().gui.setScreen(new PackMoveTargetScreen(this, target)))
                .bounds(x, y + 24, 210, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Rename pack"), b ->
                Minecraft.getInstance().gui.setScreen(new PackRenameScreen(this, target)))
                .bounds(x, y + 48, 210, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Delete pack"), b ->
                Minecraft.getInstance().gui.setScreen(new PackDeleteScreen(this, target)))
                .bounds(x, y + 72, 210, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Open containing folder"), b -> {
                Minecraft.getInstance().gui.setScreen(owner);
                owner.openFolder(target.getParent());
            }).bounds(x, y + 96, 210, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Refresh repository"), b -> {
                Minecraft.getInstance().getResourcePackRepository().reload();
                Minecraft.getInstance().gui.setScreen(ownerScreen);
                ownerScreen.refreshScreen();
            }).bounds(x, y + 120, 210, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> Minecraft.getInstance().gui.setScreen(ownerScreen))
                .bounds(x, y + 144, 210, 20).build());
        }

        @Override
        public void onClose() { Minecraft.getInstance().gui.setScreen(ownerScreen); }
    }

    private final class PackMoveTargetScreen extends Screen {
        private final Screen returnScreen;
        private final Path target;
        private int moveScrollOffset;

        PackMoveTargetScreen(Screen returnScreen, Path target) {
            super(Component.literal("Move pack to folder"));
            this.returnScreen = returnScreen;
            this.target = target;
        }

        @Override
        protected void init() {
            addRenderableWidget(Button.builder(Component.literal("Back"), b -> Minecraft.getInstance().gui.setScreen(returnScreen))
                .bounds(8, 8, 72, 20).build());
            int rowHeight = 24;
            int top = 44;
            int visibleRows = Math.max(1, (height - top - 12) / rowHeight);
            List<Path> destinations = folders.stream()
                .filter(folder -> !folder.equals(target.getParent()))
                .toList();
            int maxScroll = Math.max(0, destinations.size() - visibleRows);
            moveScrollOffset = Math.max(0, Math.min(moveScrollOffset, maxScroll));
            for (int i = moveScrollOffset; i < Math.min(destinations.size(), moveScrollOffset + visibleRows); i++) {
                Path folder = destinations.get(i);
                int y = top + (i - moveScrollOffset) * rowHeight;
                String name = root.relativize(folder).toString().replace(java.io.File.separatorChar, '/');
                addRenderableWidget(Button.builder(Component.literal("▰ " + name), b -> {
                    Minecraft.getInstance().gui.setScreen(PackManagerScreen.this);
                    movePack(target, folder);
                }).bounds(12, y, Math.max(100, width - 24), 20).build());
            }
        }

        @Override
        public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
            int visibleRows = Math.max(1, (height - 56) / 24);
            int destinationCount = (int) folders.stream()
                .filter(folder -> !folder.equals(target.getParent())).count();
            int maxScroll = Math.max(0, destinationCount - visibleRows);
            int next = Math.max(0, Math.min(maxScroll, moveScrollOffset - (int) Math.signum(verticalAmount) * 3));
            if (next == moveScrollOffset) return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
            moveScrollOffset = next;
            clearWidgets();
            init();
            return true;
        }

        @Override
        public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
            super.extractRenderState(graphics, mouseX, mouseY, partialTick);
            graphics.text(font, "Choose a destination folder", 12, 32, 0xFFFFFFFF);
            if (folders.stream().noneMatch(folder -> !folder.equals(target.getParent()))) {
                graphics.text(font, "No destination folders available", 12, 56, 0xFFB8BEC8);
            }
        }

        @Override
        public void onClose() { Minecraft.getInstance().gui.setScreen(returnScreen); }
    }

    private final class PackRenameScreen extends Screen {
        private final Screen returnScreen;
        private final Path target;
        private EditBox nameField;

        PackRenameScreen(Screen returnScreen, Path target) {
            super(Component.literal("Rename resource pack"));
            this.returnScreen = returnScreen;
            this.target = target;
        }

        @Override
        protected void init() {
            nameField = new EditBox(font, width / 2 - 110, height / 2 - 12, 220, 20, Component.literal("Pack name"));
            boolean zipPack = Files.isRegularFile(target)
                && target.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".zip");
            nameField.setMaxLength(255);
            nameField.setValue(target.getFileName().toString());
            addRenderableWidget(nameField);
            addRenderableWidget(Button.builder(Component.literal("Save"), b -> save())
                .bounds(width / 2 - 105, height / 2 + 18, 100, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> Minecraft.getInstance().gui.setScreen(returnScreen))
                .bounds(width / 2 + 5, height / 2 + 18, 100, 20).build());
            setInitialFocus(nameField);
        }

        private void save() {
            PackEntry entry = packs.stream().filter(item -> item.path.equals(target)).findFirst().orElse(null);
            if (entry == null || entry.required || !safePath(target) || Files.isSymbolicLink(target)) return;
            String value = nameField.getValue().trim();
            if (!PackFolderIndex.isSafeSingleSegment(value)) return;
            if (Files.isRegularFile(target)
                && target.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".zip")) {
                value = value.toLowerCase(Locale.ROOT).endsWith(".zip")
                    ? value.substring(0, value.length() - 4) + ".zip"
                    : value + ".zip";
            }
            if (value.length() > 255) return;
            Path destination = target.resolveSibling(value).toAbsolutePath().normalize();
            if (!destination.startsWith(root) || destination.equals(target)
                || Files.exists(destination, java.nio.file.LinkOption.NOFOLLOW_LINKS)) return;
            List<String> oldSelection = new ArrayList<>(Minecraft.getInstance().getResourcePackRepository().getSelectedIds());
            try {
                try {
                    Files.move(target, destination, StandardCopyOption.ATOMIC_MOVE);
                } catch (java.nio.file.AtomicMoveNotSupportedException ignored) {
                    Files.move(target, destination);
                }
                var repository = Minecraft.getInstance().getResourcePackRepository();
                repository.reload();
                Set<String> available = repository.getAvailablePacks().stream()
                    .map(Pack::getId).collect(java.util.stream.Collectors.toSet());
                List<String> selected = PackFolderIndex.rewriteNestedPackIds(oldSelection, root, target, destination)
                    .stream().filter(available::contains).toList();
                repository.setSelected(selected);
                if (oldSelection.contains(entry.id)) Minecraft.getInstance().reloadResourcePacks();
                Minecraft.getInstance().gui.setScreen(PackManagerScreen.this);
                refreshScreen();
            } catch (IOException | SecurityException | IllegalArgumentException exception) {
                System.err.println("[Resource Organizer] Rename pack failed: " + exception.getMessage());
            }
        }

        @Override
        public void onClose() { Minecraft.getInstance().gui.setScreen(returnScreen); }
    }

    private final class PackDeleteScreen extends Screen {
        private final Screen returnScreen;
        private final Path target;

        PackDeleteScreen(Screen returnScreen, Path target) {
            super(Component.literal("Delete resource pack?"));
            this.returnScreen = returnScreen;
            this.target = target;
        }

        @Override
        protected void init() {
            addRenderableWidget(Button.builder(Component.literal("Delete permanently"), b -> confirmDelete())
                .bounds(width / 2 - 105, height / 2, 130, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> Minecraft.getInstance().gui.setScreen(returnScreen))
                .bounds(width / 2 + 30, height / 2, 75, 20).build());
        }

        private void confirmDelete() {
            PackEntry entry = packs.stream().filter(item -> item.path.equals(target)).findFirst().orElse(null);
            if (entry == null || entry.required || !safePath(target) || Files.isSymbolicLink(target)) return;
            List<String> selectedBeforeDelete = new ArrayList<>(
                Minecraft.getInstance().getResourcePackRepository().getSelectedIds()
            );
            try {
                if (Files.isDirectory(target)) {
                    try (Stream<Path> walk = Files.walk(target)) {
                        for (Path path : walk.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
                    }
                } else {
                    Files.delete(target);
                }
                var repository = Minecraft.getInstance().getResourcePackRepository();
                repository.reload();
                Set<String> available = repository.getAvailablePacks().stream()
                    .map(Pack::getId).collect(java.util.stream.Collectors.toSet());
                List<String> retained = selectedBeforeDelete.stream().filter(available::contains).toList();
                repository.setSelected(retained);
                if (!retained.equals(selectedBeforeDelete)) Minecraft.getInstance().reloadResourcePacks();
                Minecraft.getInstance().gui.setScreen(PackManagerScreen.this);
                refreshScreen();
            } catch (IOException | SecurityException exception) {
                System.err.println("[Resource Organizer] Delete pack failed: " + exception.getMessage());
            }
        }

        @Override
        public void onClose() { Minecraft.getInstance().gui.setScreen(returnScreen); }
    }
}
