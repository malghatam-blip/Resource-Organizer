package dev.resourceorganizer;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;
import net.minecraft.network.chat.Component;

import java.util.List;

public final class ResourceOrganizerClient implements ClientModInitializer {
    private static final int BUTTON_WIDTH = 86;
    private static final int BUTTON_HEIGHT = 20;

    @Override
    public void onInitializeClient() {
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (!(screen instanceof PackSelectionScreen)) return;

            int[][] candidates = {
                {scaledWidth - BUTTON_WIDTH - 8, scaledHeight - BUTTON_HEIGHT - 8},
                {scaledWidth - BUTTON_WIDTH - 8, 8},
                {8, scaledHeight - BUTTON_HEIGHT - 8},
                {8, 8},
                {scaledWidth / 2 - BUTTON_WIDTH / 2, 8},
                {scaledWidth / 2 - BUTTON_WIDTH / 2, 34}
            };
            List<AbstractWidget> widgets = Screens.getWidgets(screen);
            int chosenX = Math.max(4, scaledWidth - BUTTON_WIDTH - 8);
            int chosenY = Math.max(4, scaledHeight - BUTTON_HEIGHT - 8);
            for (int[] candidate : candidates) {
                int x = Math.max(4, Math.min(candidate[0], scaledWidth - BUTTON_WIDTH - 4));
                int y = Math.max(4, Math.min(candidate[1], scaledHeight - BUTTON_HEIGHT - 4));
                if (!overlapsButton(widgets, x, y, BUTTON_WIDTH, BUTTON_HEIGHT)) {
                    chosenX = x;
                    chosenY = y;
                    break;
                }
            }

            widgets.add(Button.builder(
                Component.literal("Folders"),
                button -> client.gui.setScreen(new OrganizerScreen(
                    screen,
                    client.getResourcePackDirectory()
                ))
            ).bounds(chosenX, chosenY, BUTTON_WIDTH, BUTTON_HEIGHT).build());
        });
    }

    private static boolean overlapsButton(
        List<AbstractWidget> widgets, int x, int y, int width, int height
    ) {
        for (AbstractWidget widget : widgets) {
            if (!(widget instanceof Button)) continue;
            boolean overlaps = x < widget.getX() + widget.getWidth()
                && x + width > widget.getX()
                && y < widget.getY() + widget.getHeight()
                && y + height > widget.getY();
            if (overlaps) return true;
        }
        return false;
    }
}
