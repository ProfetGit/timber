package io.github.profetgit.vanillatimber.mixin;

import org.spongepowered.asm.mixin.Mixin;

// Chop mode's breaking crack: Forge's model hands the crack pass the core only (ChopModels), so nothing to do here. Empty stand-in for the common mixin's Fabric-only body
@Mixin(targets = "net.minecraft.client.renderer.LevelRenderer")
abstract class BlockCrackMixin {
}
