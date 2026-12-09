package dev.resourceorganizer.mixin;

import dev.resourceorganizer.NestedPackRepositorySource;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.RepositorySource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.file.Path;
import java.util.Set;
import java.util.LinkedHashSet;

/** Adds nested resource-pack discovery to the client repository after construction. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
    @Shadow @Final private PackRepository resourcePackRepository;
    @Shadow public abstract Path getResourcePackDirectory();

    @Inject(method = "<init>", at = @At("TAIL"))
    private void resourceOrganizer$registerNestedPackSource(CallbackInfo callback) {
        PackRepositoryAccessor accessor =
            (PackRepositoryAccessor) (Object) resourcePackRepository;
        Set<RepositorySource> sources = accessor.resourceOrganizer$getSources();
        boolean alreadyRegistered = sources.stream()
            .anyMatch(source -> source instanceof NestedPackRepositorySource);
        if (!alreadyRegistered) {
            Set<RepositorySource> updatedSources = new LinkedHashSet<>(sources);
            updatedSources.add(new NestedPackRepositorySource(getResourcePackDirectory()));
            accessor.resourceOrganizer$setSources(updatedSources);
            resourcePackRepository.reload();
        }
    }
}
