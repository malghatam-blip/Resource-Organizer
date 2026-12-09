package dev.resourceorganizer.mixin;

import dev.resourceorganizer.OrganizerConfig;
import net.minecraft.client.gui.screens.packs.PackSelectionModel;
import net.minecraft.server.packs.repository.PackCompatibility;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Hides compatibility warning decoration in the actual pack list without changing activation checks. */
@Mixin(targets = "net.minecraft.client.gui.screens.packs.TransferableSelectionList$PackEntry")
abstract class TransferableSelectionListPackEntryMixin {
    @Redirect(
        method = "extractContent",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/packs/PackSelectionModel$Entry;getCompatibility()Lnet/minecraft/server/packs/repository/PackCompatibility;"
        ),
        require = 0
    )
    private PackCompatibility resourceOrganizer$hideWarningDecoration(PackSelectionModel.Entry entry) {
        return OrganizerConfig.getInstance().hideWarnings()
            ? PackCompatibility.COMPATIBLE
            : entry.getCompatibility();
    }
}
