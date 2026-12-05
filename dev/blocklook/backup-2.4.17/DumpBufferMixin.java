package io.github.profetgit.vanillatimber.mixin;

//? if fabric && >=26.1 {
import com.mojang.blaze3d.vertex.BufferBuilder;
import io.github.profetgit.blocklook.BlockLook;
import io.github.profetgit.vanillatimber.client.VertexDump;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Test switch only (VertexDump): the copies' vertices as the game's buffer receives them. */
@Mixin(BufferBuilder.class)
abstract class DumpBufferMixin {
    @Inject(method = "addVertex(FFFIFFIIFFF)V", at = @At("HEAD"), require = 0)
    private void vanilla_timber$dump(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz, CallbackInfo ci) {
        if (VertexDump.active != null && BlockLook.current != null) VertexDump.copy(BlockLook.current.home, x, y, z, color, u, v, overlay, light, nx, ny, nz);
    }
}
//?} else {
/*import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;

// Placeholder: the dump hook exists only where BlockLook is nested (26.x Fabric).
@Mixin(Minecraft.class)
abstract class DumpBufferMixin {
}
*///?}
