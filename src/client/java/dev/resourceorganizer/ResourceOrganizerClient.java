package dev.resourceorganizer;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.HashSet;
import java.util.Set;

public final class ResourceOrganizerClient implements ClientModInitializer {
    private static final int BUTTON_WIDTH = 86;
    private static final int BUTTON_HEIGHT = 20;
    private static final int PADDING = 8;
    private static final int GAP = 4;

    @Override
    public void onInitializeClient() {
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (!(screen instanceof PackSelectionScreen)) return;

            int buttonWidth = Math.min(BUTTON_WIDTH, Math.max(1, scaledWidth - PADDING * 2));
            int buttonHeight = Math.min(BUTTON_HEIGHT, Math.max(1, scaledHeight - PADDING * 2));
            List<AbstractWidget> widgets = Screens.getWidgets(screen);
            int[][] candidates = candidatePositions(scaledWidth, scaledHeight, buttonWidth, buttonHeight);
            for (int[] candidate : candidates) {
                int x = candidate[0];
                int y = candidate[1];
                if (overlapsWidget(widgets, x, y, buttonWidth, buttonHeight)) continue;

                widgets.add(Button.builder(
                    Component.literal("Folders"),
                    button -> {
                        java.nio.file.Path resourcePackDirectory = client.getResourcePackDirectory();
                        if (resourcePackDirectory == null) {
                            resourcePackDirectory = client.gameDirectory.toPath().resolve("resourcepacks");
                        }
                        client.gui.setScreen(new OrganizerScreen(screen, resourcePackDirectory));
                    }
                ).bounds(x, y, buttonWidth, buttonHeight).build());
                return;
            }
        });
    }

    private static int[][] candidatePositions(int screenWidth, int screenHeight, int buttonWidth, int buttonHeight) {
        List<int[]> positions = new ArrayList<>();
        int maxX = Math.max(PADDING, screenWidth - buttonWidth - PADDING);
        int maxY = Math.max(PADDING, screenHeight - buttonHeight - PADDING);

        // Prefer the lower-right corner, then the other corners.
        positions.add(new int[]{maxX, maxY});
        positions.add(new int[]{maxX, PADDING});
        positions.add(new int[]{PADDING, maxY});
        positions.add(new int[]{PADDING, PADDING});

        for (int y = maxY; y >= PADDING; y -= buttonHeight + GAP) {
            for (int x = maxX; x >= PADDING; x -= buttonWidth + GAP) {
                positions.add(new int[]{x, y});
            }
        }
        Set<String> seen = new HashSet<>();
        List<int[]> unique = new ArrayList<>();
        for (int[] position : positions) {
            if (seen.add(position[0] + ":" + position[1])) unique.add(position);
        }
        return unique.toArray(int[][]::new);
    }

    private static boolean overlapsWidget(
        List<AbstractWidget> widgets, int x, int y, int width, int height
    ) {
        for (AbstractWidget widget : widgets) {
            if (!widget.visible) continue;
            boolean overlaps = x < widget.getX() + widget.getWidth()
                && x + width > widget.getX()
                && y < widget.getY() + widget.getHeight()
                && y + height > widget.getY();
            if (overlaps) return true;
        }
        return false;
    }
}
