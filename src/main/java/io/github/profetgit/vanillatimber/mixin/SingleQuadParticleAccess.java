package io.github.profetgit.vanillatimber.mixin;

import org.spongepowered.asm.mixin.Mixin;
//? if forge && >=26.1 {
/*import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(SingleQuadParticle.class)
public interface SingleQuadParticleAccess {
    @Invoker("setSprite")
    void vanilla_timber$setSprite(TextureAtlasSprite sprite);
}
*///?} else {
@Mixin(targets = "net.minecraft.client.particle.SingleQuadParticle")
public interface SingleQuadParticleAccess {
}
//?}
