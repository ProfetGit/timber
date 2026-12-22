package io.github.profetgit.vanillatimber.core;

import java.util.ArrayList;
import java.util.List;

/**
 * A fall over an edge as physics instead of a curve: the trunk is a rigid bar seen from the side, let go with the speed
 * the fall curve gave it, that slides, tips and tumbles over the real ground until it lies still. Run once, on the server
 * at the chop; the ticks go out with the fall, so displays, meshes and drops all follow the same motion.
 *
 * <p>Frame: z along the fall, y up from the ground the tree stood on, 0 at the pivot (the stump's fall-side foot).
 *
 * @param p      pitch per tick, centi-degrees, from the first tick of the fall curve
 * @param y      pivot height per tick, thousandths of a block
 * @param z      pivot distance along the fall per tick, thousandths
 * @param impact index of the first hard hit
 * @param thuds  indices of later hits
 * @param rest   index from which the tree may start to pop: the last one on dry ground; afloat the ticks after it keep it bobbing
 */
public record Tumble(int[] p, int[] y, int[] z, int impact, int[] thuds, int rest) {
    /** The ground from the side: whether the cell {@code [z, z+1) x [y, y+1)} is solid. */
    public interface Ground {
        boolean solid(int z, int y);

        /** Whether the cell holds water. */
        default boolean water(int z, int y) {
            return false;
        }
    }

    /** The curve runs to this pitch, then the bar is free. */
    static final double FREE = 72;
    static final double GRAVITY = 0.055, FRICTION = 0.6, BOUNCE = 0.6;
    /** The most speed a hit gives back: a springy hop whatever the height, never a rubber ball. */
    static final double HOP = 0.36;
    static final int SUB = 24, MAX = 200;
    /** Cells looked at behind the pivot, and below it. */
    public static final int BACK = 3, DEEP = 48;

    /** Water: how much of a floating trunk lies under it, its surface in the cell, the swell, the drag across and along the trunk, and how much more its leafy crown end slaps and lifts than its foot. */
    static final double DRAFT = 0.32, SURFACE = 0.89, SWELL = 0.07, WET = 0.04, ACROSS = 0.22, CROWN = 8, LEAVES = 1.5, ALONG = 0.07;
    /** Ticks a trunk floats after it hits the water before it breaks up. */
    static final int FLOAT = 50;

    /** Whether the tree ends afloat. */
    public boolean floats() {
        return rest < p.length - 1;
    }

    /** How far the bar can reach along the fall. */
    public static int reach(int len) {
        return 2 * len + 14;
    }

    /** The tumble of a trunk {@code len} long and {@code w} thick, or null when it ends about where the curve puts it. */
    public static Tumble run(int len, double w, int dur, Ground g) {
        // level ground under the whole trunk: the curve's own fall, no need to read thousands of blocks
        boolean level = true;
        for (int z = 0; z <= len + 2 && level; z++) level = g.solid(z, -1) && !g.solid(z, 0);
        if (level) return null;
        List<double[]> out = new ArrayList<>();
        double th = 0, om = 0;
        int u = 0;
        while (u < dur) {
            u++;
            double was = th;
            th = Curve.at(dur, u) / 100.0 - Curve.LEAN;
            om = th - was;
            out.add(new double[] {th, 0, 0});
            if (th >= FREE) break;
        }
        // cells only: rows from -DEEP-1 (a floor) up, columns from -BACK
        int zn = reach(len) + BACK, yn = DEEP + len + 4;
        boolean[][] cell = new boolean[zn][yn];
        List<double[]> corners = new ArrayList<>();
        for (int i = 0; i < zn; i++) for (int j = 0; j < yn; j++) cell[i][j] = j == 0 || g.solid(i - BACK, j - DEEP);
        for (int i = 1; i < zn - 1; i++) for (int j = 0; j < yn - 1; j++) {
            if (!cell[i][j] || cell[i][j + 1]) continue;
            if (!cell[i + 1][j] && !cell[i + 1][j + 1]) corners.add(new double[] {i - BACK + 1, j - DEEP + 1});
            if (!cell[i - 1][j] && !cell[i - 1][j + 1]) corners.add(new double[] {i - BACK, j - DEEP + 1});
        }
        // per column the top water's surface (NaN: none) and its bed
        double[] surf = new double[zn], bed = new double[zn];
        boolean pond = false;
        for (int i = 0; i < zn; i++) {
            surf[i] = Double.NaN;
            for (int j = yn - 1; j > 0; j--) {
                if (cell[i][j] || !g.water(i - BACK, j - DEEP)) continue;
                surf[i] = j - DEEP + SURFACE;
                while (j > 0 && !cell[i][j] && g.water(i - BACK, j - DEEP)) j--;
                bed[i] = j - DEEP + 1;
                pond = true;
                break;
            }
        }
        int slices = Math.max(4, len), wet0 = -1;
        boolean[] wet = new boolean[slices];
        double afloat = 0;
        double hu = len / 2.0, hv = w / 2, inertia = (len * (double) len + w * w) / 12;
        double a = Math.toRadians(th), va = Math.min(Math.toRadians(om), Math.sqrt(3 * GRAVITY / len) * 1.15);
        double sz = Math.sin(a), sy = Math.cos(a);
        // the bar's long axis is (sin, cos) in (z, y), its thickness runs (-cos, sin) away from the fall side
        double cz = hu * sz - hv * sy, cy = hu * sy + hv * sz, vz = va * cy, vy = -va * cz;
        int impact = -1, first = -1, still = 0, last = -9, nudges = 0;
        List<Integer> thuds = new ArrayList<>();
        double[] q = new double[5];
        for (int t = 0; t < (wet0 >= 0 ? wet0 + FLOAT + len + 26 : MAX); t++) {
            double hard = 0;
            boolean touch = false, outer = false;
            for (int s = 0; s < SUB; s++) {
                vy -= GRAVITY / SUB;
                if (pond) {
                    // the leaves burst at the splash: the crown's slap fades, the bare log bobs
                    double leafy = wet0 < 0 ? 1 : Math.max(0, 1 - (t - wet0) / 20.0);
                    // each slice is lifted by the water it pushes aside and slowed by it, more across the trunk than along it
                    afloat = 0;
                    double uz = Math.sin(a), uy = Math.cos(a), r = Math.max(0.5, hv), fz = 0, fy = 0, fa = 0;
                    for (int i = 0; i < slices; i++) {
                        double pu = ((i + 0.5) / slices * 2 - 1) * hu, rz = pu * uz, ry = pu * uy, x = cz + rz, yy = cy + ry;
                        int col = (int) Math.floor(x) + BACK;
                        if (col < 0 || col >= zn || Double.isNaN(surf[col]) || yy + r < bed[col]) {
                            wet[i] = false;
                            continue;
                        }
                        double top = surf[col] + SWELL * Math.sin(0.19 * (t + s / (double) SUB) + 0.45 * x);
                        double in = Math.max(0, Math.min(1, (top - yy + r) / (2 * r)));
                        double sz1 = vz + va * ry, sy1 = vy - va * rz;
                        if (in > 0.25 && !wet[i]) {
                            wet[i] = true;
                            hard = Math.max(hard, -sy1 * 0.8);
                        } else if (in <= 0) wet[i] = false;
                        if (in <= 0) continue;
                        afloat += in / slices;
                        double along = sz1 * uz + sy1 * uy, across = -sz1 * uy + sy1 * uz, sp = 1 + 1.5 * Math.hypot(along, across);
                        double da = -along * ALONG * sp * in, dc = -across * ACROSS * sp * in * (pu > 0 ? 1 + (CROWN - 1) * leafy : 1);
                        double gz = da * uz - dc * uy, gy = da * uy + dc * uz + GRAVITY * in / DRAFT * (pu > 0 ? 1 + LEAVES * leafy : 1);
                        fz += gz;
                        fy += gy;
                        fa += ry * gz - rz * gy;
                    }
                    vz += fz / slices / SUB;
                    vy += fy / slices / SUB;
                    va += fa / slices / inertia / SUB;
                    if (wet0 < 0 && afloat > WET) wet0 = t;
                }
                cz += vz / SUB;
                cy += vy / SUB;
                a += va / SUB;
                for (int c = 0; c < 4 + corners.size(); c++) {
                    sz = Math.sin(a);
                    sy = Math.cos(a);
                    if (c < 4) {
                        double pu = (c & 1) == 0 ? -hu : hu, pv = (c & 2) == 0 ? -hv : hv;
                        double x = cz + pu * sz - pv * sy, y = cy + pu * sy + pv * sz;
                        if (!inCell(cell, x, y, q)) continue;
                    } else {
                        double[] k = corners.get(c - 4);
                        double dz = k[0] - cz, dy = k[1] - cy, pu = dz * sz + dy * sy, pv = -dz * sy + dy * sz;
                        double du = hu - Math.abs(pu), dv = hv - Math.abs(pv);
                        if (du <= 0 || dv <= 0) continue;
                        q[0] = k[0];
                        q[1] = k[1];
                        // pushed out through the nearest face of the bar, away from the ground's corner
                        if (dv <= du) {
                            double f = pv > 0 ? -1 : 1;
                            q[2] = -sy * f;
                            q[3] = sz * f;
                            q[4] = dv;
                        } else {
                            double f = pu > 0 ? -1 : 1;
                            q[2] = sz * f;
                            q[3] = sy * f;
                            q[4] = du;
                        }
                    }
                    touch = true;
                    double rz = q[0] - cz, ry = q[1] - cy, nz = q[2], ny = q[3];
                    // spin is positive from y toward z: a point's speed is (va * ry, -va * rz)
                    double rn = ry * nz - rz * ny, vn = (vz + va * ry) * nz + (vy - va * rz) * ny;
                    double push = q[4] * 0.4 / (1 + rn * rn / inertia);
                    cz += nz * push;
                    cy += ny * push;
                    a += rn * push / inertia;
                    if (vn >= 0) continue;
                    outer |= rz * Math.sin(a) + ry * Math.cos(a) > hu * 0.3;
                    boolean end = (rz * Math.sin(a) + ry * Math.cos(a)) > -hu * 0.4;
                    if (end) hard = Math.max(hard, -vn);
                    double j = ((vn < -0.09 ? Math.min(HOP, -vn * BOUNCE) : 0) - vn) / (1 + rn * rn / inertia);
                    vz += nz * j;
                    vy += ny * j;
                    va += rn * j / inertia;
                    double tz = ny, ty = -nz, rt = ry * tz - rz * ty, vt = (vz + va * ry) * tz + (vy - va * rz) * ty;
                    double jt = Math.max(-FRICTION * j, Math.min(FRICTION * j, -vt / (1 + rt * rt / inertia)));
                    vz += tz * jt;
                    vy += ty * jt;
                    va += rt * jt / inertia;
                }
            }
            va *= 0.985;
            if (impact >= 0 && touch && afloat < WET) {
                // wood and branches dig in: it comes to rest instead of sliding and rocking on
                double damp = Math.max(0, Math.min(0.985, 1.5 - (out.size() - impact) / 60.0));
                vz *= damp;
                va *= damp;
                if (damp < 0.5) vy *= damp;
            }
            double z0 = cz - hu * Math.sin(a) + hv * Math.cos(a), y0 = cy - hu * Math.cos(a) - hv * Math.sin(a);
            out.add(new double[] {Math.toDegrees(a), y0, z0});
            int at = out.size() - 1;
            // the crown reaches further down than the trunk
            outer |= solidAt(cell, cz + 0.8 * hu * Math.sin(a), cy + 0.8 * hu * Math.cos(a) - 1.3);
            if (first < 0 && t > 1 && (outer || afloat > WET)) first = at;
            // lying on the slope without one hard hit: that is the landing
            if (impact < 0 && first >= 0 && at - first >= 2) hard = 1;
            if (hard > 0.16 && t > 1 || impact < 0 && afloat > WET) {
                if (impact < 0) impact = at;
                else if (at - last >= 4 && thuds.size() < 4) thuds.add(at);
                if (at - last >= 4 || impact == at) last = at;
            }
            still = afloat < WET && Math.abs(va) * hu < 0.012 && Math.hypot(vz, vy) < 0.012 + GRAVITY / SUB ? still + 1 : 0;
            if (still >= 3 && t > 6) {
                // balanced on its end: tip it over
                if (nudges++ < 3 && Math.abs(Math.sin(a)) < 0.4) {
                    va += (Math.sin(a) * Math.cos(a) >= 0 ? 1 : -1) * 0.04;
                    still = 0;
                } else break;
            }
        }
        double[] e = out.get(out.size() - 1);
        if (Double.isNaN(e[0] + e[1] + e[2])) return null;
        boolean floats = wet0 >= 0 && afloat >= WET;
        if (!floats && Math.abs(e[0] - 90) < 9 && Math.abs(e[1]) < 0.6 && Math.abs(e[2]) < 1.2) return null;
        // eased down without a hard hit: the moment it first touched
        if (impact < 0) impact = first < 0 ? out.size() - 1 : first;
        if (!floats) hop(out, len, thuds.isEmpty() ? impact : thuds.get(thuds.size() - 1), thuds);
        while (out.size() < impact + 9) out.add(out.get(out.size() - 1));
        int n = out.size();
        int[] p = new int[n], y = new int[n], z = new int[n];
        for (int i = 0; i < n; i++) {
            double[] f = out.get(i);
            p[i] = (int) Math.round(f[0] * 100);
            y[i] = (int) Math.round(f[1] * 1000);
            z[i] = (int) Math.round(f[2] * 1000);
        }
        int rest = floats ? Math.max(impact + 9, Math.min(n - 2, n - len - 26)) : n - 1;
        return new Tumble(p, y, z, impact, thuds.stream().mapToInt(Integer::intValue).filter(h -> h <= rest).toArray(), rest);
    }

    /**
     * The last hit's cartoon bounce, on top of the physics: where the trunk bridges an edge and the ground the two contacts
     * eat the rebound and it stopped dead (director 2026-12-22). The lower end kicks up about the higher one, drops, and
     * hops once more, smaller.
     */
    private static void hop(List<double[]> out, int len, int from, List<Integer> thuds) {
        int t1 = Math.min(11, 7 + len / 8), t2 = Math.max(4, t1 * 3 / 5);
        double lift = Math.toDegrees(Math.atan((0.7 + 0.05 * len) / len)), rise = 0;
        while (out.size() <= from + t1 + t2 + 1) out.add(out.get(out.size() - 1));
        for (int i = 1; i <= t1; i++) rise = Math.max(rise, mid(out.get(from + i), len) - mid(out.get(from), len));
        lift *= 1 - 0.7 * Math.min(1, rise);
        for (int i = 1; i < t1 + t2; i++) {
            double u = i < t1 ? i / (double) t1 : (i - t1) / (double) t2;
            double d = lift * (i < t1 ? 1 : 0.32) * 4 * u * (1 - u);
            double[] f = out.get(from + i).clone();
            double a = Math.toRadians(f[0]), s = Math.sin(a) >= 0 ? 1 : -1;
            if (Math.cos(a) <= 0) {
                f[0] -= s * d;
            } else {
                // the foot is the lower end: the tip stays where it is
                double b = Math.toRadians(f[0] + s * d);
                f[1] += len * (Math.cos(a) - Math.cos(b));
                f[2] += len * (Math.sin(a) - Math.sin(b));
                f[0] += s * d;
            }
            out.set(from + i, f);
        }
        thuds.removeIf(h -> h > from);
        thuds.add(from + t1);
        thuds.add(from + t1 + t2);
    }

    private static boolean solidAt(boolean[][] cell, double z, double y) {
        int i = (int) Math.floor(z) + BACK, j = (int) Math.floor(y) + DEEP;
        return i >= 0 && i < cell.length && j < cell[0].length && (j < 0 || cell[i][j]);
    }

    private static double mid(double[] f, int len) {
        return f[1] + Math.cos(Math.toRadians(f[0])) * len / 2;
    }

    /** A bar corner in solid ground: {@code q} = the point, the way out (up, or sideways where that is open), how deep. */
    private static boolean inCell(boolean[][] cell, double z, double y, double[] q) {
        int i = (int) Math.floor(z) + BACK, j = (int) Math.floor(y) + DEEP;
        if (i < 0 || i >= cell.length || j >= cell[0].length || j >= 0 && !cell[i][j]) return false;
        q[0] = z;
        q[1] = y;
        double best = j < 0 || j + 1 >= cell[0].length || !cell[i][j + 1] ? j - DEEP + 1 - y : 9;
        q[2] = 0;
        q[3] = 1;
        if (j >= 0) {
            double right = i - BACK + 1 - z, left = z - (i - BACK);
            if (i + 1 < cell.length && !cell[i + 1][j] && right < best) {
                best = right;
                q[2] = 1;
                q[3] = 0;
            }
            if (i > 0 && !cell[i - 1][j] && left < best) {
                best = left;
                q[2] = -1;
                q[3] = 0;
            }
        }
        q[4] = Math.min(best, 0.6);
        return true;
    }
}
