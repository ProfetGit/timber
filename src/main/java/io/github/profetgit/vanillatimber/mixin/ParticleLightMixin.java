package io.github.profetgit.vanillatimber.mixin;

import org.spongepowered.asm.mixin.Mixin;
//? if >=1.21.11 || <1.21.2 {
import io.github.profetgit.vanillatimber.client.ChopModels;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Chop mode (PRD 5.13): a particle in a narrowed log's hollow shows in the open, but the cell is still a solid block to
 * the game, which lights it black. It takes the hollow's light instead.
 */
@Mixin(Particle.class)
abstract class ParticleLightMixin {
    @Shadow @Final protected ClientLevel level;
    @Shadow protected double x;
    @Shadow protected double y;
    @Shadow protected double z;

//? if >=26.1 {
    @Inject(method = "getLightCoords", at = @At("HEAD"), cancellable = true)
//?} else {
/*    @Inject(method = "getLightColor", at = @At("HEAD"), cancellable = true)
*///?}
    private void vanilla_timber$hollow(float partialTick, CallbackInfoReturnable<Integer> cir) {
        int light = ChopModels.hollowLight(level, x, y, z);
        if (light >= 0) cir.setReturnValue(light);
    }
}
//?} else {
/*@Mixin(targets = "net.minecraft.client.particle.Particle")
abstract class ParticleLightMixin {
}
*///?}
