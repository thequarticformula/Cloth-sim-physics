package dev.headband.client;

/**
 * One headband tail, simulated as a chain of points with Verlet integration.
 * Everything is in WORLD space, so running, turning and falling make the tail
 * trail behind on its own.
 */
public class RibbonSim {
    // ---- tuning knobs: play with these for more or less "aura" ----
    static final double GRAVITY = 0.018;       // blocks/tick^2 pulling down
    static final double AIR_DRAG = 0.08;       // how strongly the cloth follows the air (higher = floatier)
    static final double DAMPING = 0.985;       // general energy loss per tick
    static final int ITERATIONS = 16;          // constraint passes (higher = less stretchy)
    static final double FLUTTER = 0.018;       // strength of the rippling/flapping
    // ---------------------------------------------------------------

    final int n;
    final double segLen;
    final double phase;                        // so the two tails don't move in sync
    final double[][] pos, prev, last;          // last = snapshot from previous tick, for smooth rendering

    public RibbonSim(int points, double segLen, double phase) {
        this.n = points;
        this.segLen = segLen;
        this.phase = phase;
        pos = new double[n][3];
        prev = new double[n][3];
        last = new double[n][3];
    }

    /** Snap the whole tail to hang straight down from the anchor (spawn / teleport). */
    public void reset(double ax, double ay, double az) {
        for (int i = 0; i < n; i++) {
            pos[i][0] = ax; pos[i][1] = ay - i * segLen; pos[i][2] = az;
            System.arraycopy(pos[i], 0, prev[i], 0, 3);
            System.arraycopy(pos[i], 0, last[i], 0, 3);
        }
    }

    /**
     * @param anchor   knot position behind the head
     * @param air      velocity of the air (wind), blocks/tick
     * @param side     unit vector pointing to the player's right (used for flutter direction)
     * @param body     body collider: centerX, centerZ, feetY, neckY, radius, headCenterY, headRadius
     */
    public void tick(double[] anchor, double[] air, double[] side, double[] body, double time) {
        for (int i = 0; i < n; i++) System.arraycopy(pos[i], 0, last[i], 0, 3);

        // 1. integrate
        for (int i = 1; i < n; i++) {
            double t = (double) i / (n - 1);          // 0 at knot, 1 at tip
            double[] p = pos[i], q = prev[i];
            double vx = (p[0] - q[0]) * DAMPING;
            double vy = (p[1] - q[1]) * DAMPING;
            double vz = (p[2] - q[2]) * DAMPING;

            // air drag: velocity relaxes toward the wind -> trailing, lifting when falling
            vx += (air[0] - vx) * AIR_DRAG;
            vy += (air[1] - vy) * AIR_DRAG;
            vz += (air[2] - vz) * AIR_DRAG;

            vy -= GRAVITY;

            // flutter: a travelling wave that grows toward the tip and with airspeed
            double rel = Math.sqrt(sq(air[0] - vx) + sq(air[1] - vy) + sq(air[2] - vz));
            double wave = Math.sin(time * 0.9 + phase - i * 0.85) * FLUTTER * t * (0.35 + rel * 6.0);
            vx += side[0] * wave;
            vy += wave * 0.4;
            vz += side[2] * wave;

            System.arraycopy(p, 0, q, 0, 3);
            p[0] += vx; p[1] += vy; p[2] += vz;
        }

        // 2. constraints
        for (int it = 0; it < ITERATIONS; it++) {
            pos[0][0] = anchor[0]; pos[0][1] = anchor[1]; pos[0][2] = anchor[2];
            for (int i = 0; i < n - 1; i++) {
                double[] a = pos[i], b = pos[i + 1];
                double dx = b[0] - a[0], dy = b[1] - a[1], dz = b[2] - a[2];
                double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (d < 1e-7) continue;
                double diff = (d - segLen) / d;
                double wa = (i == 0) ? 0.0 : 0.5;
                double wb = (i == 0) ? 1.0 : 0.5;
                a[0] += dx * diff * wa; a[1] += dy * diff * wa; a[2] += dz * diff * wa;
                b[0] -= dx * diff * wb; b[1] -= dy * diff * wb; b[2] -= dz * diff * wb;
            }
            for (int i = 1; i < n; i++) collide(pos[i], body);
        }
        pos[0][0] = anchor[0]; pos[0][1] = anchor[1]; pos[0][2] = anchor[2];
        prev[0][0] = anchor[0]; prev[0][1] = anchor[1]; prev[0][2] = anchor[2];
    }

    /** Keeps the tail from clipping into the body (cylinder) and head (sphere), so it wraps around you. */
    private static void collide(double[] p, double[] b) {
        double cx = b[0], cz = b[1], feet = b[2], neck = b[3], r = b[4], hy = b[5], hr = b[6];
        if (p[1] > feet && p[1] < neck) {
            double dx = p[0] - cx, dz = p[2] - cz;
            double d = Math.sqrt(dx * dx + dz * dz);
            if (d < r && d > 1e-6) {
                p[0] = cx + dx / d * r;
                p[2] = cz + dz / d * r;
            }
        }
        double dx = p[0] - cx, dy = p[1] - hy, dz = p[2] - cz;
        double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (d < hr && d > 1e-6) {
            double s = hr / d;
            p[0] = cx + dx * s; p[1] = hy + dy * s; p[2] = cz + dz * s;
        }
    }

    private static double sq(double v) { return v * v; }
}
