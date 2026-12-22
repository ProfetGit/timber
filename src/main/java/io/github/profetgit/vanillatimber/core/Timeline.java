package io.github.profetgit.vanillatimber.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The whole fall as a pure function of (tree, tick): a tick-exact port of the 1.3.6 controller ({@code anim/tick} and
 * the phases under it), run once from the spec. Server and client build the same timeline from the same spec, so the
 * displays the server poses and the mesh a modded client draws can't disagree.
 *
 * <p>Tick 0 is the chop tick (the rest pose); frame {@code n} holds the controller state at the end of tick {@code n}.
 * Viewers see tick {@code n} one tick after its packets arrive (displays interpolate over 1 tick), so the drawing time
 * {@code tau} of {@link #sample} is in the same units: the pose of tick n is reached at tau = n.
 */
public final class Timeline {
    /** Something the server does on a tick: a sound, the slam, a ring's drops, the end. */
    public enum Kind { CHOP, LAND, CREAK, CRACK, WHOOSH, IMPACT, LEAVES_GONE, THUD, RING, FINISH, INHALE, POOF }

    public record Event(int tick, Kind kind, int ring, float volume, float pitch) {}

    // spring and shiver constants of 1.3.6 (load.mcfunction #flex_*, anim/shiver)
    static final int FLEX_K = 35, FLEX_C = 35, FLEX_M = 90;
    static final double BEND_MAX = 700;
    static final int[] SHIVER = {350, -260, 180, -110, 50};
    /** lean_back.mcfunction: the lean's pitch per step, centi-degrees. */
    static final int[] LEAN = {-55, -198, -394, -606, -802, -945, -1000};
    /** Ticks a popping ring lives after it is tagged (pop keys at u = 1, 4, 5; killed at u = 7). */
    public static final int POP_LIFE = 6;

    /**
     * Ticks from a server frame's packets arriving to that frame's pose fully drawn by a vanilla client, on average (see
     * the mesh's anchor): a landed ring's blocks show on arrival, so its drawing stops this much before its tick.
     */
    public static final double LAG = 1.5 - 1.0 / 6;

    public final FallSpec spec;
    /** The poof style: after the slam the tree holds still, swells and vanishes in one cloud (no ripple, no landed blocks). */
    public final boolean poof;
    /** Log rings that turn into blocks at their pop tick instead of popping ({@code land_blocks}); all false when none. */
    public final boolean[] landed;
    /** Per frame: pitch and tip bend (centi-degrees, as 1.3.6), squash (x1000), height offset (blocks), phase. */
    public final double[] p, bn, gx, gy, gz, lx, lz, dy, dz;
    public final int[] ph;
    /** Tick each log ring is tagged to pop (-1: never), for rings 0..km. */
    public final int[] popTick;
    /** Tick the leaves are killed (they are gone from tau = leavesGone - 1). */
    public final int leavesGone;
    /** Last tick (everything is killed at its end). */
    public final int end;
    /** First tick the lying tree no longer moves (the slam's bounce has settled), or -1. */
    public final int settled;
    public final List<Event> events;


    public Timeline(FallSpec spec, boolean[] logRings) {
        this(spec, logRings, null);
    }

    public Timeline(FallSpec spec, boolean[] logRings, boolean[] landed) {
        this(spec, logRings, landed, false);
    }

    public Timeline(FallSpec spec, boolean[] logRings, boolean[] landed, boolean poof) {
        this.spec = spec;
        this.poof = poof;
        this.landed = !poof && landed != null && landed.length == logRings.length ? landed : new boolean[logRings.length];
        boolean any = false;
        for (boolean b : this.landed) any |= b;
        Sim s = new Sim(spec, logRings, poof, any);
        s.run();
        int n = s.frames.size();
        p = new double[n];
        bn = new double[n];
        gx = new double[n];
        gy = new double[n];
        gz = new double[n];
        lx = new double[n];
        lz = new double[n];
        dy = new double[n];
        dz = new double[n];
        ph = new int[n];
        for (int i = 0; i < n; i++) {
            double[] f = s.frames.get(i);
            p[i] = f[0];
            bn[i] = f[1];
            gx[i] = f[2];
            gy[i] = f[3];
            gz[i] = f[4];
            lx[i] = f[5];
            lz[i] = f[6];
            dy[i] = f[7];
            ph[i] = (int) f[8];
            dz[i] = f[9];
        }
        popTick = s.popTick;
        leavesGone = s.leavesGone;
        settled = s.settled;
        end = n - 1;
        events = Collections.unmodifiableList(s.events);
    }

    /** Events of one tick, in the order 1.3.6 fired them. */
    public List<Event> eventsAt(int tick) {
        List<Event> out = new ArrayList<>();
        for (Event e : events) if (e.tick == tick) out.add(e);
        return out;
    }

    /** The pose at drawing time {@code tau} (ticks; fractional between frames), interpolated linearly like displays. */
    public Sample sample(double tau, Sample out) {
        double t = Math.max(0, Math.min(end, tau));
        int a = (int) Math.floor(t);
        int b = Math.min(end, a + 1);
        double f = t - a;
        out.tau = tau;
        out.pitch = lerp(p[a], p[b], f) / 100.0;
        out.bend = lerp(bn[a], bn[b], f) / 100.0;
        out.gx = lerp(gx[a], gx[b], f) / 1000.0;
        out.gy = lerp(gy[a], gy[b], f) / 1000.0;
        out.gz = lerp(gz[a], gz[b], f) / 1000.0;
        out.lx = lerp(lx[a], lx[b], f) / 1000.0;
        out.lz = lerp(lz[a], lz[b], f) / 1000.0;
        out.dy = lerp(dy[a], dy[b], f);
        out.dz = lerp(dz[a], dz[b], f);
        out.leaves = leavesGone < 0 || tau < leavesGone - 1;
        out.alive = tau < end;
        // the spawn pose is 1.006x about each block's centre (no z-fighting with the blocks still standing); the first
        // pose update brings it to 1 over the next tick
        out.inflate = 0.006 * (1 - Math.max(0, Math.min(1, tau)));
        return out;
    }

    /**
     * A popping log ring's scale at drawing time {@code tau}: {xz, y}, about each block's centre; null when the ring
     * isn't popping, {0, 0} once it is gone. The keys (1.25/0.7 over 3 ticks, 0.8/1.45 over 1, 0 over 2) start when
     * the tag tick's packets arrive, one tick before that tick's pose is reached.
     */
    public float[] pop(int ring, double tau, float[] out) {
        // a landed ring never pops: it lies where it fell and becomes blocks there
        if (lands(ring)) return null;
        if (ring < 0 || ring >= popTick.length || popTick[ring] < 0) return null;
        double x = tau - (popTick[ring] - 1);
        if (x <= 0) return null;
        if (x < 3) {
            double u = x / 3;
            out[0] = (float) lerp(1, 1.25, u);
            out[1] = (float) lerp(1, 0.7, u);
        } else if (x < 4) {
            double u = x - 3;
            out[0] = (float) lerp(1.25, 0.8, u);
            out[1] = (float) lerp(0.7, 1.45, u);
        } else if (x < 6) {
            double u = (x - 4) / 2;
            out[0] = (float) lerp(0.8, 0, u);
            out[1] = (float) lerp(1.45, 0, u);
        } else {
            out[0] = 0;
            out[1] = 0;
        }
        return out;
    }

    /** Ticks from the slam to {@link #settled}: the bounce ({@code Sim.ripple}'s first arc). */
    public static final int BOUNCE = 4;

    /**
     * How far the kept parts have eased from the hit pose onto the block grid and the light their blocks get, at drawing
     * time {@code t}: 0 until the slam, a smoothstep to 1 at the settle, on top of the bounce, so the hand-over shows nothing.
     */
    public double lie(double t) {
        if (settled < 0 || landTick() < 0) return 0;
        int a = Math.max(0, settled - BOUNCE);
        if (t <= a) return 0;
        double f = Math.min(1, (t - a) / Math.max(1, settled - a));
        return f * f * (3 - 2 * f);
    }

    /** Whether ring {@code k} turns into blocks (never popping). */
    public boolean lands(int k) {
        return k >= 0 && k < landed.length && landed[k];
    }

    /**
     * The drawing time from which a landed ring (and the leaves landing with it) is no longer drawn: every landed ring
     * turns into blocks on one tick, the last landed ring's pop tick, so no frame shows part of the tree as blocks and
     * part still animated (critic 2026-11-17).
     */
    public double landTau(int k) {
        return landTick() - LAG + MESH_HOLD;
    }

    /**
     * Ticks the mesh keeps drawing the landed rings after their blocks arrive. The mesh is drawn a hair inside the blocks
     * from the settle on (it rests exactly where they come), so the blocks cover it as soon as their chunk section is
     * rebuilt, whenever that is: no blank frame and nothing drawn twice (a short hold blanked 2 frames under load).
     */
    public static final double MESH_HOLD = 6.0;

    /**
     * Ticks the landed rings stay drawn after their blocks arrive (1 still blanked a frame under load), so the client has rebuilt the chunk sections before the
     * animated tree goes (critic 2026-11-17: a blank frame or two at the hand-over otherwise). The server keeps vanilla
     * clients' displays the same one tick.
     */
    public static final double HOLD = 2.0;

    /**
     * The one tick every landed ring turns into blocks on, or -1 when none lands: two ticks after the lying tree has
     * stopped moving, so the frames drawn around the blocks' arrival are already the resting pose the blocks take.
     */
    public int landTick() {
        boolean any = false;
        for (int k = 0; k < landed.length; k++) any |= lands(k);
        if (!any) return -1;
        return settled >= 0 ? Math.min(end - 1, settled + 2) : Math.max(0, end - 1);
    }

    static double lerp(double a, double b, double f) {
        return a + (b - a) * f;
    }

    /** One drawn pose: degrees, scale factors, blocks. */
    public static final class Sample {
        public double tau, pitch, bend, gx, gy, gz, lx, lz, dy, dz, inflate;
        public boolean leaves, alive;
    }

    /** The 1.3.6 controller, one call of {@link #tick} per server tick. */
    private static final class Sim {
        final FallSpec s;
        final boolean[] logRings;
        final boolean poof;
        final List<double[]> frames = new ArrayList<>();
        final List<Event> events = new ArrayList<>();
        final int[] popTick;
        int leavesGone = -1, settled = -1;
        /** Some leaves stay fallen: the crown keeps its shape at the slam (a squash made the kept leaves jump for a frame, critic). */
        final boolean keep;
        int n, t, ph, dur, kr, ks, kf, kx, at;
        double p, bn, bv, pv, wv, gx = 1000, gy = 1000, gz = 1000, lx = 1000, lz = 1000, y, y0, z;
        boolean shiver = true, flex = true, hang, whoosh, dropped, done;

        Sim(FallSpec s, boolean[] logRings, boolean poof, boolean keep) {
            this.s = s;
            this.keep = keep;
            this.logRings = logRings;
            this.poof = poof;
            popTick = new int[s.km() + 1];
            java.util.Arrays.fill(popTick, -1);
            dur = s.dur();
            hang = s.fd() > 0;
            ph = hang ? 6 : 0;
        }

        void run() {
            event(Kind.CHOP, -1, 1, 0.6f);
            frame();
            while (!done && n < 2000) {
                n++;
                tick();
                frame();
            }
        }

        void frame() {
            frames.add(new double[] {p, bn, gx, gy, gz, lx, lz, y, ph, z});
        }

        void event(Kind k, int ring, float v, float pitch) {
            events.add(new Event(n, k, ring, v, pitch));
        }

        void phase(int to) {
            ph = to;
            t = 0;
        }

        void shape(double gx, double gy, double gz, double lx, double lz) {
            this.gx = gx;
            this.gy = gy;
            this.gz = gz;
            this.lx = lx;
            this.lz = lz;
        }

        void tick() {
            t++;
            switch (ph) {
                case 0 -> lean();
                case 1 -> fall();
                case 2 -> bounce();
                case 4 -> tipping();
                case 5 -> drop();
                case 6 -> { }
                case 8 -> poofing();
                default -> ripple();
            }
            pose();
            if (ph == 6) plunge();
        }

        void lean() {
            if (hang) {
                if (t == 5) shapeY(350);
                if (t == 6) shapeY(150);
                if (t == 7) shapeY(-120);
                if (t == 8) shapeY(-40);
                if (t == 9) shapeY(0);
                leanBack(t - 5);
            } else {
                leanBack(t - 2);
            }
        }

        /** The whole tree squashes (a > 0) or stretches by a/1000 blocks at its top, and widens by half as much. */
        void shapeY(double a) {
            double q = a / s.h();
            gy = 1000 - q;
            gx = 1000 + q / 2;
            gz = gx;
            lx = gx;
            lz = gx;
        }

        void leanBack(int l) {
            if (l <= 0) return;
            if (l == 1) event(Kind.CREAK, -1, 1, 0.5f);
            p = LEAN[Math.min(l, 7) - 1];
            if (l >= 7) {
                event(Kind.CRACK, -1, 0.9f, 0.55f);
                phase(1);
            }
        }

        /** Over an edge: the tumble's ticks, the slam's squash and the leaves' burst at its first hard hit, then the pops. */
        void tumble() {
            Tumble r = s.path();
            int i = Math.min(t, r.p().length) - 1, u = i - r.impact();
            if (t == 1) y0 = y;
            follow(i);
            if (!whoosh && i * 2 >= r.impact()) {
                whoosh = true;
                event(Kind.WHOOSH, -1, 0.8f, 0.6f);
            }
            if (u == 0) {
                // the trunk stays springy: it whips and wobbles out of the hit
                if (keep) shape(1060, 1000, 820, 1000, 1000);
                else shape(1060, 1000, 820, 1080, 380);
                event(Kind.IMPACT, -1, 1.6f, 0.6f);
            }
            if (u == 1) {
                if (keep) shape(980, 1000, 1060, 1000, 1000);
                else shape(980, 1000, 1060, 1140, 90);
            }
            if (u == 2) {
                if (!poof) {
                    leavesGone = n;
                    event(Kind.LEAVES_GONE, -1, 0, 0);
                }
                shape(1010, 1000, 985, 1000, 1000);
            }
            if (u == 3) shape(1000, 1000, 1000, 1000, 1000);
            for (int j = 0; j < r.thuds().length; j++) {
                // each hit is softer, higher and squashes less than the one before
                int h = r.thuds()[j];
                double f = Math.pow(0.65, j);
                if (h == i) {
                    event(Kind.THUD, -1, (float) Math.max(0.35, f), 0.75f + 0.12f * j);
                    shape(1000 + 50 * f, 1000, 1000 - 130 * f, 1000, 1000);
                }
                if (h == i - 1) shape(1000 - 18 * f, 1000, 1000 + 48 * f, 1000, 1000);
                if (h == i - 2) shape(1000, 1000, 1000, 1000, 1000);
            }
            if (i < r.rest()) return;
            phase(poof ? 8 : 7);
            kx = 4;
        }

        /** The tumble's tick {@code i}; afloat it goes on under the pops. */
        void follow(int i) {
            Tumble r = s.path();
            at = Math.min(i, r.p().length - 1);
            p = r.p()[at];
            y = y0 + r.y()[at] / 1000.0;
            z = r.z()[at] / 1000.0;
        }

        void fall() {
            if (s.path() != null) {
                tumble();
                return;
            }
            int u = Math.min(t, dur);
            long f = Curve.at(dur, u);
            long fr = Math.max(Math.round(s.hit() * 100), 9000) + 1000;
            p = Math.floorDiv(f * fr, 10000L) - 1000;
            if (u * 100 / dur >= 55 && !whoosh) {
                whoosh = true;
                event(Kind.WHOOSH, -1, 0.8f, 0.6f);
            }
            if (p >= s.hit() * 100) settle();
        }

        void settle() {
            p = s.hit() * 100;
            phase(4);
            dur = 1;
        }

        void tipping() {
            if (t < dur) return;
            if (s.dr() >= 1 && !dropped) {
                phase(5);
                dropped = true;
                y0 = y;
                dur = Math.min(s.dr() + 2, 10);
                return;
            }
            p = s.hit() * 100;
            phase(2);
            flex = false;
            bn = 0;
            bv = 0;
            if (keep) shape(1060, 1000, 820, 1000, 1000);
            else shape(1060, 1000, 820, 1080, 380);
            event(Kind.IMPACT, -1, 1.6f, 0.6f);
        }

        void drop() {
            y = y0 - (double) s.dr() * t * t / ((double) dur * dur);
            if (t >= dur) settle();
        }

        void bounce() {
            if (t == 1) {
                if (keep) shape(980, 1000, 1060, 1000, 1000);
                else shape(980, 1000, 1060, 1140, 90);
            }
            if (t == 2) {
                if (!poof) {
                    leavesGone = n;
                    event(Kind.LEAVES_GONE, -1, 0, 0);
                }
                shape(1010, 1000, 985, 1000, 1000);
            }
            if (t == 3) shape(1000, 1000, 1000, 1000, 1000);
            if (t == 7) {
                event(Kind.THUD, -1, 0.8f, 0.9f);
                shape(1040, 1000, 900, 1000, 1000);
            }
            if (t == 8) shape(990, 1000, 1030, 1000, 1000);
            if (t >= 8 && poof) {
                phase(8);
                shape(1000, 1000, 1000, 1000, 1000);
                return;
            }
            if (t >= 8) {
                phase(7);
                kr = 0;
                ks = 0;
                kf = 0;
                kx = 4;
                shape(1000, 1000, 1000, 1000, 1000);
                return;
            }
            arc(1, 6, 400, 3600);
        }

        /** Swells the trunk's cross-section by {@code xz} and shrinks its length to {@code y} (thousandths). */
        void swell(double xz, double y) {
            shape(xz, y, xz, xz, xz);
        }

        /**
         * The poof, after the bounce has settled (u counts from there): one still beat, a small two-tick gulp (the tree squashes
         * down, not up), one tick of stretch as it springs, then the cloud takes it all on one tick. 5 ticks after the settle.
         */
        void poofing() {
            int u = t;
            if (s.path() != null) follow(at + 1);
            if (u == 2) {
                event(Kind.INHALE, -1, 0.8f, 1.1f);
                swell(1030, 965);
            }
            if (u == 3) swell(1055, 930);
            if (u == 4) shape(920, 1170, 920, 920, 920);
            if (u == 5) event(Kind.POOF, -1, 1.2f, 0.9f);
            if (u == 6) {
                event(Kind.FINISH, -1, 0, 0);
                done = true;
            }
        }

        void arc(int t0, int len, double num, double den) {
            long x = t - t0;
            p = Math.round(s.hit() * 100) - Math.floorDiv(x * (len - x) * Math.round(s.amp() * 100) * (long) num, (long) den);
        }

        int gap(int k) {
            int g0 = s.km() >= 17 ? 2 : s.km() >= 9 ? 3 : 4;
            return Math.max(1, g0 - Math.floorDiv(k, 3));
        }

        void ripple() {
            if (s.path() != null) follow(at + 1);
            if (t <= 4 && s.path() == null) arc(0, 4, 140, 1600);
            if (t == 4) {
                if (s.path() == null) event(Kind.THUD, -1, 0.5f, 1.2f);
                settled = n;
            }
            while (kr <= s.km() && t >= ks) {
                popTick[kr] = n;
                kr++;
                ks += gap(kr);
            }
            while (kf <= s.km() && t >= kx) {
                float pp = Math.min(80 + 6 * kf, 170) / 100f;
                event(Kind.RING, kf, 0.7f, pp);
                kf++;
                kx += gap(kf);
            }
            if (kf > s.km() && !popping()) {
                event(Kind.FINISH, -1, 0, 0);
                done = true;
            }
        }

        boolean popping() {
            for (int k = 0; k < popTick.length; k++) {
                if (popTick[k] >= 0 && logRings[k] && n - popTick[k] < POP_LIFE) return true;
            }
            return false;
        }

        void pose() {
            double w = p - pv;
            double acc = w - wv;
            pv = p;
            wv = w;
            if (shiver) {
                int a = t >= 1 && t <= 5 ? SHIVER[t - 1] : 0;
                bn = Math.floorDiv(Math.floorDiv(a * 172L, 10L), (long) s.h());
                bv = 0;
                if (t >= 6) shiver = false;
            }
            // the tick the shiver ends, the spring already runs (1.3.6 tests the tag after anim/shiver removed it)
            if (flex && !shiver) {
                bv -= Math.floorDiv((long) bn * FLEX_K, 100L);
                bv -= Math.floorDiv((long) bv * FLEX_C, 100L);
                bv -= Math.floorDiv((long) acc * FLEX_M, 100L);
                bn = Math.max(-BEND_MAX, Math.min(BEND_MAX, bn + bv));
            }
        }

        void plunge() {
            if (t <= 2) return;
            int tau = t - 3;
            double tt = (double) s.ft() * s.ft();
            double u = (s.fd() - 0.3) * (tt - (double) tau * tau) / tt;
            y = -s.fd() + u;
            if (tau < s.ft()) return;
            event(Kind.LAND, -1, 1, 0.6f);
            phase(0);
            t = 4;
        }
    }
}
