package dev.octanebula.voxelmcp.world.expr;

/** Public face of the noise functions, shared by expressions and scripts. */
public final class NoiseFunctions {
    private NoiseFunctions() {}

    public static double perlin(double seed, double x, double y, double z, double frequency, double octaves, double persistence) {
        return Noise.perlin(seed, x, y, z, frequency, octaves, persistence);
    }

    public static double voronoi(double seed, double x, double y, double z, double frequency) {
        return Noise.voronoi(seed, x, y, z, frequency);
    }

    public static double ridgedmulti(double seed, double x, double y, double z, double frequency, double octaves) {
        return Noise.ridgedmulti(seed, x, y, z, frequency, octaves);
    }
}
