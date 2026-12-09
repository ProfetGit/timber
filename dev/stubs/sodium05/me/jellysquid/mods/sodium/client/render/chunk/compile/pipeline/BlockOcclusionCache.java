package me.jellysquid.mods.sodium.client.render.chunk.compile.pipeline;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

// Compile-time stand-in for Sodium 0.5's class (excluded from the jar).
public class BlockOcclusionCache {
    public boolean shouldDrawSide(BlockState selfState, BlockGetter view, BlockPos selfPos, Direction facing) { throw new AssertionError(); }
}
