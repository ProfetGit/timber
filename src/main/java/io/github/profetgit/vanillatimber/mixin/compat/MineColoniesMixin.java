package io.github.profetgit.vanillatimber.mixin.compat;

import io.github.profetgit.vanillatimber.server.Workers;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** MineColonies: a citizen is about to break a block with its tool ({@link Workers} acts on a Lumberjack's log). */
@Pseudo
@Mixin(targets = "com.minecolonies.core.util.citizenutils.CitizenItemUtils", remap = false)
abstract class MineColoniesMixin {
    @Inject(method = "breakBlockWithToolInHand", at = @At("HEAD"), require = 0, remap = false)
    private static void vanilla_timber$fell(@Coerce LivingEntity citizen, BlockPos pos, CallbackInfo ci) {
        Workers.breaking(citizen, pos);
    }
}
