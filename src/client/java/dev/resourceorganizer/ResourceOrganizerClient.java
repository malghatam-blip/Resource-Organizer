package dev.resourceorganizer;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;
import net.minecraft.network.chat.Component;

public final class ResourceOrganizerClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (screen instanceof PackSelectionScreen) {
                int buttonWidth = 86;
                int x = Math.max(8, scaledWidth - buttonWidth - 8);
                int y = Math.max(8, scaledHeight - 32);
                Screens.getWidgets(screen).add(Button.builder(
                    Component.literal("Folders"),
                    button -> client.gui.setScreen(new OrganizerScreen(
                        screen,
                        client.getResourcePackDirectory()
                    ))
                ).bounds(x, y, buttonWidth, 20).build());
            }
        });
    }
}
