package io.github.profetgit.vanillatimber.mixin;

import io.github.profetgit.vanillatimber.client.ChopModels;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Chop mode (PRD 5.13): a particle in a narrowed log's hollow takes the hollow's light. The Forge 1.21.1 copy of the common mixin
@Mixin(Particle.class)
abstract class ParticleLightMixin {
    @Shadow @Final protected ClientLevel level;
    @Shadow protected double x;
    @Shadow protected double y;
    @Shadow protected double z;

    @Inject(method = "getLightColor", at = @At("HEAD"), cancellable = true)
    private void vanilla_timber$hollow(float partialTick, CallbackInfoReturnable<Integer> cir) {
        int light = ChopModels.hollowLight(level, x, y, z);
        if (light >= 0) cir.setReturnValue(light);
    }
}
