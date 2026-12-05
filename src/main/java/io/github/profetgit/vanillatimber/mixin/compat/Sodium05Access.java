package io.github.profetgit.vanillatimber.mixin.compat;

//? if fabric && <1.21.2 {
/*import me.jellysquid.mods.sodium.client.model.light.data.QuadLightData;
import me.jellysquid.mods.sodium.client.model.quad.BakedQuadView;
import me.jellysquid.mods.sodium.client.render.chunk.compile.buffers.ChunkModelBuilder;
import me.jellysquid.mods.sodium.client.render.chunk.compile.pipeline.BlockOcclusionCache;
import me.jellysquid.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderContext;
import me.jellysquid.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderer;
import me.jellysquid.mods.sodium.client.render.chunk.terrain.material.Material;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/^* Sodium 0.5's block renderer: its occlusion test and its quad writer, for {@link Sodium05ChopMixin} (stand-ins in dev/stubs/sodium05). ^/
@Mixin(value = BlockRenderer.class, remap = false)
public interface Sodium05Access {
    @Accessor("occlusionCache")
    BlockOcclusionCache vanilla_timber$occlusion();

    @Invoker("writeGeometry")
    void vanilla_timber$write(BlockRenderContext ctx, ChunkModelBuilder builder, Vec3 offset, Material material, BakedQuadView quad, int[] colors, QuadLightData light);
}
*///?} else {
import org.spongepowered.asm.mixin.Mixin;

/** Sodium 0.5 exists only for Minecraft 1.20.1-1.21.1 on Fabric: nothing here (MixinPlugin skips a net.minecraft target). */
@Mixin(targets = "net.minecraft.client.Minecraft")
public interface Sodium05Access {
}
//?}
