package io.github.profetgit.vanillatimber.mixin;

import org.spongepowered.asm.mixin.Mixin;

// Chop mode's break chips: Forge asks the model for its sprite with the position (ChopModels), so nothing to do here. Empty stand-in for the common mixin's Fabric-only body
@Mixin(targets = "net.minecraft.client.particle.TerrainParticle")
abstract class TerrainChipMixin {
}
