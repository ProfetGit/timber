package io.github.profetgit.vanillatimber.mixin.compat;

//? if fabric && <1.21.2 {
/*import io.github.profetgit.vanillatimber.client.ChopModels;
import io.github.profetgit.vanillatimber.client.ChoppedCells;
import me.jellysquid.mods.sodium.client.model.light.data.QuadLightData;
import me.jellysquid.mods.sodium.client.model.quad.BakedQuadView;
import me.jellysquid.mods.sodium.client.render.chunk.compile.ChunkBuildBuffers;
import me.jellysquid.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderContext;
import me.jellysquid.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderer;
import me.jellysquid.mods.sodium.client.render.chunk.terrain.material.DefaultMaterials;
import me.jellysquid.mods.sodium.client.render.chunk.terrain.material.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/^*
 * Chop mode under Sodium 0.5 without Indium (1.20.1, 1.21.1 Fabric): Sodium reads a block's quads with no position, so
 * the log model's cut never shows and the log stays whole while it is chopped (CurseForge report 2026-12-05). A cut
 * cell's quads are written here instead, through Sodium's own writer. Applied only when MixinPlugin finds Sodium 0.5's
 * shapes and no Indium (Indium runs the model's own drawing).
 ^/
@Mixin(value = BlockRenderer.class, remap = false)
abstract class Sodium05ChopMixin {
    @Inject(method = "renderModel", at = @At("HEAD"), cancellable = true, require = 0)
    private void vanilla_timber$chopped(BlockRenderContext ctx, ChunkBuildBuffers buffers, CallbackInfo ci) {
        if (!ChoppedCells.any()) return;
        Sodium05Access self = (Sodium05Access) (Object) this;
        BlockAndTintGetter level = (BlockAndTintGetter) (Object) ctx.world();
        BlockPos pos = ctx.pos();
        BlockState state = ctx.state();
        QuadLightData light = new QuadLightData();
        boolean cut = ChopModels.sodiumCell(ctx.model(), level, pos, state, (quad, cull, layer, abgr, shade, lm) -> {
            if (cull != null && !self.vanilla_timber$occlusion().shouldDrawSide(state, level, pos, cull)) return;
            System.arraycopy(shade, 0, light.br, 0, 4);
            System.arraycopy(lm, 0, light.lm, 0, 4);
            Material material = DefaultMaterials.forRenderLayer(layer);
            self.vanilla_timber$write(ctx, buffers.get(material), Vec3.ZERO, material, (BakedQuadView) (Object) quad, abgr, light);
        });
        if (cut) ci.cancel();
    }
}
*///?} else {
import org.spongepowered.asm.mixin.Mixin;

/** Sodium 0.5 exists only for Minecraft 1.20.1-1.21.1 on Fabric: nothing here (MixinPlugin skips a net.minecraft target). */
@Mixin(targets = "net.minecraft.client.Minecraft")
abstract class Sodium05ChopMixin {
}
//?}
