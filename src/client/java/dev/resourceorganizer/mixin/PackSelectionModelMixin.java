package dev.resourceorganizer.mixin;

import dev.resourceorganizer.OrganizerConfig;
import net.minecraft.client.gui.screens.packs.PackSelectionModel;
import net.minecraft.server.packs.repository.PackSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.stream.Stream;

/** Filters only non-required built-in/default entries from Minecraft's real pack lists. */
@Mixin(PackSelectionModel.class)
abstract class PackSelectionModelMixin {
    @Inject(method = "getSelected", at = @At("RETURN"), cancellable = true)
    private void resourceOrganizer$hideSelectedDefaults(
        CallbackInfoReturnable<Stream<PackSelectionModel.Entry>> callback
    ) {
        if (OrganizerConfig.getInstance().hideDefaults()) {
            callback.setReturnValue(callback.getReturnValue().filter(entry -> !resourceOrganizer$isHiddenDefault(entry)));
        }
    }

    @Inject(method = "getUnselected", at = @At("RETURN"), cancellable = true)
    private void resourceOrganizer$hideAvailableDefaults(
        CallbackInfoReturnable<Stream<PackSelectionModel.Entry>> callback
    ) {
        if (OrganizerConfig.getInstance().hideDefaults()) {
            callback.setReturnValue(callback.getReturnValue().filter(entry -> !resourceOrganizer$isHiddenDefault(entry)));
        }
    }

    @Unique
    private static boolean resourceOrganizer$isHiddenDefault(PackSelectionModel.Entry entry) {
        if (entry.isRequired()) return false;
        PackSource source = entry.getPackSource();
        return source == PackSource.BUILT_IN || source == PackSource.FEATURE;
    }
}
