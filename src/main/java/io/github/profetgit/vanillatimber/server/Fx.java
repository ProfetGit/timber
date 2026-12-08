package io.github.profetgit.vanillatimber.server;

//? if >=26.3
import net.minecraft.commands.arguments.coordinates.LocalCoordinates;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.registries.BuiltInRegistries;
//? if >=1.20.5
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

/**
 * The fall's sounds and particles, the same ids, volumes, pitches, spreads and counts as 1.3.6 ({@code anim/fx/*},
 * {@code anim/ring_pop}, {@code anim/step_impact}, {@code disp/start}). Vanilla only, so every client hears them.
 */
final class Fx {
    private Fx() {}

    // 26.4 groups block sounds by material (SoundEvents.WOOD.breakSound() ...)
    //? if <26.4 {
    private static final SoundEvent WOOD_BREAK = SoundEvents.WOOD_BREAK, WOOD_FALL = SoundEvents.WOOD_FALL, WOOD_HIT = SoundEvents.WOOD_HIT;
    private static final SoundEvent AZALEA_LEAVES_BREAK = SoundEvents.AZALEA_LEAVES_BREAK, WOOL_BREAK = SoundEvents.WOOL_BREAK;
    //?} else {
    /*private static final SoundEvent WOOD_BREAK = SoundEvents.WOOD.breakSound().orElseThrow().value();
    private static final SoundEvent WOOD_FALL = SoundEvents.WOOD.fallSound().orElseThrow().value();
    private static final SoundEvent WOOD_HIT = SoundEvents.WOOD.hitSound().orElseThrow().value();
    private static final SoundEvent AZALEA_LEAVES_BREAK = SoundEvents.AZALEA_LEAVES.breakSound().orElseThrow().value();
    private static final SoundEvent WOOL_BREAK = SoundEvents.WOOL.breakSound().orElseThrow().value();
    *///?}

    static void sound(ServerLevel level, Vec3 at, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, at.x, at.y, at.z, sound, SoundSource.BLOCKS, volume, pitch);
    }

    static void particle(ServerLevel level, ParticleOptions p, Vec3 at, double dx, double dy, double dz, double speed, int count) {
        level.sendParticles(p, at.x, at.y, at.z, count, dx, dy, dz, speed);
    }

    static BlockParticleOption block(BlockState state) {
        return new BlockParticleOption(ParticleTypes.BLOCK, state);
    }

    /** {@code execute rotated <yaw> <pitch> positioned ^ ^up ^forward}. */
    static Vec3 local(Vec3 from, double pitch, double yaw, double up, double forward) {
        return local(from, new Vec2((float) pitch, (float) yaw), 0, up, forward);
    }

    /** {@code ^left ^up ^forward} from {@code from} turned by {@code rot} (x pitch, y yaw), the maths /execute uses. */
    static Vec3 local(Vec3 from, Vec2 rot, double left, double up, double forward) {
        //? if >=26.4 {
        /*return new LocalCoordinates.XYZ(left, up, forward).apply(from, rot);
        *///?} else if >=26.3 {
        return new LocalCoordinates(left, up, forward).apply(from, rot);
        //?} else if >=26.1 {
        /*return Vec3.applyLocalCoordinatesToRotation(rot, new Vec3(left, up, forward)).add(from);
        *///?} else {
        /*float yaw = (rot.y + 90f) * (float) (Math.PI / 180.0), pitch = -rot.x * (float) (Math.PI / 180.0), pitchUp = (-rot.x + 90f) * (float) (Math.PI / 180.0);
        Vec3 fwd = new Vec3(Mth.cos(yaw) * Mth.cos(pitch), Mth.sin(pitch), Mth.sin(yaw) * Mth.cos(pitch));
        Vec3 upv = new Vec3(Mth.cos(yaw) * Mth.cos(pitchUp), Mth.sin(pitchUp), Mth.sin(yaw) * Mth.cos(pitchUp));
        Vec3 lft = fwd.cross(upv).scale(-1.0);
        return new Vec3(from.x + fwd.x * forward + upv.x * up + lft.x * left, from.y + fwd.y * forward + upv.y * up + lft.y * left,
            from.z + fwd.z * forward + upv.z * up + lft.z * left);
        *///?}
    }

    /** The falling-leaf particle 1.3.6 picked per leaf block ({@code disp/leaf_fx}). */
    static ParticleOptions leafParticle(BlockState leaf) {
        if (leaf == null) return tinted(0.282f, 0.71f, 0.094f);
        // a wart crown or a mushroom cap sheds dust of its own colour, not green flakes
        if (!leafy(leaf)) return new BlockParticleOption(ParticleTypes.FALLING_DUST, leaf.getBlock().defaultBlockState());
        if (leaf.is(Blocks.CHERRY_LEAVES)) return ParticleTypes.CHERRY_LEAVES;
//? if >=1.21.4
        if (leaf.is(Blocks.PALE_OAK_LEAVES)) return ParticleTypes.PALE_OAK_LEAVES;
        if (leaf.is(Blocks.BIRCH_LEAVES)) return tinted(0.502f, 0.655f, 0.333f);
        if (leaf.is(Blocks.SPRUCE_LEAVES)) return tinted(0.38f, 0.6f, 0.38f);
        if (leaf.is(Blocks.MANGROVE_LEAVES)) return tinted(0.573f, 0.776f, 0.282f);
        if (leaf.is(Blocks.AZALEA_LEAVES)) return tinted(0.55f, 0.72f, 0.28f);
        if (leaf.is(Blocks.FLOWERING_AZALEA_LEAVES)) return tinted(0.6f, 0.68f, 0.36f);
        return tinted(0.282f, 0.71f, 0.094f);
    }

    /** A leaf block (tagged or a modded {@code LeavesBlock}), not a connected type's crown block. */
    static boolean leafy(BlockState leaf) {
        return leaf.is(net.minecraft.tags.BlockTags.LEAVES) || leaf.getBlock() instanceof net.minecraft.world.level.block.LeavesBlock;
    }

    private static ParticleOptions tinted(float r, float g, float b) {
//? if >=1.21.5 {
        return ColorParticleOption.create(ParticleTypes.TINTED_LEAVES, r, g, b);
//?} else if >=1.21.2 {
/*        return new DustParticleOptions(net.minecraft.util.ARGB.colorFromFloat(1f, r, g, b), 1f);
*///?} else {
        /*return new DustParticleOptions(new org.joml.Vector3f(r, g, b), 1f);
*///?}
    }

    /** The chop: the crack, a puff at the cut, the crown shakes ({@code disp/start}, {@code fx/shake}). */
    static void chop(ServerLevel level, Fall f, Vec3 at) {
        Tree t = f.tree;
        sound(level, at, WOOD_BREAK, 1, 0.6f);
        particle(level, ParticleTypes.SMALL_GUST, at.add(0, t.hang() ? -0.5 : 0.5, 0), 0.25, 0.2, 0.25, 0, 1);
        if (t.leaf() == null) return;
        Vec3 crown = local(at, 0, t.yaw(), 0, f.lz).add(0, f.cy, 0);
        particle(level, f.leafParticle, crown, f.cr, 0.8, f.cr, 0, 4);
        sound(level, at.add(0, 3, 0), AZALEA_LEAVES_BREAK, 0.7f, 1.2f);
        particle(level, block(t.leaf().getBlock().defaultBlockState()), crown, f.cr, 0.8, f.cr, 0.05, 20);
    }

    /**
     * {@code animation} 0 ({@code disp/instant}): a puff and the crack of wood where the tree stood, and its crown bursts
     * into leaf crumbs where it was (2.3.0, director: a tree that just vanishes "looks kinda stupid").
     */
    static void instant(ServerLevel level, Fall f, Vec3 at) {
        particle(level, ParticleTypes.SMALL_GUST, at.add(0, 1, 0), 0.5, 0.6, 0.5, 0, 3);
        sound(level, at, WOOD_BREAK, 1, 0.6f);
        Tree t = f.tree;
        if (t.leaf() == null) return;
        Vec3 crown = local(at, 0, t.yaw(), 0, f.lz).add(0, f.cy, 0);
        sound(level, crown, AZALEA_LEAVES_BREAK, 0.8f, 1.1f);
        particle(level, f.leafParticle, crown, f.cr, 0.8, f.cr, 0, 8);
        particle(level, block(t.leaf().getBlock().defaultBlockState()), crown, f.cr, 0.8, f.cr, 0.05, 40);
    }

    /** The trunk lands on the stump after a plunge ({@code fx/land}, {@code land_at}). */
    static void land(ServerLevel level, Fall f, Vec3 at) {
        sound(level, at, WOOD_FALL, 1, 0.6f);
        sound(level, at, SoundEvents.GENERIC_BIG_FALL, 0.6f, 1.1f);
        Vec3 p = local(at, 0, f.tree.yaw(), 0.15, f.lz);
        particle(level, ParticleTypes.SMALL_GUST, p, 0.4, 0.05, 0.4, 0, 3);
        particle(level, block(f.tree.log()), p, 0.4, 0.1, 0.4, 0, 8);
    }

    static void creak(ServerLevel level, Vec3 at) {
        sound(level, at, SoundEvents.WOODEN_DOOR_OPEN, 1, 0.5f);
    }

    static void crack(ServerLevel level, Fall f, Vec3 at) {
        sound(level, at, WOOD_BREAK, 0.9f, 0.55f);
        sound(level, at, SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, 0.3f, 0.9f);
        particle(level, block(f.tree.log()), at.add(0, 0.2, 0), 0.3, 0.1, 0.3, 0, 6);
    }

    static void whoosh(ServerLevel level, Vec3 at) {
        sound(level, at, SoundEvents.PLAYER_ATTACK_SWEEP, 0.8f, 0.6f);
    }

    static void thud(ServerLevel level, Vec3 at, float v, float p) {
        sound(level, at, WOOD_FALL, v, p);
        sound(level, at, SoundEvents.GENERIC_BIG_FALL, v, p);
    }

    /**
     * The slam: sounds, dust and leaf bursts walked along the lying trunk, the flutter over the crown
     * ({@code fx/impact}, {@code walk_impact}, {@code step_impact}, {@code fx/flutter}). Returns the leaf drop points.
     */
    static java.util.List<Vec3> impact(ServerLevel level, Fall f, Vec3 at, double pitch) {
        Tree t = f.tree;
        sound(level, at, SoundEvents.GENERIC_BIG_FALL, 1.6f, 0.6f);
        sound(level, at, WOOD_BREAK, 1.2f, 0.5f);
        sound(level, at, AZALEA_LEAVES_BREAK, 1.4f, 0.7f);
        sound(level, at, AZALEA_LEAVES_BREAK, 1.0f, 1.1f);
        java.util.List<Vec3> points = new java.util.ArrayList<>();
        double cw = t.cw() / 1000.0;
        int rs = t.spec().rs(), h = t.spec().h();
        BlockParticleOption leaf = t.leaf() == null ? null : block(t.leaf().getBlock().defaultBlockState());
        int burst = t.leaf() == null || leafy(t.leaf()) ? 24 : 36;
        BlockParticleOption log = block(t.log());
        Vec3 p = local(at, pitch, t.yaw(), 0.5, f.lz);
        for (int k = 0; k < h; k++) {
            boolean even = k % 2 == 0;
            if (k >= rs && leaf != null) {
                particle(level, leaf, p.add(0, 0.5, 0), cw, cw, cw, 0.09, burst);
                particle(level, ParticleTypes.SMALL_GUST, p.add(0, 0.5, 0), cw, cw, cw, 0, 3);
                if (even) points.add(p.add(0, 0.5, 0));
            }
            particle(level, ParticleTypes.DUST_PLUME, p.add(0, -0.3, 0), 0.35, 0.05, 0.35, 0.02, 3);
            if (k < rs && even) particle(level, log, p, 0.4, 0.3, 0.4, 0, 5);
            p = local(p, pitch, t.yaw(), 1, 0);
        }
        Vec3 flutter = local(at, pitch, t.yaw(), f.cy, f.lz).add(0, 0.6, 0);
        particle(level, f.leafParticle, flutter, f.cr, 0.4, f.cr, 0, 6);
        return points;
    }

    /** The poof's wind-up: a held breath, the pitch climbing with the swell. */
    static void inhale(ServerLevel level, Vec3 at) {
        sound(level, at, SoundEvents.SLIME_SQUISH_SMALL, 1.0f, 0.6f);
    }

    /**
     * The poof: one cloud over the whole lying tree, a pop and a puff. The walk takes about 24 steps whatever the size, so a
     * giant costs what an oak does; the crown gets one big cloud on top.
     */
    static void poof(ServerLevel level, Fall f, Vec3 at, double pitch) {
        Tree t = f.tree;
        sound(level, at, SoundEvents.BUBBLE_COLUMN_BUBBLE_POP, 1.6f, 0.6f);
        sound(level, at, SoundEvents.BUBBLE_COLUMN_BUBBLE_POP, 1.2f, 1.1f);
        sound(level, at, SoundEvents.PUFFER_FISH_BLOW_OUT, 1.2f, 1.0f);
        sound(level, at, WOOL_BREAK, 1.2f, 0.6f);
        int h = t.spec().h(), step = Math.max(1, h / 24);
        double cw = t.cw() / 1000.0;
        Vec3 p = local(at, pitch, t.yaw(), 0.5, f.lz);
        for (int k = 0; k < h; k += step) {
            vanillaOnly(level, ParticleTypes.POOF, p.add(0, 0.5, 0), cw * 0.5 + 0.1, 0.3, cw * 0.5 + 0.1, 0.02, 7);
            vanillaOnly(level, ParticleTypes.CLOUD, p.add(0, 0.5, 0), cw * 0.4, 0.25, cw * 0.4, 0.015, 4);
            vanillaOnly(level, ParticleTypes.SMALL_GUST, p.add(0, 0.5, 0), cw * 0.4, 0.2, cw * 0.4, 0, 1);
            p = local(p, pitch, t.yaw(), step, 0);
        }
        Vec3 mid = local(at, pitch, t.yaw(), h / 2.0, f.lz).add(0, 0.8, 0);
        vanillaOnly(level, ParticleTypes.POOF, mid, 0.35, 0.35, 0.35, 0.04, 14);
        Vec3 crown = local(at, pitch, t.yaw(), f.cy, f.lz).add(0, 0.6, 0);
        vanillaOnly(level, ParticleTypes.POOF, crown, f.cr * 0.6, 0.4, f.cr * 0.6, 0.04, 14);
        vanillaOnly(level, ParticleTypes.CLOUD, crown, f.cr * 0.5, 0.35, f.cr * 0.5, 0.03, 8);
        particle(level, f.leafParticle, crown, f.cr * 0.6, 0.4, f.cr * 0.6, 0.05, 10);
        particle(level, block(t.log()), at.add(0, 0.4, 0), 0.3, 0.2, 0.3, 0.06, 6);
    }

    /** The poof's cloud for players without Timber only: a modded client draws its own sprites at the poof tick. */
    static void vanillaOnly(ServerLevel level, ParticleOptions p, Vec3 at, double dx, double dy, double dz, double speed, int count) {
        for (net.minecraft.server.level.ServerPlayer pl : level.players()) {
            if (Viewers.local(pl)) continue;
//? if >=1.21.11 {
            level.sendParticles(pl, p, false, false, at.x, at.y, at.z, count, dx, dy, dz, speed);
//?} else {
            /*level.sendParticles(pl, p, false, at.x, at.y, at.z, count, dx, dy, dz, speed);
*///?}
        }
    }

    /** The trunk bonks a mob: a wooden thunk, a knock on a door, and a few crits. */
    static void bonk(ServerLevel level, Vec3 at) {
        sound(level, at, WOOD_HIT, 1f, 0.7f);
        sound(level, at, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, 0.3f, 1.5f);
        particle(level, ParticleTypes.CRIT, at, 0.25, 0.3, 0.25, 0.4, 6);
    }

    /** A log ring pops ({@code ring_pop}): chips, a puff, a crack and a pop, pitch rising up the trunk. */
    static void ringPop(ServerLevel level, Fall f, Vec3 at, float pp) {
        particle(level, block(f.tree.log()), at, 0.35, 0.35, 0.35, 0.12, 22);
        particle(level, ParticleTypes.SMALL_GUST, at, 0.25, 0.25, 0.25, 0, 2);
        popSound(level, at, f.pivot(), WOOD_BREAK, 0.7f, pp);
        popSound(level, at, f.pivot(), SoundEvents.CHICKEN_EGG, 0.6f, pp + 0.3f);
    }

    /** A ring farther off than this and than the stump is played nearer. */
    private static final double POP_NEAR = 8;

    /**
     * A pop is quiet, so vanilla drops it 16 blocks out, which a tall tree's upper rings pass. Each player hears it from the
     * ring's direction, but no farther off than the stump (or {@link #POP_NEAR}).
     */
    private static void popSound(ServerLevel level, Vec3 at, Vec3 stump, SoundEvent sound, float volume, float pitch) {
        long seed = level.getRandom().nextLong();
        for (ServerPlayer player : level.players()) {
            Vec3 ear = player.getEyePosition(), to = at.subtract(ear);
            double d = to.length(), max = Math.max(POP_NEAR, ear.distanceTo(stump));
            Vec3 p = d > max ? ear.add(to.scale(max / d)) : at;
            if (ear.distanceToSqr(p) < 16 * 16) {
                player.connection.send(new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), SoundSource.BLOCKS,
                    p.x, p.y, p.z, volume, pitch, seed));
            }
        }
    }
}
