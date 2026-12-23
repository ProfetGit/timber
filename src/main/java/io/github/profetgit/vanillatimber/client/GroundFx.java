package io.github.profetgit.vanillatimber.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
//? if >=26.3 {
import io.github.profetgit.vanillatimber.Timber;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
//?} else if <1.21.2 {
/*import io.github.profetgit.vanillatimber.Timber;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
*///?}

/**
 * What a falling tree stirs up on a modded client: Timber's own dust (one colour on every ground), splash and foam-ring sprites
 * ({@code textures/particle/{dust,dust_small,splash,wake}_*.png}, painted by {@code dev/art/tree_fx.lua}), put straight into the
 * particle engine. The frozen targets between 1.21.2 and 26.2 keep the vanilla particles the server sends ({@code server/Fx.stir}).
 */
final class GroundFx {
    private GroundFx() {}

    /** Along the whole trunk; only where it touches; the same but not in water; small puffs where it touches; afloat (not a stir); the short drop onto the stump. */
    static final int ALL = 0, TOUCH = 1, TOUCH_DRY = 2, SOFT = 3, SWIM = 4, STUMP = 5;

    private static final int DUST = 0, DUST_SMALL = 1, SPLASH = 2, WAKE = 3;
    private static final String[] NAMES = {"dust_", "dust_small_", "splash_", "wake_"};
    private static final int[] COUNTS = {12, 10, 12, 14};

    static boolean wet(ClientLevel level, double x, double y, double z) {
        return water(level, BlockPos.containing(x, y, z));
    }

    /** One ring dips into the water at this spot: a splash to one side and every third ring a foam ring. */
    static void splash(ClientLevel level, double x, double y, double z, double sx, double sz, double half, int k) {
        double top = surface(level, x, y, z);
        RandomSource r = level.getRandom();
        double side = (k % 2 == 0 ? 1 : -1) * (half + 0.2 + r.nextDouble() * 0.4);
        if (water(level, BlockPos.containing(x + sx * side, top - 0.4, z + sz * side)))
            puff(level, x + sx * side, top + 0.95, z + sz * side, SPLASH, 1.7F + r.nextFloat() * 0.5F, 12 + r.nextInt(4), 0, 0);
        if (k % 3 == 0) wake(level, x, y, z, k);
    }

    static void wake(ClientLevel level, double x, double y, double z, int k) {
        // each ring lies a little higher than the last: they overlap
        puff(level, x, surface(level, x, y, z) + 0.03 + k % 12 * 0.004, z, WAKE, 4F, 20 + level.getRandom().nextInt(5), 0, 0);
    }

    /**
     * One log ring's worth, {@code k} counting along the trunk: dust to both sides of it, or a splash and every third ring a wake.
     * {@code sx, sz} points sideways off the trunk, {@code half} is half its width.
     */
    static void stir(ClientLevel level, double x, double y, double z, double sx, double sz, double half, int k, int how) {
        RandomSource r = level.getRandom();
        boolean stump = how == STUMP, whole = how == ALL || stump;
        BlockPos.MutableBlockPos q = BlockPos.containing(x, y, z).mutable();
        // a log's centre can lie a hair inside the ground at the slam
        if (!water(level, q) && level.getBlockState(q).getCollisionShape(level, q).isEmpty()) q.move(0, -1, 0);
        if (water(level, q)) {
            if (whole || how == TOUCH) splash(level, x, q.getY() + 0.5, z, sx, sz, half, k);
            return;
        }
        for (int i = 0; i < (whole ? 3 : 0) && level.getBlockState(q).getCollisionShape(level, q).isEmpty(); i++) q.move(0, -1, 0);
        BlockState ground = level.getBlockState(q);
        if (ground.getCollisionShape(level, q).isEmpty() || !whole && y - q.getY() > 1.95) return;
        for (int s = -1; s <= 1; s += 2) {
            for (int small = 0; small < 2; small++) {
                boolean skip = (k + (s + 1) / 2) % 2 != 0;
                if (stump ? small == 0 : how == SOFT ? small == 0 || skip : small == 0 && skip) continue;
                float size = small == 0 ? 1.7F + r.nextFloat() * 0.6F : stump ? 0.7F + r.nextFloat() * 0.2F : 0.9F + r.nextFloat() * 0.3F;
                double off = s * (half + (small == 0 || stump ? 0.25 : 0.55) + r.nextDouble() * (stump ? 0.15 : 0.35)), along = (r.nextDouble() - 0.5) * 0.8;
                double v = s * (0.07 + r.nextDouble() * 0.06) * (stump ? 0.6 : 1);
                puff(level, x + sx * off - sz * along, q.getY() + 1 + size * 0.5 - 0.06, z + sz * off + sx * along,
                    small == 0 ? DUST : DUST_SMALL, size, small == 0 ? 15 + r.nextInt(6) : 10 + r.nextInt(5), sx * v, sz * v);
            }
        }
    }

    private static boolean water(ClientLevel level, BlockPos p) {
        return level.getFluidState(p).is(FluidTags.WATER);
    }

    private static double surface(ClientLevel level, double x, double y, double z) {
        BlockPos.MutableBlockPos q = BlockPos.containing(x, y, z).mutable();
        for (int i = 0; i < 4 && water(level, q.above()); i++) q.move(0, 1, 0);
        return q.getY() + 0.9;
    }

    /** One sprite, {@code size} blocks wide and high, drifting {@code xa, za}; dust in its one colour, a wake flat on the water. */
    private static void puff(ClientLevel level, double x, double y, double z, int set, float size, int life, double xa, double za) {
//? if >=26.3 || <1.21.2 {
        Puff p = new Puff(level, x, y, z, set, size, life, xa, za);
        if (set == DUST || set == DUST_SMALL) p.setColor(0.93F, 0.85F, 0.71F);
        Minecraft.getInstance().particleEngine.add(p);
//?}
    }

//? if >=26.3 || <1.21.2 {
    private static final TextureAtlasSprite[][] SPRITES = new TextureAtlasSprite[4][];

    private static TextureAtlasSprite[] frames(int set) {
        TextureAtlasSprite first = sprite(set, 0);
        // a resource reload stitches new sprites
        if (SPRITES[set] != null && SPRITES[set][0] == first) return SPRITES[set];
        TextureAtlasSprite[] out = new TextureAtlasSprite[COUNTS[set]];
        for (int i = 0; i < out.length; i++) out[i] = sprite(set, i);
        return SPRITES[set] = out;
    }
//?}

//? if >=26.3 {
    private static TextureAtlasSprite sprite(int set, int i) {
        return Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.PARTICLES).getSprite(Identifier.fromNamespaceAndPath(Timber.ID, NAMES[set] + i));
    }

    /** Stands upright on the ground and turns to the camera, or lies flat (a wake); plays its frames once. */
    private static final class Puff extends SingleQuadParticle {
        private static final FacingCameraMode FLAT = (target, camera, partial) -> target.rotationX((float) (-Math.PI / 2));
        private final TextureAtlasSprite[] frames;
        private final boolean flat;

        Puff(ClientLevel level, double x, double y, double z, int set, float size, int life, double xa, double za) {
            super(level, x, y, z, frames(set)[0]);
            this.frames = frames(set);
            this.flat = set == WAKE;
            this.xd = xa;
            this.yd = 0;
            this.zd = za;
            this.friction = 0.86F;
            this.gravity = 0;
            this.lifetime = life;
            this.quadSize = size * 0.5F;
            this.hasPhysics = false;
        }

        @Override
        public void tick() {
            super.tick();
            this.setSprite(this.frames[Math.min(this.frames.length - 1, this.age * this.frames.length / this.lifetime)]);
        }

        @Override
        public FacingCameraMode getFacingCameraMode() {
            return this.flat ? FLAT : FacingCameraMode.LOOKAT_Y;
        }

        @Override
        public float getQuadSize(float a) {
            return this.quadSize;
        }

        /** Beside a landed log or in the ground a cell's own light is 0 (black): the brightest of it and the six around it. */
        @Override
        protected int getLightCoords(float a) {
            BlockPos at = BlockPos.containing(this.x, this.y, this.z);
            if (!this.level.hasChunkAt(at)) return 15728640;
            int b = 0, sk = 0;
            for (int i = 0; i < 7; i++) {
                int l = LightCoordsUtil.getLightCoords(this.level, i == 0 ? at : at.relative(Direction.values()[i - 1]));
                b = Math.max(b, LightCoordsUtil.block(l));
                sk = Math.max(sk, LightCoordsUtil.sky(l));
            }
            return LightCoordsUtil.pack(b, sk);
        }

        @Override
        protected SingleQuadParticle.Layer getLayer() {
            return SingleQuadParticle.Layer.OPAQUE;
        }
    }
//?} else if <1.21.2 {
/*    private static TextureAtlasSprite sprite(int set, int i) {
        return ((TextureAtlas) Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_PARTICLES)).getSprite(Identifier.fromNamespaceAndPath(Timber.ID, NAMES[set] + i));
    }

    // the same sprite on the older particle classes
    private static final class Puff extends TextureSheetParticle {
        private final TextureAtlasSprite[] frames;
        private final boolean flat;

        Puff(ClientLevel level, double x, double y, double z, int set, float size, int life, double xa, double za) {
            super(level, x, y, z);
            this.frames = frames(set);
            this.setSprite(this.frames[0]);
            this.flat = set == WAKE;
            this.xd = xa;
            this.yd = 0;
            this.zd = za;
            this.friction = 0.86F;
            this.gravity = 0;
            this.lifetime = life;
            this.quadSize = size * 0.5F;
            this.hasPhysics = false;
        }

        @Override
        public void tick() {
            super.tick();
            this.setSprite(this.frames[Math.min(this.frames.length - 1, this.age * this.frames.length / this.lifetime)]);
        }

        @Override
        public float getQuadSize(float a) {
            return this.quadSize;
        }

        @Override
        protected int getLightColor(float a) {
            BlockPos at = BlockPos.containing(this.x, this.y, this.z);
            if (!this.level.hasChunkAt(at)) return 15728640;
            int b = 0, sk = 0;
            for (int i = 0; i < 7; i++) {
                int l = LevelRenderer.getLightColor(this.level, i == 0 ? at : at.relative(Direction.values()[i - 1]));
                b = Math.max(b, LightTexture.block(l));
                sk = Math.max(sk, LightTexture.sky(l));
            }
            return LightTexture.pack(b, sk);
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_OPAQUE;
        }
*///?}
//? if <1.20.5 {
/*
        @Override
        public void render(com.mojang.blaze3d.vertex.VertexConsumer out, net.minecraft.client.Camera camera, float a) {
            var eye = camera.getPosition();
            float px = (float) (this.xo + (this.x - this.xo) * a - eye.x), py = (float) (this.yo + (this.y - this.yo) * a - eye.y), pz = (float) (this.zo + (this.z - this.zo) * a - eye.z);
            // this version's quads face -z
            org.joml.Quaternionf q = this.flat ? new org.joml.Quaternionf().rotationX((float) (Math.PI / 2))
                : new org.joml.Quaternionf(0, camera.rotation().y, 0, camera.rotation().w).normalize();
            int light = this.getLightColor(a);
            org.joml.Vector3f v = new org.joml.Vector3f();
            for (int i = 0; i < 4; i++) {
                boolean right = i >= 2, up = i == 1 || i == 2;
                v.set(right ? 1 : -1, up ? 1 : -1, 0).rotate(q).mul(this.quadSize).add(px, py, pz);
                out.vertex(v.x, v.y, v.z).uv(right ? this.getU0() : this.getU1(), up ? this.getV0() : this.getV1())
                    .color(this.rCol, this.gCol, this.bCol, this.alpha).uv2(light).endVertex();
            }
        }
    }
*///?} else if <1.21.2 {
/*
        private static final FacingCameraMode FLAT = (target, camera, partial) -> target.rotationX((float) (-Math.PI / 2));

        @Override
        public FacingCameraMode getFacingCameraMode() {
            return this.flat ? FLAT : FacingCameraMode.LOOKAT_Y;
        }
    }
*///?}
}
