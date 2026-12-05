package me.jellysquid.mods.sodium.client.render.chunk.compile;

import me.jellysquid.mods.sodium.client.render.chunk.compile.buffers.ChunkModelBuilder;
import me.jellysquid.mods.sodium.client.render.chunk.terrain.material.Material;

// Compile-time stand-in for Sodium 0.5's class (excluded from the jar).
public class ChunkBuildBuffers {
    public ChunkModelBuilder get(Material material) { throw new AssertionError(); }
}
