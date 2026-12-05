package io.github.profetgit.vanillatimber.server;

import io.github.profetgit.vanillatimber.core.FallSpec;
import io.github.profetgit.vanillatimber.core.Layout;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongHeapPriorityQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

/**
 * The chop's scan on the live level, ported from the 1.3.6 job ({@code job/p2..p8}, {@code flood/*}, {@code own/*},
 * {@code leaves/*}, {@code fall/*}). Unlike the pack it never removes blocks to look: the tree's own cells count as
 * open wherever 1.3.6 had already taken them out.
 *
 * <p>Ownership between touching trees, placed logs, the build rules, decor and the creaking heart as 1.3.6; a tree over
 * {@code max_logs} is left alone (1.3.6 felled its first logs).
 */
public final class TreeScan {
    public static final TagKey<Block> LOGS = TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("timber", "logs"));
    public static final TagKey<Block> PASSABLE = TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("timber", "passable"));
    public static final TagKey<Block> GAP_OPEN = TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("timber", "gap_open"));
    /** Set by the last {@link #scan}: it gave up because the tree has more logs than {@code max_logs}. */
    public static volatile boolean tooBig;
    /** Why the last {@link #scan} found no tree (tests and debug logging), or null when it found one. */
    public static volatile String why;
    public static final TagKey<Block> NOT_GROUND = TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("timber", "not_ground"));
    public static final TagKey<Block> DECOR = TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("timber", "decor"));
    public static final TagKey<Block> HANGING = TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("timber", "hanging"));
    public static final TagKey<Block> RISING = TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("timber", "rising"));
    /** Never taken as decor, whatever the support rule says (a pack or player's opt-out). */
    public static final TagKey<Block> KEEP = TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("timber", "keep"));
    static final int[] TRIES = {3375, -3375, 0, 6750, -6750, 9000, -9000};
    /** Fall directions tried with {@code land_blocks} on: the facing axis, then the side axes (never back at the player). */
    static final int[] AXIS_TRIES = {0, 9000, -9000};
    /** 1.3.6's face order (+x, -x, +y, -y, +z, -z), which decides what the walk takes first at the cap. */
    private static final Direction[] FACES = {Direction.EAST, Direction.WEST, Direction.UP, Direction.DOWN, Direction.SOUTH, Direction.NORTH};
    /** Offsets within 1.5 blocks (faces and edges): ground logs this close are one seed ({@code own/seed_grow}). */
    private static final int[][] NEAR;

    static {
        List<int[]> near = new ArrayList<>();
        for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
            int d2 = dx * dx + dy * dy + dz * dz;
            if (d2 > 0 && d2 <= 2) near.add(new int[] {dx, dy, dz});
        }
        NEAR = near.toArray(new int[0][]);
    }

    /** Bits of one field in {@link #spread}'s queue entries: room for a million nodes (a flood stops under 20000). */
    private static final int NODE = 20;

    /** A straight trunk this tall over the ground is one even when its crown is not straight over it. */
    private static final int TALL = 12;

    /** Trunks whose wood meets face to face on this many levels in a row, over both their feet, are one tree. */
    private static final int JOINED = 3;

    /** The same for wood with no trunk beside a trunk: it is no tree of its own, so it takes less to belong to one. */
    private static final int LEANS = 2;

    /** The widest a tree's own feet stand apart: wood further across is never compared (and a forest stays cheap). */
    private static final int SPAN = 8;

    /** The straight wood over the ground cell {@code cell}: its column, that cell's height and the highest it reaches. */
    private record Run(long column, int foot, int head, int cell) {}

    private TreeScan() {}

    static boolean natural(BlockState s) {
        return TreeType.naturalLeaf(s);
    }

    /** The tree the chop at {@code origin} (already broken; it was {@code chopped}) would fell, or null. */
    public static Tree scan(ServerLevel level, BlockPos origin, BlockState chopped, float playerYaw) {
        return scan(level, origin, chopped, playerYaw, null);
    }

    /**
     * As {@link #scan(ServerLevel, BlockPos, BlockState, float)}, for chop mode's final chop through a layer ({@code cut},
     * packed cells, the origin among them; null for a classic chop): the layer's cells are gone with the origin, the
     * footprint is the layer, and the tree hangs when the layer was all of its trunk at that height.
     */
    public static Tree scan(ServerLevel level, BlockPos origin, BlockState chopped, float playerYaw, long[] cutCells) {
        LongOpenHashSet cut = cutCells == null ? null : new LongOpenHashSet(cutCells);
        Block log = chopped.getBlock();
        tooBig = false;
        TreeType type = TreeTypes.forTrunk(chopped);
        why = null;
        if (type == null) return no("not a trunk");
        boolean connected = type.rule() == TreeType.Rule.CONNECTED;
        int radius = Config.radius(), maxLogs = Config.maxLogs(), maxBlocks = Config.maxBlocks();
        Placed placed = Placed.get(level);
        boolean protect = Config.on(Config.Key.PROTECT);
        // flood (1.3.6 flood/*): 26 neighbours of the same wood (Wood.joins) within the radius across, plus creaking hearts on a
        // face; node 0 is the chopped cell. Placed logs are walked through but never owned.
        List<BlockPos> nodes = new ArrayList<>();
        Long2IntOpenHashMap index = new Long2IntOpenHashMap();
        index.defaultReturnValue(-1);
        LongOpenHashSet seen = new LongOpenHashSet();
        BitSet ground = new BitSet(), mine = new BitSet(), heart = new BitSet();
        nodes.add(origin);
        index.put(origin.asLong(), 0);
        seen.add(origin.asLong());
        if (ground(level.getBlockState(origin.below()), log, type)) ground.set(0);
        int floodLogs = 0;
        for (int i = 0; i < nodes.size(); i++) {
            BlockPos p = nodes.get(i);
            // the chopped cell (and a chop-mode layer's) is already gone: it was the chopped block
            BlockState here = level.getBlockState(p), from = i == 0 || here.isAir() ? chopped : here;
            for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dy == 0 && dz == 0) continue;
                BlockPos q = p.offset(dx, dy, dz);
                if (seen.contains(q.asLong())) continue;
                BlockState s = level.getBlockState(q);
                boolean face = Math.abs(dx) + Math.abs(dy) + Math.abs(dz) == 1;
                if (heartBlock(s)) {
                    if (!face) continue;
                    seen.add(q.asLong());
                    heart.set(nodes.size());
                } else {
                    boolean joins = Wood.joins(log, from, s, dy == 1 && dx == 0 && dz == 0);
                    // wood that doesn't join from here may still join from the block under it
                    if (joins || !Wood.sameWood(log, s)) seen.add(q.asLong());
                    if (!joins || Math.abs(q.getX() - origin.getX()) > radius || Math.abs(q.getZ() - origin.getZ()) > radius) continue;
                    // max_logs is one tree's size, checked once the logs have owners; the flood also walks the touching
                    // trees, and stops for good at four times that
                    if (floodLogs >= 4 * maxLogs) {
                        tooBig = true;
                        return no("too big");
                    }
                    floodLogs++;
                    if (ground(level.getBlockState(q.below()), log, type)) ground.set(nodes.size());
                    if (protect && placed.holds(level, q) || placed.landedHolds(level, q)) mine.set(nodes.size());
                }
                index.put(q.asLong(), nodes.size());
                nodes.add(q);
            }
        }
        if (floodLogs == 0) return no("no logs above");

        // ownership (own/*): ground logs within 1.5 of each other seed one label (more when the cluster holds trunks that
        // stand apart), then the labels spread together (spread: straight up first); the tree is the chopped cell's label
        int n = nodes.size();
        int[] label = new int[n];
        IntArrayList next = new IntArrayList();
        IntArrayList stack = new IntArrayList();
        int labels = 0;
        List<Run> trunks = new ArrayList<>();
        // the straight wood of each ground cluster that has no trunk
        List<List<Run>> bare = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            if (!ground.get(i) || mine.get(i) || label[i] != 0) continue;
            int mark = ++labels, first = next.size();
            label[i] = mark;
            next.add(i);
            stack.add(i);
            while (!stack.isEmpty()) {
                BlockPos p = nodes.get(stack.popInt());
                for (int[] o : NEAR) {
                    int k = index.get(BlockPos.asLong(p.getX() + o[0], p.getY() + o[1], p.getZ() + o[2]));
                    if (k < 0 || !ground.get(k) || mine.get(k) || label[k] != 0) continue;
                    label[k] = mark;
                    next.add(k);
                    stack.add(k);
                }
            }
            labels += split(level, type, nodes, index, mine, cut, label, next.subList(first, next.size()), labels, trunks, bare);
        }
        join(nodes, mine, cut, label, trunks, bare);
        spread(nodes, index, label, mine, next);
        int tree = label[0];
        if (tree == 0) {
            tree = label[0] = -1;
            spread(nodes, index, label, mine, IntArrayList.of(0));
        }
        List<BlockPos> ours = new ArrayList<>();
        BitSet oursHeart = new BitSet(), oursGround = new BitSet();
        int owned = 0;
        for (int i = 0; i < n; i++) {
            if (label[i] != tree) continue;
            if (heart.get(i)) oursHeart.set(ours.size());
            else if (i > 0) owned++;
            if (ground.get(i)) oursGround.set(ours.size());
            ours.add(nodes.get(i));
        }
        if (owned == 0) return no("owned by another tree");
        if (owned > maxLogs) {
            tooBig = true;
            return no("too big");
        }
        // build rules (job/p2): leaves touching the owned logs, at least one per 8 logs, and natural leaves 1-2 above the top
        int leafCount = 0, top = Integer.MIN_VALUE;
        for (BlockPos p : ours) {
            for (Direction d : Direction.values()) if (type.isCrown(level.getBlockState(p.relative(d)))) leafCount++;
            top = Math.max(top, p.getY());
        }
        // a connected crown (fungus hat, mushroom cap) touches its stem only at the top: no per-log ratio
        if (leafCount <= 0 || !connected && leafCount * 8 < owned) return no("build: " + leafCount + " crown faces on " + owned + " logs");
        // 1.3.6: a crown block 1-2 straight above a top log. A random-spread crown (azalea) misses that cell ~6% of the
        // time, so a top log inside the crown counts too: crown on 2+ of its four sides or of the four around the cell above
        boolean crown = false;
        for (BlockPos p : ours) {
            if (p.getY() >= top - 1 && crowned(level, type, p)) {
                crown = true;
                break;
            }
        }
        if (!crown) return no("build: no crown over or around the top");
        // a tree with a fence post, plank, barrel or the like against its wood is part of a build (a village house's garden
        // tree, a hut with a trunk through it): a natural tree has none, and a lantern or ladder on it is the tree's decor
        for (int j = 0; !OLD_LEAVES && j < ours.size(); j++) {
            if (oursHeart.get(j)) continue;
            BlockPos p = ours.get(j);
            for (Direction d : Direction.values()) {
                if (built(level.getBlockState(p.relative(d)))) return no("build: " + level.getBlockState(p.relative(d)).getBlock().getDescriptionId() + " against the trunk");
            }
        }
        BlockPos base = null, lowest = null;
        int total = 1;
        for (int j = 0; j < ours.size(); j++) {
            BlockPos p = ours.get(j);
            if (oursHeart.get(j)) continue;
            if (!p.equals(origin)) total++;
            if (lowest == null || lower(p, lowest)) lowest = p;
            if (oursGround.get(j) && (base == null || lower(p, base))) base = p;
        }
        if (base == null) base = lowest;
        int oy = origin.getY();
        List<BlockPos> logs = new ArrayList<>();
        List<BlockPos> kept = new ArrayList<>();
        List<BlockPos> roots = new ArrayList<>();
        for (int j = 0; j < ours.size(); j++) {
            BlockPos p = ours.get(j);
            if (p.getY() < oy) continue;
            kept.add(p);
            if (oursGround.get(j) && !oursHeart.get(j)) roots.add(p);
            if (!oursHeart.get(j) && !p.equals(origin) && (cut == null || !cut.contains(p.asLong()))) logs.add(p);
        }
        ours = kept;
        if (logs.isEmpty()) return no("nothing above the cut");

        // footprint: our cells at the cut level next to the chop; gap: open cells under it
        int fx0 = Integer.MAX_VALUE, fx1 = Integer.MIN_VALUE, fz0 = Integer.MAX_VALUE, fz1 = Integer.MIN_VALUE, by = oy;
        int gap = 99, low = 0, cutLow = 0;
        for (BlockPos p : ours) {
            if (p.getY() != oy) continue;
            low++;
            if (cut != null ? !cut.contains(p.asLong()) : Math.abs(p.getX() - origin.getX()) > 1 || Math.abs(p.getZ() - origin.getZ()) > 1) continue;
            cutLow++;
            fx0 = Math.min(fx0, p.getX());
            fx1 = Math.max(fx1, p.getX());
            fz0 = Math.min(fz0, p.getZ());
            fz1 = Math.max(fz1, p.getZ());
            int c = 0;
            BlockPos.MutableBlockPos m = p.mutable().move(0, -1, 0);
            while (level.getBlockState(m).is(GAP_OPEN) && c < 17) {
                c++;
                m.move(0, -1, 0);
            }
            gap = Math.min(gap, c);
        }
        if (gap >= 17) gap = 0;

        // leaves by the distance rule (leaves/*), then the logs, each taking its decor (decor/*) as it goes
        Take take = new Take(level, maxBlocks, type);
        if (connected) {
            // every stem block of this tree, under the cut too: none of them is a neighbour's
            List<BlockPos> own = new ArrayList<>();
            for (int i = 0; i < n; i++) if (label[i] == tree) own.add(nodes.get(i));
            take.connected(ours, own, take.neighbours(ours, own, cut, placed, origin, radius), origin, radius);
        }
        else {
            for (BlockPos p : ours) take.leaves(p, 1);
            take.measured(ours);
            take.decaying();
        }
        for (BlockPos p : logs) {
            take.blocks++;
            take.around(p);
        }
        take.dependents(logs);
        List<BlockPos> leaves = take.crown;
        LongOpenHashSet treeLogs = new LongOpenHashSet();
        for (BlockPos p : logs) treeLogs.add(p.asLong());
        if (cut != null) treeLogs.addAll(cut);
        // decor and the crown are the tree's own cells for the sweep (vanilla leaves are open anyway; a fungus hat,
        // a mushroom cap or a data type's crown is not)
        for (BlockPos p : leaves) treeLogs.add(p.asLong());
        int ymax = by, lymin = Integer.MAX_VALUE;
        for (int i = 0; i < leaves.size(); i++) {
            if (take.decor.get(i)) continue;
            BlockPos p = leaves.get(i);
            ymax = Math.max(ymax, p.getY());
            lymin = Math.min(lymin, p.getY());
        }
        for (BlockPos p : logs) ymax = Math.max(ymax, p.getY());

        // pivot and the fall direction
        int fcx = (fx0 + fx1 + 1) * 500, fcz = (fz0 + fz1 + 1) * 500;
        // classic: 1.3.6 caps the base at 2 wide; a chop-mode layer tips about its real footprint
        int w = Math.max(fx1 - fx0, fz1 - fz0) + 1;
        if (cut == null) w = Math.min(w, 2);
        int hw = w * 500 - 10, lz = -hw;
        int py0 = by * 1000 + 2 - gap * 1000;
        int h = ymax - by + 1;
        // land_blocks: the tree falls along an axis, so it lies down as a straight row of blocks (user 2026-11-18: "make
        // the trees only fall a given axis, not diagonally"); the facing axis first, the two side axes if it is blocked
        boolean axis = Config.get(Config.Key.LAND_BLOCKS) > 0 && Config.on(Config.Key.ANIMATION);
        int pyaw = axis ? Math.floorMod((int) Math.round(playerYaw / 90.0) * 9000, 36000) : Layout.snapYaw(playerYaw);
        int[] tries = axis ? AXIS_TRIES : TRIES;
        Sweep sw = new Sweep(level, treeLogs, fcx, py0, fcz, hw, lz, h);
        int best = -1, byaw = pyaw;
        boolean done = false;
        for (int i = 0; i < tries.length && !(axis ? done : i >= 2 && done); i++) {
            int yaw = Math.floorMod(pyaw + tries[i], 36000);
            int th = sw.sweep(yaw);
            if (th > best) {
                best = th;
                byaw = yaw;
            }
            if (th >= 8500) done = true;
        }
        int dr = 0;
        if (best >= 13500) {
            best = 10500;
            dr = sw.drop(byaw);
        }

        int bin = byaw / 1125;
        int px = Layout.pivotX(fcx, hw, bin), pz = Layout.pivotZ(fcz, hw, bin);
        // 1.3.6: one log at the cut level; a chop-mode layer cut hangs when it took the whole trunk there (a 2x2's four)
        boolean hang = (cut == null ? low == 1 : low == cutLow) && lymin > oy;
        int py = py0 + gap * 1000 + (hang ? 1000 : 0);
        BlockPos anchorCell = BlockPos.containing(px / 1000.0, py / 1000.0, pz / 1000.0);
        BlockPos anchor = null;
        List<Tree.Part> parts = new ArrayList<>(leaves.size() + logs.size());
        int km = 0, cw = 600;
        for (int pass = 0; pass < 2; pass++) {
            List<BlockPos> list = pass == 0 ? leaves : logs;
            for (int i = 0; i < list.size(); i++) {
                BlockPos p = list.get(i);
                int wx = p.getX() * 1000 - px, wy = p.getY() * 1000 - py, wz = p.getZ() * 1000 - pz;
                int k = Layout.ring(wy), tx = Layout.tx(wx, wz, bin);
                if (pass == 1) km = Math.max(km, k);
                else cw = Math.max(cw, Math.abs(tx) + 500);
                parts.add(new Tree.Part(p, level.getBlockState(p), pass == 0, tx, wy, Layout.tz(wx, wz, bin), k));
                if (p.equals(anchorCell)) anchor = p;
            }
        }
        boolean[] logRings = new boolean[km + 1];
        for (Tree.Part part : parts) if (!part.leaf()) logRings[part.k()] = true;
        int rs = lymin == Integer.MAX_VALUE ? h : lymin - by - (hang ? 1 : 0);
        FallSpec spec = FallSpec.sized(h, best / 100.0, gap, hang, dr, km, rs);
        BlockState leaf = take.lastLeaf == null ? null : level.getBlockState(take.lastLeaf);
        return new Tree(origin, parts, px, py, pz, bin, spec, logRings, anchor, gap, hang, logs.size(), take.leafCount, hw,
            Math.min(cw, 4000), chopped, leaf, roots, base.immutable(), total, take.watch);
    }

    /**
     * Test switch for before/after runs: "true" = the scan as released in 2.4.32 (no {@link Take#decaying}, no {@link #built});
     * "pre238" = also without 2.3.8+'s work on leftover leaves ({@link Take#measured}, {@code Fall.wake}, {@code Fall.sweep}).
     */
    static final String OLD = System.getProperty("vanilla_timber.test.oldleaves", "false");
    private static final boolean OLD_LEAVES = OLD.equals("true") || OLD.equals("pre238");

    /** Blocks people build with: against a trunk they make it part of a build, not a tree. */
    private static boolean built(BlockState s) {
        return s.is(BlockTags.PLANKS) || s.is(BlockTags.FENCES) || s.is(BlockTags.FENCE_GATES) || s.is(BlockTags.WALLS) || s.is(BlockTags.STAIRS)
            || s.is(BlockTags.SLABS) || s.is(BlockTags.DOORS) || s.is(BlockTags.TRAPDOORS) || s.is(Blocks.BARREL) || s.is(Blocks.CHEST)
            || s.is(Blocks.TRAPPED_CHEST) || s.is(Blocks.CRAFTING_TABLE) || s.is(Blocks.FURNACE);
    }

    private static boolean lower(BlockPos a, BlockPos b) {
        if (a.getY() != b.getY()) return a.getY() < b.getY();
        if (a.getX() != b.getX()) return a.getX() < b.getX();
        return a.getZ() < b.getZ();
    }

    /** A trunk cell stands on ground unless the block below is {@code #timber:not_ground}, its own trunk or crown (a mushroom stem on a stem). */
    private static boolean ground(BlockState below, Block log, TreeType type) {
        return !below.is(NOT_GROUND) && !Wood.sameWood(log, below) && !type.isCrown(below);
    }

    private static Tree no(String reason) {
        why = reason;
        return null;
    }

    private static boolean heartBlock(BlockState s) {
//? if >=1.21.4 {
        return s.is(Blocks.CREAKING_HEART);
//?} else {
        /*return false;
*///?}
    }

    /** One 26-step layer at a time from {@code front}: unowned, unplaced nodes take the label of the node that reaches them first. */
    /** Whether the trunk cell {@code p} ends in a crown: a crown block 1-2 above it, or around it or the cell over it. */
    private static boolean crowned(ServerLevel level, TreeType type, BlockPos p) {
        if (type.isCrown(level.getBlockState(p.above())) || type.isCrown(level.getBlockState(p.above(2)))) return true;
        int side = 0, over = 0;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            if (type.isCrown(level.getBlockState(p.relative(d)))) side++;
            if (type.isCrown(level.getBlockState(p.above().relative(d)))) over++;
        }
        return side >= 2 || over >= 2;
    }

    /**
     * Trees that only touch at the ground. A trunk in {@code cluster} (ground cells, all labelled {@code labels}) is a
     * ground cell with wood straight over it, ending in a crown or {@link #TALL}; trunk cells that meet face to face, seen
     * from above, are one (a 2x2, a thick giant). Trunks that stand apart (roots between them, or only corners touching)
     * get a label each, and the other ground cells go to the nearest. Returns how many labels were added. The cluster's
     * trunks go into {@code found}; the straight wood of a cluster with none into {@code bare}.
     */
    private static int split(ServerLevel level, TreeType type, List<BlockPos> nodes, Long2IntOpenHashMap index, BitSet mine,
            LongOpenHashSet cut, int[] label, IntList cluster, int labels, List<Run> found, List<List<Run>> bare) {
        Long2ObjectOpenHashMap<IntArrayList> trunks = new Long2ObjectOpenHashMap<>();
        List<Run> straight = new ArrayList<>();
        int before = found.size();
        for (int j = 0; j < cluster.size(); j++) {
            BlockPos p = nodes.get(cluster.getInt(j)), top = p;
            while (true) {
                BlockPos up = top.above();
                int k = index.get(up.asLong());
                // a chop-mode layer's cells are gone but the trunk went through them
                if (k >= 0 ? mine.get(k) : cut == null || !cut.contains(up.asLong())) break;
                top = up;
            }
            int rise = top.getY() - p.getY();
            Run run = new Run(BlockPos.asLong(p.getX(), 0, p.getZ()), p.getY(), top.getY(), cluster.getInt(j));
            if (rise >= TALL || rise >= 3 && crowned(level, type, top)) {
                trunks.computeIfAbsent(run.column(), c -> new IntArrayList()).add(run.cell());
                found.add(run);
            } else if (rise >= LEANS) {
                straight.add(run);
            }
        }
        if (found.size() == before && !straight.isEmpty()) bare.add(straight);
        if (trunks.size() < 2) return 0;
        LongArrayList columns = new LongArrayList(trunks.keySet());
        columns.sort(null);
        LongOpenHashSet left = new LongOpenHashSet(columns);
        IntOpenHashSet open = new IntOpenHashSet(cluster);
        IntArrayList front = new IntArrayList();
        LongArrayList queue = new LongArrayList();
        int added = -1;
        for (long start : columns) {
            if (!left.remove(start)) continue;
            // the first trunk keeps the cluster's label
            added++;
            queue.add(start);
            while (!queue.isEmpty()) {
                long c = queue.popLong();
                for (int k : trunks.get(c)) {
                    label[k] = labels + added;
                    front.add(k);
                    open.remove(k);
                }
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    long beside = BlockPos.offset(c, d);
                    if (left.remove(beside)) queue.add(beside);
                }
            }
        }
        if (added == 0) return 0;
        for (int j = 0; j < front.size(); j++) {
            int from = front.getInt(j);
            BlockPos p = nodes.get(from);
            for (int[] o : NEAR) {
                int k = index.get(BlockPos.asLong(p.getX() + o[0], p.getY() + o[1], p.getZ() + o[2]));
                if (k < 0 || !open.remove(k)) continue;
                label[k] = label[from];
                front.add(k);
            }
        }
        return added;
    }

    /**
     * Trunks that grow into one another above the ground are one tree, whichever ground they stand on (a giant on several
     * feet); so is a cluster with no trunk of its own that grows into one (its buttress). Their labels become one.
     */
    private static void join(List<BlockPos> nodes, BitSet mine, LongOpenHashSet cut, int[] label, List<Run> trunks, List<List<Run>> bare) {
        // the wood at each height looked at, numbered by piece
        Int2ObjectOpenHashMap<Long2IntOpenHashMap> slices = new Int2ObjectOpenHashMap<>();
        for (int i = 0; i < trunks.size(); i++) for (int j = i + 1; j < trunks.size(); j++) {
            int keep = label[trunks.get(i).cell()], other = label[trunks.get(j).cell()];
            if (keep != other && joined(nodes, mine, cut, slices, trunks.get(i), trunks.get(j), JOINED)) relabel(label, other, keep);
        }
        for (List<Run> foot : bare) {
            grown:
            for (Run run : foot) for (Run trunk : trunks) {
                if (!joined(nodes, mine, cut, slices, run, trunk, LEANS)) continue;
                relabel(label, label[run.cell()], label[trunk.cell()]);
                break grown;
            }
        }
    }

    private static void relabel(int[] label, int from, int to) {
        for (int i = 0; i < label.length; i++) if (label[i] == from) label[i] = to;
    }

    /** Whether the wood over two ground cells is one piece on {@code levels} levels in a row above both of them. */
    private static boolean joined(List<BlockPos> nodes, BitSet mine, LongOpenHashSet cut, Int2ObjectOpenHashMap<Long2IntOpenHashMap> slices,
            Run a, Run b, int levels) {
        if (Math.abs(BlockPos.getX(a.column()) - BlockPos.getX(b.column())) > SPAN
                || Math.abs(BlockPos.getZ(a.column()) - BlockPos.getZ(b.column())) > SPAN) return false;
        int run = 0, top = Math.min(a.head(), b.head());
        for (int y = Math.max(a.foot(), b.foot()) + 1; y <= top; y++) {
            Long2IntOpenHashMap slice = slices.get(y);
            if (slice == null) slices.put(y, slice = slice(nodes, mine, cut, y));
            int piece = slice.get(BlockPos.asLong(BlockPos.getX(a.column()), y, BlockPos.getZ(a.column())));
            run = piece != 0 && piece == slice.get(BlockPos.asLong(BlockPos.getX(b.column()), y, BlockPos.getZ(b.column()))) ? run + 1 : 0;
            if (run >= levels) return true;
        }
        return false;
    }

    /** The wood at height {@code y}, each cell numbered (from 1) by the face-connected piece it belongs to. */
    private static Long2IntOpenHashMap slice(List<BlockPos> nodes, BitSet mine, LongOpenHashSet cut, int y) {
        LongOpenHashSet wood = new LongOpenHashSet();
        for (int i = 0; i < nodes.size(); i++) if (!mine.get(i) && nodes.get(i).getY() == y) wood.add(nodes.get(i).asLong());
        // a chop-mode layer's cells are gone but the trunk went through them
        if (cut != null) for (long c : cut) if (BlockPos.getY(c) == y) wood.add(c);
        Long2IntOpenHashMap pieces = new Long2IntOpenHashMap();
        LongArrayList open = new LongArrayList();
        int count = 0;
        for (long start : wood.toLongArray()) {
            if (pieces.containsKey(start)) continue;
            pieces.put(start, ++count);
            open.add(start);
            while (!open.isEmpty()) {
                long c = open.popLong();
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    long beside = BlockPos.offset(c, d);
                    if (!wood.contains(beside) || pieces.containsKey(beside)) continue;
                    pieces.put(beside, count);
                    open.add(beside);
                }
            }
        }
        return pieces;
    }

    /**
     * Each seed's label spreads over the 26 neighbours; a cell goes to the label that reaches it with the least travel
     * sideways and down, then in the fewest steps. So a trunk standing over its own base stays its own, however a
     * neighbour's branch touches it. Cells labelled before the call are left alone.
     */
    private static void spread(List<BlockPos> nodes, Long2IntOpenHashMap index, int[] label, BitSet mine, IntArrayList seeds) {
        long[] best = new long[nodes.size()];
        Arrays.fill(best, Long.MAX_VALUE);
        // queue entry: travel, steps, node, NODE bits each
        LongHeapPriorityQueue queue = new LongHeapPriorityQueue();
        for (int j = 0; j < seeds.size(); j++) {
            best[seeds.getInt(j)] = 0;
            queue.enqueue(seeds.getInt(j));
        }
        while (!queue.isEmpty()) {
            long entry = queue.dequeueLong();
            int from = (int) (entry & (1 << NODE) - 1);
            if (entry >>> NODE != best[from]) continue;
            BlockPos p = nodes.get(from);
            for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
                int k = index.get(BlockPos.asLong(p.getX() + dx, p.getY() + dy, p.getZ() + dz));
                if (k < 0 || mine.get(k) || label[k] != 0 && best[k] == Long.MAX_VALUE) continue;
                long travel = Math.abs(dx) + Math.abs(dz) + (dy < 0 ? 1 : 0);
                long cost = best[from] + (travel << NODE) + 1;
                if (cost >= best[k]) continue;
                best[k] = cost;
                label[k] = label[from];
                queue.enqueue(cost << NODE | k);
            }
        }
    }

    private record Reach(List<BlockPos> cells, Long2IntOpenHashMap steps) {}

    /** The crown walk: leaves (in order, decor interleaved where 1.3.6 took it) under the {@code max_blocks} cap. */
    private static final class Take {
        final ServerLevel level;
        final int max;
        final TreeType type;
        final List<BlockPos> crown = new ArrayList<>();
        final BitSet decor = new BitSet();
        final LongOpenHashSet taken = new LongOpenHashSet();
        int blocks, leafCount;
        BlockPos lastLeaf;
        /** Blocks that stand on the tree but whose own survival check cannot run without it ({@link Support}): popped after the fall if they cannot stay. */
        final List<BlockPos> watch = new ArrayList<>();
        /** The connected walk's own stems, the stems of the trees whose crowns it can reach, and the crown blocks it left to them. */
        List<BlockPos> own = List.of(), others = List.of();
        final LongOpenHashSet rejected = new LongOpenHashSet();

        Take(ServerLevel level, int max, TreeType type) {
            this.level = level;
            this.max = max;
            this.type = type;
        }

        /** PRD 5.3 connected rule: crown blocks touching the trunk, then each other through up to max_crown_gap cells, within the radius. */
        void connected(List<BlockPos> trunk, List<BlockPos> own, List<BlockPos> others, BlockPos origin, int radius) {
            this.own = own;
            this.others = others;
            int reach = 1 + type.maxCrownGap();
            java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<>();
            for (BlockPos p : trunk) visit(p, 1, origin, radius, queue);
            while (!queue.isEmpty() && blocks < max) visit(queue.poll(), reach, origin, radius, queue);
            // the particles' block: the crown's commonest (a fungus's wart, not the shroomlight it took last)
            java.util.Map<net.minecraft.world.level.block.Block, Integer> count = new java.util.HashMap<>();
            int most = 0;
            for (BlockPos q : crown) {
                int c = count.merge(level.getBlockState(q).getBlock(), 1, Integer::sum);
                if (c > most) {
                    most = c;
                    lastLeaf = q;
                }
            }
        }

        /**
         * The stems of other trees of this kind (placed blocks aside) near any crown block the connected walk can get to.
         * In a nether forest the caps touch while the stems stand apart, so the walk has to know them before it starts.
         */
        List<BlockPos> neighbours(List<BlockPos> trunk, List<BlockPos> own, LongOpenHashSet cut, Placed placed, BlockPos origin, int radius) {
            LongOpenHashSet known = new LongOpenHashSet(), seen = new LongOpenHashSet();
            for (BlockPos p : own) known.add(p.asLong());
            if (cut != null) known.addAll(cut);
            known.add(origin.asLong());
            List<BlockPos> found = new ArrayList<>();
            java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<>(trunk);
            int stems = trunk.size(), wide = 1 + type.maxCrownGap();
            while (!queue.isEmpty() && seen.size() < 4 * max) {
                BlockPos from = queue.poll();
                int reach = stems-- > 0 ? 1 : wide;
                for (int dy = -reach; dy <= reach; dy++) for (int dx = -reach; dx <= reach; dx++) for (int dz = -reach; dz <= reach; dz++) {
                    BlockPos q = from.offset(dx, dy, dz);
                    BlockState s = level.getBlockState(q);
                    if (type.isCrown(s)) {
                        if (Math.abs(q.getX() - origin.getX()) <= radius && Math.abs(q.getZ() - origin.getZ()) <= radius && seen.add(q.asLong())) queue.add(q);
                    } else if (TreeTypes.forTrunk(s) == type && !placed.holds(level, q) && known.add(q.asLong())) stem(q, known, placed, found);
                }
            }
            return found;
        }

        /** Adds the whole stem through {@code start} to {@code found} (a stem is far smaller than the cap of 256). */
        private void stem(BlockPos start, LongOpenHashSet known, Placed placed, List<BlockPos> found) {
            int first = found.size();
            found.add(start);
            for (int i = first; i < found.size() && found.size() - first < 256; i++) {
                for (int[] o : NEAR) {
                    BlockPos q = found.get(i).offset(o[0], o[1], o[2]);
                    if (TreeTypes.forTrunk(level.getBlockState(q)) == type && !placed.holds(level, q) && known.add(q.asLong())) found.add(q);
                }
            }
        }

        private void visit(BlockPos from, int reach, BlockPos origin, int radius, java.util.ArrayDeque<BlockPos> queue) {
            for (int dy = -reach; dy <= reach; dy++) for (int dx = -reach; dx <= reach; dx++) for (int dz = -reach; dz <= reach; dz++) {
                if (dx == 0 && dy == 0 && dz == 0) continue;
                BlockPos q = from.offset(dx, dy, dz);
                if (Math.abs(q.getX() - origin.getX()) > radius || Math.abs(q.getZ() - origin.getZ()) > radius) continue;
                if (taken.contains(q.asLong()) || rejected.contains(q.asLong()) || !type.isCrown(level.getBlockState(q))) continue;
                if (!nearerOurs(q)) {
                    rejected.add(q.asLong());
                    continue;
                }
                if (blocks >= max) return;
                taken.add(q.asLong());
                blocks++;
                leafCount++;
                lastLeaf = q;
                crown.add(q);
                around(q);
                BlockPos up = q.above();
                if (level.getBlockState(up).is(Blocks.SNOW)) decor(up);
                queue.add(q);
            }
        }

        /** A crown block belongs to the tree whose nearest stem is closest (a tie stays with this tree), so a crowded fungus forest keeps its neighbours' crowns. */
        private boolean nearerOurs(BlockPos q) {
            if (others.isEmpty()) return true;
            double mine = nearest(q, own), theirs = nearest(q, others);
            return mine <= theirs;
        }

        private static double nearest(BlockPos q, List<BlockPos> logs) {
            double best = Double.MAX_VALUE;
            for (BlockPos p : logs) best = Math.min(best, p.distSqr(q));
            return best;
        }

        /**
         * Natural leaves next to {@code from} of distance {@code d} or more, then theirs above their own distance, up to 7.
         * 1.3.6 took exactly d (vanilla's rule, the same set while distances are settled); a rising chain also takes a
         * patch whose stored distances are stale (worldgen across a chunk corner leaves a swamp oak's quadrant one too high).
         */
        void leaves(BlockPos from, int d) {
            if (d > LeavesBlock.DECAY_DISTANCE) return;
            for (Direction dir : FACES) {
                BlockPos q = from.relative(dir);
                BlockState s = level.getBlockState(q);
                if (!natural(s) || !s.hasProperty(LeavesBlock.DISTANCE)) continue;
                int dq = s.getValue(LeavesBlock.DISTANCE);
                if (dq < d) continue;
                if (blocks >= max || !taken.add(q.asLong())) continue;
                blocks++;
                leafCount++;
                lastLeaf = q;
                crown.add(q);
                around(q);
                BlockPos up = q.above();
                if (level.getBlockState(up).is(Blocks.SNOW)) decor(up);
                leaves(q, dq + 1);
            }
        }

        /**
         * The stored distance is only as good as whoever wrote it: a leaf claiming to be nearer a log than it is breaks the
         * rising chain and stays, with everything behind it. So the leaves the walk missed are measured again from the logs
         * as they stand, and go if no log that stays is nearer than this tree's. With true distances this adds nothing.
         */
        void measured(List<BlockPos> trunk) {
            if (OLD.equals("pre238")) return;
            Reach mine = reach(trunk, s -> natural(s) && s.hasProperty(LeavesBlock.DISTANCE), LeavesBlock.DECAY_DISTANCE);
            List<BlockPos> missed = new ArrayList<>();
            for (BlockPos q : mine.cells.subList(trunk.size(), mine.cells.size())) if (!taken.contains(q.asLong())) missed.add(q);
            if (missed.isEmpty()) return;
            LongOpenHashSet felled = new LongOpenHashSet();
            for (BlockPos p : trunk) felled.add(p.asLong());
            // every leaf a standing log could reach a missed one through, then those that touch such a log
            Reach nearby = reach(missed, s -> s.hasProperty(LeavesBlock.DISTANCE), LeavesBlock.DECAY_DISTANCE - 1);
            List<BlockPos> beside = new ArrayList<>();
            for (BlockPos q : nearby.cells) {
                for (Direction dir : FACES) {
                    BlockPos log = q.relative(dir);
                    BlockState s = level.getBlockState(log);
                    if (!felled.contains(log.asLong()) && (s.is(BlockTags.LOGS) || TreeTypes.forTrunk(s) != null)) {
                        beside.add(q);
                        break;
                    }
                }
            }
            // those are 1 from their log already, so one step less
            Reach theirs = reach(beside, s -> s.hasProperty(LeavesBlock.DISTANCE), LeavesBlock.DECAY_DISTANCE - 1);
            for (BlockPos q : missed) {
                int other = theirs.steps.get(q.asLong());
                if (other >= 0 && other + 1 < mine.steps.get(q.asLong())) continue;
                if (blocks >= max) return;
                taken.add(q.asLong());
                blocks++;
                leafCount++;
                lastLeaf = q;
                crown.add(q);
                around(q);
                BlockPos up = q.above();
                if (level.getBlockState(up).is(Blocks.SNOW)) decor(up);
            }
        }

        /**
         * Leaves of this crown that were already decaying (distance 7, no log within reach) and touch a taken leaf, corners included: the walk
         * above never reaches them, vanilla would drop them in about a minute, so they go with the fall instead of hanging.
         * Only natural distance-7 leaves, only through each other, and never a persistent one, so a standing neighbour's crown (distance under 7) stays.
         */
        void decaying() {
            if (OLD_LEAVES) return;
            java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<>();
            for (int i = 0; i < crown.size(); i++) if (!decor.get(i)) queue.add(crown.get(i));
            while (!queue.isEmpty() && blocks < max) {
                BlockPos p = queue.poll();
                // corners too: worldgen leaves one-leaf tips that only touch the crown by an edge
                for (BlockPos near : BlockPos.betweenClosed(p.offset(-1, -1, -1), p.offset(1, 1, 1))) {
                    BlockPos q = near.immutable();
                    if (taken.contains(q.asLong())) continue;
                    BlockState s = level.getBlockState(q);
                    if (!natural(s) || !s.hasProperty(LeavesBlock.DISTANCE) || s.getValue(LeavesBlock.DISTANCE) < LeavesBlock.DECAY_DISTANCE) continue;
                    if (blocks >= max) return;
                    taken.add(q.asLong());
                    blocks++;
                    leafCount++;
                    lastLeaf = q;
                    crown.add(q);
                    around(q);
                    BlockPos up = q.above();
                    if (level.getBlockState(up).is(Blocks.SNOW)) decor(up);
                    queue.add(q);
                }
            }
        }

        /** The cells within {@code most} face steps of {@code from} through blocks passing {@code through}, nearest first. */
        private Reach reach(List<BlockPos> from, Predicate<BlockState> through, int most) {
            Reach r = new Reach(new ArrayList<>(from), new Long2IntOpenHashMap());
            r.steps.defaultReturnValue(-1);
            for (BlockPos p : from) r.steps.put(p.asLong(), 0);
            for (int i = 0; i < r.cells.size(); i++) {
                BlockPos p = r.cells.get(i);
                int next = r.steps.get(p.asLong()) + 1;
                if (next > most) continue;
                for (Direction dir : FACES) {
                    BlockPos q = p.relative(dir);
                    if (r.steps.containsKey(q.asLong()) || !through.test(level.getBlockState(q))) continue;
                    r.steps.put(q.asLong(), next);
                    r.cells.add(q);
                }
            }
            return r;
        }

        /** Decor on the six faces of a taken block. */
        void around(BlockPos p) {
            for (Direction dir : FACES) {
                BlockPos q = p.relative(dir);
                if (type.isDecor(level.getBlockState(q)) || dir == Direction.DOWN && loose(q)) decor(q);
            }
        }

        /**
         * A block of some mod's own hanging under a tree block with nothing under it: no collision, no fluid, no block entity,
         * drawn as a model (a plain {@code Block} vine such as Luminous Nether's ash vines is none of the vine classes or tags).
         * Floor plants are out because they stand on something sturdy; fire is out by class.
         */
        private boolean loose(BlockPos q) {
            BlockState s = level.getBlockState(q);
            if (s.isAir() || s.hasBlockEntity() || s.getBlock() instanceof BaseFireBlock || !s.getFluidState().isEmpty()) return false;
            if (s.getRenderShape() != RenderShape.MODEL || !s.getCollisionShape(level, q).isEmpty()) return false;
            BlockPos below = q.below();
            return !level.getBlockState(below).isFaceSturdy(level, below, Direction.UP);
        }

        /** One decor block, the vines or moss hanging straight below it, and twisting vines growing straight up from it. */
        void decor(BlockPos q) {
            if (!takeDecor(q)) return;
            for (BlockPos d = q.below(); (TreeType.hanging(level.getBlockState(d)) || loose(d)) && takeDecor(d); d = d.below()) { }
            for (BlockPos u = q.above(); level.getBlockState(u).is(RISING) && takeDecor(u); u = u.above()) { }
        }

        /**
         * The general rule: every block next to the tree that stands now and would not without the tree's cells (an apple under
         * its fruit leaves, a lantern under a branch, a torch on a log) goes with it. Newly taken cells can carry more, so it runs
         * on them again, three rounds at most.
         */
        void dependents(List<BlockPos> logs) {
            LongOpenHashSet gone = new LongOpenHashSet(taken);
            List<BlockPos> frontier = new ArrayList<>(logs);
            for (BlockPos p : crown) {
                gone.add(p.asLong());
                frontier.add(p);
            }
            for (BlockPos p : logs) gone.add(p.asLong());
            Support support = new Support(level, gone);
            for (int round = 0; round < 3 && !frontier.isEmpty() && blocks < max; round++) {
                List<BlockPos> next = new ArrayList<>();
                for (BlockPos src : frontier) {
                    for (Direction dir : FACES) {
                        BlockPos q = src.relative(dir);
                        if (gone.contains(q.asLong()) || taken.contains(q.asLong())) continue;
                        BlockState s = level.getBlockState(q);
                        if (s.isAir() || type.isCrown(s) || s.is(BlockTags.LOGS) || s.is(KEEP) || s.hasBlockEntity() || s.isCollisionShapeFullBlock(level, q)) continue;
                        if (support.dependsOn(q, s)) {
                            int before = crown.size();
                            decor(q);
                            for (int i = before; i < crown.size(); i++) {
                                gone.add(crown.get(i).asLong());
                                next.add(crown.get(i));
                            }
                        } else if (support.unknown) {
                            watch.add(q);
                        }
                    }
                }
                frontier = next;
            }
        }

        private boolean takeDecor(BlockPos q) {
            if (blocks >= max || level.getBlockState(q).is(KEEP) || !taken.add(q.asLong())) return false;
            blocks++;
            decor.set(crown.size());
            crown.add(q);
            return true;
        }
    }

    /** The pitch sweep along the tilted trunk line, {@code execute positioned/rotated} arithmetic and all. */
    private record Sweep(ServerLevel level, LongOpenHashSet tree, int fcx, int py0, int fcz, int hw, int lz, int h) {
        /** Last free pitch x100 from 6 degrees up in steps of 3 (capped 135), as {@code fall/sweep}. */
        int sweep(int yaw) {
            int th = 600;
            while (true) {
                if (th >= 13501) return 13500;
                if (hits(yaw, th)) return th - 300;
                th += 300;
            }
        }

        Vec3 lane0(int yaw, int pitch) {
            float y = (float) (yaw * 0.01), x = (float) (pitch * 0.01);
            Vec3 p = new Vec3(fcx * 0.001, py0 * 0.001, fcz * 0.001);
            p = Fx.local(p, new Vec2(0, y), 0, 0, hw * 0.001);
            p = Fx.local(p, new Vec2(x, y), 0, 0, lz * 0.001);
            return Fx.local(p, new Vec2(x, y), 0, 0.5, 0);
        }

        boolean hits(int yaw, int pitch) {
            Vec3 p = lane0(yaw, pitch);
            Vec2 rot = new Vec2((float) (pitch * 0.01), (float) (yaw * 0.01));
            for (int r = h; ; ) {
                if (!open(BlockPos.containing(p))) return true;
                if (--r < 1) return false;
                p = Fx.local(p, rot, 0, 1, 0);
            }
        }

        /** Blocks the lying tree drops when it tips over an edge: the fewest open cells under its lanes, cap 16. */
        int drop(int yaw) {
            Vec3 p = lane0(yaw, 10500);
            Vec2 rot = new Vec2(105f, (float) (yaw * 0.01));
            int drop = 16;
            for (int r = h; ; ) {
                int c = 0;
                Vec3 q = p;
                while (true) {
                    q = q.add(0, -1, 0);
                    if (!open(BlockPos.containing(q))) break;
                    if (++c >= 16) break;
                }
                drop = Math.min(drop, c);
                if (--r < 1) return drop;
                p = Fx.local(p, rot, 0, 1, 0);
            }
        }

        boolean open(BlockPos p) {
            BlockState s = level.getBlockState(p);
            return s.is(PASSABLE) || s.is(BlockTags.LEAVES) || s.getBlock() instanceof LeavesBlock || tree.contains(p.asLong());
        }
    }
}
