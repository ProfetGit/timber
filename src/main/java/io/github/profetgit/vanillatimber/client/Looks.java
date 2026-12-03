package io.github.profetgit.vanillatimber.client;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;
//? if <1.21.2 || (>=26.1 <26.2) {
/*import io.github.profetgit.blocklook.BlockLook;
import io.github.profetgit.blocklook.LookGroup;
import io.github.profetgit.blocklook.LookPass;
import io.github.profetgit.vanillatimber.client.compat.IrisCompat;
*///?}

/**
 * The falling blocks drawn by the shared BlockLook library (tools/BlockLook) on the targets where the 2.4.0 mesh failed the
 * director's look (26.1.2, 1.21.1, 1.20.1, every loader): each block is the real block while it rests (the client holds its cell) and
 * a BlockLook copy from the first frame it moves. Elsewhere {@link #on} is false and {@link MeshFall} draws everything.
 * {@code -Dvanilla_timber.blocklook=false} turns it off (old-vs-new comparisons).
 */
final class Looks {
    private Looks() {}

//? if <1.21.2 || (>=26.1 <26.2) {
    /*private static final boolean ON = !"false".equals(System.getProperty("vanilla_timber.blocklook"));

    // Only the cases the director failed on the 2.4.0 mesh: the ones that passed (1.20.1 under a shader pack, 26.1.2 without
    // one) keep it.
    static boolean on() {
//? if <1.21 {
        /^return ON && !IrisCompat.active();
^///?} else if >=26.1 {
        return ON && IrisCompat.active();
//?} else {
        /^return ON;
^///?}
    }

    static void hold(BlockPos pos) {
        BlockLook.hold(pos);
    }

    static void release(BlockPos pos) {
        BlockLook.release(pos);
    }

    // The server's change for a held cell has arrived.
    static boolean waiting(BlockPos pos) {
        return BlockLook.waiting(pos);
    }

    // The tree as one piece (its blocks and the light round them, as they stand now): the copies see each other.
    static Object group(java.util.List<BlockPos> cells) {
        LookGroup g = LookGroup.capture(cells);
        g.ownShadow = true;
        g.asEntity = true;
        return g;
    }

    // A block left the piece (leaves burst, a log ring popped): the others see air there.
    static void leave(Object group, BlockPos pos) {
        if (group != null) ((LookGroup) group).leave(pos);
    }

    // 0 = the piece keeps its standing look, 1 = it follows the world's light.
    static void follow(Object group, float w) {
        if (group != null) ((LookGroup) group).follow = w;
    }

    // Draws state as the block from home at camera-relative pose m; false: the mesh draws it.
    static boolean draw(RenderPass pass, BlockState state, BlockPos home, Matrix4f m, float moved, float turned, Object group) {
        pass.ps.pushPose();
        pass.ps.mulPose(m);
        // before 1.20.5 a matrix turns the positions only: the faces' normals (their shade once the piece follows the world)
//? if <1.20.5
        /^pass.ps.last().normal().mul(m.normal(new org.joml.Matrix3f()));^/
        try {
            if (pass.look == null) pass.look = pass.shadow ? LookPass.shadow(pass.target()) : LookPass.of(pass.target());
            return BlockLook.draw(state, home, pass.ps, (LookPass) pass.look, moved, turned, (LookGroup) group);
        } finally {
            pass.ps.popPose();
        }
    }

    static void flush(RenderPass pass) {
        if (pass.look != null) ((LookPass) pass.look).flush();
    }
*///?} else {
    static boolean on() {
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

    static void follow(Object group, float w) {
    }

    static boolean draw(RenderPass pass, BlockState state, BlockPos home, Matrix4f m, float moved, float turned, Object group) {
        return false;
    }

    static void flush(RenderPass pass) {
    }
//?}
}
