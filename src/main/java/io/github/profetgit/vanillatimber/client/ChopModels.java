package io.github.profetgit.vanillatimber.client;

//? if >=1.21.11 {
import io.github.profetgit.vanillatimber.core.Cut;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HugeMushroomBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.Property;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;
//? if fabric {
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelModifier;
import net.fabricmc.fabric.api.client.model.loading.v1.wrapper.WrapperBlockStateModel;
import net.fabricmc.fabric.api.util.TriState;
//?}
//? if neoforge {
/*import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ModelEvent;
*///?}
//? if forge {
/*import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelProperty;
*///?}
//? if fabric && >=26.1 {
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.ShadeMode;
//?}
//? if fabric && <26.1 {
/*import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.renderer.v1.mesh.ShadeMode;
*///?}
//? if >=26.1 {
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.geometry.BakedQuad;
//?} else {
/*import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.world.level.BlockAndTintGetter;
*///?}

/**
 * Chop mode's shrinking logs (PRD 5.13): the one class that names Fabric's model loading and Renderer APIs. A log's
 * baked model is wrapped, and at a cell the server said is cut ({@link ChoppedCells}) the wrapper emits the box the cell
 * still fills instead of the cube: the stripped log's own quads, cropped so texels stay 1:1, plus the neighbours' faces at
 * the cell boundary, since the cell stays a full occluder and the neighbours' faces toward it are culled. The cells of
 * one layer (a 2x2 trunk's four, up to 5x5) share a footprint: where two cut cells meet, neither draws a face; a cell the
 * footprint has left (a wide trunk's outer ring) draws only the neighbours' closing faces. A port to another
 * loader or version swaps this class and the call in the client entry.
 */
public final class ChopModels {
    private static final Direction[] DIRS = Direction.values();
    private static final Map<BlockState, Skin> SKINS = new ConcurrentHashMap<>();
    private static volatile Object skinsFor;

    private ChopModels() {}

//? if fabric {
    public static void register() {
        ModelLoadingPlugin.register(ctx -> ctx.modifyBlockModelAfterBake().register(ModelModifier.WRAP_PHASE,
            (model, c) -> trunk(c.state()) ? new Chopped(model) : model));
    }
//?}
//? if neoforge {
    /*public static void register(IEventBus modBus) {
        modBus.addListener((ModelEvent.ModifyBakingResult e) ->
            e.getBakingResult().blockStateModels().replaceAll((state, model) -> trunk(state) ? new Chopped(model) : model));
    }
*///?}
//? if forge {
    /*public static void register() {
        ModelEvent.ModifyBakingResult.BUS.addListener(e ->
            e.getResults().blockStateModels().replaceAll((state, model) -> trunk(state) ? new Chopped(model) : model));
    }
*///?}

    // tags aren't bound when the models bake, so the wrapper goes on everything log-shaped; a cell the server hasn't chopped is untouched
    private static boolean trunk(BlockState state) {
        Block block = state.getBlock();
        if (block instanceof RotatedPillarBlock || block instanceof HugeMushroomBlock) return true;
        String path = BuiltInRegistries.BLOCK.getKey(block).getPath();
        return path.contains("log") || path.contains("wood") || path.contains("stem") || path.contains("hyphae") || path.contains("trunk");
    }

    private static Direction.Axis axisOf(BlockState state) {
        return state.getOptionalValue(BlockStateProperties.AXIS).orElse(Direction.Axis.Y);
    }

    // ---- the core's faces: the stripped log's quads, one per direction ----

    private record Skin(BakedQuad[] faces) {}

//? if >=26.1 {
    private static Object modelSet() {
        return Minecraft.getInstance().getModelManager().getBlockStateModelSet();
    }

    private static BlockStateModel model(BlockState state) {
        return ((BlockStateModelSet) modelSet()).get(state);
    }
//?} else {
    /*private static Object modelSet() {
        return Minecraft.getInstance().getModelManager().getMissingBlockStateModel();
    }

    private static BlockStateModel model(BlockState state) {
        return Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
    }
*///?}

    private static BlockState allFaces(BlockState state) {
        for (Property<?> p : state.getProperties()) {
            if (p instanceof BooleanProperty b && switch (p.getName()) {
                case "north", "east", "south", "west", "up", "down" -> true;
                default -> false;
            }) state = state.setValue(b, true);
        }
        return state;
    }

    private static @Nullable BlockState stripped(BlockState state) {
        Identifier id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (id.getPath().startsWith("stripped_")) return null;
        Block block = BuiltInRegistries.BLOCK.getOptional(id.withPath("stripped_" + id.getPath())).orElse(null);
        if (block == null) return null;
        BlockState out = block.defaultBlockState();
        for (Property<?> p : state.getProperties()) out = copy(state, out, p);
        return out;
    }

    private static <T extends Comparable<T>> BlockState copy(BlockState from, BlockState to, Property<T> p) {
        return to.hasProperty(p) ? to.setValue(p, from.getValue(p)) : to;
    }

    private static BakedQuad[] faces(BlockState state) {
        List<BlockStateModelPart> parts = new ArrayList<>();
        model(state).collectParts(RandomSource.create(42L), parts);
        BakedQuad[] out = new BakedQuad[6];
        for (Direction d : DIRS) {
            for (BlockStateModelPart part : parts) {
                if (out[d.ordinal()] != null) break;
                List<BakedQuad> list = part.getQuads(d);
                if (!list.isEmpty()) out[d.ordinal()] = list.getFirst();
                else for (BakedQuad q : part.getQuads(null)) if (q.direction() == d) out[d.ordinal()] = q;
            }
        }
        return out;
    }

    private static Skin skin(BlockState state) {
        Object set = modelSet();
        if (skinsFor != set) {
            SKINS.clear();
            skinsFor = set;
        }
        return SKINS.computeIfAbsent(state, ChopModels::buildSkin);
    }

    private static Skin buildSkin(BlockState state) {
        Direction.Axis axis = axisOf(state);
        BakedQuad[] own = faces(allFaces(state));
        BlockState strip = stripped(state);
        BakedQuad[] theirs = strip == null ? new BakedQuad[6] : faces(allFaces(strip));
        BakedQuad end = own[Direction.get(Direction.AxisDirection.POSITIVE, axis).ordinal()];
        if (end == null) end = own[Direction.get(Direction.AxisDirection.NEGATIVE, axis).ordinal()];
        BakedQuad[] out = new BakedQuad[6];
        for (Direction d : DIRS) {
            BakedQuad q = theirs[d.ordinal()];
            if (q == null) {
                q = own[d.ordinal()];
                if (q != null && end != null && d.getAxis() != axis) q = resprite(q, sprite(end));
            }
            out[d.ordinal()] = q;
        }
        return new Skin(out);
    }

    // ---- quad surgery ----

    private static float u(BakedQuad q, int i) {
        return UVPair.unpackU(q.packedUV(i));
    }

    private static float v(BakedQuad q, int i) {
        return UVPair.unpackV(q.packedUV(i));
    }

//? if >=26.1 {
    private static TextureAtlasSprite sprite(BakedQuad q) {
        return q.materialInfo().sprite();
    }

    private static int tint(BakedQuad q) {
        return q.materialInfo().tintIndex();
    }

    private static BakedQuad make(BakedQuad q, Vector3fc[] pos, long[] uv, TextureAtlasSprite sprite, int tint) {
        return new BakedQuad(pos[0], pos[1], pos[2], pos[3], uv[0], uv[1], uv[2], uv[3], q.direction(), withSprite(q.materialInfo(), sprite, tint));
    }
//?} else {
    /*private static TextureAtlasSprite sprite(BakedQuad q) {
        return q.sprite();
    }

    private static int tint(BakedQuad q) {
        return q.tintIndex();
    }

    private static BakedQuad make(BakedQuad q, Vector3fc[] pos, long[] uv, TextureAtlasSprite sprite, int tint) {
        return new BakedQuad(pos[0], pos[1], pos[2], pos[3], uv[0], uv[1], uv[2], uv[3], tint, q.direction(), sprite, q.shade(), q.lightEmission());
    }
*///?}
//? if >=26.3 {
    private static BakedQuad.MaterialInfo withSprite(BakedQuad.MaterialInfo m, TextureAtlasSprite sprite, int tint) {
        return new BakedQuad.MaterialInfo(sprite, m.layer(), m.itemRenderType(), m.itemGlintRenderType(), m.itemGlintSpecialRenderType(), tint,
            m.shadeDirectionOverride(), m.lightEmission());
    }
//?} else if >=26.1 {
/*    private static BakedQuad.MaterialInfo withSprite(BakedQuad.MaterialInfo m, TextureAtlasSprite sprite, int tint) {
        return new BakedQuad.MaterialInfo(sprite, m.layer(), m.itemRenderType(), tint, m.shade(), m.lightEmission());
    }
*///?}

    /** The same quad showing {@code sprite}'s whole texture where it showed its own sprite's. */
    private static BakedQuad resprite(BakedQuad q, TextureAtlasSprite sprite) {
        TextureAtlasSprite old = sprite(q);
        long[] uv = new long[4];
        for (int i = 0; i < 4; i++) {
            float nu = (u(q, i) - old.getU0()) / (old.getU1() - old.getU0());
            float nv = (v(q, i) - old.getV0()) / (old.getV1() - old.getV0());
            uv[i] = UVPair.pack(sprite.getU0() + nu * (sprite.getU1() - sprite.getU0()), sprite.getV0() + nv * (sprite.getV1() - sprite.getV0()));
        }
        return make(q, new Vector3fc[] {q.position0(), q.position1(), q.position2(), q.position3()}, uv, sprite, tint(q));
    }

    private static float coord(Vector3fc p, int axis) {
        return axis == 0 ? p.x() : axis == 1 ? p.y() : p.z();
    }

    /**
     * A full face of a log cropped to {@code box} ({@link Cut}): the face moves to the box's bound on its own axis and
     * loses what lies outside the box on the other two. The UVs follow the positions, so the texture is cropped, never
     * scaled.
     */
    static BakedQuad crop(BakedQuad q, int box) {
        Direction d = q.direction();
        int plane = d.getAxis().ordinal();
        Vector3fc p0 = q.position0(), p1 = q.position1(), p3 = q.position3();
        float[] e1 = {p1.x() - p0.x(), p1.y() - p0.y(), p1.z() - p0.z()};
        float[] e2 = {p3.x() - p0.x(), p3.y() - p0.y(), p3.z() - p0.z()};
        float l1 = e1[0] * e1[0] + e1[1] * e1[1] + e1[2] * e1[2], l2 = e2[0] * e2[0] + e2[1] * e2[1] + e2[2] * e2[2];
        float u0 = u(q, 0), v0 = v(q, 0), du1 = u(q, 1) - u0, dv1 = v(q, 1) - v0, du2 = u(q, 3) - u0, dv2 = v(q, 3) - v0;
        Vector3f[] pos = new Vector3f[4];
        long[] uv = new long[4];
        for (int i = 0; i < 4; i++) {
            Vector3fc p = q.position(i);
            float[] c = {p.x(), p.y(), p.z()};
            float[] n = new float[3];
            for (int a = 0; a < 3; a++) {
                float lo = Cut.lo(box, a) / 16f, hi = Cut.hi(box, a) / 16f;
                if (a == plane) n[a] = d.getAxisDirection() == Direction.AxisDirection.POSITIVE ? hi : lo;
                else n[a] = c[a] < 0.5f ? lo : hi;
            }
            float dx = n[0] - p0.x(), dy = n[1] - p0.y(), dz = n[2] - p0.z();
            float s = (dx * e1[0] + dy * e1[1] + dz * e1[2]) / l1, t = (dx * e2[0] + dy * e2[1] + dz * e2[2]) / l2;
            pos[i] = new Vector3f(n[0], n[1], n[2]);
            uv[i] = UVPair.pack(u0 + s * du1 + t * du2, v0 + s * dv1 + t * dv2);
        }
        return make(q, pos, uv, sprite(q), tint(q));
    }

    private static BakedQuad moved(BakedQuad q, Direction by) {
        Vector3f[] pos = new Vector3f[4];
        for (int i = 0; i < 4; i++) pos[i] = new Vector3f(q.position(i)).add(by.getStepX(), by.getStepY(), by.getStepZ());
        return make(q, pos, new long[] {q.packedUV0(), q.packedUV1(), q.packedUV2(), q.packedUV3()}, sprite(q), -1);
    }

    // ---- the cell's quads ----

    /** The biome (or block) colour of {@code state}'s tint layer in the world, or -1 when it has none. */
    private static int tintColor(BlockState state, BlockAndTintGetter level, BlockPos pos, int tint) {
//? if >=26.1 {
        java.util.List<net.minecraft.client.color.block.BlockTintSource> sources = Minecraft.getInstance().getBlockColors().getTintSources(state);
        net.minecraft.client.color.block.BlockTintSource src = tint < sources.size() ? sources.get(tint) : null;
        return src == null ? -1 : src.colorInWorld(state, level, pos);
//?} else {
        /*return Minecraft.getInstance().getBlockColors().getColor(state, level, pos, tint);
*///?}
    }

    /**
     * What the neighbour in {@code d} shows toward the cell, moved onto the cell's boundary: the face the culling took away.
     * A tinted face (grass, foliage, water) keeps its biome colour as a vertex colour, because the log's model has no tint.
     */
    private static List<Cell> closing(BlockAndTintGetter level, BlockPos pos, Direction d) {
        BlockPos np = pos.relative(d);
        BlockState n = level.getBlockState(np);
        List<BlockStateModelPart> parts = new ArrayList<>();
        model(n).collectParts(RandomSource.create(42L), parts);
        List<Cell> out = new ArrayList<>();
        for (BlockStateModelPart part : parts) {
            for (BakedQuad q : part.getQuads(d.getOpposite())) {
                int tint = tint(q);
                int col = tint >= 0 ? tintColor(n, level, np, tint) : -1;
                out.add(new Cell(moved(q, d), null, -1, col, layerOf(part, n), false));
            }
        }
        return out;
    }

//? if neoforge && <26.1 {
    /*private static @Nullable ChunkSectionLayer layerOf(BlockStateModelPart part, BlockState state) {
        return part.getRenderType(state);
    }
*///?} else if forge && <26.1 {
/*    private static @Nullable ChunkSectionLayer layerOf(BlockStateModelPart part, BlockState state) {
        ChunkSectionLayer layer = part.layer();
        if (layer != null) return layer;
        for (ChunkSectionLayer l : net.minecraft.client.renderer.ItemBlockRenderTypes.getRenderLayers(state)) return l;
        return null;
    }
*///?} else {
    private static @Nullable ChunkSectionLayer layerOf(BlockStateModelPart part, BlockState state) {
        return null;
    }
//?}

    /** The core's quads, each with the direction it is culled by (null: never). */
    private record Cell(BakedQuad quad, @Nullable Direction cull, int light, int color, @Nullable ChunkSectionLayer layer, boolean core) {
        Cell(BakedQuad quad, @Nullable Direction cull, int light) {
            this(quad, cull, light, -1, null, true);
        }
    }

    /**
     * The light inside a cut cell's hollow, for the faces of the blocks around it that now look into it: those blocks
     * are solid, so the renderer's own sample (the cell beyond) is dark. The brightest block and sky light found past
     * the cut, in the four directions and above and below, lights them.
     */
    private static int cavityLight(BlockAndTintGetter level, BlockPos pos) {
        int bl = 0, sk = 0;
        for (Direction d : DIRS) {
            BlockPos.MutableBlockPos m = pos.mutable().move(d);
            for (int i = 0; i < 6 && ChoppedCells.box(m) != Cut.WHOLE; i++) m.move(d);
            bl = Math.max(bl, level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, m));
            sk = Math.max(sk, level.getBrightness(net.minecraft.world.level.LightLayer.SKY, m));
        }
        return net.minecraft.util.LightCoordsUtil.pack(bl, sk);
    }

    /**
     * The hollow's light at a point in a cut cell, or right above or below one (a chip born at the cut's edge flies into
     * the log there and still shows), else -1.
     */
    public static int hollowLight(BlockAndTintGetter level, double x, double y, double z) {
        if (!ChoppedCells.any()) return -1;
        BlockPos pos = BlockPos.containing(x, y, z);
        for (BlockPos cell : new BlockPos[] {pos, pos.below(), pos.above()})
            if (ChoppedCells.box(cell) != Cut.WHOLE) return cavityLight(level, cell);
        return -1;
    }

    /**
     * A cut cell's quads. Per face: the neighbour's face toward the cell where the box leaves the boundary open (unless the
     * neighbour is cut too: it draws its own box), then the box's own face, culled like a full face when it lies on the
     * boundary, left out where it meets the neighbour's box face to face (inside one layer), always drawn otherwise.
     */
    private static List<Cell> cell(BlockAndTintGetter level, BlockPos pos, BlockState state, int box) {
        Skin skin = skin(state);
        List<Cell> out = new ArrayList<>();
        boolean empty = Cut.empty(box);
        int cavity = -1;
        for (Direction d : DIRS) {
            int axis = d.getAxis().ordinal();
            boolean up = d.getAxisDirection() == Direction.AxisDirection.POSITIVE;
            int next = ChoppedCells.box(pos.relative(d));
            boolean nextCut = next != Cut.WHOLE;
            if (!nextCut && !Cut.covers(box, axis, up)) {
                // the neighbour's face now looks into the cut's hollow: it takes the light of the open air around the cut
                if (cavity < 0) cavity = cavityLight(level, pos);
                for (Cell c : closing(level, pos, d)) out.add(new Cell(c.quad(), c.cull(), cavity, c.color(), c.layer(), false));
            }
            if (empty) continue;
            BakedQuad q = skin.faces()[d.ordinal()];
            if (q == null) continue;
            Direction cull = null;
            if (Cut.touches(box, axis, up)) {
                if (nextCut && (up ? Cut.meets(box, next, axis) : Cut.meets(next, box, axis))) continue;
                if (!nextCut) cull = d;
            }
            int own = -1;
            if (!Cut.touches(box, axis, up) || nextCut) {
                // the face moved in from the cell's boundary, or looks at another cut cell (solid, so the renderer's sample is dark): it takes the hollow's light
                if (cavity < 0) cavity = cavityLight(level, pos);
                own = cavity;
            }
            out.add(new Cell(crop(q, box), cull, own));
        }
        return out;
    }

//? if fabric {
    private static void emit(QuadEmitter e, Cell c) {
        e.cullFace(c.cull());
        e.fromBakedQuad(c.quad());
        e.tintIndex(tint(c.quad()));
        if (c.color() != -1) for (int i = 0; i < 4; i++) e.color(i, 0xFF000000 | c.color());
        if (c.light() >= 0) for (int i = 0; i < 4; i++) e.lightmap(i, c.light());
        e.ambientOcclusion(c.light() >= 0 ? TriState.FALSE : TriState.DEFAULT);
        e.shadeMode(ShadeMode.VANILLA);
        e.emit();
    }
//?}

    /** The breaking overlay's quads at a cut cell: the box only, so the crack sits on what is drawn. */
    public static @Nullable BlockStateModelPart crackPart(BlockState state, BlockPos pos) {
        int box = ChoppedCells.box(pos);
        if (box == Cut.WHOLE) return null;
        Skin skin = skin(state);
        List<BakedQuad> quads = new ArrayList<>();
        if (!Cut.empty(box)) for (Direction d : DIRS) if (skin.faces()[d.ordinal()] != null) quads.add(crop(skin.faces()[d.ordinal()], box));
        BlockStateModel model = model(state);
        return new BlockStateModelPart() {
            @Override
            public List<BakedQuad> getQuads(@Nullable Direction direction) {
                return direction == null ? quads : List.of();
            }

            @Override
            public boolean useAmbientOcclusion() {
                return false;
            }

//? if >=26.1 {
            @Override
            public net.minecraft.client.resources.model.sprite.Material.Baked particleMaterial() {
                return model.particleMaterial();
            }

            @Override
            public int materialFlags() {
                return model.materialFlags();
            }
//?} else {
            /*@Override
            public TextureAtlasSprite particleIcon() {
                return model.particleIcon();
            }
*///?}
        };
    }

//? if >=26.1 <26.2 {
    /*// 26.1 submits the crack as a whole model: the same core part, wrapped.
    public static @Nullable BlockStateModel crackModel(BlockState state, BlockPos pos) {
        BlockStateModelPart core = crackPart(state, pos);
        if (core == null) return null;
        BlockStateModel base = model(state);
        return new BlockStateModel() {
            @Override
            public void collectParts(RandomSource random, List<BlockStateModelPart> output) {
                output.add(core);
            }

            @Override
            public net.minecraft.client.resources.model.sprite.Material.Baked particleMaterial() {
                return base.particleMaterial();
            }

            @Override
            public int materialFlags() {
                return base.materialFlags();
            }
        };
    }

*///?}
//? if fabric {
    /** The log's model, which at a chopped cell draws the core. */
    private static final class Chopped extends WrapperBlockStateModel {
        Chopped(BlockStateModel wrapped) {
            super(wrapped);
        }

        @Override
        public void emitQuads(QuadEmitter emitter, BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random,
                              Predicate<@Nullable Direction> cullTest) {
            int box = ChoppedCells.box(pos);
//? if >=26.1 {
            // Fabric's renderer API calls with an empty world outside chunk building: an item or display (at zero) is the
            // whole log; the breaking crack of a cut cell adds nothing, BlockCrackMixin draws it on the core. No light
            // lookups there: an empty world has no light engine under Starlight (ScalableLux) and one throws.
            if (level == BlockAndTintGetter.EMPTY) {
                if (box == Cut.WHOLE || pos.equals(BlockPos.ZERO)) super.emitQuads(emitter, level, pos, state, random, cullTest);
                return;
            }
//?}
            if (box == Cut.WHOLE) {
                super.emitQuads(emitter, level, pos, state, random, cullTest);
                return;
            }
            ChoppedCells.drew();
            for (Cell c : cell(level, pos, state, box)) emit(emitter, c);
        }

        @Override
        public @Nullable Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
            return ChoppedCells.box(pos) == Cut.WHOLE ? super.createGeometryKey(level, pos, state, random) : null;
        }

        // the chips of a cut cell are the stripped wood it shows (Fabric asks this for every block particle)
        @Override
//? if >=26.1 {
        public net.minecraft.client.resources.model.sprite.Material.Baked particleMaterial(BlockAndTintGetter level, BlockPos pos, BlockState state) {
            BlockState strip = ChoppedCells.box(pos) == Cut.WHOLE ? null : stripped(state);
            return strip == null ? super.particleMaterial(level, pos, state) : model(strip).particleMaterial();
        }
//?} else {
        /*public TextureAtlasSprite particleSprite(BlockAndTintGetter level, BlockPos pos, BlockState state) {
            BlockState strip = ChoppedCells.box(pos) == Cut.WHOLE ? null : stripped(state);
            return strip == null ? super.particleSprite(level, pos, state) : model(strip).particleIcon();
        }
*///?}
    }
//?}
    /** Self-test: the widest horizontal span (in blocks) of the core's quads the model hands out at a cut cell, -1 where the cell is whole. */
    public static float coreSpan(BlockAndTintGetter level, BlockPos pos) {
        int box = ChoppedCells.box(pos);
        if (box == Cut.WHOLE) return -1f;
        float span = 0f;
        for (Cell c : cell(level, pos, level.getBlockState(pos), box)) {
            if (!c.core()) continue;
            for (int a = 0; a < 3; a += 2) {
                float lo = 9f, hi = -9f;
                for (int i = 0; i < 4; i++) {
                    lo = Math.min(lo, coord(c.quad().position(i), a));
                    hi = Math.max(hi, coord(c.quad().position(i), a));
                }
                span = Math.max(span, hi - lo);
            }
        }
        return span;
    }

//? if neoforge {
    /*/^* Both light channels rise to this much when a quad is lit by the hollow (a quad only knows one emission, no sky/block pair). ^/
    private static int emission(int light) {
        return Math.max(light >> 4 & 15, light >> 20 & 15);
    }

    /^* {@code c}'s quad for NeoForge: the hollow's light as emission with flat lighting, the neighbour's biome colour as baked colour. ^/
    private static BakedQuad lit(Cell c) {
        BakedQuad q = c.quad();
        boolean hollow = c.light() >= 0;
        int emission = hollow ? Math.max(emission(c.light()), lightEmissionOf(q)) : lightEmissionOf(q);
        net.neoforged.neoforge.client.model.quad.BakedColors colors = c.color() != -1
            ? net.neoforged.neoforge.client.model.quad.BakedColors.of(0xFF000000 | c.color()) : q.bakedColors();
//? if >=26.1 {
        BakedQuad.MaterialInfo m = q.materialInfo();
        boolean ao = !hollow && m.ambientOcclusion();
//? if >=26.3 {
        BakedQuad.MaterialInfo info = new BakedQuad.MaterialInfo(m.sprite(), m.layer(), m.itemRenderType(), m.itemGlintRenderType(), m.itemGlintSpecialRenderType(),
            m.tintIndex(), m.shadeDirectionOverride(), emission, ao);
//?} else {
        /^BakedQuad.MaterialInfo info = new BakedQuad.MaterialInfo(m.sprite(), m.layer(), m.itemRenderType(), m.tintIndex(), m.shade(), emission, ao);
^///?}
        return new BakedQuad(q.position0(), q.position1(), q.position2(), q.position3(), q.packedUV0(), q.packedUV1(), q.packedUV2(), q.packedUV3(),
            q.direction(), info, q.bakedNormals(), colors);
//?} else {
        /^return new BakedQuad(q.position0(), q.position1(), q.position2(), q.position3(), q.packedUV0(), q.packedUV1(), q.packedUV2(), q.packedUV3(),
            q.tintIndex(), q.direction(), q.sprite(), q.shade(), emission, q.bakedNormals(), colors, !hollow && q.hasAmbientOcclusion());
^///?}
    }

    private static int lightEmissionOf(BakedQuad q) {
//? if >=26.1 {
        return q.materialInfo().lightEmission();
//?} else {
        /^return q.lightEmission();
^///?}
    }

    /^* One render layer's quads of a cut cell, by the direction that culls them (null: never). ^/
    private static final class Part implements BlockStateModelPart {
        private final BlockStateModel base;
        private final Map<@Nullable Direction, List<BakedQuad>> quads;
        private final @Nullable ChunkSectionLayer layer;

        Part(BlockStateModel base, Map<@Nullable Direction, List<BakedQuad>> quads, @Nullable ChunkSectionLayer layer) {
            this.base = base;
            this.quads = quads;
            this.layer = layer;
        }

        @Override
        public List<BakedQuad> getQuads(@Nullable Direction direction) {
            return quads.getOrDefault(direction, List.of());
        }

        @Override
        public boolean useAmbientOcclusion() {
            return true;
        }

//? if >=26.1 {
        @Override
        public net.minecraft.client.resources.model.sprite.Material.Baked particleMaterial() {
            return base.particleMaterial();
        }

        @Override
        public int materialFlags() {
            int flags = 0;
            for (List<BakedQuad> list : quads.values()) for (BakedQuad q : list) flags |= q.materialInfo().flags();
            return flags;
        }
//?} else {
        /^@Override
        public TextureAtlasSprite particleIcon() {
            return base.particleIcon();
        }

        @Override
        public ChunkSectionLayer getRenderType(BlockState state) {
            return layer != null ? layer : BlockStateModelPart.super.getRenderType(state);
        }
^///?}
    }

    /^* A cut cell's parts: one per render layer its quads draw in. ^/
    private static List<BlockStateModelPart> parts(BlockAndTintGetter level, BlockPos pos, BlockState state, int box) {
        BlockStateModel base = model(state);
        Map<@Nullable ChunkSectionLayer, Map<@Nullable Direction, List<BakedQuad>>> groups = new java.util.LinkedHashMap<>();
        for (Cell c : cell(level, pos, state, box))
            groups.computeIfAbsent(c.layer(), k -> new java.util.HashMap<>()).computeIfAbsent(c.cull(), k -> new ArrayList<>()).add(lit(c));
        List<BlockStateModelPart> out = new ArrayList<>();
        for (Map.Entry<@Nullable ChunkSectionLayer, Map<@Nullable Direction, List<BakedQuad>>> e : groups.entrySet())
            out.add(new Part(base, e.getValue(), e.getKey()));
        return out;
    }

    /^* Self-test: the sprite the chips of the block at {@code pos} use (what the particle engine asks the model). ^/
    public static String chipSprite(BlockAndTintGetter level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
//? if >=26.1 {
        return model(state).particleMaterial(level, pos, state).sprite().contents().name().toString();
//?} else {
        /^return model(state).particleIcon(level, pos, state).contents().name().toString();
^///?}
    }

    /^* Self-test: the quads the model hands the renderer at {@code pos} against the quads the cell rule builds ({-1, -1} where the cell is whole). ^/
    public static int[] quadCounts(BlockAndTintGetter level, BlockPos pos) {
        int box = ChoppedCells.box(pos);
        if (box == Cut.WHOLE) return new int[] {-1, -1};
        BlockState state = level.getBlockState(pos);
        List<BlockStateModelPart> parts = new ArrayList<>();
        model(state).collectParts(level, pos, state, RandomSource.create(42L), parts);
        int viaModel = 0;
        for (BlockStateModelPart part : parts) {
            for (Direction side : new Direction[] {null, Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST})
                viaModel += part.getQuads(side).size();
        }
        return new int[] {viaModel, cell(level, pos, state, box).size()};
    }

    /^* The log's model, which at a chopped cell draws the core. ^/
    private static final class Chopped extends net.neoforged.neoforge.client.model.DelegateBlockStateModel {
        Chopped(BlockStateModel wrapped) {
            super(wrapped);
        }

        @Override
        public void collectParts(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, List<BlockStateModelPart> parts) {
            int box = ChoppedCells.box(pos);
            if (box == Cut.WHOLE || isEmpty(level)) {
                super.collectParts(level, pos, state, random, parts);
                return;
            }
            ChoppedCells.drew();
            parts.addAll(parts(level, pos, state, box));
        }

        // the chips of a cut cell are the stripped wood it shows
        @Override
//? if >=26.1 {
        public net.minecraft.client.resources.model.sprite.Material.Baked particleMaterial(BlockAndTintGetter level, BlockPos pos, BlockState state) {
            BlockState strip = ChoppedCells.box(pos) == Cut.WHOLE ? null : stripped(state);
            return strip == null ? super.particleMaterial(level, pos, state) : model(strip).particleMaterial();
        }
//?} else {
        /^public TextureAtlasSprite particleIcon(BlockAndTintGetter level, BlockPos pos, BlockState state) {
            BlockState strip = ChoppedCells.box(pos) == Cut.WHOLE ? null : stripped(state);
            return strip == null ? super.particleIcon(level, pos, state) : model(strip).particleIcon();
        }
^///?}
    }

    // items and display entities draw the model with an empty world at zero: always the whole log
    private static boolean isEmpty(BlockAndTintGetter level) {
//? if >=26.1 {
        return level == BlockAndTintGetter.EMPTY;
//?} else {
        /^return level instanceof net.minecraft.world.level.EmptyBlockAndTintGetter;
^///?}
    }
*///?}
//? if forge {
    /*private static final ModelProperty<List<Cell>> CELLS = new ModelProperty<>();
    private static final ModelProperty<BlockState> STRIPPED = new ModelProperty<>();
    private static final ModelProperty<ChunkSectionLayer> OWN = new ModelProperty<>();

    /^* Both light channels rise to this much when a quad is lit by the hollow (a quad only knows one emission, no sky/block pair). ^/
    private static int emission(int light) {
        return Math.max(light >> 4 & 15, light >> 20 & 15);
    }

    /^* {@code c}'s quad for Forge: the hollow's light as emission (flat lighting where the quad carries the flag). Forge has no baked vertex colour: a neighbour's biome tint is lost. ^/
    private static BakedQuad lit(Cell c) {
        BakedQuad q = c.quad();
        boolean hollow = c.light() >= 0;
//? if >=26.1 {
        BakedQuad.MaterialInfo m = q.materialInfo();
        int emission = hollow ? Math.max(emission(c.light()), m.lightEmission()) : m.lightEmission();
//? if >=26.3 {
        BakedQuad.MaterialInfo info = new BakedQuad.MaterialInfo(m.sprite(), m.layer(), m.itemRenderType(), m.itemGlintRenderType(), m.itemGlintSpecialRenderType(),
            m.tintIndex(), m.shadeDirectionOverride(), emission);
//?} else {
        /^BakedQuad.MaterialInfo info = new BakedQuad.MaterialInfo(m.sprite(), m.layer(), m.itemRenderType(), m.tintIndex(), m.shade(), emission);
^///?}
        return new BakedQuad(q.position0(), q.position1(), q.position2(), q.position3(), q.packedUV0(), q.packedUV1(), q.packedUV2(), q.packedUV3(),
            q.direction(), info);
//?} else {
        /^int emission = hollow ? Math.max(emission(c.light()), q.lightEmission()) : q.lightEmission();
        return new BakedQuad(q.position0(), q.position1(), q.position2(), q.position3(), q.packedUV0(), q.packedUV1(), q.packedUV2(), q.packedUV3(),
            q.tintIndex(), q.direction(), q.sprite(), q.shade(), emission, !hollow && q.ambientOcclusion());
^///?}
    }

    /^* One render layer's quads of a cut cell, by the direction that culls them (null: never). ^/
    private static final class Part implements BlockStateModelPart {
        private final BlockStateModel base;
        private final Map<@Nullable Direction, List<BakedQuad>> quads;
        private final @Nullable ChunkSectionLayer layer;

        Part(BlockStateModel base, Map<@Nullable Direction, List<BakedQuad>> quads, @Nullable ChunkSectionLayer layer) {
            this.base = base;
            this.quads = quads;
            this.layer = layer;
        }

        @Override
        public List<BakedQuad> getQuads(@Nullable Direction direction) {
            return quads.getOrDefault(direction, List.of());
        }

//? if >=26.1 {
        // no per-quad flag on 26.x: the whole cell is lit flat
        @Override
        public boolean useAmbientOcclusion() {
            return false;
        }

        @Override
        public net.minecraft.client.resources.model.sprite.Material.Baked particleMaterial() {
            return base.particleMaterial();
        }

        @Override
        public int materialFlags() {
            int flags = 0;
            for (List<BakedQuad> list : quads.values()) for (BakedQuad q : list) flags |= q.materialInfo().flags();
            return flags;
        }
//?} else {
        /^@Override
        public boolean useAmbientOcclusion() {
            return true;
        }

        @Override
        public TextureAtlasSprite particleIcon() {
            return base.particleIcon();
        }

        @Override
        public @Nullable ChunkSectionLayer layer() {
            return layer;
        }
^///?}
    }

    /^* A cut cell's quads (the layer filter is Forge 1.21.11's: null takes all), one part per render layer. ^/
    private static List<BlockStateModelPart> parts(BlockStateModel base, List<Cell> cells, @Nullable ChunkSectionLayer only, @Nullable ChunkSectionLayer own) {
        Map<@Nullable ChunkSectionLayer, Map<@Nullable Direction, List<BakedQuad>>> groups = new java.util.LinkedHashMap<>();
        for (Cell c : cells) {
            if (only != null && (c.layer() == null ? own : c.layer()) != only) continue;
            groups.computeIfAbsent(c.layer(), k -> new java.util.HashMap<>()).computeIfAbsent(c.cull(), k -> new ArrayList<>()).add(lit(c));
        }
        List<BlockStateModelPart> out = new ArrayList<>();
        for (Map.Entry<@Nullable ChunkSectionLayer, Map<@Nullable Direction, List<BakedQuad>>> e : groups.entrySet())
            out.add(new Part(base, e.getValue(), e.getKey()));
        return out;
    }

//? if >=26.1 {
    /^* The sprite of the stripped wood the chips of a cut cell at {@code pos} show (Forge 26.x, where the particle path never sees our model data), else null. ^/
    public static @Nullable TextureAtlasSprite chipsAt(BlockState state, BlockPos pos) {
        if (ChoppedCells.box(pos) == Cut.WHOLE) return null;
        BlockState strip = stripped(state);
        return strip == null ? null : model(strip).particleMaterial().sprite();
    }

//?}
    /^* Self-test: the sprite the chips of the block at {@code pos} use (what the particle engine asks the model). ^/
    public static String chipSprite(BlockAndTintGetter level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        BlockStateModel m = model(state);
//? if >=26.4.1 {
        /^return m.particleMaterial(level, pos, state).sprite().contents().name().toString();
^///?} else if >=26.1 {
        return m.particleMaterial(m.getModelData(level, pos, state, ModelData.EMPTY)).sprite().contents().name().toString();
//?} else {
        /^return m.particleIcon(m.getModelData(level, pos, state, ModelData.EMPTY)).contents().name().toString();
^///?}
    }

    /^* Self-test: the quads the model hands the renderer at {@code pos} against the quads the cell rule builds ({-1, -1} where the cell is whole). ^/
    public static int[] quadCounts(BlockAndTintGetter level, BlockPos pos) {
        int box = ChoppedCells.box(pos);
        if (box == Cut.WHOLE) return new int[] {-1, -1};
        BlockState state = level.getBlockState(pos);
        BlockStateModel m = model(state);
        List<BlockStateModelPart> parts = new ArrayList<>();
//? if >=26.4.1 {
        /^m.collectParts(level, pos, state, RandomSource.create(42L), parts);
^///?} else if >=26.1 {
        m.collectParts(RandomSource.create(42L), parts, m.getModelData(level, pos, state, ModelData.EMPTY));
//?} else {
        /^ModelData data = m.getModelData(level, pos, state, ModelData.EMPTY);
        for (ChunkSectionLayer layer : m.getRenderTypes(state, RandomSource.create(42L), data)) m.collectParts(RandomSource.create(42L), parts, data, layer);
^///?}
        int viaModel = 0;
        for (BlockStateModelPart part : parts) {
            for (Direction side : new Direction[] {null, Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST})
                viaModel += part.getQuads(side).size();
        }
        return new int[] {viaModel, cell(level, pos, state, box).size()};
    }

    /^* The log's model, which at a chopped cell draws the core: {@code getModelData} (the one hook that sees the level) builds the cell's quads, the collect calls hand them out. ^/
    private static final class Chopped implements BlockStateModel {
        private final BlockStateModel wrapped;

        Chopped(BlockStateModel wrapped) {
            this.wrapped = wrapped;
        }

//? if <26.4.1 {
        @Override
        public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
            data = wrapped.getModelData(level, pos, state, data);
            int box = ChoppedCells.box(pos);
            if (box == Cut.WHOLE || isEmpty(level)) return data;
            ChoppedCells.drew();
            BlockState strip = stripped(state);
            ModelData.Builder out = data.derive().with(CELLS, cell(level, pos, state, box));
            if (strip != null) out.with(STRIPPED, strip);
//? if <26.1 {
            /^for (ChunkSectionLayer layer : wrapped.getRenderTypes(state, RandomSource.create(42L), data)) {
                out.with(OWN, layer);
                break;
            }
^///?}
            return out.build();
        }
//?}

        @Override
        public void collectParts(RandomSource random, List<BlockStateModelPart> output) {
            wrapped.collectParts(random, output);
        }

//? if >=26.4.1 {
        /^// Forge 68 dropped the model data hook: the model sees the level itself
        @Override
        public void collectParts(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, List<BlockStateModelPart> output) {
            int box = ChoppedCells.box(pos);
            if (box == Cut.WHOLE || isEmpty(level)) {
                wrapped.collectParts(level, pos, state, random, output);
                return;
            }
            ChoppedCells.drew();
            output.addAll(parts(wrapped, cell(level, pos, state, box), null, null));
        }

        @Override
        public net.minecraft.client.resources.model.sprite.Material.Baked particleMaterial() {
            return wrapped.particleMaterial();
        }

        @Override
        public net.minecraft.client.resources.model.sprite.Material.Baked particleMaterial(BlockAndTintGetter level, BlockPos pos, BlockState state) {
            BlockState strip = ChoppedCells.box(pos) == Cut.WHOLE ? null : stripped(state);
            return strip == null ? wrapped.particleMaterial(level, pos, state) : model(strip).particleMaterial();
        }

        @Override
        public int materialFlags() {
            return wrapped.materialFlags();
        }
^///?} else if >=26.1 {
        @Override
        public void collectParts(RandomSource random, List<BlockStateModelPart> output, ModelData data) {
            List<Cell> cells = data == null ? null : data.get(CELLS);
            if (cells == null) wrapped.collectParts(random, output, data);
            else output.addAll(parts(wrapped, cells, null, null));
        }

        @Override
        public net.minecraft.client.resources.model.sprite.Material.Baked particleMaterial() {
            return wrapped.particleMaterial();
        }

        @Override
        public net.minecraft.client.resources.model.sprite.Material.Baked particleMaterial(ModelData data) {
            BlockState strip = data == null ? null : data.get(STRIPPED);
            return strip == null ? wrapped.particleMaterial(data) : model(strip).particleMaterial();
        }

        @Override
        public int materialFlags() {
            return wrapped.materialFlags();
        }
//?} else {
        /^@Override
        public java.util.Collection<ChunkSectionLayer> getRenderTypes(BlockState state, RandomSource random, ModelData data) {
            List<Cell> cells = data == null ? null : data.get(CELLS);
            java.util.Collection<ChunkSectionLayer> own = wrapped.getRenderTypes(state, random, data);
            if (cells == null) return own;
            java.util.Set<ChunkSectionLayer> out = new java.util.LinkedHashSet<>(own);
            for (Cell c : cells) if (c.layer() != null) out.add(c.layer());
            return out;
        }

        @Override
        public void collectParts(RandomSource random, List<BlockStateModelPart> output, ModelData data, @Nullable ChunkSectionLayer renderType) {
            List<Cell> cells = data == null ? null : data.get(CELLS);
            if (cells == null) wrapped.collectParts(random, output, data, renderType);
            else output.addAll(parts(wrapped, cells, renderType, data.get(OWN)));
        }

        @Override
        public TextureAtlasSprite particleIcon() {
            return wrapped.particleIcon();
        }

        @Override
        public TextureAtlasSprite particleIcon(ModelData data) {
            BlockState strip = data == null ? null : data.get(STRIPPED);
            return strip == null ? wrapped.particleIcon(data) : model(strip).particleIcon();
        }
^///?}
    }

    // items and display entities draw the model with an empty world at zero: always the whole log
    private static boolean isEmpty(BlockAndTintGetter level) {
//? if >=26.1 {
        return level == BlockAndTintGetter.EMPTY;
//?} else {
        /^return level instanceof net.minecraft.world.level.EmptyBlockAndTintGetter;
^///?}
    }
*///?}
}
//?} else if fabric {
/*import io.github.profetgit.vanillatimber.core.Cut;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelModifier;
import net.fabricmc.fabric.api.renderer.v1.RendererAccess;
import net.fabricmc.fabric.api.renderer.v1.material.BlendMode;
import net.fabricmc.fabric.api.renderer.v1.material.RenderMaterial;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.renderer.v1.model.ForwardingBakedModel;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HugeMushroomBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.Property;
import org.jetbrains.annotations.Nullable;

/^*
 * Chop mode's shrinking logs (PRD 5.13) on Fabric 1.21.1 and 1.20.1 (also the Quilt jars): a log's baked model is wrapped
 * through Fabric API's model loading, and at a cell the server said is cut ({@link ChoppedCells}) the wrapper emits the
 * cell's quads through the Renderer API: the stripped log's own faces cropped to the box, plus the neighbours' faces at the
 * cell boundary that culling took away. Same rules as the class for 1.21.11+/26.x. Light: a quad the cell moved into the
 * hollow gets the hollow's light as its vertex lightmap on a material without ambient occlusion. Needs a Renderer API
 * implementation (Indigo ships with Fabric API; Sodium has its own).
 ^/
public final class ChopModels {
    private static final Direction[] DIRS = Direction.values();
    private static final Map<BlockState, Skin> SKINS = new ConcurrentHashMap<>();
    private static final ThreadLocal<Boolean> CRACK = ThreadLocal.withInitial(() -> false);
    private static volatile Object skinsFor;

    private ChopModels() {}

    public static void register() {
        ModelLoadingPlugin.register(ctx -> ctx.modifyModelAfterBake().register(ModelModifier.WRAP_PHASE, (model, c) -> {
//? if >=1.21 {
            if (model == null || c.topLevelId() == null) return model;
            String id = c.topLevelId().toString();
//?} else {
            /^if (model == null) return model;
            String id = c.id().toString();
^///?}
            int hash = id.indexOf('#');
            if (hash < 0 || id.endsWith("#inventory")) return model;
            ResourceLocation block = ResourceLocation.tryParse(id.substring(0, hash));
            Block b = block == null ? null : BuiltInRegistries.BLOCK.getOptional(block).orElse(null);
            return b != null && trunk(b) ? new Chopped(model) : model;
        }));
    }

    /^* The breaking overlay is being drawn on this thread: a cut cell then emits only its core, so the crack sits on what is drawn. ^/
    public static void cracking(boolean on) {
        CRACK.set(on);
    }

    // tags aren't bound when the models bake, so the wrapper goes on everything log-shaped; a cell the server hasn't chopped is untouched
    private static boolean trunk(Block block) {
        if (block instanceof RotatedPillarBlock || block instanceof HugeMushroomBlock) return true;
        String path = BuiltInRegistries.BLOCK.getKey(block).getPath();
        return path.contains("log") || path.contains("wood") || path.contains("stem") || path.contains("hyphae") || path.contains("trunk");
    }

    private static Direction.Axis axisOf(BlockState state) {
        return state.getOptionalValue(BlockStateProperties.AXIS).orElse(Direction.Axis.Y);
    }

    private static BakedModel model(BlockState state) {
        return Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
    }

    // ---- the core's faces: the stripped log's quads, one per direction ----

    private record Skin(BakedQuad[] faces) {}

    private static BlockState allFaces(BlockState state) {
        for (Property<?> p : state.getProperties()) {
            if (p instanceof BooleanProperty b && switch (p.getName()) {
                case "north", "east", "south", "west", "up", "down" -> true;
                default -> false;
            }) state = state.setValue(b, true);
        }
        return state;
    }

    private static @Nullable BlockState stripped(BlockState state) {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (id.getPath().startsWith("stripped_")) return null;
        Block block = BuiltInRegistries.BLOCK.getOptional(id.withPath("stripped_" + id.getPath())).orElse(null);
        if (block == null) return null;
        BlockState out = block.defaultBlockState();
        for (Property<?> p : state.getProperties()) out = copy(state, out, p);
        return out;
    }

    private static <T extends Comparable<T>> BlockState copy(BlockState from, BlockState to, Property<T> p) {
        return to.hasProperty(p) ? to.setValue(p, from.getValue(p)) : to;
    }

    private static BakedQuad[] faces(BlockState state) {
        BakedModel m = model(state);
        BakedQuad[] out = new BakedQuad[6];
        for (Direction d : DIRS) {
            List<BakedQuad> list = m.getQuads(state, d, RandomSource.create(42L));
            if (!list.isEmpty()) out[d.ordinal()] = list.get(0);
            else for (BakedQuad q : m.getQuads(state, null, RandomSource.create(42L))) if (q.getDirection() == d) out[d.ordinal()] = q;
        }
        return out;
    }

    private static Skin skin(BlockState state) {
        Object set = Minecraft.getInstance().getModelManager().getMissingModel();
        if (skinsFor != set) {
            SKINS.clear();
            skinsFor = set;
        }
        return SKINS.computeIfAbsent(state, ChopModels::buildSkin);
    }

    private static Skin buildSkin(BlockState state) {
        Direction.Axis axis = axisOf(state);
        BakedQuad[] own = faces(allFaces(state));
        BlockState strip = stripped(state);
        BakedQuad[] theirs = strip == null ? new BakedQuad[6] : faces(allFaces(strip));
        BakedQuad end = own[Direction.get(Direction.AxisDirection.POSITIVE, axis).ordinal()];
        if (end == null) end = own[Direction.get(Direction.AxisDirection.NEGATIVE, axis).ordinal()];
        BakedQuad[] out = new BakedQuad[6];
        for (Direction d : DIRS) {
            BakedQuad q = theirs[d.ordinal()];
            if (q == null) {
                q = own[d.ordinal()];
                if (q != null && end != null && d.getAxis() != axis) q = resprite(q, end.getSprite());
            }
            out[d.ordinal()] = q;
        }
        return new Skin(out);
    }

    // ---- quad surgery: 8 ints per vertex, position 0-2, colour 3, uv 4-5, light 6 ----

    private static float pos(BakedQuad q, int i, int a) {
        return Float.intBitsToFloat(q.getVertices()[i * 8 + a]);
    }

    private static float u(BakedQuad q, int i) {
        return Float.intBitsToFloat(q.getVertices()[i * 8 + 4]);
    }

    private static float v(BakedQuad q, int i) {
        return Float.intBitsToFloat(q.getVertices()[i * 8 + 5]);
    }

    private static BakedQuad make(BakedQuad q, float[] pos, float[] uv, TextureAtlasSprite sprite, int tint) {
        int[] vs = q.getVertices().clone();
        for (int i = 0; i < 4; i++) {
            for (int a = 0; a < 3; a++) vs[i * 8 + a] = Float.floatToRawIntBits(pos[i * 3 + a]);
            vs[i * 8 + 4] = Float.floatToRawIntBits(uv[i * 2]);
            vs[i * 8 + 5] = Float.floatToRawIntBits(uv[i * 2 + 1]);
        }
        return new BakedQuad(vs, tint, q.getDirection(), sprite, q.isShade());
    }

    private static float[] positions(BakedQuad q) {
        float[] out = new float[12];
        for (int i = 0; i < 4; i++) for (int a = 0; a < 3; a++) out[i * 3 + a] = pos(q, i, a);
        return out;
    }

    /^* The same quad showing {@code sprite}'s whole texture where it showed its own sprite's. ^/
    private static BakedQuad resprite(BakedQuad q, TextureAtlasSprite sprite) {
        TextureAtlasSprite old = q.getSprite();
        float[] uv = new float[8];
        for (int i = 0; i < 4; i++) {
            float nu = (u(q, i) - old.getU0()) / (old.getU1() - old.getU0());
            float nv = (v(q, i) - old.getV0()) / (old.getV1() - old.getV0());
            uv[i * 2] = sprite.getU0() + nu * (sprite.getU1() - sprite.getU0());
            uv[i * 2 + 1] = sprite.getV0() + nv * (sprite.getV1() - sprite.getV0());
        }
        return make(q, positions(q), uv, sprite, q.getTintIndex());
    }

    /^*
     * A full face of a log cropped to {@code box} ({@link Cut}): the face moves to the box's bound on its own axis and
     * loses what lies outside the box on the other two. The UVs follow the positions, so the texture is cropped, never
     * scaled.
     ^/
    static BakedQuad crop(BakedQuad q, int box) {
        Direction d = q.getDirection();
        int plane = d.getAxis().ordinal();
        float[] e1 = {pos(q, 1, 0) - pos(q, 0, 0), pos(q, 1, 1) - pos(q, 0, 1), pos(q, 1, 2) - pos(q, 0, 2)};
        float[] e2 = {pos(q, 3, 0) - pos(q, 0, 0), pos(q, 3, 1) - pos(q, 0, 1), pos(q, 3, 2) - pos(q, 0, 2)};
        float l1 = e1[0] * e1[0] + e1[1] * e1[1] + e1[2] * e1[2], l2 = e2[0] * e2[0] + e2[1] * e2[1] + e2[2] * e2[2];
        float u0 = u(q, 0), v0 = v(q, 0), du1 = u(q, 1) - u0, dv1 = v(q, 1) - v0, du2 = u(q, 3) - u0, dv2 = v(q, 3) - v0;
        float[] out = new float[12];
        float[] uv = new float[8];
        for (int i = 0; i < 4; i++) {
            float[] n = new float[3];
            for (int a = 0; a < 3; a++) {
                float lo = Cut.lo(box, a) / 16f, hi = Cut.hi(box, a) / 16f;
                if (a == plane) n[a] = d.getAxisDirection() == Direction.AxisDirection.POSITIVE ? hi : lo;
                else n[a] = pos(q, i, a) < 0.5f ? lo : hi;
            }
            float dx = n[0] - pos(q, 0, 0), dy = n[1] - pos(q, 0, 1), dz = n[2] - pos(q, 0, 2);
            float s = (dx * e1[0] + dy * e1[1] + dz * e1[2]) / l1, t = (dx * e2[0] + dy * e2[1] + dz * e2[2]) / l2;
            for (int a = 0; a < 3; a++) out[i * 3 + a] = n[a];
            uv[i * 2] = u0 + s * du1 + t * du2;
            uv[i * 2 + 1] = v0 + s * dv1 + t * dv2;
        }
        return make(q, out, uv, q.getSprite(), q.getTintIndex());
    }

    /^* {@code q} moved one block toward {@code by}, its tint index dropped: the log's model has no tint, the cell's colour is a vertex colour. ^/
    private static BakedQuad moved(BakedQuad q, Direction by) {
        float[] p = positions(q);
        for (int i = 0; i < 4; i++) {
            p[i * 3] += by.getStepX();
            p[i * 3 + 1] += by.getStepY();
            p[i * 3 + 2] += by.getStepZ();
        }
        float[] uv = new float[8];
        for (int i = 0; i < 4; i++) {
            uv[i * 2] = u(q, i);
            uv[i * 2 + 1] = v(q, i);
        }
        return make(q, p, uv, q.getSprite(), -1);
    }

    // ---- the cell's quads ----

    /^* One quad of a cut cell: the direction it is culled by (null: never), its light inside the hollow (-1: sampled as usual), a vertex colour (-1: none), the blend mode of the block it came from (null: the log's), whether it is the box's own face. ^/
    private record Cell(BakedQuad quad, @Nullable Direction cull, int light, int color, @Nullable BlendMode blend, boolean core) {
        Cell(BakedQuad quad, @Nullable Direction cull, int light) {
            this(quad, cull, light, -1, null, true);
        }
    }

    /^*
     * What the neighbour in {@code d} shows toward the cell, moved onto the cell's boundary: the face the culling took away.
     * A tinted face (grass, foliage, water) keeps its biome colour as a vertex colour, because the log's model has no tint.
     ^/
    private static void closing(BlockAndTintGetter level, BlockPos pos, Direction d, int light, List<Cell> out) {
        BlockPos np = pos.relative(d);
        BlockState n = level.getBlockState(np);
        if (n.getRenderShape() != RenderShape.MODEL) return;
        BlendMode blend = BlendMode.fromRenderLayer(ItemBlockRenderTypes.getChunkRenderType(n));
        for (BakedQuad q : model(n).getQuads(n, d.getOpposite(), RandomSource.create(42L))) {
            int tint = q.getTintIndex();
            int col = tint >= 0 ? Minecraft.getInstance().getBlockColors().getColor(n, level, np, tint) : -1;
            out.add(new Cell(moved(q, d), null, light, col, blend, false));
        }
    }

    /^*
     * The light inside a cut cell's hollow, for the faces of the blocks around it that now look into it: those blocks
     * are solid, so the renderer's own sample (the cell beyond) is dark. The brightest block and sky light found past
     * the cut, in the four directions and above and below, lights them.
     ^/
    private static int cavityLight(BlockAndTintGetter level, BlockPos pos) {
        int bl = 0, sk = 0;
        for (Direction d : DIRS) {
            BlockPos.MutableBlockPos m = pos.mutable().move(d);
            for (int i = 0; i < 6 && ChoppedCells.box(m) != Cut.WHOLE; i++) m.move(d);
            bl = Math.max(bl, level.getBrightness(LightLayer.BLOCK, m));
            sk = Math.max(sk, level.getBrightness(LightLayer.SKY, m));
        }
        return LightTexture.pack(bl, sk);
    }

    /^*
     * The hollow's light at a point in a cut cell, or right above or below one (a chip born at the cut's edge flies into
     * the log there and still shows), else -1.
     ^/
    public static int hollowLight(BlockAndTintGetter level, double x, double y, double z) {
        if (!ChoppedCells.any()) return -1;
        BlockPos pos = BlockPos.containing(x, y, z);
        for (BlockPos cell : new BlockPos[] {pos, pos.below(), pos.above()})
            if (ChoppedCells.box(cell) != Cut.WHOLE) return cavityLight(level, cell);
        return -1;
    }

    /^* The stripped wood the chips of a cut cell at {@code pos} show (the vanilla particle never asks the model for a position), else null. ^/
    public static @Nullable TextureAtlasSprite chipsAt(BlockState state, BlockPos pos) {
        if (ChoppedCells.box(pos) == Cut.WHOLE) return null;
        BlockState strip = stripped(state);
        return strip == null ? null : model(strip).getParticleIcon();
    }

    /^*
     * A cut cell's quads. Per face: the neighbour's face toward the cell where the box leaves the boundary open (unless the
     * neighbour is cut too: it draws its own box), then the box's own face, culled like a full face when it lies on the
     * boundary, left out where it meets the neighbour's box face to face (inside one layer), always drawn otherwise.
     ^/
    private static List<Cell> cell(BlockAndTintGetter level, BlockPos pos, BlockState state, int box) {
        Skin skin = skin(state);
        List<Cell> out = new ArrayList<>();
        boolean empty = Cut.empty(box);
        int cavity = -1;
        for (Direction d : DIRS) {
            int axis = d.getAxis().ordinal();
            boolean up = d.getAxisDirection() == Direction.AxisDirection.POSITIVE;
            int next = ChoppedCells.box(pos.relative(d));
            boolean nextCut = next != Cut.WHOLE;
            if (!nextCut && !Cut.covers(box, axis, up)) {
                if (cavity < 0) cavity = cavityLight(level, pos);
                closing(level, pos, d, cavity, out);
            }
            if (empty) continue;
            BakedQuad q = skin.faces()[d.ordinal()];
            if (q == null) continue;
            Direction cull = null;
            if (Cut.touches(box, axis, up)) {
                if (nextCut && (up ? Cut.meets(box, next, axis) : Cut.meets(next, box, axis))) continue;
                if (!nextCut) cull = d;
            }
            int own = -1;
            if (!Cut.touches(box, axis, up) || nextCut) {
                if (cavity < 0) cavity = cavityLight(level, pos);
                own = cavity;
            }
            out.add(new Cell(crop(q, box), cull, own));
        }
        return out;
    }

    private static void emit(QuadEmitter e, Cell c) {
        RenderMaterial material = RendererAccess.INSTANCE.getRenderer().materialFinder()
            .blendMode(c.blend() == null ? BlendMode.DEFAULT : c.blend())
            .ambientOcclusion(c.light() >= 0 ? TriState.FALSE : TriState.DEFAULT)
            .find();
        e.fromVanilla(c.quad(), material, c.cull());
        if (c.color() != -1) for (int i = 0; i < 4; i++) e.color(i, 0xFF000000 | c.color());
        if (c.light() >= 0) for (int i = 0; i < 4; i++) e.lightmap(i, c.light());
        e.emit();
    }

    /^* Self-test: the sprite the chips of the block at {@code pos} use (the cut cell's stripped wood, else the log's own). ^/
    public static String chipSprite(BlockAndTintGetter level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        TextureAtlasSprite chips = chipsAt(state, pos);
        return (chips != null ? chips : model(state).getParticleIcon()).contents().name().toString();
    }

    /^* Self-test: the widest horizontal span (in blocks) of the core's quads the model hands out at a cut cell, -1 where the cell is whole. ^/
    public static float coreSpan(BlockAndTintGetter level, BlockPos pos) {
        int box = ChoppedCells.box(pos);
        if (box == Cut.WHOLE) return -1f;
        float span = 0f;
        for (Cell c : cell(level, pos, level.getBlockState(pos), box)) {
            if (!c.core()) continue;
            for (int a = 0; a < 3; a += 2) {
                float lo = 9f, hi = -9f;
                for (int i = 0; i < 4; i++) {
                    lo = Math.min(lo, pos(c.quad(), i, a));
                    hi = Math.max(hi, pos(c.quad(), i, a));
                }
                span = Math.max(span, hi - lo);
            }
        }
        return span;
    }

    /^* Self-test: a quad of a cut cell: face, cull side, sprite, position box and where its texture coordinates sit inside that sprite (0..1 = on the tile). ^/
    private static String describe(BakedQuad q, @Nullable Direction cull, boolean core) {
        TextureAtlasSprite sp = q.getSprite();
        float pu0 = 9, pu1 = -9, pv0 = 9, pv1 = -9;
        float[] lo = {9, 9, 9}, hi = {-9, -9, -9};
        for (int i = 0; i < 4; i++) {
            float su = (u(q, i) - sp.getU0()) / (sp.getU1() - sp.getU0()), sv = (v(q, i) - sp.getV0()) / (sp.getV1() - sp.getV0());
            pu0 = Math.min(pu0, su);
            pu1 = Math.max(pu1, su);
            pv0 = Math.min(pv0, sv);
            pv1 = Math.max(pv1, sv);
            for (int a = 0; a < 3; a++) {
                lo[a] = Math.min(lo[a], pos(q, i, a));
                hi[a] = Math.max(hi[a], pos(q, i, a));
            }
        }
        return String.format(java.util.Locale.ROOT, "%s %s cull=%s %s pos[%.2f-%.2f,%.2f-%.2f,%.2f-%.2f] uv[%.2f-%.2f,%.2f-%.2f]",
            core ? "core" : "close", q.getDirection(), cull, sp.contents().name().getPath(), lo[0], hi[0], lo[1], hi[1], lo[2], hi[2], pu0, pu1, pv0, pv1);
    }

    /^* The breaking crack's model at a cut cell: only the core's faces, by cull side; null when the cell is whole. ^/
    public static @Nullable BakedModel crackModel(BlockAndTintGetter level, BakedModel model, BlockState state, BlockPos pos) {
        int box = ChoppedCells.box(pos);
        if (box == Cut.WHOLE || !(model instanceof Chopped)) return null;
        if ("false".equals(System.getProperty("vanilla_timber.crackfix"))) return null; // test switch: films the old crack
        Map<Direction, List<BakedQuad>> sides = new java.util.HashMap<>();
        List<BakedQuad> free = new ArrayList<>();
        for (Cell c : cell(level, pos, state, box)) {
            if (!c.core()) continue;
            if (c.cull() == null) free.add(c.quad());
            else sides.computeIfAbsent(c.cull(), k -> new ArrayList<>()).add(c.quad());
        }
        return new ForwardingBakedModel() {
            {
                this.wrapped = model;
            }

            @Override
            public boolean isVanillaAdapter() {
                return true;
            }

            @Override
            public List<BakedQuad> getQuads(@Nullable BlockState s, @Nullable Direction side, RandomSource random) {
                return side == null ? free : sides.getOrDefault(side, List.of());
            }
        };
    }

    /^* Self-test: every quad a cut cell hands out. ^/
    public static List<String> dumpCell(BlockAndTintGetter level, BlockPos pos) {
        List<String> out = new ArrayList<>();
        int box = ChoppedCells.box(pos);
        if (box == Cut.WHOLE) return out;
        for (Cell c : cell(level, pos, level.getBlockState(pos), box)) out.add(describe(c.quad(), c.cull(), c.core()));
        return out;
    }

    /^* One of a cut cell's quads as Sodium 0.5 writes it: the quad, its cull side (null: never culled), its layer, and per-vertex ABGR colour, shade and light. ^/
    public interface SodiumSink {
        void quad(BakedQuad quad, @Nullable Direction cull, RenderType layer, int[] abgr, float[] shade, int[] light);
    }

    /^*
     * Sodium 0.5 without Indium reads only {@code getQuads}, which has no position, so {@link Chopped#emitBlockQuads}
     * never runs and the cut log stays whole (CurseForge report 2026-12-05). Its block renderer asks this instead
     * ({@code mixin/compat/SodiumChopMixin}): false for a whole cell; else the cell's quads go to {@code sink}, lit as
     * {@link #emit} lights them (the hollow's light without AO, else the light beyond the face).
     ^/
    public static boolean sodiumCell(BakedModel model, BlockAndTintGetter level, BlockPos pos, BlockState state, SodiumSink sink) {
        if (!(model instanceof Chopped)) return false;
        int box = ChoppedCells.box(pos);
        if (box == Cut.WHOLE) return false;
        ChoppedCells.drew();
        RenderType own = ItemBlockRenderTypes.getChunkRenderType(state);
        int[] abgr = new int[4], light = new int[4];
        float[] shade = new float[4];
        for (Cell c : cell(level, pos, state, box)) {
            BakedQuad q = c.quad();
            RenderType layer = c.blend() == null || c.blend().blockRenderLayer == null ? own : c.blend().blockRenderLayer;
            int col = c.color() == -1 ? -1 : 0xFF000000 | (c.color() & 0xFF) << 16 | (c.color() & 0xFF00) | (c.color() >> 16 & 0xFF);
            int lm = c.light() >= 0 ? c.light() : net.minecraft.client.renderer.LevelRenderer.getLightColor(level, pos.relative(c.cull() != null ? c.cull() : q.getDirection()));
            java.util.Arrays.fill(abgr, col);
            java.util.Arrays.fill(shade, level.getShade(q.getDirection(), q.isShade()));
            java.util.Arrays.fill(light, lm);
            sink.quad(q, c.cull(), layer, abgr, shade, light);
        }
        return true;
    }

    /^* The log's model, which at a chopped cell draws the core. ^/
    private static final class Chopped extends ForwardingBakedModel {
        Chopped(BakedModel wrapped) {
            this.wrapped = wrapped;
        }

        // false sends the model through emitBlockQuads (a vanilla adapter's quads are read directly)
        @Override
        public boolean isVanillaAdapter() {
            return false;
        }

        @Override
        public void emitBlockQuads(BlockAndTintGetter level, BlockState state, BlockPos pos, Supplier<RandomSource> random, RenderContext context) {
            // items and display entities never come through here (the vanilla item and single-block paths read getQuads): always the whole log
            int box = ChoppedCells.box(pos);
            if (box == Cut.WHOLE) {
                super.emitBlockQuads(level, state, pos, random, context);
                return;
            }
            boolean crack = CRACK.get();
            if (!crack) ChoppedCells.drew();
            QuadEmitter emitter = context.getEmitter();
            for (Cell c : cell(level, pos, state, box)) if (!crack || c.core()) emit(emitter, c);
        }
    }
}
*///?} else if neoforge && <1.21.2 {
/*import io.github.profetgit.vanillatimber.core.Cut;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HugeMushroomBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import org.jetbrains.annotations.Nullable;

/^*
 * Chop mode's shrinking logs (PRD 5.13) on NeoForge 1.21.1: a log's baked model is wrapped. At a cell the server said is
 * cut ({@link ChoppedCells}) the wrapper's {@code getModelData} builds the cell's quads (it is the one hook that sees the
 * level and the position) and {@code getQuads} hands them out: the stripped log's own faces cropped to the box, plus the
 * neighbours' faces at the cell boundary that culling took away. Same rules as the Fabric class for 1.21.11+/26.x. Light:
 * a quad the cell moved into the hollow carries the hollow's light as its baked vertex light (NeoForge takes the brighter
 * of that and the sampled light) and uses flat lighting.
 ^/
public final class ChopModels {
    private static final Direction[] DIRS = Direction.values();
    private static final Map<BlockState, Skin> SKINS = new ConcurrentHashMap<>();
    private static final ModelProperty<Cells> CELLS = new ModelProperty<>();
    private static final ModelProperty<net.minecraft.client.renderer.texture.TextureAtlasSprite> CHIPS = new ModelProperty<>();
    private static volatile Object skinsFor;

    private ChopModels() {}

    public static void register(IEventBus modBus) {
        modBus.addListener((ModelEvent.ModifyBakingResult e) -> {
            Map<ModelResourceLocation, BakedModel> models = e.getModels();
            for (Block block : BuiltInRegistries.BLOCK) {
                if (!trunk(block)) continue;
                for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                    ModelResourceLocation id = BlockModelShaper.stateToModelLocation(state);
                    BakedModel m = models.get(id);
                    if (m != null) models.put(id, new Chopped(m));
                }
            }
        });
    }

    // tags aren't bound when the models bake, so the wrapper goes on everything log-shaped; a cell the server hasn't chopped is untouched
    private static boolean trunk(Block block) {
        if (block instanceof RotatedPillarBlock || block instanceof HugeMushroomBlock) return true;
        String path = BuiltInRegistries.BLOCK.getKey(block).getPath();
        return path.contains("log") || path.contains("wood") || path.contains("stem") || path.contains("hyphae") || path.contains("trunk");
    }

    private static Direction.Axis axisOf(BlockState state) {
        return state.getOptionalValue(BlockStateProperties.AXIS).orElse(Direction.Axis.Y);
    }

    private static BakedModel model(BlockState state) {
        return Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
    }

    // ---- the core's faces: the stripped log's quads, one per direction ----

    private record Skin(BakedQuad[] faces) {}

    private static BlockState allFaces(BlockState state) {
        for (Property<?> p : state.getProperties()) {
            if (p instanceof BooleanProperty b && switch (p.getName()) {
                case "north", "east", "south", "west", "up", "down" -> true;
                default -> false;
            }) state = state.setValue(b, true);
        }
        return state;
    }

    private static @Nullable BlockState stripped(BlockState state) {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (id.getPath().startsWith("stripped_")) return null;
        Block block = BuiltInRegistries.BLOCK.getOptional(id.withPath("stripped_" + id.getPath())).orElse(null);
        if (block == null) return null;
        BlockState out = block.defaultBlockState();
        for (Property<?> p : state.getProperties()) out = copy(state, out, p);
        return out;
    }

    private static <T extends Comparable<T>> BlockState copy(BlockState from, BlockState to, Property<T> p) {
        return to.hasProperty(p) ? to.setValue(p, from.getValue(p)) : to;
    }

    private static BakedQuad[] faces(BlockState state) {
        BakedModel m = model(state);
        BakedQuad[] out = new BakedQuad[6];
        for (Direction d : DIRS) {
            List<BakedQuad> list = m.getQuads(state, d, RandomSource.create(42L), ModelData.EMPTY, null);
            if (!list.isEmpty()) out[d.ordinal()] = list.get(0);
            else for (BakedQuad q : m.getQuads(state, null, RandomSource.create(42L), ModelData.EMPTY, null)) if (q.getDirection() == d) out[d.ordinal()] = q;
        }
        return out;
    }

    private static Skin skin(BlockState state) {
        Object set = Minecraft.getInstance().getModelManager().getMissingModel();
        if (skinsFor != set) {
            SKINS.clear();
            skinsFor = set;
        }
        return SKINS.computeIfAbsent(state, ChopModels::buildSkin);
    }

    private static Skin buildSkin(BlockState state) {
        Direction.Axis axis = axisOf(state);
        BakedQuad[] own = faces(allFaces(state));
        BlockState strip = stripped(state);
        BakedQuad[] theirs = strip == null ? new BakedQuad[6] : faces(allFaces(strip));
        BakedQuad end = own[Direction.get(Direction.AxisDirection.POSITIVE, axis).ordinal()];
        if (end == null) end = own[Direction.get(Direction.AxisDirection.NEGATIVE, axis).ordinal()];
        BakedQuad[] out = new BakedQuad[6];
        for (Direction d : DIRS) {
            BakedQuad q = theirs[d.ordinal()];
            if (q == null) {
                q = own[d.ordinal()];
                if (q != null && end != null && d.getAxis() != axis) q = resprite(q, end.getSprite());
            }
            out[d.ordinal()] = q;
        }
        return new Skin(out);
    }

    // ---- quad surgery: 8 ints per vertex, position 0-2, colour 3, uv 4-5, light 6 ----

    private static float pos(BakedQuad q, int i, int a) {
        return Float.intBitsToFloat(q.getVertices()[i * 8 + a]);
    }

    private static float u(BakedQuad q, int i) {
        return Float.intBitsToFloat(q.getVertices()[i * 8 + 4]);
    }

    private static float v(BakedQuad q, int i) {
        return Float.intBitsToFloat(q.getVertices()[i * 8 + 5]);
    }

    private static BakedQuad make(BakedQuad q, float[] pos, float[] uv, TextureAtlasSprite sprite, int tint) {
        int[] vs = q.getVertices().clone();
        for (int i = 0; i < 4; i++) {
            for (int a = 0; a < 3; a++) vs[i * 8 + a] = Float.floatToRawIntBits(pos[i * 3 + a]);
            vs[i * 8 + 4] = Float.floatToRawIntBits(uv[i * 2]);
            vs[i * 8 + 5] = Float.floatToRawIntBits(uv[i * 2 + 1]);
        }
        return new BakedQuad(vs, tint, q.getDirection(), sprite, q.isShade(), q.hasAmbientOcclusion());
    }

    private static float[] positions(BakedQuad q) {
        float[] out = new float[12];
        for (int i = 0; i < 4; i++) for (int a = 0; a < 3; a++) out[i * 3 + a] = pos(q, i, a);
        return out;
    }

    /^* The same quad showing {@code sprite}'s whole texture where it showed its own sprite's. ^/
    private static BakedQuad resprite(BakedQuad q, TextureAtlasSprite sprite) {
        TextureAtlasSprite old = q.getSprite();
        float[] uv = new float[8];
        for (int i = 0; i < 4; i++) {
            float nu = (u(q, i) - old.getU0()) / (old.getU1() - old.getU0());
            float nv = (v(q, i) - old.getV0()) / (old.getV1() - old.getV0());
            uv[i * 2] = sprite.getU0() + nu * (sprite.getU1() - sprite.getU0());
            uv[i * 2 + 1] = sprite.getV0() + nv * (sprite.getV1() - sprite.getV0());
        }
        return make(q, positions(q), uv, sprite, q.getTintIndex());
    }

    /^*
     * A full face of a log cropped to {@code box} ({@link Cut}): the face moves to the box's bound on its own axis and
     * loses what lies outside the box on the other two. The UVs follow the positions, so the texture is cropped, never
     * scaled.
     ^/
    static BakedQuad crop(BakedQuad q, int box) {
        Direction d = q.getDirection();
        int plane = d.getAxis().ordinal();
        float[] e1 = {pos(q, 1, 0) - pos(q, 0, 0), pos(q, 1, 1) - pos(q, 0, 1), pos(q, 1, 2) - pos(q, 0, 2)};
        float[] e2 = {pos(q, 3, 0) - pos(q, 0, 0), pos(q, 3, 1) - pos(q, 0, 1), pos(q, 3, 2) - pos(q, 0, 2)};
        float l1 = e1[0] * e1[0] + e1[1] * e1[1] + e1[2] * e1[2], l2 = e2[0] * e2[0] + e2[1] * e2[1] + e2[2] * e2[2];
        float u0 = u(q, 0), v0 = v(q, 0), du1 = u(q, 1) - u0, dv1 = v(q, 1) - v0, du2 = u(q, 3) - u0, dv2 = v(q, 3) - v0;
        float[] out = new float[12];
        float[] uv = new float[8];
        for (int i = 0; i < 4; i++) {
            float[] n = new float[3];
            for (int a = 0; a < 3; a++) {
                float lo = Cut.lo(box, a) / 16f, hi = Cut.hi(box, a) / 16f;
                if (a == plane) n[a] = d.getAxisDirection() == Direction.AxisDirection.POSITIVE ? hi : lo;
                else n[a] = pos(q, i, a) < 0.5f ? lo : hi;
            }
            float dx = n[0] - pos(q, 0, 0), dy = n[1] - pos(q, 0, 1), dz = n[2] - pos(q, 0, 2);
            float s = (dx * e1[0] + dy * e1[1] + dz * e1[2]) / l1, t = (dx * e2[0] + dy * e2[1] + dz * e2[2]) / l2;
            for (int a = 0; a < 3; a++) out[i * 3 + a] = n[a];
            uv[i * 2] = u0 + s * du1 + t * du2;
            uv[i * 2 + 1] = v0 + s * dv1 + t * dv2;
        }
        return make(q, out, uv, q.getSprite(), q.getTintIndex());
    }

    /^* {@code q} moved one block toward {@code by}, its tint baked into the vertex colour ({@code color} >= 0) as the log has no tint. ^/
    private static BakedQuad moved(BakedQuad q, Direction by, int color) {
        float[] p = positions(q);
        for (int i = 0; i < 4; i++) {
            p[i * 3] += by.getStepX();
            p[i * 3 + 1] += by.getStepY();
            p[i * 3 + 2] += by.getStepZ();
        }
        float[] uv = new float[8];
        for (int i = 0; i < 4; i++) {
            uv[i * 2] = u(q, i);
            uv[i * 2 + 1] = v(q, i);
        }
        BakedQuad out = make(q, p, uv, q.getSprite(), -1);
        if (color != -1) {
            int abgr = 0xFF000000 | (color & 0xFF) << 16 | (color >> 8 & 0xFF) << 8 | (color >> 16 & 0xFF);
            for (int i = 0; i < 4; i++) out.getVertices()[i * 8 + 3] = abgr;
        }
        return out;
    }

    /^* {@code q} lit at least by {@code light} (baked vertex light) and drawn with flat lighting. ^/
    private static BakedQuad lit(BakedQuad q, int light) {
        int[] vs = q.getVertices().clone();
        int bl = light & 0xFFFF, sl = light >>> 16;
        for (int i = 0; i < 4; i++) {
            int old = vs[i * 8 + 6];
            vs[i * 8 + 6] = Math.max(old & 0xFFFF, bl) | Math.max(old >>> 16, sl) << 16;
        }
        return new BakedQuad(vs, q.getTintIndex(), q.getDirection(), q.getSprite(), q.isShade(), false);
    }

    // ---- the cell's quads ----

    /^* One quad of a cut cell: the direction it is culled by (null: never), the layers it draws in, whether it is the box's own face. ^/
    private record Cell(BakedQuad quad, @Nullable Direction cull, ChunkRenderTypeSet types, boolean core) {}

    /^* Self-test: a quad of a cut cell: face, cull side, sprite, position box and where its texture coordinates sit inside that sprite (0..1 = on the tile). ^/
    private static String describe(BakedQuad q, @Nullable Direction cull, boolean core) {
        TextureAtlasSprite sp = q.getSprite();
        float pu0 = 9, pu1 = -9, pv0 = 9, pv1 = -9;
        float[] lo = {9, 9, 9}, hi = {-9, -9, -9};
        for (int i = 0; i < 4; i++) {
            float su = (u(q, i) - sp.getU0()) / (sp.getU1() - sp.getU0()), sv = (v(q, i) - sp.getV0()) / (sp.getV1() - sp.getV0());
            pu0 = Math.min(pu0, su);
            pu1 = Math.max(pu1, su);
            pv0 = Math.min(pv0, sv);
            pv1 = Math.max(pv1, sv);
            for (int a = 0; a < 3; a++) {
                lo[a] = Math.min(lo[a], pos(q, i, a));
                hi[a] = Math.max(hi[a], pos(q, i, a));
            }
        }
        return String.format(java.util.Locale.ROOT, "%s %s cull=%s %s pos[%.2f-%.2f,%.2f-%.2f,%.2f-%.2f] uv[%.2f-%.2f,%.2f-%.2f]",
            core ? "core" : "close", q.getDirection(), cull, sp.contents().name().getPath(), lo[0], hi[0], lo[1], hi[1], lo[2], hi[2], pu0, pu1, pv0, pv1);
    }

    /^* Self-test: every quad a cut cell hands out. ^/
    public static List<String> dumpCell(BlockAndTintGetter level, BlockPos pos) {
        List<String> out = new ArrayList<>();
        int box = ChoppedCells.box(pos);
        if (box == Cut.WHOLE) return out;
        BlockState state = level.getBlockState(pos);
        BakedModel m = model(state);
        for (Cell c : cell(level, pos, state, box, m.getRenderTypes(state, RandomSource.create(42L), ModelData.EMPTY)).all())
            out.add(describe(c.quad(), c.cull(), c.core()) + " layers=" + c.types());
        return out;
    }

    private record Cells(List<Cell> all, ChunkRenderTypeSet types) {
        List<BakedQuad> quads(@Nullable Direction side, @Nullable RenderType layer) {
            List<BakedQuad> out = new ArrayList<>();
            for (Cell c : all) {
                if (c.cull() != side) continue;
                if (layer == null ? c.core() : c.types().contains(layer)) out.add(c.quad());
            }
            return out;
        }
    }

    /^*
     * What the neighbour in {@code d} shows toward the cell, moved onto the cell's boundary: the face the culling took away.
     * A tinted face (grass, foliage, water) keeps its biome colour as a vertex colour, because the log's model has no tint.
     ^/
    private static void closing(BlockAndTintGetter level, BlockPos pos, Direction d, int light, List<Cell> out) {
        BlockPos np = pos.relative(d);
        BlockState n = level.getBlockState(np);
        if (n.getRenderShape() != RenderShape.MODEL) return;
        BakedModel m = model(n);
        ModelData data = m.getModelData(level, np, n, ModelData.EMPTY);
        RandomSource rand = RandomSource.create(42L);
        ChunkRenderTypeSet types = m.getRenderTypes(n, rand, data);
        for (BakedQuad q : m.getQuads(n, d.getOpposite(), RandomSource.create(42L), data, null)) {
            int tint = q.getTintIndex();
            int col = tint >= 0 ? Minecraft.getInstance().getBlockColors().getColor(n, level, np, tint) : -1;
            out.add(new Cell(lit(moved(q, d, col), light), null, types, false));
        }
    }

    /^*
     * The light inside a cut cell's hollow, for the faces of the blocks around it that now look into it: those blocks
     * are solid, so the renderer's own sample (the cell beyond) is dark. The brightest block and sky light found past
     * the cut, in the four directions and above and below, lights them.
     ^/
    private static int cavityLight(BlockAndTintGetter level, BlockPos pos) {
        int bl = 0, sk = 0;
        for (Direction d : DIRS) {
            BlockPos.MutableBlockPos m = pos.mutable().move(d);
            for (int i = 0; i < 6 && ChoppedCells.box(m) != Cut.WHOLE; i++) m.move(d);
            bl = Math.max(bl, level.getBrightness(LightLayer.BLOCK, m));
            sk = Math.max(sk, level.getBrightness(LightLayer.SKY, m));
        }
        return LightTexture.pack(bl, sk);
    }

    /^*
     * The hollow's light at a point in a cut cell, or right above or below one (a chip born at the cut's edge flies into
     * the log there and still shows), else -1.
     ^/
    public static int hollowLight(BlockAndTintGetter level, double x, double y, double z) {
        if (!ChoppedCells.any()) return -1;
        BlockPos pos = BlockPos.containing(x, y, z);
        for (BlockPos cell : new BlockPos[] {pos, pos.below(), pos.above()})
            if (ChoppedCells.box(cell) != Cut.WHOLE) return cavityLight(level, cell);
        return -1;
    }

    /^*
     * A cut cell's quads. Per face: the neighbour's face toward the cell where the box leaves the boundary open (unless the
     * neighbour is cut too: it draws its own box), then the box's own face, culled like a full face when it lies on the
     * boundary, left out where it meets the neighbour's box face to face (inside one layer), always drawn otherwise.
     ^/
    private static Cells cell(BlockAndTintGetter level, BlockPos pos, BlockState state, int box, ChunkRenderTypeSet own) {
        Skin skin = skin(state);
        List<Cell> out = new ArrayList<>();
        boolean empty = Cut.empty(box);
        int cavity = -1;
        for (Direction d : DIRS) {
            int axis = d.getAxis().ordinal();
            boolean up = d.getAxisDirection() == Direction.AxisDirection.POSITIVE;
            int next = ChoppedCells.box(pos.relative(d));
            boolean nextCut = next != Cut.WHOLE;
            if (!nextCut && !Cut.covers(box, axis, up)) {
                if (cavity < 0) cavity = cavityLight(level, pos);
                closing(level, pos, d, cavity, out);
            }
            if (empty) continue;
            BakedQuad q = skin.faces()[d.ordinal()];
            if (q == null) continue;
            Direction cull = null;
            if (Cut.touches(box, axis, up)) {
                if (nextCut && (up ? Cut.meets(box, next, axis) : Cut.meets(next, box, axis))) continue;
                if (!nextCut) cull = d;
            }
            BakedQuad c = crop(q, box);
            if (!Cut.touches(box, axis, up) || nextCut) {
                if (cavity < 0) cavity = cavityLight(level, pos);
                c = lit(c, cavity);
            }
            out.add(new Cell(c, cull, own, true));
        }
        List<ChunkRenderTypeSet> sets = new ArrayList<>();
        sets.add(own);
        for (Cell c : out) sets.add(c.types());
        return new Cells(out, ChunkRenderTypeSet.union(sets));
    }

    /^* Self-test: the sprite the chips of the block at {@code pos} use (what the particle engine asks the model). ^/
    public static String chipSprite(BlockAndTintGetter level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        BakedModel m = model(state);
        return m.getParticleIcon(m.getModelData(level, pos, state, ModelData.EMPTY)).contents().name().toString();
    }

    /^* Self-test: the widest horizontal span (in blocks) of the core's quads the model hands out at a cut cell, -1 where the cell is whole. ^/
    public static float coreSpan(BlockAndTintGetter level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        BakedModel m = model(state);
        ModelData data = m.getModelData(level, pos, state, ModelData.EMPTY);
        if (!data.has(CELLS)) return -1f;
        float span = 0f;
        for (Direction side : new Direction[] {null, Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST}) {
            for (BakedQuad q : m.getQuads(state, side, RandomSource.create(42L), data, null)) {
                for (int a = 0; a < 3; a += 2) {
                    float lo = 9f, hi = -9f;
                    for (int i = 0; i < 4; i++) {
                        lo = Math.min(lo, pos(q, i, a));
                        hi = Math.max(hi, pos(q, i, a));
                    }
                    span = Math.max(span, hi - lo);
                }
            }
        }
        return span;
    }

    /^* The log's model, which at a chopped cell draws the core. ^/
    private static final class Chopped extends BakedModelWrapper<BakedModel> {
        Chopped(BakedModel wrapped) {
            super(wrapped);
        }

        @Override
        public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
            data = super.getModelData(level, pos, state, data);
            int box = ChoppedCells.box(pos);
            if (box == Cut.WHOLE) return data;
            ChoppedCells.drew();
            ChunkRenderTypeSet own = super.getRenderTypes(state, RandomSource.create(42L), data);
            ModelData.Builder out = data.derive().with(CELLS, cell(level, pos, state, box, own));
            BlockState strip = stripped(state);
            if (strip != null) out.with(CHIPS, model(strip).getParticleIcon(ModelData.EMPTY));
            return out.build();
        }

        @Override
        public net.minecraft.client.renderer.texture.TextureAtlasSprite getParticleIcon(ModelData data) {
            net.minecraft.client.renderer.texture.TextureAtlasSprite chips = data.get(CHIPS);
            return chips != null ? chips : super.getParticleIcon(data);
        }

        @Override
        public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand, ModelData data, @Nullable RenderType layer) {
            Cells c = data.get(CELLS);
            return c == null ? super.getQuads(state, side, rand, data, layer) : c.quads(side, layer);
        }

        @Override
        public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource rand, ModelData data) {
            Cells c = data.get(CELLS);
            return c == null ? super.getRenderTypes(state, rand, data) : c.types();
        }
    }
}
*///?} else {
/*public final class ChopModels {
    private ChopModels() {}
}
*///?}
