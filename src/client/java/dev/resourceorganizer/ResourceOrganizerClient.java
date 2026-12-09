package dev.resourceorganizer;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;
import net.minecraft.network.chat.Component;

public final class ResourceOrganizerClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (screen instanceof PackSelectionScreen) {
                screen.addRenderableWidget(Button.builder(
                    Component.literal("Folders"),
                    button -> client.setScreen(new OrganizerScreen(
                        screen,
                        client.getResourcePackDirectory()
                    ))
                ).bounds(8, 8, 86, 20).build());
            }
        });
    }
}
