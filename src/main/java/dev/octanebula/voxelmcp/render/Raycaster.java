package dev.octanebula.voxelmcp.render;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;

import java.awt.image.BufferedImage;

/**
 * Orthographic voxel raycaster over a {@link Snapshot}. One ray per pixel, stepped voxel by
 * voxel (Amanatides & Woo); non-full blocks are tested against their real shape boxes so
 * stairs, slabs, fences and torches read correctly. Shading is Minecraft-like per face with a
 * soft key light and edge occlusion. Translucent blocks (glass, water, ice) blend and continue.
 */
public final class Raycaster {
    /** Camera basis and framing, all in world coordinates. {@code scale} is blocks per pixel. */
    public record Camera(double[] forward, double[] right, double[] up, double[] center, double scale, int width, int height) {
    }

    public static final int DEFAULT_SKY = 0x87CEEB;
    private static final int MAX_TRANSLUCENT = 6;
    /** Sentinel for "nothing hit"; callers decide whether that is sky colour or transparency. */
    private static final int SKY = 0x7FFFFFFF;

    private final Snapshot snap;
    private final Camera cam;
    private final double[] light;
    private final int[] topColor, sideColor, opacity;
    private final boolean[] translucent;
    /** Per state: textures for top, side, bottom (null when unavailable) and their tints. */
    private final Textures.Texture[][] textures;
    private final int[][] tints;
    private final boolean textured;
    private long blockPixels, samples;
    private int supersample = 1;
    /** Background: 0xRRGGBB, or -1 for a transparent background. */
    private int background = DEFAULT_SKY;

    public Raycaster withBackground(int rgbOrMinusOne) {
        this.background = rgbOrMinusOne;
        return this;
    }

    /** Trace {@code s}x{@code s} rays per pixel and average them: smoother edges, {@code s}² the work. */
    public Raycaster withSupersample(int s) {
        this.supersample = Math.clamp(s, 1, 4);
        return this;
    }

    public Raycaster(Snapshot snap, Camera cam) {
        this.snap = snap;
        this.cam = cam;
        // key light over the camera's left shoulder, from above
        double[] l = {-cam.forward()[0] - 0.35 * cam.right()[0] + 0.9, -cam.forward()[1] + 1.4, -cam.forward()[2] - 0.35 * cam.right()[2] + 0.4};
        this.light = normalize(l);
        int n = snap.stateCount();
        topColor = new int[n];
        sideColor = new int[n];
        opacity = new int[n];
        translucent = new boolean[n];
        textures = new Textures.Texture[n][];
        tints = new int[n][];
        boolean anyTexture = false;
        for (int i = 1; i < n; i++) {
            BlockState s = snap.state(i);
            BlockFaces.Entry e = BlockFaces.of(s);
            topColor[i] = e.avgTop();
            sideColor[i] = e.avgSide();
            String path = BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
            boolean glassy = path.contains("glass") || path.contains("ice") || path.equals("water") || path.equals("bubble_column");
            translucent[i] = glassy || (snap.isFullCube(i) && e.opacity() < 50);
            opacity[i] = glassy ? Math.max(30, e.opacity()) : (snap.isFullCube(i) ? Math.max(e.opacity(), 50) : 100);
            Textures.Texture top = e.top().texture() == null ? null : Textures.get(e.top().texture());
            Textures.Texture side = e.side().texture() == null ? null : Textures.get(e.side().texture());
            Textures.Texture bottom = e.bottom().texture() == null ? null : Textures.get(e.bottom().texture());
            if (top != null || side != null) anyTexture = true;
            textures[i] = new Textures.Texture[]{top, side == null ? top : side, bottom == null ? top : bottom};
            tints[i] = new int[]{e.top().tint(), e.side().tint(), e.bottom().tint()};
        }
        textured = anyTexture;
    }

    /** True when real block textures were available for this render. */
    public boolean textured() {
        return textured;
    }

    public BufferedImage render() {
        int w = cam.width(), h = cam.height(), s = supersample;
        boolean transparent = background == -1;
        BufferedImage img = new BufferedImage(w, h, transparent ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        int[] row = new int[w];
        int[] sub = new int[w * s * s]; // s sub-rows of w*s samples, ARGB
        double[] f = cam.forward(), r = cam.right(), u = cam.up(), c = cam.center();
        double far = snap.sizeX + snap.sizeY + snap.sizeZ + 8;
        double scale = cam.scale() / s;
        int W = w * s, H = h * s;
        blockPixels = 0;
        samples = (long) W * H;
        for (int j = 0; j < h; j++) {
            for (int sj = 0; sj < s; sj++) {
                double vy = (H / 2.0 - (j * s + sj) - 0.5) * scale;
                int base = sj * W;
                for (int i = 0; i < W; i++) {
                    double vx = (i - W / 2.0 + 0.5) * scale;
                    double ox = c[0] + r[0] * vx + u[0] * vy - f[0] * far;
                    double oy = c[1] + r[1] * vx + u[1] * vy - f[1] * far;
                    double oz = c[2] + r[2] * vx + u[2] * vy - f[2] * far;
                    int px = trace(ox, oy, oz, f[0], f[1], f[2]);
                    if (px != SKY) blockPixels++;
                    if (px == SKY) sub[base + i] = transparent ? 0 : (0xFF000000 | background);
                    else sub[base + i] = 0xFF000000 | px;
                }
            }
            if (s == 1) {
                for (int i = 0; i < w; i++) row[i] = transparent ? sub[i] : (sub[i] & 0xFFFFFF);
            } else {
                // premultiplied average of the s*s samples under each pixel
                for (int i = 0; i < w; i++) {
                    long a = 0, rr = 0, gg = 0, bb = 0;
                    for (int sj = 0; sj < s; sj++) for (int si = 0; si < s; si++) {
                        int p = sub[sj * W + i * s + si];
                        int pa = p >>> 24;
                        a += pa; rr += ((p >> 16) & 255) * pa; gg += ((p >> 8) & 255) * pa; bb += (p & 255) * pa;
                    }
                    int n = s * s;
                    if (a == 0) row[i] = 0;
                    else {
                        int oa = (int) (a / n), or = (int) (rr / a), og = (int) (gg / a), ob = (int) (bb / a);
                        row[i] = transparent ? (oa << 24) | (or << 16) | (og << 8) | ob : (or << 16) | (og << 8) | ob;
                    }
                }
            }
            img.setRGB(0, j, w, 1, row, 0, w);
        }
        return img;
    }

    /** Fraction of the last rendered image covered by blocks rather than sky. */
    public double coverage() {
        return samples == 0 ? 0 : blockPixels / (double) samples;
    }

    /** Colour seen along one ray. */
    private int trace(double ox, double oy, double oz, double dx, double dy, double dz) {
        // clip to the snapshot box
        double bx0 = snap.minX, by0 = snap.minY, bz0 = snap.minZ;
        double bx1 = bx0 + snap.sizeX, by1 = by0 + snap.sizeY, bz1 = bz0 + snap.sizeZ;
        double tmin = 0, tmax = Double.MAX_VALUE;
        double[] tb = new double[2];
        if (!slab(ox, dx, bx0, bx1, tb)) return SKY;
        tmin = Math.max(tmin, tb[0]);
        tmax = Math.min(tmax, tb[1]);
        if (!slab(oy, dy, by0, by1, tb)) return SKY;
        tmin = Math.max(tmin, tb[0]);
        tmax = Math.min(tmax, tb[1]);
        if (!slab(oz, dz, bz0, bz1, tb)) return SKY;
        tmin = Math.max(tmin, tb[0]);
        tmax = Math.min(tmax, tb[1]);
        if (tmax <= tmin) return SKY;

        double t = tmin + 1e-6;
        double px = ox + dx * t, py = oy + dy * t, pz = oz + dz * t;
        int ix = (int) Math.floor(px), iy = (int) Math.floor(py), iz = (int) Math.floor(pz);
        int sx = dx > 0 ? 1 : (dx < 0 ? -1 : 0), sy = dy > 0 ? 1 : (dy < 0 ? -1 : 0), sz = dz > 0 ? 1 : (dz < 0 ? -1 : 0);
        double tdx = sx == 0 ? Double.MAX_VALUE : Math.abs(1 / dx);
        double tdy = sy == 0 ? Double.MAX_VALUE : Math.abs(1 / dy);
        double tdz = sz == 0 ? Double.MAX_VALUE : Math.abs(1 / dz);
        double tmx = sx == 0 ? Double.MAX_VALUE : t + ((sx > 0 ? ix + 1 - px : px - ix) * tdx);
        double tmy = sy == 0 ? Double.MAX_VALUE : t + ((sy > 0 ? iy + 1 - py : py - iy) * tdy);
        double tmz = sz == 0 ? Double.MAX_VALUE : t + ((sz > 0 ? iz + 1 - pz : pz - iz) * tdz);
        // entry normal: which slab produced tmin
        int nx = 0, ny = 0, nz = 0;
        if (tmin == 0) {
            nx = -sx;
        } else if (Math.abs((ox + dx * tmin) - (dx > 0 ? bx0 : bx1)) < 1e-6) nx = -sx;
        else if (Math.abs((oy + dy * tmin) - (dy > 0 ? by0 : by1)) < 1e-6) ny = -sy;
        else nz = -sz;

        int accumulated = -1; // colour so far from translucent layers, -1 none
        double accumulatedAlpha = 0;
        int layers = 0;
        int steps = 0, maxSteps = snap.sizeX + snap.sizeY + snap.sizeZ + 3;
        double tEnter = t;
        while (steps++ < maxSteps && snap.contains(ix, iy, iz)) {
            int idx = snap.index(ix, iy, iz);
            double tExit = Math.min(tmx, Math.min(tmy, tmz));
            if (idx != 0) {
                double hitT;
                int hnx = nx, hny = ny, hnz = nz;
                if (snap.isFullCube(idx)) {
                    hitT = tEnter;
                } else {
                    double[] boxes = snap.shape(idx);
                    hitT = Double.MAX_VALUE;
                    double[] tb2 = new double[2];
                    int[] normal = new int[3];
                    for (int b = 0; b < boxes.length; b += 6) {
                        double ht = boxHit(ox, oy, oz, dx, dy, dz, ix + boxes[b], iy + boxes[b + 1], iz + boxes[b + 2],
                                ix + boxes[b + 3], iy + boxes[b + 4], iz + boxes[b + 5], tEnter - 1e-7, tExit + 1e-7, tb2, normal);
                        if (ht < hitT) {
                            hitT = ht;
                            hnx = normal[0];
                            hny = normal[1];
                            hnz = normal[2];
                        }
                    }
                }
                if (hitT != Double.MAX_VALUE) {
                    double hx = ox + dx * hitT, hy = oy + dy * hitT, hz = oz + dz * hitT;
                    int texel = texel(idx, hnx, hny, hnz, hx - ix, hy - iy, hz - iz);
                    int alpha = texel == -1 ? 255 : (texel >>> 24) & 255;
                    if (alpha == 0) {
                        // see-through texel (leaf hole, glass pane gap): fall through to the next voxel
                    } else {
                    int color = shade(idx, texel, hnx, hny, hnz, hx, hy, hz, ix, iy, iz);
                    boolean partial = texel != -1 && alpha < 255;
                    if ((translucent[idx] || partial) && layers < MAX_TRANSLUCENT) {
                        double a = texel != -1 ? alpha / 255.0 : opacity[idx] / 100.0;
                        if (translucent[idx] && texel != -1) a = Math.max(a, opacity[idx] / 100.0 * 0.6);
                        if (accumulated < 0) {
                            accumulated = color;
                            accumulatedAlpha = a;
                        } else {
                            accumulated = blend(accumulated, color, 1 - accumulatedAlpha);
                            accumulatedAlpha = accumulatedAlpha + a * (1 - accumulatedAlpha);
                        }
                        layers++;
                        // continue through this voxel
                    } else {
                        return accumulated < 0 ? color : blend(accumulated, color, 1 - accumulatedAlpha);
                    }
                    }
                }
            }
            // advance
            if (tmx < tmy && tmx < tmz) {
                ix += sx;
                tEnter = tmx;
                tmx += tdx;
                nx = -sx; ny = 0; nz = 0;
            } else if (tmy < tmz) {
                iy += sy;
                tEnter = tmy;
                tmy += tdy;
                nx = 0; ny = -sy; nz = 0;
            } else {
                iz += sz;
                tEnter = tmz;
                tmz += tdz;
                nx = 0; ny = 0; nz = -sz;
            }
        }
        if (accumulated < 0) return SKY;
        return blend(accumulated, background == -1 ? DEFAULT_SKY : background, 1 - accumulatedAlpha);
    }

    /** ARGB texel under the hit point, or -1 when no texture is available for that face. */
    private int texel(int idx, int nx, int ny, int nz, double fx, double fy, double fz) {
        Textures.Texture[] t = textures[idx];
        if (t == null) return -1;
        int face = ny > 0 ? 0 : (ny < 0 ? 2 : 1);
        Textures.Texture tex = t[face];
        if (tex == null) return -1;
        double u, v;
        if (ny > 0) { u = fx; v = fz; }
        else if (ny < 0) { u = fx; v = 1 - fz; }
        else if (nz < 0) { u = 1 - fx; v = 1 - fy; }
        else if (nz > 0) { u = fx; v = 1 - fy; }
        else if (nx < 0) { u = fz; v = 1 - fy; }
        else { u = 1 - fz; v = 1 - fy; }
        int argb = tex.sample(u, v);
        int tint = tints[idx][face];
        if (tint != -1) {
            int r = ((argb >> 16) & 255) * ((tint >> 16) & 255) / 255;
            int g = ((argb >> 8) & 255) * ((tint >> 8) & 255) / 255;
            int b = (argb & 255) * (tint & 255) / 255;
            argb = (argb & 0xFF000000) | (r << 16) | (g << 8) | b;
        }
        return argb;
    }

    private int shade(int idx, int texel, int nx, int ny, int nz, double hx, double hy, double hz, int ix, int iy, int iz) {
        int base = texel != -1 ? (texel & 0xFFFFFF) : (ny > 0 ? topColor[idx] : sideColor[idx]);
        double face = ny > 0 ? 1.0 : (ny < 0 ? 0.5 : (nz != 0 ? 0.8 : 0.65));
        double diffuse = Math.max(0, nx * light[0] + ny * light[1] + nz * light[2]);
        double lit = face * (0.72 + 0.28 * diffuse);
        // edge occlusion: darken near edges whose neighbour (in the face plane) is occupied
        double ao = 1.0;
        if (snap.isFullCube(idx)) {
            double fx = hx - ix, fy = hy - iy, fz = hz - iz; // 0..1 within the block
            int ax = ix + nx, ay = iy + ny, az = iz + nz;    // the cell in front of the face
            if (ny != 0) {
                ao -= occl(ax + 1, ay, az) * edge(1 - fx) + occl(ax - 1, ay, az) * edge(fx) + occl(ax, ay, az + 1) * edge(1 - fz) + occl(ax, ay, az - 1) * edge(fz);
            } else if (nx != 0) {
                ao -= occl(ax, ay + 1, az) * edge(1 - fy) + occl(ax, ay - 1, az) * edge(fy) + occl(ax, ay, az + 1) * edge(1 - fz) + occl(ax, ay, az - 1) * edge(fz);
            } else {
                ao -= occl(ax, ay + 1, az) * edge(1 - fy) + occl(ax, ay - 1, az) * edge(fy) + occl(ax + 1, ay, az) * edge(1 - fx) + occl(ax - 1, ay, az) * edge(fx);
            }
            ao = Math.max(0.55, ao);
        }
        return scale(base, lit * ao);
    }

    private double occl(int x, int y, int z) {
        int i = snap.index(x, y, z);
        return i != 0 && snap.isFullCube(i) && !translucent[i] ? 1 : 0;
    }

    private static double edge(double d) {
        return d < 0.35 ? 0.22 * (1 - d / 0.35) : 0;
    }

    private static int scale(int rgb, double k) {
        int r = (int) Math.min(255, ((rgb >> 16) & 255) * k), g = (int) Math.min(255, ((rgb >> 8) & 255) * k), b = (int) Math.min(255, (rgb & 255) * k);
        return (r << 16) | (g << 8) | b;
    }

    private static int blend(int front, int back, double backWeight) {
        double fw = 1 - backWeight;
        int r = (int) (((front >> 16) & 255) * fw + ((back >> 16) & 255) * backWeight);
        int g = (int) (((front >> 8) & 255) * fw + ((back >> 8) & 255) * backWeight);
        int b = (int) ((front & 255) * fw + (back & 255) * backWeight);
        return (r << 16) | (g << 8) | b;
    }

    private static boolean slab(double o, double d, double lo, double hi, double[] out) {
        if (d == 0) {
            if (o < lo || o > hi) return false;
            out[0] = -Double.MAX_VALUE;
            out[1] = Double.MAX_VALUE;
            return true;
        }
        double t0 = (lo - o) / d, t1 = (hi - o) / d;
        if (t0 > t1) {
            double tmp = t0;
            t0 = t1;
            t1 = tmp;
        }
        out[0] = t0;
        out[1] = t1;
        return true;
    }

    /** Nearest entry t of the ray into the box within [tlo, thi], or MAX_VALUE; writes the entry normal. */
    private static double boxHit(double ox, double oy, double oz, double dx, double dy, double dz,
                                 double x0, double y0, double z0, double x1, double y1, double z1,
                                 double tlo, double thi, double[] tb, int[] normal) {
        double tmin = tlo, tmax = thi;
        int axis = -1;
        if (!slab(ox, dx, x0, x1, tb)) return Double.MAX_VALUE;
        if (tb[0] > tmin) { tmin = tb[0]; axis = 0; }
        tmax = Math.min(tmax, tb[1]);
        if (!slab(oy, dy, y0, y1, tb)) return Double.MAX_VALUE;
        if (tb[0] > tmin) { tmin = tb[0]; axis = 1; }
        tmax = Math.min(tmax, tb[1]);
        if (!slab(oz, dz, z0, z1, tb)) return Double.MAX_VALUE;
        if (tb[0] > tmin) { tmin = tb[0]; axis = 2; }
        tmax = Math.min(tmax, tb[1]);
        if (tmax < tmin) return Double.MAX_VALUE;
        normal[0] = normal[1] = normal[2] = 0;
        if (axis == 0) normal[0] = dx > 0 ? -1 : 1;
        else if (axis == 1) normal[1] = dy > 0 ? -1 : 1;
        else if (axis == 2) normal[2] = dz > 0 ? -1 : 1;
        else {
            // ray started inside the box: use the dominant direction
            normal[1] = dy > 0 ? -1 : 1;
        }
        return tmin;
    }

    static double[] normalize(double[] v) {
        double l = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
        return l == 0 ? new double[]{0, 1, 0} : new double[]{v[0] / l, v[1] / l, v[2] / l};
    }

    static double[] cross(double[] a, double[] b) {
        return new double[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }
}
