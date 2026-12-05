package io.github.profetgit.vanillatimber.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.core.BlockPos;

/**
 * Test switch {@code -Dvanilla_timber.debug.dump=<tau,tau,...>} (fall ticks) + {@code ...dumpfile=<path>}: at those fall times
 * writes every vertex of the old mesh (all blocks, as 2.4.0 would draw them) and of the BlockLook copies (as the game's buffer
 * receives them), in the shader pack's shadow pass and the main pass, so the two paths can be compared value by value.
 */
public final class VertexDump {
    private VertexDump() {}

//? if fabric && >=26.1 {
    private static final double[] TAUS = parse(System.getProperty("vanilla_timber.debug.dump"));
    private static java.io.PrintWriter out;
    private static int next;
    private static int nextS;
    /** The pass whose copies are recorded now ("S" or "M"), or null. */
    public static String active;
    private static final java.util.Set<Long> crsSeen = new java.util.HashSet<>();

    private static double[] parse(String s) {
        if (s == null || s.isBlank()) return new double[0];
        String[] p = s.split(",");
        double[] d = new double[p.length];
        for (int i = 0; i < p.length; i++) d[i] = Double.parseDouble(p[i].trim());
        return d;
    }

    public static boolean on() {
        return TAUS.length > 0;
    }

    private static java.io.PrintWriter out() {
        if (out == null) {
            try {
                out = new java.io.PrintWriter(new java.io.FileWriter(System.getProperty("vanilla_timber.debug.dumpfile", "timber-dump.txt")), true);
            } catch (java.io.IOException e) {
                throw new RuntimeException(e);
            }
        }
        return out;
    }

    /** Called once per pass by the fall before it draws: true when this pass dumps the mesh (and arms the copy recording). */
    static boolean frame(double tau, boolean shadow) {
        active = null;
        int i = shadow ? nextS : next;
        if (i >= TAUS.length || tau < TAUS[i]) return false;
        crsSeen.clear();
        if (shadow) nextS++;
        else next++;
        active = shadow ? "S" : "M";
        out().printf(java.util.Locale.ROOT, "F %s %.3f%n", active, tau);
        return true;
    }

    static VertexConsumer recorder() {
        return new Rec();
    }

    static void block(VertexConsumer vc, BlockPos home) {
        if (vc instanceof Rec r) r.home = home;
    }

    /** One vertex of a copy, as the game's buffer gets it. */
    public static void copy(BlockPos home, float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
        if (crsSeen.add(home.asLong())) out().printf("E C %d %d %d %s%n", home.getX(), home.getY(), home.getZ(), crs());
        line('C', home, x, y, z, color, u, v, overlay, light, nx, ny, nz);
    }

    static void meshCrs() {
        if (active != null && crsSeen.add(Long.MIN_VALUE)) out().printf("E M 0 0 0 %s%n", crs());
    }

    private static void line(char k, BlockPos h, float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
        out().printf(java.util.Locale.ROOT, "%c %d %d %d %.5f %.5f %.5f %08x %.6f %.6f %08x %08x %.4f %.4f %.4f%n", k, h.getX(), h.getY(), h.getZ(), x, y, z, color, u, v,
            overlay, light, nx, ny, nz);
    }

    private static Object crsInstance;
    private static java.lang.reflect.Method ge, gb, gi;

    private static String crs() {
        try {
            if (crsInstance == null) {
                Class<?> c = Class.forName("net.irisshaders.iris.uniforms.CapturedRenderingState");
                crsInstance = c.getField("INSTANCE").get(null);
                ge = c.getMethod("getCurrentRenderedEntity");
                gb = c.getMethod("getCurrentRenderedBlockEntity");
                gi = c.getMethod("getCurrentRenderedItem");
            }
            return ge.invoke(crsInstance) + " " + gb.invoke(crsInstance) + " " + gi.invoke(crsInstance);
        } catch (Throwable t) {
            return "? ? ?";
        }
    }

    /** The old mesh's vertices, fluent calls gathered into one line each. */
    private static final class Rec implements VertexConsumer {
        BlockPos home = BlockPos.ZERO;
        float x, y, z, u, v, nx, ny, nz;
        int color, overlay, light;
        boolean open;

        private void flush() {
            if (open) line('M', home, x, y, z, color, u, v, overlay, light, nx, ny, nz);
            open = false;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            flush();
            this.x = x;
            this.y = y;
            this.z = z;
            open = true;
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            color = (a & 255) << 24 | (r & 255) << 16 | (g & 255) << 8 | b & 255;
            return this;
        }

        @Override
        public VertexConsumer setColor(int c) {
            color = c;
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            this.u = u;
            this.v = v;
            return this;
        }

        @Override
        public VertexConsumer setUv1(int a, int b) {
            overlay = a & 0xFFFF | b << 16;
            return this;
        }

        @Override
        public VertexConsumer setUv2(int a, int b) {
            light = a & 0xFFFF | b << 16;
            return this;
        }

//? if >=26.3 {
        @Override
        public VertexConsumer setUv3(float u, float v) {
            return this;
        }

//?}
        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            nx = x;
            ny = y;
            nz = z;
            flush();
            return this;
        }

        @Override
        public VertexConsumer setLineWidth(float w) {
            return this;
        }
    }
//?} else {
    /*public static String active;

    public static boolean on() {
        return false;
    }

    static boolean frame(double tau, boolean shadow) {
        return false;
    }

    static VertexConsumer recorder() {
        return null;
    }

    static void block(VertexConsumer vc, BlockPos home) {
    }

    static void meshCrs() {
    }
*///?}
}
