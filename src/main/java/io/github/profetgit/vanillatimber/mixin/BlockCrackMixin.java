package io.github.profetgit.vanillatimber.mixin;

import org.spongepowered.asm.mixin.Mixin;
//? if !neoforge && >=26.2 {
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import io.github.profetgit.vanillatimber.client.ChopModels;
import java.util.List;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.state.level.BlockBreakingRenderState;
import net.minecraft.util.RandomSource;
import org.spongepowered.asm.mixin.injection.At;

/** Chop mode (PRD 5.13): the breaking crack is drawn on the narrowed log's core, not the full cube around it. */
@Mixin(LevelRenderer.class)
abstract class BlockCrackMixin {
    @WrapOperation(method = "submitBlockDestroyAnimation", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/block/dispatch/BlockStateModel;collectParts(Lnet/minecraft/util/RandomSource;Ljava/util/List;)V"))
    private void vanilla_timber$core(BlockStateModel model, RandomSource random, List<BlockStateModelPart> parts, Operation<Void> original,
                                     @Local(name = "state") BlockBreakingRenderState state) {
        BlockStateModelPart core = ChopModels.crackPart(state.blockState(), state.blockPos());
        if (core != null) parts.add(core);
        else original.call(model, random, parts);
    }
}
//?} else if neoforge && >=26.2 {
/*import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import io.github.profetgit.vanillatimber.client.ChopModels;
import java.util.List;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.state.level.BlockBreakingRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.injection.At;

/^* Chop mode (PRD 5.13): the breaking crack is drawn on the narrowed log's core, not the full cube around it (NeoForge asks the model with an empty world). ^/
@Mixin(LevelRenderer.class)
abstract class BlockCrackMixin {
    @WrapOperation(method = "submitBlockDestroyAnimation", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/block/dispatch/BlockStateModel;collectParts(Lnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/util/RandomSource;Ljava/util/List;)V"))
    private void vanilla_timber$core(BlockStateModel model, BlockAndTintGetter level, BlockPos zero, BlockState blockState, RandomSource random,
                                     List<BlockStateModelPart> parts, Operation<Void> original, @Local(name = "state") BlockBreakingRenderState state) {
        BlockStateModelPart core = ChopModels.crackPart(state.blockState(), state.blockPos());
        if (core != null) parts.add(core);
        else original.call(model, level, zero, blockState, random, parts);
    }
}
*///?} else if >=26.1 {
/*import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import io.github.profetgit.vanillatimber.client.ChopModels;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.state.level.BlockBreakingRenderState;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelRenderer.class)
abstract class BlockCrackMixin {
    @WrapOperation(method = "submitBlockDestroyAnimation", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitBreakingBlockModel(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/block/dispatch/BlockStateModel;JI)V"))
    private void vanilla_timber$core(SubmitNodeCollector collector, PoseStack poseStack, BlockStateModel model, long seed, int progress,
                                     Operation<Void> original, @Local(name = "state") BlockBreakingRenderState state) {
        BlockStateModel core = ChopModels.crackModel(state.blockState(), state.blockPos());
        original.call(collector, poseStack, core != null ? core : model, seed, progress);
    }
}
*///?} else if neoforge && >=1.21.11 {
/*import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.profetgit.vanillatimber.client.ChopModels;
import java.util.List;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BlockRenderDispatcher.class)
abstract class BlockCrackMixin {
    @WrapOperation(method = "renderBreakingTexture", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/block/model/BlockStateModel;collectParts(Lnet/minecraft/world/level/BlockAndTintGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/util/RandomSource;Ljava/util/List;)V"))
    private void vanilla_timber$core(BlockStateModel model, BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random,
                                     List<BlockStateModelPart> parts, Operation<Void> original) {
        BlockStateModelPart core = ChopModels.crackPart(state, pos);
        if (core != null) parts.add(core);
        else original.call(model, level, pos, state, random, parts);
    }
}
*///?} else if forge && >=1.21.11 {
/*import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.profetgit.vanillatimber.client.ChopModels;
import java.util.List;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BlockRenderDispatcher.class)
abstract class BlockCrackMixin {
    @WrapOperation(method = "renderBreakingTexture(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/BlockAndTintGetter;Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraftforge/client/model/data/ModelData;)V",
        at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/block/model/BlockStateModel;collectParts(Lnet/minecraft/util/RandomSource;Ljava/util/List;Lnet/minecraftforge/client/model/data/ModelData;Lnet/minecraft/client/renderer/chunk/ChunkSectionLayer;)V"))
    private void vanilla_timber$core(BlockStateModel model, RandomSource random, List<BlockStateModelPart> parts, ModelData data, @Nullable ChunkSectionLayer layer,
                                     Operation<Void> original, BlockState state, BlockPos pos, BlockAndTintGetter level) {
        BlockStateModelPart core = ChopModels.crackPart(state, pos);
        if (core != null) parts.add(core);
        else original.call(model, random, parts, data, layer);
    }
}
*///?} else if fabric && >=1.21.11 {
/*import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import io.github.profetgit.vanillatimber.client.ChopModels;
import java.util.List;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BlockRenderDispatcher.class)
abstract class BlockCrackMixin {
    @WrapOperation(method = "renderBreakingTexture", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/block/model/BlockStateModel;collectParts(Lnet/minecraft/util/RandomSource;Ljava/util/List;)V"))
    private void vanilla_timber$core(BlockStateModel model, RandomSource random, List<BlockStateModelPart> parts, Operation<Void> original,
                                     @Local(argsOnly = true) BlockState state, @Local(argsOnly = true) BlockPos pos) {
        BlockStateModelPart core = ChopModels.crackPart(state, pos);
        if (core != null) parts.add(core);
        else original.call(model, random, parts);
    }
}
*///?} else if fabric {
/*import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.profetgit.vanillatimber.client.ChopModels;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.injection.At;

/^* Chop mode (PRD 5.13): the breaking crack of a narrowed log is drawn on the core only (the model emits the whole cell otherwise). ^/
@Mixin(BlockRenderDispatcher.class)
abstract class BlockCrackMixin {
    @WrapOperation(method = "renderBreakingTexture", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/block/ModelBlockRenderer;tesselateBlock(Lnet/minecraft/world/level/BlockAndTintGetter;Lnet/minecraft/client/resources/model/BakedModel;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;ZLnet/minecraft/util/RandomSource;JI)V"))
    private void vanilla_timber$core(ModelBlockRenderer renderer, BlockAndTintGetter level, BakedModel model, BlockState state, BlockPos pos, PoseStack pose,
                                     VertexConsumer consumer, boolean cull, RandomSource random, long seed, int overlay, Operation<Void> original) {
        // a model that hands out only the core: the crack then sits on it with any renderer (with Sodium, Fabric's own
        // drawer is off and the vanilla one reads getQuads, which knows no position: the crack covered the whole cube)
        BakedModel core = ChopModels.crackModel(level, model, state, pos);
        ChopModels.cracking(true);
        try {
            original.call(renderer, level, core != null ? core : model, state, pos, pose, consumer, cull, random, seed, overlay);
        } finally {
            ChopModels.cracking(false);
        }
    }
}
*///?} else {
/*@Mixin(targets = "net.minecraft.client.renderer.LevelRenderer")
abstract class BlockCrackMixin {
}
*///?}
