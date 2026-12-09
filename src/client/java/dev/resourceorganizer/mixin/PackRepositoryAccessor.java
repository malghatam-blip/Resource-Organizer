package dev.resourceorganizer.mixin;

import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.RepositorySource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Set;

/** Exposes the repository's mutable source set; 26.2 no longer exposes addPackFinder. */
@Mixin(PackRepository.class)
public interface PackRepositoryAccessor {
    @Accessor("sources")
    Set<RepositorySource> resourceOrganizer$getSources();

    @Mutable
    @Accessor("sources")
    void resourceOrganizer$setSources(Set<RepositorySource> sources);
}
