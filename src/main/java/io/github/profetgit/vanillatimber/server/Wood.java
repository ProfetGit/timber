package io.github.profetgit.vanillatimber.server;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Which blocks make up one trunk. Worldgen mods build a tree from more than one block: logs with bark blocks
 * ({@code stripped_spruce_log} + {@code stripped_spruce_wood}), or logs with their own branch blocks
 * ({@code maple_log} + {@code maple_branch}, in no log tag), or a plain lower trunk under a stripped upper one (a
 * Scots pine). A trunk is the chopped block, the log or bark block of the same wood, and that wood's branches: the block
 * named {@code <wood>_branch} (guita's Branches and the beams of guita's Woodworks count as vanilla wood), or one in {@code #timber:branches} from the same mod. Between stripped and plain wood the
 * trunk only crosses straight up, so a stripped build beside a tree stays.
 */
public final class Wood {
    public static final TagKey<Block> BRANCHES = TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("timber", "branches"));
    private static final Pattern LOG = Pattern.compile("(stripped_)?(.+?)_(log|wood|stem|hyphae)");
    private static final Pattern GUITA = Pattern.compile("(?:stripped_)?(.+?)_(?:branch|stipe)");
    private static final Pattern BEAM = Pattern.compile("(?:stripped_)?(.+?)_beam");
    private static final Pattern TRUNK = Pattern.compile("(stripped_)?(.+?)_trunk");
    private static final Map<Block, Name> NAMES = new ConcurrentHashMap<>();

    /** {@code kind}: "log" for logs and bark blocks, "stem" for the nether's, "branch", or "" for anything else. */
    private record Name(String mod, String wood, boolean stripped, String kind) {}

    private Wood() {}

    /**
     * Whether {@code s}, next to the trunk block {@code from}, is part of a trunk of {@code trunk} blocks; {@code above}:
     * it sits straight on top of {@code from}.
     */
    static boolean joins(Block trunk, BlockState from, BlockState s, boolean above, BlockState under) {
        if (s.is(trunk)) return true;
        if (!sameWood(trunk, s)) return foreignLimb(trunk, from, s, above, under);
        Name b = name(s.getBlock());
        return b.kind().equals("branch") || s.is(BRANCHES) || above || b.stripped() == name(from.getBlock()).stripped();
    }

    /** A log or bark block of another wood from the same mod: a worldgen tree may mix woods (a copper beech's poplar limbs). */
    static boolean foreign(Block trunk, BlockState s) {
        if (s.isAir() || s.is(TreeTypes.NEVER) || s.is(BRANCHES) || s.is(trunk)) return false;
        Name a = name(trunk), b = name(s.getBlock());
        return a.kind().equals("log") && b.kind().equals("log") && a.mod().equals(b.mod()) && !a.wood().equals(b.wood());
    }

    /**
     * Another wood joins only as a limb: it is off the ground (log, branch, leaves or air under it, never terrain), it
     * touches the trunk's wood or a limb of its own wood, and it is not part of a column of its own wood that goes down
     * (a neighbouring tree of another wood stays).
     */
    private static boolean foreignLimb(Block trunk, BlockState from, BlockState s, boolean above, BlockState under) {
        if (!foreign(trunk, s)) return false;
        if (!(under.isAir() || under.is(BlockTags.LOGS) || under.is(BRANCHES) || under.is(BlockTags.LEAVES))) return false;
        Name a = name(s.getBlock()), f = name(from.getBlock());
        boolean fromOwn = sameWood(trunk, from), fromLimb = foreign(trunk, from) && f.wood().equals(a.wood());
        if (!fromOwn && !fromLimb) return false;
        return above && fromLimb || !(under.is(BlockTags.LOGS) && sameWood(s.getBlock(), under));
    }

    /** Whether {@code s} is wood of the same tree as {@code trunk}, stripped or not. */
    static boolean sameWood(Block trunk, BlockState s) {
        if (s.is(trunk)) return true;
        if (s.isAir() || s.is(TreeTypes.NEVER)) return false;
        Name a = name(trunk), b = name(s.getBlock());
        if (a.kind().isEmpty() || !a.mod().equals(b.mod())) return false;
        return s.is(BRANCHES) || a.wood().equals(b.wood()) && (b.kind().equals("branch") || b.kind().equals(a.kind()));
    }

    /** A branch block: not a trunk to chop, but part of one (and protected like a log when a player places it). */
    static boolean branch(BlockState s) {
        return s.is(BRANCHES) || name(s.getBlock()).kind().equals("branch");
    }

    private static Name name(Block block) {
        return NAMES.computeIfAbsent(block, b -> {
            Identifier id = BuiltInRegistries.BLOCK.getKey(b);
            String path = id.getPath();
            // guita's Branches adds branches for vanilla wood under its own id
            if (id.getNamespace().equals("branches")) {
                Matcher g = GUITA.matcher(path);
                if (g.matches()) return new Name("minecraft", g.group(1), false, "branch");
            }
            // guita's Woodworks, the newer Branches, calls them beams
            if (id.getNamespace().equals("gwoodworks")) {
                Matcher g = BEAM.matcher(path);
                if (g.matches()) return new Name("minecraft", g.group(1), false, "branch");
            }
            // Malum's trunks mix sap-filled (exposed), tapped (revealed) and blighted blocks into the plain logs
            if (id.getNamespace().equals("malum")) path = path.replaceFirst("^(exposed|revealed)_", "").replaceFirst("^blighted_soulwood$", "soulwood_wood");
            // Midgard Foxed builds its trees from <wood>_trunk blocks (wall-like, plain and stripped) beside its logs and branches
            if (id.getNamespace().equals("middgard")) {
                Matcher t = TRUNK.matcher(path);
                if (t.matches()) return new Name("middgard", t.group(2), t.group(1) != null, "log");
            }
            if (path.endsWith("_branch")) return new Name(id.getNamespace(), path.substring(0, path.length() - 7), false, "branch");
            Matcher m = LOG.matcher(path);
            if (!m.matches()) return new Name(id.getNamespace(), path, false, "");
            String kind = m.group(3).equals("stem") || m.group(3).equals("hyphae") ? "stem" : "log";
            return new Name(id.getNamespace(), m.group(2), m.group(1) != null, kind);
        });
    }
}
