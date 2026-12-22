package cn.miststar;

import java.util.SplittableRandom;

/**
 * RAG 288. A visual volume, not a flock simulation. Coordinates in blocks,
 * Y=0 at sea level. Keep the seed stable between frames and density changes.
 */
public final class SeaGlowSwarmGeometry {
    public enum Density {
        DAY(32), VEIL(96), MIST(288);
        public final int count;
        Density(int count) { this.count = count; }
    }

    @FunctionalInterface public interface Point {
        /** RGB = RGB24 tip tint. Tile 0..2 = silhouette, row 0..1 = wing pose. */
        void draw(int index, float x, float y, float z, float width,
                  int tile, int row, int rgb, int bodyAlpha, int tipAlpha);
    }

    private static final int[] INKS = {
        0x84F8E4, 0xFFCC77, 0xA8CAFF, 0xFF9EC7, 0xD9B2FF, 0xDAF999
    };
    private record Fly(double x, double z, double stagger, double lifespan, double lift,
                       double phase, double rate, double flutter, double flicker, long key,
                       float width, int shape, int tint) {}
    private final Fly[] flies = new Fly[Density.MIST.count];

    public SeaGlowSwarmGeometry(long seed) {
        var r = new SplittableRandom(seed);
        // Uniform area disk; low and high detail share the first 96 flies.
        for (int i = 0; i < flies.length; i++) {
            double a = Math.TAU * r.nextDouble(), d = Math.sqrt(r.nextDouble());
            flies[i] = new Fly(3.18*d*Math.cos(a), 1.76*d*Math.sin(a),
                r.nextDouble(), r.nextDouble(6.6,12.0), r.nextDouble(1.55,3.15),
                Math.TAU*r.nextDouble(), r.nextDouble(1.5,3.8), r.nextDouble(3.1,6.7),
                r.nextDouble(0.28,0.92), r.nextLong(), r.nextFloat(.088f,.164f),
                r.nextInt(3), INKS[r.nextInt(INKS.length)]);
        }
    }

    private static double ease(double x) {
        x = Math.clamp(x,0.0,1.0);
        return x*x*(3-2*x);
    }
    // Independent noise knots, not a common flash timer or an RNG advanced per frame.
    private static double knot(long key, long n) {
        long v = key + n*0x9E3779B97F4A7C15L;
        v = (v ^ (v >>> 30)) * 0xBF58476D1CE4E5B9L;
        v = (v ^ (v >>> 27)) * 0x94D049BB133111EBL;
        return ((v ^ (v >>> 31)) >>> 11) * 0x1.0p-53;
    }
    private static double noise(long key, double u) {
        long k = (long)Math.floor(u);
        double w = ease(u-k);
        return (1-w)*knot(key,k) + w*knot(key,k+1);
    }

    /** Seconds since the start of the vignette. Lift is supplied by the synchronised bounds. */
    public void sample(double seconds, Density density, float lift, Point output) {
        if (!Double.isFinite(seconds)) throw new IllegalArgumentException("seconds");
        double t = Math.max(seconds,0);
        for (int i = 0; i < density.count; i++) {
            Fly f = flies[i];
            double c = t/f.lifespan + f.stagger;
            c -= Math.floor(c);
            double vis = ease((c-.012)/.08) * ease((.988-c)/.15);
            double bend = t*f.rate+f.phase;
            double x = f.x + .139*Math.cos(bend) + .076*Math.sin(1.74*bend);
            double z = f.z + .192*Math.sin(.79*bend+f.phase);
            double rise = lift;
            double y = .117 + .065*c + rise*(f.lift*c*c + .028*Math.sin(1.25*bend));
            double light = .34 + .66*noise(f.key,t/f.flicker);
            int pose = Math.sin(t*Math.TAU*f.flutter + f.phase) > 0 ? 0 : 1;
            output.draw(i,(float)x,(float)y,(float)z,f.width,f.shape,pose,f.tint,
                (int)Math.round(211*vis),(int)Math.round(255*vis*light));
        }
    }
}
