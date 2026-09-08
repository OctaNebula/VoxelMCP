package dev.octanebula.voxelmcp.world.expr;

import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.synth.ImprovedNoise;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Noise functions with WorldEdit's signatures, backed by Minecraft's own Perlin implementation
 * instead of jlibnoise. Outputs are roughly in [-1, 1].
 */
final class Noise {
    private Noise() {}

    private static final ConcurrentHashMap<Long, ImprovedNoise> PERLIN = new ConcurrentHashMap<>();

    private static ImprovedNoise perlinFor(long seed) {
        return PERLIN.computeIfAbsent(seed, s -> new ImprovedNoise(RandomSource.create(s)));
    }

    /** {@code perlin(seed, x, y, z, frequency, octaves, persistence)}: fractal Perlin, lacunarity 2. */
    static double perlin(double seed, double x, double y, double z, double frequency, double octaves, double persistence) {
        ImprovedNoise n = perlinFor((long) seed);
        int oct = Math.max(1, (int) octaves);
        double value = 0, amplitude = 1, f = frequency;
        for (int i = 0; i < oct; i++) {
            value += n.noise(x * f, y * f, z * f) * amplitude;
            f *= 2;
            amplitude *= persistence;
        }
        return value;
    }

    /** {@code ridgedmulti(seed, x, y, z, frequency, octaves)}: libnoise-style ridged multifractal. */
    static double ridgedmulti(double seed, double x, double y, double z, double frequency, double octaves) {
        ImprovedNoise n = perlinFor((long) seed);
        int oct = Math.max(1, (int) octaves);
        double value = 0, weight = 1, f = frequency;
        final double offset = 1.0, gain = 2.0, exponent = 1.0;
        for (int i = 0; i < oct; i++) {
            double signal = n.noise(x * f, y * f, z * f);
            signal = offset - Math.abs(signal);
            signal *= signal * weight;
            weight = Math.clamp(signal * gain, 0.0, 1.0);
            value += signal * Math.pow(f, -exponent) / Math.pow(frequency, -exponent);
            f *= 2;
        }
        return value * 1.25 - 1.0;
    }

    /** {@code voronoi(seed, x, y, z, frequency)}: the random value of the nearest jittered cell point. */
    static double voronoi(double seed, double x, double y, double z, double frequency) {
        x *= frequency;
        y *= frequency;
        z *= frequency;
        int xi = (int) Math.floor(x), yi = (int) Math.floor(y), zi = (int) Math.floor(z);
        long s = (long) seed;
        double best = Double.MAX_VALUE;
        double bestValue = 0;
        for (int cx = xi - 1; cx <= xi + 1; cx++) {
            for (int cy = yi - 1; cy <= yi + 1; cy++) {
                for (int cz = zi - 1; cz <= zi + 1; cz++) {
                    double px = cx + hash01(cx, cy, cz, s, 0);
                    double py = cy + hash01(cx, cy, cz, s, 1);
                    double pz = cz + hash01(cx, cy, cz, s, 2);
                    double d = (px - x) * (px - x) + (py - y) * (py - y) + (pz - z) * (pz - z);
                    if (d < best) {
                        best = d;
                        bestValue = hash01(cx, cy, cz, s, 3) * 2 - 1;
                    }
                }
            }
        }
        return bestValue;
    }

    private static double hash01(int x, int y, int z, long seed, int salt) {
        long h = seed * 0x9E3779B97F4A7C15L + x * 0xBF58476D1CE4E5B9L + y * 0x94D049BB133111EBL + z * 0xD6E8FEB86659FD93L + salt * 0x2545F4914F6CDD1DL;
        h ^= h >>> 31;
        h *= 0x7FB5D329728EA185L;
        h ^= h >>> 27;
        h *= 0x81DADEF4BC2DD44DL;
        h ^= h >>> 33;
        return (h >>> 11) * 0x1.0p-53;
    }
}
