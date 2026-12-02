package io.github.profetgit.vanillatimber.mixin;

import org.spongepowered.asm.mixin.Mixin;
//? if forge && >=26.1 {
/*import io.github.profetgit.vanillatimber.client.ChopModels;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.TerrainParticle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/^*
 * Chop mode (PRD 5.13) on Forge 26.x: the break chips ask the model for its sprite with the world's model data, which
 * never carries a cut cell, so a cut cell's chips take the stripped wood here.
 ^/
@Mixin(TerrainParticle.class)
abstract class TerrainChipMixin {
    @Inject(method = "updateSprite", at = @At("RETURN"))
    private void vanilla_timber$chips(BlockState state, BlockPos pos, CallbackInfoReturnable<Particle> cir) {
        TextureAtlasSprite chips = pos == null ? null : ChopModels.chipsAt(state, pos);
        if (chips != null) ((SingleQuadParticleAccess) (Object) this).vanilla_timber$setSprite(chips);
    }
}
*///?} else if fabric && <1.21.2 {
/*import io.github.profetgit.vanillatimber.client.ChopModels;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.TerrainParticle;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/^*
 * Chop mode (PRD 5.13) on Fabric 1.21.1 and 1.20.1: the break chips take their sprite from the block state alone, so a cut
 * cell's chips take the stripped wood here.
 ^/
@Mixin(TerrainParticle.class)
abstract class TerrainChipMixin extends TextureSheetParticle {
    protected TerrainChipMixin(ClientLevel level, double x, double y, double z) {
        super(level, x, y, z);
    }

    @Inject(method = "<init>(Lnet/minecraft/client/multiplayer/ClientLevel;DDDDDDLnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;)V", at = @At("RETURN"))
    private void vanilla_timber$chips(ClientLevel level, double x, double y, double z, double xa, double ya, double za, BlockState state, BlockPos pos, CallbackInfo ci) {
        TextureAtlasSprite chips = pos == null ? null : ChopModels.chipsAt(state, pos);
        if (chips != null) setSprite(chips);
    }
}
*///?} else {
@Mixin(targets = "net.minecraft.client.particle.TerrainParticle")
abstract class TerrainChipMixin {
}
//?}
