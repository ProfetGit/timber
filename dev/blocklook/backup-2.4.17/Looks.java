package io.github.profetgit.vanillatimber.client;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;
//? if fabric && >=26.1 {
import io.github.profetgit.blocklook.BlockLook;
import io.github.profetgit.blocklook.LookGroup;
import io.github.profetgit.blocklook.LookPass;
//?}

/**
 * The falling blocks drawn by the shared BlockLook library (tools/BlockLook), where it is nested (26.x Fabric): each block is
 * the real block while it rests (the client holds its cell) and a BlockLook copy from the first frame it moves. Elsewhere
 * {@link #on} is false and {@link MeshFall} draws everything as before. {@code -Dvanilla_timber.blocklook=false} turns it off
 * (old-vs-new comparisons).
 */
final class Looks {
    private Looks() {}

//? if fabric && >=26.1 {
    private static final boolean ON = !"false".equals(System.getProperty("vanilla_timber.blocklook"));

    static boolean on() {
        return ON;
    }

    static void hold(BlockPos pos) {
        BlockLook.hold(pos);
    }

    static void release(BlockPos pos) {
        BlockLook.release(pos);
    }

    /** Test switch: copies replace the standing tree at rest too (the chunk skips it), to compare a still copy with the block. */
    static final boolean REST_COPY = Boolean.getBoolean("vanilla_timber.debug.restcopy");

    static void ghost(BlockPos pos) {
        BlockLook.ghost(pos);
    }

    static void unghost(BlockPos pos) {
        BlockLook.unghost(pos);
    }

    /** The server's change for a held cell has arrived. */
    static boolean waiting(BlockPos pos) {
        return BlockLook.waiting(pos);
    }

    /** The tree as one piece (its blocks and the light round them, as they stand now): the copies see each other. */
    static Object group(java.util.List<BlockPos> cells) {
        LookGroup g = LookGroup.capture(cells);
        g.ownShadow = true;
        g.asEntity = true;
        return g;
    }

    /** A block left the piece (leaves burst, a log ring popped): the others see air there. */
    static void leave(Object group, BlockPos pos) {
        if (group != null) ((LookGroup) group).leave(pos);
    }

    /** 0 = the piece keeps its standing look, 1 = it follows the world's light. */
    static void follow(Object group, float w) {
        if (group != null) ((LookGroup) group).follow = w;
    }

    /** Draws {@code state} as the block from {@code home} at camera-relative pose {@code m}; false: the mesh draws it. */
    static boolean draw(RenderPass pass, BlockState state, BlockPos home, Matrix4f m, float moved, float turned, Object group) {
        pass.ps.pushPose();
        pass.ps.mulPose(m);
        try {
            LookPass lp = pass.shadow ? LookPass.shadow(pass.collector()) : LookPass.of(pass.collector());
            return BlockLook.draw(state, home, pass.ps, lp, moved, turned, (LookGroup) group);
        } finally {
            pass.ps.popPose();
        }
    }
//?} else {
    /*static boolean on() {
        return false;
    }

    static void hold(BlockPos pos) {
    }

    static void release(BlockPos pos) {
    }

    static boolean waiting(BlockPos pos) {
        return false;
    }

    static Object group(java.util.List<BlockPos> cells) {
        return null;
    }

    static void leave(Object group, BlockPos pos) {
    }

    static final boolean REST_COPY = false;

    static void ghost(BlockPos pos) {
    }

    static void unghost(BlockPos pos) {
    }

    static void follow(Object group, float w) {
    }

    static boolean draw(RenderPass pass, BlockState state, BlockPos home, Matrix4f m, float moved, float turned, Object group) {
        return false;
    }
*///?}
}
