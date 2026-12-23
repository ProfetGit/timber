package io.github.profetgit.vanillatimber.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.profetgit.vanillatimber.client.compat.IrisCompat;
import io.github.profetgit.vanillatimber.core.DrawnPose;
import io.github.profetgit.vanillatimber.core.Layout;
import io.github.profetgit.vanillatimber.core.Rig;
import io.github.profetgit.vanillatimber.core.Timeline;
import io.github.profetgit.vanillatimber.net.TreeFall;
import io.github.profetgit.vanillatimber.platform.Platform;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * One fall drawn by this client (PRD 5.5): the tree's block models baked once into tree-frame vertices, grouped by
 * (ring, log|leaf, render type), and posed every frame from the same {@link Timeline} the server's displays follow, as
 * a vanilla client draws those displays ({@link DrawnPose}: the transformation's share trails like theirs, so sharp
 * keys are rounded off the same way). The pose of group k is the display rig in one matrix:
 * T(pivot + dy) Ry(-yaw) Rx(byte step) T(origin k) Rx(residual) S T(0, -k, 0), applied to v = rest corner + Ry(yaw) m.
 */
final class MeshFall {
    static final Direction[] DIRS = Direction.values();
    /**
     * Leaves whose model sticks out of its block (bushy-leaf resource packs) fell at two thirds of their standing
     * brightness (rainbow's foliage), so their colour is raised to match. Sodium lights such quads brighter than the
     * vanilla lighter {@link RestLight} asks; a shader pack also lights chunk leaves as foliage (light passes through),
     * which the entity pass it draws this mesh in does not. Measured on 26.3 with Sodium, and Complementary.
     */
    private static final float LOOSE_LIFT_PACK = 1.7f, LOOSE_LIFT_SODIUM = 1.45f;

    final TreeFall msg;
    final Timeline tl;
    final double x, y0, z;
    final float yaw;
    final int kn, kt;
    final List<Group> groups = new ArrayList<>();
    /** Per block: tree-frame centre, ring, leaf, light (eased block/sky and the packed value drawn). */
    final float[] cx, cy, cz, bl, sk;
    final int[] ring, light;
    /** Per leaf: the ring whose landing turns it into a block ({@code land_blocks}), -1 for a leaf that vanishes at the slam. */
    final int[] landRing;
    final boolean[] leaf;
    final BlockState[] states;
    final int blocks;
    /** Farthest a block centre is from the pivot. */
    final float reach;
    private Matrix4f[] shadowMats;
    private byte[] shadowSeen;
    private final Timeline.Sample shadowSample = new Timeline.Sample();
    /**
     * Ticks from a server frame's packets arriving to that frame's pose fully drawn by a vanilla client, on average. A
     * display starts toward an update on the first client tick run after the frame that handled it and gets there one
     * tick later: 1 to 2 ticks after the previous frame started, depending on the client's tick phase, so 1.5 minus half
     * a frame (60 fps) after the arrival. Every vanilla client lands within about half a tick of it, whatever its phase;
     * copying this client's own phase instead (the 0.0.5 anchor) left the mesh up to 1.3 ticks off another client's.
     */
    static final double LAG = Timeline.LAG;
    /** The client tick count when the payload was handled (the anchor gives up 4 ticks later). */
    final long handled;
    /** Client time (ticks + partial) at which the drawing time is 0, NaN until the first drawn frame; see {@link #frame}. */
    double start = Double.NaN;
    /** The cell the server clears at frame 1 and its state, while this client still shows it (null: no anchor to wait for). */
    private BlockPos probe;
    private BlockState probeState;
    /** How far the frame-1 anchor moved {@link #start}, in ticks (tests; 0 when there was none). */
    volatile double shift;
    private final double[] oy, oz;
    private final Timeline.Sample sample = new Timeline.Sample();
    /** The pose this client's displays would draw, advanced once per drawn frame in {@link #submit}. */
    private final DrawnPose drawn;
    private final float[] pop = new float[2];
    // this frame's face normals (model direction -> world) and their cardinal shade, shared by every group
    final float[] normals = new float[18], shade = new float[6];
    boolean dead;
    /** Per block and face, {@link Canopy}: the tree's own sky shade, baked once. */
    float[] canopy;
    /** Whether the lying tree's light has been baked ({@link #bakeLie}), and this frame's share of it. */
    private boolean lieBaked;
    float lieW;
    /** BlockLook draws the blocks ({@link Looks}): each block's cell, the real state held at the payload (null: not held). */
    final boolean look;
    private final BlockPos[] home;
    private final BlockState[] held;
    private final boolean[] released;
    /** Client time of this drawing, and per block the drawing that released it. */
    private double drawnAt;
    private final double[] releasedAt;
    /** This frame: drawn by BlockLook (or resting as the real block), so the mesh leaves its quads out. */
    final boolean[] looked;
    /** The whole tree for BlockLook (one piece), captured with the holds. */
    private Object lookGroup;
    /** Per block: it has left the BlockLook piece; and the drawing time the crown went (NaN while it stands). */
    private boolean[] gone;
    private double crownGone = Double.NaN;
    /** Ticks the bare tree takes to fade from the crown's shade into the daylight (as the old mesh's self-shade fade). */
    private static final double DAYLIGHT_FADE = 4;
    /** The tree-frame block turn (Ry by the bin) and the turned unit cube's centre, for each block's own pose. */
    private final Quaternionf turn = new Quaternionf();
    private final Vector3f turnedCentre = new Vector3f();
    /** The pitch of the last drawn frame and its drawing time (tests). */
    volatile double drawnPitch = Double.NaN, drawnTau = Double.NaN;

    MeshFall(TreeFall msg, ClientLevel level, long handled) {
        this.msg = msg;
        this.handled = handled;
        tl = new Timeline(msg.spec(), msg.logRings(), msg.landed(), msg.poof());
        x = msg.px() / 1000.0;
        y0 = msg.py() / 1000.0;
        z = msg.pz() / 1000.0;
        yaw = (float) (msg.bin() * 11.25);
        blocks = msg.blocks();
        cx = new float[blocks];
        cy = new float[blocks];
        cz = new float[blocks];
        bl = new float[blocks];
        sk = new float[blocks];
        ring = new int[blocks];
        landRing = new int[blocks];
        light = new int[blocks];
        leaf = new boolean[blocks];
        states = new BlockState[blocks];
        look = Looks.on();
        home = look ? new BlockPos[blocks] : null;
        held = look ? new BlockState[blocks] : null;
        released = look ? new boolean[blocks] : null;
        releasedAt = look ? new double[blocks] : null;
        looked = new boolean[blocks];
        int lo = 0, hi = 0;
        for (int i = 0; i < blocks; i++) {
            int wy = (msg.origin().getY() + msg.cells()[i * 4 + 1]) * 1000 - msg.py();
            int k = Layout.ring(wy);
            lo = Math.min(lo, k);
            hi = Math.max(hi, k);
        }
        kn = lo;
        kt = hi;
        oy = new double[kt - kn + 1];
        oz = new double[kt - kn + 1];
        drawn = new DrawnPose(tl, kn, kt);
        landRings();
        if (msg.probe() >= 0) {
            int[] cells = msg.cells();
            int i = msg.probe() * 4;
            BlockPos at = msg.origin().offset(cells[i], cells[i + 1], cells[i + 2]);
            BlockState st = msg.palette().get(cells[i + 3] >> 2);
            if (level.getBlockState(at) == st) {
                probe = at;
                probeState = st;
            }
        }
        bake(level);
        if (look) holdCells(level);
        float far = 0;
        for (int i = 0; i < blocks; i++) far = Math.max(far, cx[i] * cx[i] + cy[i] * cy[i] + cz[i] * cz[i]);
        reach = (float) Math.sqrt(far) + 1;
    }

    /**
     * Which blocks turn into blocks at the land tick: the server flags each one in the payload (bit 1 of the cell word),
     * so a cell the client would put in another ring than the server can't stay drawn after the hand-over.
     */
    private void landRings() {
        int[] cells = msg.cells();
        for (int i = 0; i < blocks; i++) landRing[i] = (cells[i * 4 + 3] & 2) != 0 ? Math.max(0, Layout.ring((msg.origin().getY() + cells[i * 4 + 1]) * 1000 - msg.py())) : -1;
    }

    /** Whether block {@code i} is still drawn at drawing time {@code tau} ({@code leavesOn}: the slam hasn't cleared the crown). */
    private boolean shown(int i, double tau, boolean leavesOn) {
        if (landRing[i] >= 0) return tau < tl.landTau(landRing[i]);
        return !leaf[i] || leavesOn;
    }

    /** Drawing time in server frames at client time {@code t}: frame n's pose is fully drawn at tau = n. */
    double tau(double t) {
        if (Double.isNaN(start)) return -1;
        double tau = t - start;
        // until frame 1's removal shows the clock is only a guess from the payload's arrival: hold the rest pose
        return probe != null ? Math.min(tau, 0) : tau;
    }

    /**
     * Each drawn frame at client time {@code t}, before {@link #submit}; {@code dt} = time since the previous frame.
     * Packets are handled at the start of a frame, before its ticks and its drawing, so the first frame that shows the
     * payload (or the frame-1 removal) handled it, and it arrived during the {@code dt} before: half of it on average.
     * The payload sets the clock from its own frame {@code e}; the frame-1 removal, which leaves with the displays' first
     * pose, replaces it (the chop tick can run long, so frame 0 leaves late and frame 1 on time).
     */
    void frame(ClientLevel level, double t, double dt) {
        double arrived = t - Math.max(0, Math.min(1, dt)) / 2;
        if (Double.isNaN(start)) start = arrived + LAG - msg.e();
        if (probe != null && (level.getBlockState(probe) != probeState || look && Looks.waiting(probe))) {
            double s = arrived + LAG - 1;
            shift = s - start;
            start = s;
            probe = null;
        }
    }

    private void bake(ClientLevel level) {
        int bin = msg.bin();
        Quaternionf right = new Quaternionf(0, (float) Layout.qs(bin), 0, (float) Layout.qc(bin));
        Vector3f q = new Vector3f(), c = right.transform(new Vector3f(0.5f, 0.5f, 0.5f));
        turn.set(right);
        turnedCentre.set(c);
        Map<Long, Group> byKey = new HashMap<>();
        BlockPos.MutableBlockPos cell = new BlockPos.MutableBlockPos();
        BlockPos o = msg.origin();
        int[] cells = msg.cells();
        canopy = Canopy.faces(msg);
        BlockBake baker = new BlockBake(level, msg);
        baker.begin();
        try {
            bakeBlocks(level, baker, right, q, c, byKey, cell, o, cells, bin);
        } finally {
            baker.end();
        }
        Timeline.Sample s0 = tl.sample(0, new Timeline.Sample());
        origins(s0);
        Matrix4f m = new Matrix4f();
        for (Group g : groups) pose(m, g.k, g.leaf, s0, 0, 0, 0).transformPosition(0, g.k + 0.5f, 0, g.rest);
    }

    private void bakeBlocks(ClientLevel level, BlockBake baker, Quaternionf right, Vector3f q, Vector3f c, Map<Long, Group> byKey,
                            BlockPos.MutableBlockPos cell, BlockPos o, int[] cells, int bin) {
        for (int i = 0; i < blocks; i++) {
            cell.set(o.getX() + cells[i * 4], o.getY() + cells[i * 4 + 1], o.getZ() + cells[i * 4 + 2]);
            BlockState state = msg.palette().get(cells[i * 4 + 3] >> 2);
            boolean lf = (cells[i * 4 + 3] & 1) != 0;
            int wx = cell.getX() * 1000 - msg.px(), wy = cell.getY() * 1000 - msg.py(), wz = cell.getZ() * 1000 - msg.pz();
            int k = Layout.ring(wy);
            float tx = Layout.tx(wx, wz, bin) / 1000f, ty = wy / 1000f, tz = Layout.tz(wx, wz, bin) / 1000f;
            cx[i] = tx + c.x;
            cy[i] = ty + c.y;
            cz[i] = tz + c.z;
            ring[i] = k;
            leaf[i] = lf;
            states[i] = state;
            int lit = lightAt(level, cell);
            bl[i] = Packed.block(lit);
            sk[i] = Packed.sky(lit);
            light[i] = lit;
            for (BlockBake.Quad quad : baker.block(cell, state)) {
                int lr = landRing[i];
                long key = (long) k << 24 | (long) (lr + 1) << 8 | (lf ? 4 : 0) | quad.layer.ordinal();
                Group g = byKey.computeIfAbsent(key, kk -> {
                    Group ng = new Group(this, k, lf, lr, quad.layer);
                    groups.add(ng);
                    return ng;
                });
                g.add(quad, right, tx, ty, tz, c, q, i, lit);
            }
        }
    }

    /**
     * The colour and light vanilla will give each kept vertex once its block is placed ({@code land_blocks}): the kept parts
     * put in at their resting cells (logs turned to the lying axis, as {@code Fall.land}), the tree's own cells emptied, each
     * block tessellated there, and every mesh vertex at the resting pose matched to the real quad facing the same world way
     * at the same corner. Run once at the slam; {@link #submit} eases toward it until the settle, so the blocks that take
     * over draw what the mesh already drew. A vertex with no match (a face the blocks cull, a log moved to a free cell)
     * keeps its own colour.
     */
    private void bakeLie(ClientLevel level) {
        lieBaked = true;
        if (level == null || tl.settled < 0) return;
        boolean any = false;
        for (Group g : groups) any |= g.landRing >= 0;
        if (!any) return;
        Timeline.Sample s = tl.sample(tl.end, new Timeline.Sample());
        double[] ly = new double[oy.length], lz = new double[oz.length];
        Rig.origins(s.pitch, s.bend, s.gy, tl.spec.h(), kn, kt, ly, lz);
        Matrix4f[] mats = new Matrix4f[(kt - kn + 1) * 2];
        Vector3f w = new Vector3f();
        int bin = msg.bin();
        Direction.Axis axis = Math.abs(Layout.sin(bin)) > Math.abs(Layout.cos(bin)) ? Direction.Axis.X : Direction.Axis.Z;
        boolean lying = Math.abs(s.pitch) >= 45;
        it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<BlockState> put = new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<>();
        it.unimi.dsi.fastutil.longs.LongOpenHashSet air = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
        long[] at = new long[blocks];
        BlockState[] st = new BlockState[blocks];
        BlockPos o = msg.origin();
        int[] cells = msg.cells();
        for (int i = 0; i < blocks; i++) {
            air.add(BlockPos.asLong(o.getX() + cells[i * 4], o.getY() + cells[i * 4 + 1], o.getZ() + cells[i * 4 + 2]));
            if (landRing[i] < 0) continue;
            int gi = (ring[i] - kn) * 2 + (leaf[i] ? 1 : 0);
            if (mats[gi] == null) mats[gi] = pose(new Matrix4f(), ring[i], 0, s.pitch, s.dy, s.dz, leaf[i] ? s.lx : s.gx, s.gy, leaf[i] ? s.lz : s.gz, ly, lz, 0, 0, 0);
            mats[gi].transformPosition(cx[i], cy[i], cz[i], w);
            at[i] = BlockPos.asLong(Mth.floor(w.x), Mth.floor(w.y), Mth.floor(w.z));
            BlockState b = states[i];
            if (!leaf[i] && lying && b.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS))
                b = b.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS, axis);
            st[i] = b;
            if (!put.containsKey(at[i])) put.put(at[i], b);
        }
        for (long c : put.keySet()) air.remove(c);
        // per block, its real quads: corner positions in the world and the vanilla colour and light at each
        Map<Integer, float[]> pos = new HashMap<>();
        Map<Integer, int[]> lit = new HashMap<>();
        Map<Integer, byte[]> face = new HashMap<>();
        Map<Integer, float[]> uvs = new HashMap<>();
        BlockBake baker = new BlockBake(level, new RestLight(level, put, air));
        baker.begin();
        try {
            BlockPos.MutableBlockPos cell = new BlockPos.MutableBlockPos();
            for (int i = 0; i < blocks; i++) {
                if (landRing[i] < 0 || put.get(at[i]) != st[i]) continue;
                cell.set(BlockPos.getX(at[i]), BlockPos.getY(at[i]), BlockPos.getZ(at[i]));
                List<BlockBake.Quad> qs = baker.block(cell, st[i]);
                float[] p = new float[qs.size() * 12];
                int[] l = new int[qs.size() * 8];
                byte[] f = new byte[qs.size()];
                float[] uv = new float[qs.size() * 8];
                for (int q = 0; q < qs.size(); q++) {
                    BlockBake.Quad bq = qs.get(q);
                    System.arraycopy(bq.uv, 0, uv, q * 8, 8);
                    f[q] = (byte) (bq.rest == null ? -1 : bq.shade);
                    for (int v = 0; v < 4; v++) {
                        p[q * 12 + v * 3] = cell.getX() + bq.pos[v * 3];
                        p[q * 12 + v * 3 + 1] = cell.getY() + bq.pos[v * 3 + 1];
                        p[q * 12 + v * 3 + 2] = cell.getZ() + bq.pos[v * 3 + 2];
                    }
                    if (bq.rest != null) System.arraycopy(bq.rest, 0, l, q * 8, 8);
                }
                pos.put(i, p);
                lit.put(i, l);
                uvs.put(i, uv);
                face.put(i, f);
            }
        } finally {
            baker.end();
        }
        // the blocks lie square on the grid, the mesh at the hit pitch: each kept vertex goes to its block's corner, turned flat
        float flat = (float) (Math.round(s.pitch / 90) * 90);
        Matrix3f r = new Matrix3f().rotationY((float) Math.toRadians(-yaw)).rotateX((float) Math.toRadians(flat)).rotateY((float) Math.toRadians(yaw));
        Matrix3f lo = new Matrix3f().rotationY((float) Math.toRadians(-yaw)).rotateX((float) Math.toRadians(flat));
        for (Direction d : DIRS) {
            r.transform(d.getStepX(), d.getStepY(), d.getStepZ(), w);
            lieNormal[d.ordinal()] = nearest(w);
        }
        Vector3f n = new Vector3f();
        int matched = 0, total = 0;
        for (Group g : groups) {
            if (g.landRing < 0) continue;
            g.lcol = new int[g.quads * 4];
            g.llight = new int[g.quads * 4];
            g.to = new float[g.quads * 12];
            g.luv = new float[g.quads * 8];
            Matrix4f mr = pose(new Matrix4f(), g.k, 0, s.pitch, s.dy, s.dz, g.leaf ? s.lx : s.gx, s.gy, g.leaf ? s.lz : s.gz, ly, lz, 0, 0, 0);
            for (int qi = 0; qi < g.quads; qi++) {
                int b = g.block[qi];
                float bx = BlockPos.getX(at[b]) + 0.5f - (float) x, by = BlockPos.getY(at[b]) + 0.5f - (float) y0, bz = BlockPos.getZ(at[b]) + 0.5f - (float) z;
                float[] p = pos.get(b);
                int[] l = lit.get(b);
                byte[] f = face.get(b);
                float[] ruv = uvs.get(b);
                int wd = lieNormal[g.dir[qi]];
                for (int v = 0; v < 4; v++) {
                    int i = (qi * 4 + v) * 3;
                    lo.transform(g.off[i], g.off[i + 1], g.off[i + 2], n);
                    mr.transformPosition(g.pos[i], g.pos[i + 1], g.pos[i + 2], w);
                    g.to[i] = bx + n.x - (float) (w.x - x);
                    g.to[i + 1] = by + n.y - (float) (w.y - y0);
                    g.to[i + 2] = bz + n.z - (float) (w.z - z);
                    total++;
                    if (p == null) continue;
                    double wx = x + bx + n.x, wy = y0 + by + n.y, wz = z + bz + n.z;
                    float best = 0.0025f;
                    int hit = -1;
                    for (int q = 0; q < f.length; q++) {
                        if (f[q] != wd) continue;
                        for (int c = 0; c < 4; c++) {
                            int j = q * 12 + c * 3;
                            float dx = (float) (p[j] - wx), dy = (float) (p[j + 1] - wy), dz = (float) (p[j + 2] - wz), d2 = dx * dx + dy * dy + dz * dz;
                            if (d2 < best) {
                                best = d2;
                                hit = q * 8 + c;
                            }
                        }
                    }
                    if (hit < 0) continue;
                    g.lcol[qi * 4 + v] = l[hit];
                    g.luv[(qi * 4 + v) * 2] = ruv[hit / 8 * 8 + hit % 8 * 2];
                    g.luv[(qi * 4 + v) * 2 + 1] = ruv[hit / 8 * 8 + hit % 8 * 2 + 1];
                    g.llight[qi * 4 + v] = l[hit + 4];
                    matched++;
                }
            }
        }
        lieMatched = total == 0 ? 0 : matched / (double) total;
        if (System.getProperty("vanilla_timber.selftest") != null)
            io.github.profetgit.vanillatimber.Timber.LOG.info("[land] lie: {} of {} kept vertices matched", matched, total);
    }

    /** Per model face, the world face it shows once the blocks lie flat ({@link #bakeLie}). */
    private final int[] lieNormal = new int[6];
    /** This frame: each model face's shade once it lies flat. */
    final float[] lieShade = new float[6];

    /** Share of kept mesh vertices {@link #bakeLie} matched to a real block's corner (tests). */
    volatile double lieMatched = Double.NaN;

    private static int nearest(Vector3f n) {
        float ax = Math.abs(n.x), ay = Math.abs(n.y), az = Math.abs(n.z);
        if (ay >= ax && ay >= az) return (n.y > 0 ? Direction.UP : Direction.DOWN).ordinal();
        if (ax >= az) return (n.x > 0 ? Direction.EAST : Direction.WEST).ordinal();
        return (n.z > 0 ? Direction.SOUTH : Direction.NORTH).ordinal();
    }

    /**
     * How much of the terrain's own AO and light a group keeps at this pose: all of it at rest (the swap shows nothing),
     * none once it has moved 4 blocks from where it stood (SeamlessDisplays' fade), where the eased light along its path
     * takes over. {@link #submit} also fades it by the pitch: the stump end barely moves but turns face up.
     */
    private static float restWeight(Matrix4f m, Group g, Vec3 cam, Vector3f tmp) {
        m.transformPosition(0, g.k + 0.5f, 0, tmp);
        double dx = tmp.x + cam.x - g.rest.x, dy = tmp.y + cam.y - g.rest.y, dz = tmp.z + cam.z - g.rest.z;
        return (float) Math.max(0, 1 - Math.sqrt(dx * dx + dy * dy + dz * dz) / 4);
    }

    static int lightAt(ClientLevel level, BlockPos cell) {
        return io.github.profetgit.vanillatimber.server.Displays.lightAt(level, cell);
    }

    /** The group matrix of ring k at the exact sample (origins from {@link #origins}), translated by -cam. */
    private Matrix4f pose(Matrix4f out, int k, boolean lf, Timeline.Sample s, double camX, double camY, double camZ) {
        return pose(out, k, 0, s.pitch, s.dy, s.dz, lf ? s.lx : s.gx, s.gy, lf ? s.lz : s.gz, oy, oz, camX, camY, camZ);
    }

    /** The group matrix of ring k as drawn this frame, translated by -cam. */
    private Matrix4f pose(Matrix4f out, int k, boolean lf, DrawnPose d, double camX, double camY, double camZ) {
        return pose(out, k, d.rot, d.res, d.dy, d.dz, lf ? d.lx : d.gx, d.gy, lf ? d.lz : d.gz, d.oy, d.oz, camX, camY, camZ);
    }

    private Matrix4f pose(Matrix4f out, int k, double rot, double res, double dy, double dz, double sx, double sy, double sz, double[] oy,
                          double[] oz, double camX, double camY, double camZ) {
        double a = Math.toRadians(yaw);
        return out.translation((float) (x - Math.sin(a) * dz - camX), (float) (y0 + dy - camY), (float) (z + Math.cos(a) * dz - camZ))
            .rotateY((float) Math.toRadians(-yaw))
            .rotateX((float) Math.toRadians(rot))
            .translate(0, (float) oy[k - kn], (float) oz[k - kn])
            .rotateX((float) Math.toRadians(res))
            .scale((float) sx, (float) sy, (float) sz)
            .translate(0, -k, 0);
    }

    private void origins(Timeline.Sample s) {
        Rig.origins(s.pitch, s.bend, s.gy, tl.spec.h(), kn, kt, oy, oz);
    }

    /** World centres of the blocks in the last drawn frame into {@code out} (x, y, z each); returns their count (tests). */
    int centres(double[] out) {
        DrawnPose d = drawn;
        if (dead || d.tau >= tl.end - 1) return 0;
        Matrix4f m = new Matrix4f();
        Vector3f w = new Vector3f();
        float[] pp = new float[2];
        int n = 0;
        for (int i = 0; i < blocks && n * 3 + 2 < out.length; i++) {
            float[] p = leaf[i] ? null : d.pop(ring[i], pp);
            if (!shown(i, d.tau, d.leaves) || !leaf[i] && landRing[i] < 0 && p != null && p[0] == 0 && p[1] == 0) continue;
            pose(m, ring[i], leaf[i], d, 0, 0, 0).transformPosition(cx[i], cy[i], cz[i], w);
            out[n * 3] = w.x;
            out[n * 3 + 1] = w.y;
            out[n * 3 + 2] = w.z;
            n++;
        }
        return n;
    }

    /** Feeds the sky-light field with the cells the tree's light-blocking blocks are in at client tick {@code ticks}. */
    void shadowCells(long ticks, GroundShadow.Voxels out) {
        if (dead) return;
        double t = Math.max(0, tau(ticks));
        if (t >= tl.end - 1) return;
        Timeline.Sample s = tl.sample(t, shadowSample);
        origins(s);
        int rings = kt - kn + 1;
        if (shadowMats == null) {
            shadowMats = new Matrix4f[rings * 2];
            shadowSeen = new byte[rings * 2];
        } else {
            java.util.Arrays.fill(shadowSeen, (byte) 0);
        }
        Vector3f w = new Vector3f();
        for (int i = 0; i < blocks; i++) {
            int d = states[i].getLightDampening();
            if (d <= 0 || !shown(i, t, s.leaves)) continue;
            int gi = (ring[i] - kn) * 2 + (leaf[i] ? 1 : 0);
            if (shadowSeen[gi] == 0) {
                float[] p = leaf[i] ? null : tl.pop(ring[i], t, pop);
                boolean shown = leaf[i] || p == null || p[0] != 0 || p[1] != 0;
                shadowSeen[gi] = (byte) (shown ? 1 : 2);
                if (shown) shadowMats[gi] = pose(shadowMats[gi] == null ? new Matrix4f() : shadowMats[gi], ring[i], leaf[i], s, 0, 0, 0);
            }
            if (shadowSeen[gi] == 2) continue;
            shadowMats[gi].transformPosition(cx[i], cy[i], cz[i], w);
            out.add(Mth.floor(w.x), Mth.floor(w.y), Mth.floor(w.z), d);
        }
    }

    /**
     * World centres of every block at server frame {@code n} (its pose fully drawn), with each block's ring in
     * {@code rings} (-1 for leaves, -2 for a log whose ring is popping at n); returns the count (tests).
     */
    int centresAt(int n, double[] out, int[] rings) {
        Timeline.Sample s = tl.sample(n, new Timeline.Sample());
        Rig.origins(s.pitch, s.bend, s.gy, tl.spec.h(), kn, kt, oy, oz);
        Matrix4f m = new Matrix4f();
        Vector3f w = new Vector3f();
        float[] pp = new float[2];
        int c = 0;
        for (int i = 0; i < blocks && c * 3 + 2 < out.length; i++) {
            pose(m, ring[i], leaf[i], s, 0, 0, 0).transformPosition(cx[i], cy[i], cz[i], w);
            out[c * 3] = w.x;
            out[c * 3 + 1] = w.y;
            out[c * 3 + 2] = w.z;
            rings[c] = leaf[i] ? -1 : tl.pop(ring[i], n, pp) != null ? -2 : ring[i];
            c++;
        }
        return c;
    }

    /** The poof: a puff at a spread of the tree's blocks as they were on its last drawn frame, bigger at the logs. */
    private boolean poofed;

    private int stirred;

    /** The tick each log ring last splashed into the water, afloat; and the last tick looked at. */
    private int[] splashed;
    private boolean[] wet;
    private int swum = -1;

    /** Dust or splashes at the plunge onto the stump, along the trunk at the slam and where a tumbling tree hits again, once each. */
    private void stirs(ClientLevel level, double t) {
        var path = tl.spec.path();
        for (; stirred < tl.events.size() && t >= tl.events.get(stirred).tick(); stirred++) {
            Timeline.Event e = tl.events.get(stirred);
            // a fall that came into view after its slam
            if (t > e.tick() + 6) continue;
            if (e.kind() == Timeline.Kind.LAND) stirTrunk(level, e.tick(), GroundFx.STUMP, true);
            if (e.kind() == Timeline.Kind.IMPACT) stirTrunk(level, e.tick(), path == null ? GroundFx.ALL : path.floats() ? GroundFx.TOUCH_DRY : GroundFx.TOUCH, false);
            if (e.kind() == Timeline.Kind.THUD && path != null) stirTrunk(level, e.tick(), GroundFx.SOFT, false);
        }
        if (path != null && path.floats() && (int) t > swum) {
            swum = (int) t;
            stirTrunk(level, swum, GroundFx.SWIM, false);
        }
    }

    /** One ring of a floating trunk: a splash as it dips in, foam rings around it while it lies in the water. */
    private void swim(ClientLevel level, int g, int tick, double x, double y, double z, double sx, double sz, double half) {
        if (splashed == null) {
            splashed = new int[kt - kn + 1];
            wet = new boolean[splashed.length];
            java.util.Arrays.fill(splashed, -99);
        }
        boolean in = GroundFx.wet(level, x, y - 0.4, z);
        if (in && !wet[g] && tick - splashed[g] > 10) {
            splashed[g] = tick;
            GroundFx.splash(level, x, y - 0.4, z, sx, sz, half, g);
        } else if (in && g % 3 == 1 && (tick + g * 5) % 16 == 0) GroundFx.wake(level, x, y - 0.4, z, g);
        wet[g] = in;
    }

    private void stirTrunk(ClientLevel level, int tick, int how, boolean stump) {
        double[] c = new double[blocks * 3];
        int[] rings = new int[blocks];
        int n = centresAt(tick, c, rings), top = kt - kn + 1;
        double[] sum = new double[top * 4];
        for (int i = 0; i < n; i++) {
            if (leaf[i]) continue;
            int g = (ring[i] - kn) * 4;
            sum[g] += c[i * 3];
            sum[g + 1] = sum[g + 3] == 0 ? c[i * 3 + 1] : Math.min(sum[g + 1], c[i * 3 + 1]);
            sum[g + 2] += c[i * 3 + 2];
            sum[g + 3]++;
        }
        double a = Math.toRadians(yaw), sx = Math.cos(a), sz = Math.sin(a);
        int every = 1 + top / 40, k = 0;
        for (int g = 0; g < top; g += every) {
            double m = sum[g * 4 + 3];
            if (m == 0) continue;
            double half = Math.min(2, Math.sqrt(m) / 2);
            if (how == GroundFx.SWIM) {
                swim(level, g, tick, sum[g * 4] / m, sum[g * 4 + 1], sum[g * 4 + 2] / m, sx, sz, half);
                continue;
            }
            GroundFx.stir(level, sum[g * 4] / m, sum[g * 4 + 1], sum[g * 4 + 2] / m, sx, sz, half, k++, how);
            if (!stump) continue;
            GroundFx.stir(level, sum[g * 4] / m, sum[g * 4 + 1], sum[g * 4 + 2] / m, -sz, sx, half, k, how);
            return;
        }
    }

    private void poofOnce(ClientLevel level) {
        if (!tl.poof || poofed || level == null) return;
        poofed = true;
        poofClouds(level);
    }

    private void poofClouds(ClientLevel level) {
        double[] c = new double[blocks * 3];
        int[] rings = new int[blocks];
        int n = centresAt(Math.max(0, tl.end - 2), c, rings);
        net.minecraft.util.RandomSource r = level.getRandom();
        int stride = Math.max(1, n / 36), nl = 0;
        for (int i = 0; i < n; i++) if (rings[i] != -1) nl++;
        int logStride = Math.max(1, nl / 22);
        int li = 0;
        for (int i = 0; i < n; i++) {
            boolean log = rings[i] != -1;
            if (log ? li++ % logStride != 0 : i % stride != 0) continue;
            double dx = c[i * 3] - x, dz = c[i * 3 + 2] - z, len = Math.max(0.5, Math.sqrt(dx * dx + dz * dz));
            float size = log ? 0.55F + r.nextFloat() * 0.3F : 0.38F + r.nextFloat() * 0.25F;
            PoofClouds.puff(level, c[i * 3] + (r.nextDouble() - 0.5) * 0.5, c[i * 3 + 1] + (r.nextDouble() - 0.3) * 0.4,
                c[i * 3 + 2] + (r.nextDouble() - 0.5) * 0.5, dx / len, dz / len, size, !log && r.nextBoolean(), r);
        }
    }

    /**
     * BlockLook: the client keeps every tree block it still shows (the server's air waits), so a resting block is the real
     * block; each is released the first frame its copy leaves the cell. The kept parts of {@code land_blocks} stay on the mesh.
     */
    private void holdCells(ClientLevel level) {
        int[] cells = msg.cells();
        BlockPos o = msg.origin();
        for (int i = 0; i < blocks; i++) {
            home[i] = o.offset(cells[i * 4], cells[i * 4 + 1], cells[i * 4 + 2]);
        }
        lookGroup = Looks.group(java.util.Arrays.asList(home));
        gone = new boolean[blocks];
        for (int i = 0; i < blocks; i++) {
            if (landRing[i] >= 0) continue;
            BlockState real = level.getBlockState(home[i]);
            if (real != states[i]) continue;
            held[i] = real;
            Looks.hold(home[i]);
        }
    }

    private void leave(int i) {
        if (gone[i]) return;
        gone[i] = true;
        Looks.leave(lookGroup, home[i]);
    }

    /** Lets go of every cell still held (the fall ended or was dropped). */
    void releaseAll() {
        if (!look) return;
        for (int i = 0; i < blocks; i++) {
            if (held[i] == null || released[i]) continue;
            released[i] = true;
            Looks.release(home[i]);
        }
    }

    /**
     * Each block through BlockLook at this frame's pose: ring matrix x T(centre) S(pop) T(-centre) Ry(bin), the unit cube's
     * lower corner in camera-relative space. Draws nothing while it rests on its real block; releases the hold the first frame
     * it moves (largest corner distance from home, as Veinminer's Stand). Marks {@link #looked} for the mesh.
     */
    private void lookBlocks(RenderPass pass, DrawnPose s, double tau, Vec3 cam, float inflate) {
        ClientLevel level = net.minecraft.client.Minecraft.getInstance().level;
        int rings = kt - kn + 1;
        Matrix4f[] mats = new Matrix4f[rings * 2];
        float turned = (float) Math.abs(drawnPitch);
        Matrix4f bm = new Matrix4f();
        Vector3f v = new Vector3f();
        float[] pp = new float[2];
        if (!s.leaves && Double.isNaN(crownGone)) crownGone = tau;
        Looks.follow(lookGroup, Double.isNaN(crownGone) ? 0f : (float) Math.min(1, Math.max(0, (tau - crownGone) / DAYLIGHT_FADE)));
        for (int i = 0; i < blocks; i++) {
            looked[i] = false;
            if (landRing[i] >= 0 || level == null) continue;
            looked[i] = true;
            if (leaf[i] && !s.leaves) {
                leave(i);
                continue;
            }
            float ex = inflate, ey = inflate;
            boolean popping = false;
            if (!leaf[i]) {
                float[] p = s.pop(ring[i], pp);
                if (p != null) {
                    // a popping log is no longer part of the piece: its neighbours draw the faces it covered, and it draws all of its own
                    leave(i);
                    if (p[0] == 0 && p[1] == 0) continue;
                    popping = true;
                    ex = p[0] * (1 + inflate) - 1;
                    ey = p[1] * (1 + inflate) - 1;
                }
            }
            int gi = (ring[i] - kn) * 2 + (leaf[i] ? 1 : 0);
            if (mats[gi] == null) mats[gi] = pose(new Matrix4f(), ring[i], leaf[i], s, cam.x, cam.y, cam.z);
            bm.set(mats[gi]).translate(cx[i], cy[i], cz[i]).scale(1 + ex, 1 + ey, 1 + ex)
                .translate(-turnedCentre.x, -turnedCentre.y, -turnedCentre.z).rotate(turn);
            BlockPos h = home[i];
            float moved = 0;
            for (int k = 0; k < 8; k++) {
                int ox = k & 1, oy = k >> 1 & 1, oz = k >> 2 & 1;
                bm.transformPosition(ox, oy, oz, v);
                double dx = v.x - (h.getX() + ox - cam.x), dy = v.y - (h.getY() + oy - cam.y), dz = v.z - (h.getZ() + oz - cam.z);
                moved = Math.max(moved, (float) Math.sqrt(dx * dx + dy * dy + dz * dz));
            }
            if (held[i] != null && !released[i]) {
                boolean standing = level.getBlockState(h) == held[i];
                if (moved < 1e-3f && standing) continue;
                released[i] = true;
                releasedAt[i] = standing ? drawnAt : Double.NEGATIVE_INFINITY;
                Looks.release(h);
            }
            // the terrain of the drawing that released the block was built with it still standing: a copy on top of it showed
            // the tree twice (a bright flash as the fall began)
            if (held[i] != null && drawnAt <= releasedAt[i]) continue;
            if (!Looks.draw(pass, states[i], h, bm, moved, turned, popping ? null : lookGroup)) looked[i] = false;
        }
    }

    /** Light every second client tick: each block's current centre, eased toward it (HavingABlast debris light). */
    void tick(ClientLevel level, long ticks) {
        // the frame-1 cell was changed some other way: keep the payload's clock
        if (probe != null && ticks - handled > 4) probe = null;
        double t = tau(ticks);
        if (t >= tl.end - 1) {
            poofOnce(level);
            releaseAll();
            dead = true;
            return;
        }
        stirs(level, t);
        if ((ticks & 1) != 0 || t < 0) return;
        tl.sample(t, sample);
        origins(sample);
        Matrix4f[] m = new Matrix4f[(kt - kn + 1) * 2];
        Vector3f w = new Vector3f();
        BlockPos.MutableBlockPos cell = new BlockPos.MutableBlockPos();
        for (int i = 0; i < blocks; i++) {
            int gi = (ring[i] - kn) * 2 + (leaf[i] ? 1 : 0);
            if (m[gi] == null) m[gi] = pose(new Matrix4f(), ring[i], leaf[i], sample, 0, 0, 0);
            m[gi].transformPosition(cx[i], cy[i], cz[i], w);
            cell.set(Math.floor(w.x), Math.floor(w.y), Math.floor(w.z));
            int l = lightAt(level, cell);
            bl[i] += (Packed.block(l) - bl[i]) * 0.35f;
            sk[i] += (Packed.sky(l) - sk[i]) * 0.35f;
            light[i] = Packed.light(Math.round(bl[i]), Math.round(sk[i]));
        }
    }

    /** This frame: one geometry per live group, posed at {@code t} (client ticks + partial); {@code shades}: see {@link RenderPass#shades}. */
    void submit(RenderPass pass, double t, float[] shades) {
        Vec3 cam = pass.cam;
        double tau = tau(t);
        if (tau >= tl.end - 1) {
            poofOnce(net.minecraft.client.Minecraft.getInstance().level);
            releaseAll();
            dead = true;
            return;
        }
        DrawnPose s = drawn.draw(tau);
        lieW = (float) tl.lie(tau);
        if (lieW > 0 && !lieBaked) bakeLie(net.minecraft.client.Minecraft.getInstance().level);
        drawnPitch = s.rot + s.res;
        drawnTau = tau;
        drawnAt = t;
        Matrix3f r = new Matrix3f().rotationY((float) Math.toRadians(-yaw)).rotateX((float) Math.toRadians(s.rot + s.res))
            .rotateY((float) Math.toRadians(yaw));
        Vector3f n = new Vector3f();
        for (Direction d : DIRS) {
            r.transform(d.getStepX(), d.getStepY(), d.getStepZ(), n);
            int o = d.ordinal() * 3;
            normals[o] = n.x;
            normals[o + 1] = n.y;
            normals[o + 2] = n.z;
            shade[d.ordinal()] = Shading.factor(n.x, n.y, n.z, shades);
        }
        float inflate = (float) s.inflate;
        if (lieW > 0) {
            for (Direction d : DIRS) {
                Direction to = DIRS[lieNormal[d.ordinal()]];
                lieShade[d.ordinal()] = Shading.factor(to.getStepX(), to.getStepY(), to.getStepZ(), shades);
            }
        }
        if (look) lookBlocks(pass, s, tau, cam, inflate);
        // a ring that turns in place (the stump end) keeps none of its rest AO and light once it has turned 30 degrees
        float turned = (float) Math.max(0, 1 - Math.abs(drawnPitch) / 30);
        Matrix4f m = new Matrix4f();
        Vector3f tmp = new Vector3f();
        for (Group g : groups) {
            if (look && g.allLooked()) continue;
            float ex = inflate, ey = inflate;
            if (g.landRing >= 0) {
                if (tau >= tl.landTau(g.landRing)) continue;
                // resting where its blocks come: a hair inside them, so they cover it the frame they are drawn
                if (tl.settled >= 0 && tau >= tl.settled) {
                    ex = -0.004f;
                    ey = -0.004f;
                }
            } else if (g.leaf) {
                if (!s.leaves) continue;
            } else {
                float[] p = s.pop(g.k, pop);
                if (p != null) {
                    if (p[0] == 0 && p[1] == 0) continue;
                    ex = p[0] * (1 + inflate) - 1;
                    ey = p[1] * (1 + inflate) - 1;
                }
            }
            g.ex = ex;
            g.ey = ey;
            pose(m, g.k, g.leaf, s, cam.x, cam.y, cam.z);
            g.w = Math.min(turned, restWeight(m, g, cam, tmp));
            if (g.to != null && lieW > 0) m.invert(g.inv);
            pass.submit(m, g.layer, g);
        }
    }

    /** The baked quads of one (ring, log|leaf, render type): tree-frame positions, offsets from each block's centre, UVs. */
    static final class Group implements RenderPass.Geometry {
        final MeshFall fall;
        final int k;
        final boolean leaf;
        final int landRing;
        final RenderPass.Layer layer;
        float[] pos = new float[48], off = new float[48], uv = new float[32];
        int[] tint = new int[4], block = new int[4];
        /** Per vertex: the terrain's colour (AO x tint) and light where the block stood (RestLight). */
        int[] rcol = new int[16], rlight = new int[16];
        /** Per vertex: the colour that stays once the terrain's is gone: the tree's own AO x tint x {@link Canopy} shade. */
        int[] rself = new int[16];
        byte[] dir = new byte[4], emission = new byte[4];
        /** Per vertex: the colour and light of the placed block at its resting cell ({@link MeshFall#bakeLie}; 0: none), or null. */
        int[] lcol, llight;
        /** Per vertex, world offset from where it rests at the hit pitch to its block's corner on the grid ({@link MeshFall#bakeLie}). */
        float[] to;
        /**
         * From the slam on: per vertex the placed block's UV at the matched corner (the standing texture turned with the tree
         * would show another pattern than the block). Faces the placed blocks cull stay: dropping them opened sky-bright
         * hairlines at the inset seams (critic 2026-11-26), and the blocks cover the mesh from the hand-over on.
         */
        float[] luv;
        /** This frame's pose inverted (the grid targets go through it), while the lie eases in. */
        final Matrix4f inv = new Matrix4f();
        /** Quads vanilla culls at rest: no rest colour or light to keep, so they always take the path light. */
        boolean[] culled = new boolean[4];
        /** Leaf quads reaching outside their block, see {@link MeshFall#LOOSE_LEAF_LIFT}. */
        boolean[] loose = new boolean[4];
        int quads;
        /** The blocks this group holds quads of (each once: a block's quads come in one run). */
        final it.unimi.dsi.fastutil.ints.IntArrayList members = new it.unimi.dsi.fastutil.ints.IntArrayList();
        float ex, ey;
        /** This frame's share of the rest colour and light, see {@link MeshFall#restWeight}. */
        float w = 1;
        /** World position of the ring's axis point at rest. */
        final Vector3f rest = new Vector3f();

        Group(MeshFall fall, int k, boolean leaf, int landRing, RenderPass.Layer layer) {
            this.fall = fall;
            this.landRing = landRing;
            this.k = k;
            this.leaf = leaf;
            this.layer = layer;
        }

        void add(BlockBake.Quad quad, Quaternionf right, float tx, float ty, float tz, Vector3f c, Vector3f q, int bi, int flat) {
            int[] lv = quad.rest, own = quad.self;
            int col = quad.color;
            // the crown only: the trunk loses its leaves at the slam, and a shader pack shades from its own shadow map
            float shade = leaf && !IrisCompat.active() ? fall.canopy[bi * 6 + quad.shade] : 1f;
            if (quads == tint.length) {
                int n = quads * 2;
                pos = java.util.Arrays.copyOf(pos, n * 12);
                off = java.util.Arrays.copyOf(off, n * 12);
                uv = java.util.Arrays.copyOf(uv, n * 8);
                tint = java.util.Arrays.copyOf(tint, n);
                block = java.util.Arrays.copyOf(block, n);
                rcol = java.util.Arrays.copyOf(rcol, n * 4);
                rlight = java.util.Arrays.copyOf(rlight, n * 4);
                rself = java.util.Arrays.copyOf(rself, n * 4);
                dir = java.util.Arrays.copyOf(dir, n);
                emission = java.util.Arrays.copyOf(emission, n);
                culled = java.util.Arrays.copyOf(culled, n);
                loose = java.util.Arrays.copyOf(loose, n);
            }
            boolean out = false;
            for (float p : quad.pos) out |= p < -0.01f || p > 1.01f;
            loose[quads] = leaf && out;
            for (int v = 0; v < 4; v++) {
                right.transform(quad.pos[v * 3], quad.pos[v * 3 + 1], quad.pos[v * 3 + 2], q);
                int i = (quads * 4 + v) * 3;
                pos[i] = tx + q.x;
                pos[i + 1] = ty + q.y;
                pos[i + 2] = tz + q.z;
                off[i] = q.x - c.x;
                off[i + 1] = q.y - c.y;
                off[i + 2] = q.z - c.z;
                uv[(quads * 4 + v) * 2] = quad.uv[v * 2];
                uv[(quads * 4 + v) * 2 + 1] = quad.uv[v * 2 + 1];
                rcol[quads * 4 + v] = lv != null ? lv[v] : col;
                rlight[quads * 4 + v] = lv != null ? lv[4 + v] : flat;
                rself[quads * 4 + v] = Packed.scaleRGB(own != null ? own[v] : col, shade);
            }
            tint[quads] = col;
            block[quads] = bi;
            if (members.isEmpty() || members.getInt(members.size() - 1) != bi) members.add(bi);
            // the shade and normal follow the face's model direction, turned by Ry(yaw) like the block
            dir[quads] = (byte) quad.shade;
            emission[quads] = (byte) quad.emission;
            culled[quads] = lv == null;
            quads++;
        }

        boolean allLooked() {
            boolean[] lk = fall.looked;
            for (int i = 0; i < members.size(); i++) if (!lk[members.getInt(i)]) return false;
            return true;
        }

        @Override
        public void render(Matrix4f m, VertexConsumer vc) {
            long t0 = System.nanoTime();
            Vector3f c = new Vector3f();
            float[] nr = fall.normals, sh = fall.shade;
            int[] lights = fall.light;
            float gx = ex, gy = ey, rw = w, lw = fall.lieW;
            int[] lc = lw > 0 ? lcol : null;
            boolean snap = lw > 0 && to != null;
            Vector3f tv = new Vector3f();
            float[] ls = fall.lieShade;
            Object2IntMap<BlockState> ids = IrisCompat.applies(vc) ? IrisCompat.ids() : null;
            int open = -1;
            float looseLift = IrisCompat.active() ? LOOSE_LIFT_PACK : Platform.get().isModLoaded("sodium") ? LOOSE_LIFT_SODIUM : 1;
            boolean[] lk = fall.look ? fall.looked : null;
            for (int qi = 0; qi < quads; qi++) {
                if (lk != null && lk[block[qi]]) continue;
                if (ids != null && block[qi] != open) {
                    if (open >= 0) IrisCompat.end(vc);
                    open = block[qi];
                    BlockState st = fall.states[open];
                    m.transformPosition(fall.cx[open], fall.cy[open], fall.cz[open], c);
                    IrisCompat.begin(vc, ids.getOrDefault(st, -1), st.getLightEmission(), Mth.floor(c.x), Mth.floor(c.y), Mth.floor(c.z));
                }
                int d = dir[qi];
                int path = lights[block[qi]], pu = path & 0xFFFF, pv = path >>> 16;
                float nx = nr[d * 3], ny = nr[d * 3 + 1], nz = nr[d * 3 + 2];
                // the bake-time light of a culled face is its emptied cell's (0 until the client's light engine catches up)
                float qw = culled[qi] ? 0 : rw;
                float lift = loose[qi] ? looseLift : 1;
                for (int v = 0; v < 4; v++) {
                    int i = (qi * 4 + v) * 3, u = (qi * 4 + v) * 2, rv = qi * 4 + v;
                    int col, li;
                    if (qw >= 1) {
                        col = rcol[rv];
                        li = rlight[rv];
                    } else {
                        col = qw <= 0 ? rself[rv] : Packed.srgbLerp(qw, rself[rv], rcol[rv]);
                        int rl = rlight[rv];
                        li = Math.round(pu + ((rl & 0xFFFF) - pu) * qw) | Math.round(pv + ((rl >>> 16) - pv) * qw) << 16;
                    }
                    if (lc != null && lc[rv] != 0) {
                        col = Packed.srgbLerp(lw, col, lc[rv]);
                        int ll = llight[rv];
                        li = Math.round((li & 0xFFFF) + ((ll & 0xFFFF) - (li & 0xFFFF)) * lw) | Math.round((li >>> 16) + ((ll >>> 16) - (li >>> 16)) * lw) << 16;
                    }
                    if (emission[qi] > 0) li = Packed.light(Math.max(Packed.block(li), emission[qi]), Packed.sky(li));
                    float tu = uv[u], tw = uv[u + 1];
                    if (snap && lc[rv] != 0) {
                        tu = luv[u];
                        tw = luv[u + 1];
                    }
                    float px = pos[i] + gx * off[i], py = pos[i + 1] + gy * off[i + 1], pz = pos[i + 2] + gx * off[i + 2], shd = sh[d];
                    if (snap) {
                        // toward the block grid, on top of the bounce: the world offset through this frame's inverted pose
                        inv.transformDirection(to[i] * lw, to[i + 1] * lw, to[i + 2] * lw, tv);
                        px += tv.x;
                        py += tv.y;
                        pz += tv.z;
                        shd += (ls[d] - shd) * lw;
                    }
//? if >=1.21 {
                    vc.addVertex(m, px, py, pz)
                        .setColor(Packed.scaleRGB(col, shd * lift)).setUv(tu, tw).setOverlay(OverlayTexture.NO_OVERLAY).setLight(li)
                        .setNormal(nx, ny, nz);
//?} else {
/*                    int argb = Packed.scaleRGB(col, shd * lift);
                    vc.vertex(m, px, py, pz)
                        .color(argb >> 16 & 0xFF, argb >> 8 & 0xFF, argb & 0xFF, argb >>> 24).uv(tu, tw).overlayCoords(OverlayTexture.NO_OVERLAY)
                        .uv2(li).normal(nx, ny, nz).endVertex();
*///?}
                }
            }
            if (open >= 0) IrisCompat.end(vc);
            ClientFalls.spent += System.nanoTime() - t0;
        }
    }
}
