package io.github.profetgit.vanillatimber.mixin.forge;

import com.llamalad7.mixinextras.sugar.Local;
import io.github.profetgit.vanillatimber.client.ChoppedCells;
import io.github.profetgit.vanillatimber.core.Cut;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.data.ModelData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Chop mode on Forge 1.x: the breaking crack is drawn on the narrowed log's core. The game hands the crack the level's
 * stored model data (none for a log), so the log's model drew the whole cube and the crack hung in the air beside the
 * core; with the cell's own data it hands out only the core (the crack asks with no render layer). The method is Forge's own
 * overload, so it has no obfuscated name (remap = false).
 */
@Mixin(BlockRenderDispatcher.class)
abstract class ForgeCrackMixin {
    @ModifyVariable(method = "renderBreakingTexture(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/BlockAndTintGetter;Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraftforge/client/model/data/ModelData;)V",
        at = @At("HEAD"), argsOnly = true, remap = false)
    private ModelData vanilla_timber$cellData(ModelData data, @Local(argsOnly = true) BlockState state, @Local(argsOnly = true) BlockPos pos,
                                             @Local(argsOnly = true) BlockAndTintGetter level) {
        // test switch -Dvanilla_timber.crackfix=false films the old crack
        if (ChoppedCells.box(pos) == Cut.WHOLE || "false".equals(System.getProperty("vanilla_timber.crackfix"))) return data;
        return Minecraft.getInstance().getBlockRenderer().getBlockModel(state).getModelData(level, pos, state, data);
    }
}
