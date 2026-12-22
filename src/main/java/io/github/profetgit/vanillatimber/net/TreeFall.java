package io.github.profetgit.vanillatimber.net;

import io.github.profetgit.vanillatimber.Timber;
import io.github.profetgit.vanillatimber.core.FallSpec;
import io.github.profetgit.vanillatimber.server.Tree;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import io.github.profetgit.vanillatimber.platform.Platform;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Server to a modded client: a tree is falling (PRD 5.5). Everything the client needs to draw the same fall the
 * displays show: the pivot and yaw bin (the client rebuilds each block's rest corner with {@code Layout}, from the same
 * integers as the server), the spec (the client builds the same {@code Timeline}), the ring mask, the blocks as a
 * palette plus cells relative to {@code origin}, and {@code e}, the server frames already played when it was sent
 * (0 at the chop; a player who walks in mid-fall gets the frame it walked in at).
 *
 * @param landed rings that turn into blocks at their pop tick instead of popping ({@code land_blocks}); the leaves landing with
 *               them follow from {@code core/Landing}
 * @param probe the block (index into {@code cells}) the server removes at frame 1, or -1 (sent after frame 0): the
 *              client starts its clock when that removal shows, the tick the displays start toward frame 1's pose
 * @param cells 4 ints per block: dx, dy, dz from {@code origin}, palette index << 1 | leaf
 */
public record TreeFall(int id, BlockPos origin, int px, int py, int pz, int bin, FallSpec spec, boolean[] logRings, boolean[] landed,
                       int e, int probe, List<BlockState> palette, int[] cells, boolean poof) implements CustomPacketPayload {
    public static final Type<TreeFall> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Timber.ID, "tree_fall"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TreeFall> CODEC = StreamCodec.of(TreeFall::write, TreeFall::read);

    @Override
    public Type<TreeFall> type() {
        return TYPE;
    }

    public int blocks() {
        return cells.length / 4;
    }

    /** The payload of one fall, sent at server frame {@code e}. Air parts (a block that changed under the scan) are left out. */
    public static TreeFall of(int id, Tree tree, int e, boolean[] landed, int[] landRing, boolean poof) {
        Map<BlockState, Integer> index = new IdentityHashMap<>();
        List<BlockState> palette = new ArrayList<>();
        List<Tree.Part> parts = tree.parts();
        int[] cells = new int[parts.size() * 4];
        int n = 0, probe = -1;
        BlockPos o = tree.origin();
        int pi = -1;
        for (Tree.Part p : parts) {
            pi++;
            if (p.state().isAir()) continue;
            if (e == 0 && probe < 0 && !p.pos().equals(tree.anchor())) probe = n / 4;
            Integer i = index.get(p.state());
            if (i == null) {
                i = palette.size();
                index.put(p.state(), i);
                palette.add(p.state());
            }
            cells[n++] = p.pos().getX() - o.getX();
            cells[n++] = p.pos().getY() - o.getY();
            cells[n++] = p.pos().getZ() - o.getZ();
            // word: palette index << 2 | lands at the land tick (2) | leaf (1)
            cells[n++] = i << 2 | (landRing != null && pi < landRing.length && landRing[pi] >= 0 ? 2 : 0) | (p.leaf() ? 1 : 0);
        }
        return new TreeFall(id, o, tree.px(), tree.py(), tree.pz(), tree.bin(), tree.spec(), tree.logRings(), landed, e, probe, palette,
            n == cells.length ? cells : java.util.Arrays.copyOf(cells, n), poof);
    }

    public static boolean canSend(ServerPlayer player) {
        return Platform.get().canSend(player, TYPE);
    }

    public void send(ServerPlayer player) {
        Platform.get().send(player, this);
    }

    private static void write(RegistryFriendlyByteBuf buf, TreeFall f) {
        buf.writeVarInt(f.id);
        buf.writeBlockPos(f.origin);
        buf.writeInt(f.px);
        buf.writeInt(f.py);
        buf.writeInt(f.pz);
        buf.writeByte(f.bin);
        FallSpec s = f.spec;
        buf.writeVarInt(s.h());
        buf.writeDouble(s.hit());
        buf.writeVarInt(s.dur());
        buf.writeDouble(s.amp());
        buf.writeVarInt(s.km());
        buf.writeDouble(s.fd());
        buf.writeVarInt(s.ft());
        buf.writeVarInt(s.dr());
        buf.writeVarInt(s.rs());
        path(buf, s.path());
        buf.writeVarInt(f.logRings.length);
        bits(buf, f.logRings);
        bits(buf, f.landed);
        buf.writeBoolean(f.poof);
        buf.writeVarInt(f.e);
        buf.writeVarInt(f.probe + 1);
        buf.writeVarInt(f.palette.size());
        for (BlockState st : f.palette) buf.writeVarInt(Block.getId(st));
        buf.writeVarInt(f.blocks());
        for (int i = 0; i < f.cells.length; i += 4) {
            zig(buf, f.cells[i]);
            zig(buf, f.cells[i + 1]);
            zig(buf, f.cells[i + 2]);
            buf.writeVarInt(f.cells[i + 3]);
        }
    }

    private static TreeFall read(RegistryFriendlyByteBuf buf) {
        int id = buf.readVarInt();
        BlockPos origin = buf.readBlockPos();
        int px = buf.readInt(), py = buf.readInt(), pz = buf.readInt(), bin = buf.readUnsignedByte();
        int h = buf.readVarInt();
        double hit = buf.readDouble();
        int dur = buf.readVarInt();
        double amp = buf.readDouble();
        int km = buf.readVarInt();
        double fd = buf.readDouble();
        int ft = buf.readVarInt(), dr = buf.readVarInt(), rs = buf.readVarInt();
        FallSpec spec = new FallSpec(h, hit, dur, amp, km, fd, ft, dr, rs, path(buf));
        boolean[] rings = new boolean[buf.readVarInt()], landed = new boolean[rings.length];
        unbits(buf, rings);
        unbits(buf, landed);
        boolean poof = buf.readBoolean();
        int e = buf.readVarInt(), probe = buf.readVarInt() - 1;
        int np = buf.readVarInt();
        List<BlockState> palette = new ArrayList<>(np);
        for (int i = 0; i < np; i++) palette.add(Block.stateById(buf.readVarInt()));
        int nb = buf.readVarInt();
        int[] cells = new int[nb * 4];
        for (int i = 0; i < cells.length; i += 4) {
            cells[i] = unzig(buf);
            cells[i + 1] = unzig(buf);
            cells[i + 2] = unzig(buf);
            cells[i + 3] = buf.readVarInt();
        }
        return new TreeFall(id, origin, px, py, pz, bin, spec, rings, landed, e, probe, palette, cells, poof);
    }

    /** Each tick as its step from the last one: 1-2 bytes a number. */
    private static void path(RegistryFriendlyByteBuf buf, io.github.profetgit.vanillatimber.core.Tumble t) {
        buf.writeVarInt(t == null ? 0 : t.p().length);
        if (t == null) return;
        for (int[] v : new int[][] {t.p(), t.y(), t.z()}) for (int i = 0; i < v.length; i++) zig(buf, v[i] - (i == 0 ? 0 : v[i - 1]));
        buf.writeVarInt(t.impact());
        buf.writeVarInt(t.thuds().length);
        for (int h : t.thuds()) buf.writeVarInt(h);
        buf.writeVarInt(t.rest());
    }

    private static io.github.profetgit.vanillatimber.core.Tumble path(RegistryFriendlyByteBuf buf) {
        int n = buf.readVarInt();
        if (n == 0) return null;
        int[][] v = new int[3][n];
        for (int[] a : v) for (int i = 0; i < n; i++) a[i] = unzig(buf) + (i == 0 ? 0 : a[i - 1]);
        int impact = buf.readVarInt();
        int[] thuds = new int[buf.readVarInt()];
        for (int i = 0; i < thuds.length; i++) thuds[i] = buf.readVarInt();
        return new io.github.profetgit.vanillatimber.core.Tumble(v[0], v[1], v[2], impact, thuds, buf.readVarInt());
    }

    private static void bits(RegistryFriendlyByteBuf buf, boolean[] v) {
        for (int i = 0; i < v.length; i += 8) {
            int b = 0;
            for (int j = 0; j < 8 && i + j < v.length; j++) if (v[i + j]) b |= 1 << j;
            buf.writeByte(b);
        }
    }

    private static void unbits(RegistryFriendlyByteBuf buf, boolean[] v) {
        for (int i = 0; i < v.length; i += 8) {
            int b = buf.readUnsignedByte();
            for (int j = 0; j < 8 && i + j < v.length; j++) v[i + j] = (b >> j & 1) != 0;
        }
    }

    private static void zig(RegistryFriendlyByteBuf buf, int v) {
        buf.writeVarInt(v << 1 ^ v >> 31);
    }

    private static int unzig(RegistryFriendlyByteBuf buf) {
        int v = buf.readVarInt();
        return v >>> 1 ^ -(v & 1);
    }
}
