package io.github.profetgit.vanillatimber.mixin.compat;

import org.spongepowered.asm.mixin.Mixin;

/** Fabric's Sodium 0.5 only: nothing on Forge (MixinPlugin skips a net.minecraft target). */
@Mixin(targets = "net.minecraft.client.Minecraft")
abstract class Sodium05ChopMixin {
}
