package dev.resourceorganizer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.repository.Pack;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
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
        addRenderableWidget(Button.builder(Component.literal("Back"), b -> Minecraft.getInstance().gui.setScreen(owner))
            .bounds(8, 8, 72, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Refresh"), b -> {
            Minecraft.getInstance().getResourcePackRepository().reload();
            refreshScreen();
        }).bounds(width - 80, 8, 72, 20).build());

        int panelGap = 12;
        int panelWidth = Math.max(120, (width - 3 * panelGap) / 2);
        int leftX = panelGap;
        int rightX = leftX + panelWidth + panelGap;
        int top = 48;
        int rowHeight = 24;
        int visibleRows = Math.max(1, (height - top - 16) / rowHeight);
        int maxScroll = Math.max(0, Math.max(packs.size(), folders.size()) - visibleRows);
        scrollOffset = Math.max(0, Math.min(scrollOffset, maxScroll));

        for (int i = scrollOffset; i < Math.min(packs.size(), scrollOffset + visibleRows); i++) {
            PackEntry entry = packs.get(i);
            int y = top + i * rowHeight;
            Rect rect = new Rect(leftX, y, panelWidth, 20);
            packRects.put(entry.path, rect);
            boolean active = Minecraft.getInstance().getResourcePackRepository()
                .getSelectedIds().contains(entry.id);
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
            Path path = root.resolve(relative).toAbsolutePath().normalize();
            if (!path.startsWith(root) || !Files.exists(path) || Files.isSymbolicLink(path)) continue;
            found.add(new PackEntry(id, path, pack.isRequired()));
        }
        found.sort(Comparator.comparing(entry -> entry.path.toString().toLowerCase()));
        packs = List.copyOf(found);

        try (Stream<Path> walk = Files.walk(root, 32)) {
            folders = walk.filter(path -> !path.equals(root))
                .filter(Files::isDirectory)
                .filter(path -> !Files.isSymbolicLink(path))
                .filter(path -> !path.getFileName().toString().startsWith("."))
                .filter(path -> !Files.exists(path.resolve("pack.mcmeta")))
                .filter(path -> !insideDirectoryPack(path))
                .filter(path -> safePath(path))
                .sorted(Comparator.comparing(path -> root.relativize(path).toString().toLowerCase(Locale.ROOT)))
                .toList();
        } catch (IOException | SecurityException exception) {
            folders = List.of();
        }
    }

    private boolean insideDirectoryPack(Path candidate) {
        Path parent = candidate.toAbsolutePath().normalize().getParent();
        while (parent != null && parent.startsWith(root)) {
            if (Files.isRegularFile(parent.resolve("pack.mcmeta"))) return true;
            if (parent.equals(root)) break;
            parent = parent.getParent();
        }
        return false;
    }

    private boolean safePath(Path path) {
        try {
            return path.toAbsolutePath().normalize().startsWith(root)
                && path.toRealPath().startsWith(root.toRealPath());
        } catch (IOException | SecurityException exception) {
            return false;
        }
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
        if (!destination.startsWith(root) || Files.exists(destination)) return;

        PackEntry entry = packs.stream().filter(item -> item.path.equals(source)).findFirst().orElse(null);
        if (entry == null || entry.required) return;
        var repository = Minecraft.getInstance().getResourcePackRepository();
        Set<String> oldSelection = Set.copyOf(repository.getSelectedIds());
        try {
            try {
                Files.move(source, destination, StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException ignored) {
                Files.move(source, destination);
            }
            repository.reload();
            List<String> selected = new ArrayList<>(oldSelection);
            selected.remove(entry.id);
            String newId = ID_PREFIX + root.relativize(destination).toString()
                .replace(java.io.File.separatorChar, '/');
            boolean wasSelected = oldSelection.contains(entry.id);
            if (wasSelected && !selected.contains(newId)) selected.add(newId);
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
            if (wasDragging && source != null && destination != null) {
                movePack(source, destination);
                return true;
            }
            if (wasDragging) return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.text(font, "Nested resource packs", 12, 34, 0xFFFFFFFF);
        graphics.text(font, "Folders — drop a pack here to move it", Math.max(140, width / 2 + 6), 34, 0xFFB8BEC8);
        if (packs.isEmpty()) graphics.text(font, "No nested packs found", 16, 58, 0xFFB8BEC8);
        if (folders.isEmpty()) graphics.text(font, "No folder drop targets", Math.max(140, width / 2 + 12), 58, 0xFFB8BEC8);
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

    private record PackEntry(String id, Path path, boolean required) {}
    private record Rect(int x, int y, int width, int height) {
        boolean contains(double mouseX, double mouseY) {
            return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height;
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
            int x = width / 2 - 100;
            int y = height / 2 - 30;
            addRenderableWidget(Button.builder(Component.literal("Toggle activation"), b -> {
                Minecraft.getInstance().gui.setScreen(ownerScreen);
                ownerScreen.togglePack(target);
            }).bounds(x, y, 200, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Open containing folder"), b -> {
                Minecraft.getInstance().gui.setScreen(owner);
                owner.openFolder(target.getParent());
            }).bounds(x, y + 24, 200, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Refresh repository"), b -> {
                Minecraft.getInstance().getResourcePackRepository().reload();
                Minecraft.getInstance().gui.setScreen(ownerScreen);
                ownerScreen.refreshScreen();
            }).bounds(x, y + 48, 200, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> Minecraft.getInstance().gui.setScreen(ownerScreen))
                .bounds(x, y + 72, 200, 20).build());
        }
        @Override
        public void onClose() { Minecraft.getInstance().gui.setScreen(ownerScreen); }
    }
}
