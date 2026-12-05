package me.jellysquid.mods.sodium.client.render.chunk.compile.pipeline;

import me.jellysquid.mods.sodium.client.world.WorldSlice;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

// Compile-time stand-in for Sodium 0.5's class (excluded from the jar).
public class BlockRenderContext {
    public BlockPos pos() { throw new AssertionError(); }
    public WorldSlice world() { throw new AssertionError(); }
    public BlockState state() { throw new AssertionError(); }
    public BakedModel model() { throw new AssertionError(); }
}
