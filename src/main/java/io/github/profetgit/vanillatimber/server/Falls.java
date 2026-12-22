package io.github.profetgit.vanillatimber.server;

import io.github.profetgit.vanillatimber.platform.Platform;
import io.github.profetgit.vanillatimber.Timber;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
//? if >=1.21.11 {
import net.minecraft.world.level.gamerules.GameRules;
//?} else {
/*import net.minecraft.world.level.GameRules;
*///?}

/** The chop: a log broken by a player who may fell starts a fall; falls step at the start of their level's tick. */
public final class Falls {
    /** The last tree scanned and the last fall started (self-test asserts read them). */
    public static volatile Tree last;
    public static volatile Fall lastFall;
    /** -Dvanilla_timber.perf=true: each fall logs its chop and per-frame server time when it ends. */
    static final boolean PERF = Boolean.getBoolean("vanilla_timber.perf");

    /** Times chops and frames: the perf log, or a self-test probe reading {@link Fall#chopMs()}. */
    static boolean timed() {
        return PERF || Fall.probe != null;
    }
    private static final Map<ServerLevel, List<Fall>> ACTIVE = new IdentityHashMap<>();
    /** Server tick of each player's last fell (PRD 5.1); cleared on leave and server stop. */
    private static final Map<java.util.UUID, Integer> FELLED = new java.util.HashMap<>();
    private static int nextId;

    private Falls() {}

    static void stopping() {
        for (List<Fall> falls : ACTIVE.values()) for (Fall f : falls) f.abort();
        ACTIVE.clear();
        Hold.clear();
        FELLED.clear();
        Viewers.clear();
        Workers.clear();
        Chops.stopping();
    }

    static void leave(ServerPlayer player) {
        FELLED.remove(player.getUUID());
        Chops.leave(player);
    }


    /** PRD 5.1 gates 1 to 3, in order: the player's toggle, game mode, sneak mode. */
    static boolean gates(ServerPlayer player) {
        if (!Players.enabled(player.level().getServer(), player.getUUID())) return false;
        GameType mode = player.gameMode.getGameModeForPlayer();
        if (mode != GameType.SURVIVAL && mode != GameType.ADVENTURE) return false;
        int sneak = Config.get(Config.Key.SNEAK);
        return !(sneak == 0 && player.isShiftKeyDown() || sneak == 1 && !player.isShiftKeyDown());
    }

    /** PRD 5.1 gates 1 to 4, in order: the player's toggle, game mode, sneak mode, the axe. */
    static boolean mayFell(ServerPlayer player) {
        if (!gates(player)) return false;
        return toolOk(player.getMainHandItem());
    }

    /** PRD 5.1 gate 4: with {@code require_axe} the held item must be on the {@code tools} list. */
    public static boolean toolOk(ItemStack tool) {
        return !Config.on(Config.Key.REQUIRE_AXE) || Config.tools().matches(tool);
    }

    static void chop(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state) {
        if (Migrate.inert) return;
        long t0 = System.nanoTime();
        int taken = Placed.take(level, pos);
        boolean placed = (taken & 1) != 0, lying = (taken & 2) != 0;
        // chop mode (PRD 5.13): a break fells only as the final chop Chops let through, with the tool it had, through its layer
        boolean chops = Config.on(Config.Key.CHOPS);
        ItemStack tool = player.getMainHandItem().copy();
        Chops.Final fin = null;
        if (chops) {
            if ((fin = Chops.takeFinal(level, player, pos)) == null) return;
            tool = fin.tool();
        }
        if (TreeTypes.forTrunk(state) == null || placed && Config.on(Config.Key.PROTECT) || lying || !chops && !mayFell(player) || busy(level, pos)) return;
        // PRD 5.1: one fell per player per tick, so a multi-break mod breaking 20 logs fells one tree
        int now = level.getServer().getTickCount();
        Integer before = FELLED.put(player.getUUID(), now);
        if (before != null && before == now) return;
        Component why = Api.cancel(level, player, pos, state);
        if (why != null) {
            FELLED.put(player.getUUID(), before == null ? -1 : before);
            if (!why.getString().isEmpty()) refuse(player, why);
            return;
        }
        Tree tree = TreeScan.scan(level, pos, state, player.getYRot(), fin == null ? null : fin.cut());
        if (tree == null) {
            if (TreeScan.tooBig) refuse(player, "toobig", "Timber: this tree is too big to fell");
            FELLED.put(player.getUUID(), before == null ? -1 : before);
            return;
        }
        last = tree;
        if (!allowed(level, player, tree)) {
            refuse(player, "protected", "Timber: part of this tree is protected");
            return;
        }
        boolean[] land = landMask(tree);
        if (!chops) wear(level, player, tree.logs() - landedLogs(tree, land));
        else Chops.breakCut(level, player, fin);
        begin(level, tree, player, tool, land, t0);
        Timber.LOG.debug("tree at {}: {} logs, {} leaves, {}", pos, tree.logs(), tree.leaves(), tree.spec());
    }

    private static void begin(ServerLevel level, Tree tree, net.minecraft.world.entity.LivingEntity cutter, ItemStack tool, boolean[] land, long t0) {
//? if >=1.21.11 {
        boolean drops = level.getGameRules().get(GameRules.BLOCK_DROPS);
//?} else {
        /*boolean drops = level.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS);
*///?}
        Fall fall = new Fall(nextId++ & 0x7FFFFFFF, level, tree, cutter, tool, drops, land);
        lastFall = fall;
        if (!Config.on(Config.Key.ANIMATION)) {
            fall.instantly();
            return;
        }
        ACTIVE.computeIfAbsent(level, l -> new ArrayList<>()).add(fall);
        fall.hold();
        if (timed()) fall.chopNs = System.nanoTime() - t0;
    }

    /**
     * A colony worker ({@link Workers}) broke the log at {@code pos}: the rest of its tree falls and drops at the worker,
     * whose own chopping then finds nothing left. The tool pays for the logs but is never broken here.
     */
    static void work(ServerLevel level, net.minecraft.world.entity.LivingEntity worker, BlockPos pos, BlockState state) {
        if (Migrate.inert || worker.isRemoved() || !level.getBlockState(pos).isAir()) return;
        int taken = Placed.take(level, pos);
        if (TreeTypes.forTrunk(state) == null || (taken & 1) != 0 && Config.on(Config.Key.PROTECT) || (taken & 2) != 0 || busy(level, pos)) return;
        long t0 = System.nanoTime();
        Tree tree = TreeScan.scan(level, pos, state, worker.getYRot(), null);
        if (tree == null) return;
        last = tree;
        ItemStack held = worker.getMainHandItem(), tool = held.copy();
        if (Config.on(Config.Key.DURABILITY) && held.isDamageableItem()) {
            held.setDamageValue(Math.min(held.getMaxDamage() - 1, held.getDamageValue() + tree.logs()));
        }
        begin(level, tree, worker, tool, new boolean[tree.logRings().length], t0);
    }

    /** The log rings that stay on the ground as blocks ({@code land_blocks}); none without the animation. */
    static boolean[] landMask(Tree tree) {
        int pct = Config.get(Config.Key.LAND_BLOCKS);
        if (!Config.on(Config.Key.ANIMATION) || Config.get(Config.Key.STYLE) == 1 || pct <= 0) return new boolean[tree.logRings().length];
        return io.github.profetgit.vanillatimber.core.Landing.rings(tree.logRings(), pct);
    }

    /** Logs in the landed rings: they cost the axe nothing, the rest drop as items. */
    static int landedLogs(Tree tree, boolean[] land) {
        int c = 0;
        for (Tree.Part p : tree.parts()) if (!p.leaf() && !p.state().isAir() && p.k() < land.length && land[p.k()]) c++;
        return c;
    }

    /**
     * PRD 5.7 claims: every block of the tree passes the break checks the chopper's own break did (spawn protection,
     * world border, adventure mode, and the loader's break event claim mods listen to), or nothing beyond the chopped log goes.
     */
    static boolean allowed(ServerLevel level, ServerPlayer player, Tree tree) {
        GameType mode = player.gameMode.getGameModeForPlayer();
        java.util.Set<Long> asked = coarse() ? new java.util.HashSet<>() : null;
        for (Tree.Part p : tree.parts()) {
            BlockPos q = p.pos();
            // adventure mode asks only the logs: a map's axe that may break logs fells the leaves with them
            if (!level.mayInteract(player, q) || !p.leaf() && player.blockActionRestricted(level, q, mode)) return false;
            if (asked != null && !asked.add(BlockPos.asLong(q.getX() >> 4, q.getY() >> 4, q.getZ() >> 4))) continue;
            if (!Platform.get().mayBreak(level, player, q, p.state())) return false;
        }
        return true;
    }

    /** Mods that charge something (hunger, thirst) for every break event: they get one claim ask per 16-block cube, not per block. */
    private static final String[] PER_EVENT_COST = {"legendarysurvivaloverhaul"};

    /** Self-test switch: 1 forces coarse claim asks, 0 forces per-block asks, -1 follows the loaded mods. */
    public static volatile int coarseClaimsForTest = -1;

    /**
     * Coarse asks keep chunk-column claim mods exact (every cube of a column is asked); a claim that protects single
     * blocks inside one 16-cube is not seen. The other protection checks stay per block either way.
     */
    private static boolean coarse() {
        int forced = coarseClaimsForTest;
        if (forced >= 0) return forced == 1;
        for (String id : PER_EVENT_COST) if (Platform.get().isModLoaded(id)) return true;
        return false;
    }

    /** PRD 5.10: a refusal says so on the action bar, with {@code feedback} on. */
    static void refuse(ServerPlayer player, String key, String fallback) {
        if (!Config.on(Config.Key.FEEDBACK)) return;
        refuse(player, Component.translatableWithFallback("vanilla_timber.msg." + key, fallback));
    }

    static void refuse(ServerPlayer player, Component text) {
        if (!Config.on(Config.Key.FEEDBACK)) return;
        Say.bar(player, Component.literal("🪓 ").append(text).withStyle(ChatFormatting.RED));
    }

    static boolean busy(ServerLevel level, BlockPos pos) {
        List<Fall> falls = ACTIVE.get(level);
        if (falls == null) return false;
        for (Fall f : falls) if (f.holds(pos)) return true;
        return false;
    }

    /**
     * The axe pays one damage per felled log, Unbreaking rolled per log ({@code tool/check}); a tree that would break it
     * still falls and the axe breaks the vanilla way (2.1; 2.0 refused it). Unbreakable and non-damageable tools pay nothing.
     */
    private static void wear(ServerLevel level, ServerPlayer player, int logs) {
        ItemStack tool = player.getMainHandItem();
        if (!Config.on(Config.Key.DURABILITY) || !tool.isDamageableItem() || logs <= 0) return;
//? if >=1.21 {
        int dmg = EnchantmentHelper.processDurabilityChange(level, tool, logs);
//?} else {
/*        int unbreaking = EnchantmentHelper.getItemEnchantmentLevel(net.minecraft.world.item.enchantment.Enchantments.UNBREAKING, tool), dmg = 0;
        for (int i = 0; i < logs; i++) {
            if (!net.minecraft.world.item.enchantment.DigDurabilityEnchantment.shouldIgnoreDurabilityDrop(tool, unbreaking, level.random)) dmg++;
        }
*///?}
        int left = tool.getMaxDamage() - tool.getDamageValue() - 1;
        if (dmg > left) {
            ItemStack broken = tool.copy();
            tool.shrink(1);
//? if >=26.3 {
            player.onEquippedItemBroken(broken, EquipmentSlot.MAINHAND);
//?} else if >=1.20.5 {
            /*player.onEquippedItemBroken(broken.getItem(), EquipmentSlot.MAINHAND);
*///?} else {
/*            player.broadcastBreakEvent(EquipmentSlot.MAINHAND);
            player.awardStat(net.minecraft.stats.Stats.ITEM_BROKEN.get(broken.getItem()));
*///?}
        } else if (dmg > 0) tool.setDamageValue(tool.getDamageValue() + dmg);
    }

    static void tick(ServerLevel level) {
        Workers.tick(level);
        List<Fall> falls = ACTIVE.get(level);
        if (falls == null || falls.isEmpty()) return;
        if (!timed()) {
            falls.removeIf(Fall::step);
            return;
        }
        falls.removeIf(f -> {
            long t0 = System.nanoTime();
            boolean done = f.step();
            if (f.stepNs != null && f.n >= 0 && f.n < f.stepNs.length) f.stepNs[f.n] = System.nanoTime() - t0;
            if (done && PERF) perf(f);
            return done;
        });
    }

    /** Frames 2 to end - 1 are the moving ticks: frame 0 spawns, frame 1 removes the blocks, the last one drops. */
    private static void perf(Fall f) {
        long[] t = f.stepNs;
        int end = f.tl.end, k = 0;
        double sum = 0, max = 0;
        for (int i = 2; i < end; i++) {
            sum += t[i];
            max = Math.max(max, t[i]);
            k++;
        }
        Timber.LOG.info(String.format(java.util.Locale.ROOT,
            "[perf] fall %d: %d logs %d leaves, chop %.3f ms, frame 0 %.3f ms, frame 1 %.3f ms, moving mean %.4f max %.4f ms over %d ticks, finish %.3f ms, displays %s, payloads %d",
            f.id, f.tree.logs(), f.tree.leaves(), f.chopNs / 1e6, t[0] / 1e6, t[1] / 1e6, k == 0 ? 0 : sum / k / 1e6, max / 1e6, k,
            t[end] / 1e6, f.spawned() ? "yes" : "no", f.payloads));
    }

    /** Tests: the in-memory falls vanish without finishing, as after a kill; the saved pending loot stays. */
    public static void crash() {
        for (List<Fall> falls : ACTIVE.values()) for (Fall f : falls) f.forget();
        ACTIVE.clear();
        FELLED.clear();
        Viewers.clear();
    }

    /** Chunk tickets held for the falls in a level (tests). */
    public static int held(ServerLevel level) {
        return Hold.count(level);
    }

    /** Falls in progress in a level (tests). */
    public static int active(ServerLevel level) {
        List<Fall> falls = ACTIVE.get(level);
        return falls == null ? 0 : falls.size();
    }
}
