package io.github.profetgit.vanillatimber.server;

import io.github.profetgit.vanillatimber.Timber;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * MineColonies' Lumberjack: the first log it breaks brings the whole tree down. {@code mixin.compat.MineColoniesMixin}
 * reports the log just before the citizen breaks it; the fall starts on the level's next tick, when it is gone.
 */
public final class Workers {
    private Workers() {}

    private record Cut(ServerLevel level, LivingEntity worker, BlockPos pos, BlockState state) {}

    private static final List<Cut> CUTS = new ArrayList<>();
    private static boolean failed;

    public static void breaking(LivingEntity citizen, BlockPos pos) {
        if (pos == null || !(citizen.level() instanceof ServerLevel level)) return;
        BlockState state = level.getBlockState(pos);
        if (TreeTypes.forTrunk(state) != null && lumberjack(citizen)) CUTS.add(new Cut(level, citizen, pos.immutable(), state));
    }

    /** Builders and miners clear logs through the same method; only the Lumberjack fells. */
    private static boolean lumberjack(LivingEntity citizen) {
        if (failed) return false;
        try {
            Object handler = citizen.getClass().getMethod("getCitizenJobHandler").invoke(citizen);
            Object job = handler.getClass().getMethod("getColonyJob").invoke(handler);
            return job != null && job.getClass().getSimpleName().equals("JobLumberjack");
        } catch (ReflectiveOperationException | RuntimeException e) {
            failed = true;
            Timber.LOG.warn("Timber: this MineColonies version is not known, its Lumberjack chops log by log ({})", e.toString());
            return false;
        }
    }

    static void tick(ServerLevel level) {
        if (CUTS.isEmpty()) return;
        List<Cut> now = new ArrayList<>();
        CUTS.removeIf(c -> c.level() == level && now.add(c));
        for (Cut c : now) Falls.work(level, c.worker(), c.pos(), c.state());
    }

    static void clear() {
        CUTS.clear();
    }
}
