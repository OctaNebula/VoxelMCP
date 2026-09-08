/*
 * VoxelMCP, a Model Context Protocol server for building in Minecraft.
 * Copyright (C) 2026 OctaNebula
 *
 * The sphere, cylinder, pyramid and line algorithms in this file are adapted from WorldEdit
 * (com.sk89q.worldedit.EditSession: makeSphere, makeCylinder, makePyramid, drawLine,
 * getBallooned, getHollowed; com.sk89q.worldedit.regions.shape.ArbitraryShape; and
 * com.sk89q.worldedit.internal.util.TransformUtil), Copyright (C) sk89q and the WorldEdit team,
 * licensed under the GNU General Public License v3. Upstream revision is recorded in THIRD_PARTY.md.
 * They are restated as membership tests over a bounding box instead of placement loops so they
 * run through VoxelMCP's sliced, undoable editor.
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the
 * GNU General Public License as published by the Free Software Foundation, either version 3 of
 * the License, or (at your option) any later version.
 */
package dev.octanebula.voxelmcp.world.shape;

import dev.octanebula.voxelmcp.world.Region;
import dev.octanebula.voxelmcp.world.edit.Job;
import dev.octanebula.voxelmcp.world.expr.Expression;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import java.util.HashSet;
import java.util.Set;

public final class Shapes {
    private Shapes() {}

    private static double lengthSq(double x, double y, double z) {
        return x * x + y * y + z * z;
    }

    private static double lengthSq(double x, double z) {
        return x * x + z * z;
    }

    /**
     * Ellipsoid centred on a block. Radii get WorldEdit's +0.5 so a radius of 1 is a 3-wide plus
     * shape and a radius of 0 is one block. Hollow keeps a one-block shell: a point is on the shell
     * when stepping outward along any axis leaves the ellipsoid.
     */
    public static Shape sphere(BlockPos c, double radiusX, double radiusY, double radiusZ, boolean hollow) {
        final double rx = radiusX + 0.5, ry = radiusY + 0.5, rz = radiusZ + 0.5;
        final double ix = 1 / rx, iy = 1 / ry, iz = 1 / rz;
        int ex = (int) Math.ceil(rx), ey = (int) Math.ceil(ry), ez = (int) Math.ceil(rz);
        Region bounds = new Region(c.getX() - ex, c.getY() - ey, c.getZ() - ez, c.getX() + ex, c.getY() + ey, c.getZ() + ez);
        Job.ShapeFilter filter = (x, y, z) -> {
            double dx = Math.abs(x - c.getX()) * ix, dy = Math.abs(y - c.getY()) * iy, dz = Math.abs(z - c.getZ()) * iz;
            if (lengthSq(dx, dy, dz) > 1) return false;
            if (!hollow) return true;
            return !(lengthSq(dx + ix, dy, dz) <= 1 && lengthSq(dx, dy + iy, dz) <= 1 && lengthSq(dx, dy, dz + iz) <= 1);
        };
        return new Shape(bounds, filter).withCenter(c.getX(), c.getY(), c.getZ());
    }

    /** Elliptic cylinder standing on {@code base}; a negative height extends downward. */
    public static Shape cylinder(BlockPos base, double radiusX, double radiusZ, int height, boolean hollow) {
        final double rx = radiusX + 0.5, rz = radiusZ + 0.5;
        final double ix = 1 / rx, iz = 1 / rz;
        int baseY = base.getY();
        if (height < 0) {
            height = -height;
            baseY -= height;
        }
        int ex = (int) Math.ceil(rx), ez = (int) Math.ceil(rz);
        Region bounds = new Region(base.getX() - ex, baseY, base.getZ() - ez, base.getX() + ex, baseY + height - 1, base.getZ() + ez);
        Job.ShapeFilter filter = (x, y, z) -> {
            double dx = Math.abs(x - base.getX()) * ix, dz = Math.abs(z - base.getZ()) * iz;
            if (lengthSq(dx, dz) > 1) return false;
            if (!hollow) return true;
            return !(lengthSq(dx + ix, dz) <= 1 && lengthSq(dx, dz + iz) <= 1);
        };
        return new Shape(bounds, filter).withCenter(base.getX(), baseY, base.getZ());
    }

    /**
     * Square pyramid with its base centred on {@code base}: {@code size} layers, the bottom one
     * {@code 2*size-1} wide. Hollow keeps each layer's outer ring, as WorldEdit does.
     */
    public static Shape pyramid(BlockPos base, int size, boolean hollow) {
        int half = size - 1;
        Region bounds = new Region(base.getX() - half, base.getY(), base.getZ() - half, base.getX() + half, base.getY() + half, base.getZ() + half);
        Job.ShapeFilter filter = (x, y, z) -> {
            int h = size - 1 - (y - base.getY());
            if (h < 0) return false;
            int dx = Math.abs(x - base.getX()), dz = Math.abs(z - base.getZ());
            if (dx > h || dz > h) return false;
            return !hollow || dx == h || dz == h;
        };
        return new Shape(bounds, filter).withCenter(base.getX(), base.getY(), base.getZ());
    }

    /** Straight line of blocks between two points, thickened to {@code radius}; hollow keeps the surface. */
    public static Shape line(BlockPos a, BlockPos b, double radius, boolean hollow) {
        Set<Long> set = new HashSet<>();
        int x1 = a.getX(), y1 = a.getY(), z1 = a.getZ(), x2 = b.getX(), y2 = b.getY(), z2 = b.getZ();
        int dx = Math.abs(x2 - x1), dy = Math.abs(y2 - y1), dz = Math.abs(z2 - z1);
        if (dx + dy + dz == 0) {
            set.add(BlockPos.asLong(x1, y1, z1));
        } else {
            int dMax = Math.max(Math.max(dx, dy), dz);
            int sx = x2 - x1 > 0 ? 1 : -1, sy = y2 - y1 > 0 ? 1 : -1, sz = z2 - z1 > 0 ? 1 : -1;
            for (int step = 0; step <= dMax; step++) {
                int tx, ty, tz;
                if (dMax == dx) {
                    tx = x1 + step * sx;
                    ty = (int) Math.round(y1 + step * ((double) dy) / dx * sy);
                    tz = (int) Math.round(z1 + step * ((double) dz) / dx * sz);
                } else if (dMax == dy) {
                    ty = y1 + step * sy;
                    tx = (int) Math.round(x1 + step * ((double) dx) / dy * sx);
                    tz = (int) Math.round(z1 + step * ((double) dz) / dy * sz);
                } else {
                    tz = z1 + step * sz;
                    ty = (int) Math.round(y1 + step * ((double) dy) / dz * sy);
                    tx = (int) Math.round(x1 + step * ((double) dx) / dz * sx);
                }
                set.add(BlockPos.asLong(tx, ty, tz));
            }
        }
        if (radius > 0) set = balloon(set, radius);
        if (hollow) set = hollowed(set);
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (long p : set) {
            minX = Math.min(minX, BlockPos.getX(p));
            minY = Math.min(minY, BlockPos.getY(p));
            minZ = Math.min(minZ, BlockPos.getZ(p));
            maxX = Math.max(maxX, BlockPos.getX(p));
            maxY = Math.max(maxY, BlockPos.getY(p));
            maxZ = Math.max(maxZ, BlockPos.getZ(p));
        }
        Set<Long> points = set;
        Direction.Axis axis = dx >= dy && dx >= dz ? Direction.Axis.X : (dy >= dz ? Direction.Axis.Y : Direction.Axis.Z);
        Region bounds = new Region(minX, minY, minZ, maxX, maxY, maxZ);
        return new Shape(bounds, (x, y, z) -> points.contains(BlockPos.asLong(x, y, z)), bounds.center(), axis);
    }

    private static Set<Long> balloon(Set<Long> set, double radius) {
        Set<Long> out = new HashSet<>();
        int ceil = (int) Math.ceil(radius);
        double rsq = radius * radius;
        for (long p : set) {
            int px = BlockPos.getX(p), py = BlockPos.getY(p), pz = BlockPos.getZ(p);
            for (int x = px - ceil; x <= px + ceil; x++) {
                for (int y = py - ceil; y <= py + ceil; y++) {
                    for (int z = pz - ceil; z <= pz + ceil; z++) {
                        if (lengthSq(x - px, y - py, z - pz) <= rsq) out.add(BlockPos.asLong(x, y, z));
                    }
                }
            }
        }
        return out;
    }

    private static Set<Long> hollowed(Set<Long> set) {
        Set<Long> out = new HashSet<>();
        for (long p : set) {
            int x = BlockPos.getX(p), y = BlockPos.getY(p), z = BlockPos.getZ(p);
            boolean interior = set.contains(BlockPos.asLong(x + 1, y, z)) && set.contains(BlockPos.asLong(x - 1, y, z))
                    && set.contains(BlockPos.asLong(x, y + 1, z)) && set.contains(BlockPos.asLong(x, y - 1, z))
                    && set.contains(BlockPos.asLong(x, y, z + 1)) && set.contains(BlockPos.asLong(x, y, z - 1));
            if (!interior) out.add(p);
        }
        return out;
    }

    /** Coordinate systems an expression sees, mirroring {@code //generate}'s default, {@code -c} and {@code -o}. */
    public enum Coords {
        /** Box mapped to -1..1 on each axis (WorldEdit's default). */
        UNIT,
        /** Blocks from the box centre. */
        CENTER,
        /** Plain local coordinates. */
        LOCAL;

        public static Coords parse(String s) {
            return switch (s.toLowerCase()) {
                case "unit" -> UNIT;
                case "center", "centre" -> CENTER;
                case "local" -> LOCAL;
                default -> throw new IllegalArgumentException("coordinates must be unit, center, or local; got '" + s + "'");
            };
        }
    }

    /**
     * Every block in {@code region} where {@code expression > 0}. Hollow keeps blocks with at
     * least one of the six neighbours outside the shape, evaluating the expression beyond the
     * box edge like WorldEdit does, so a shape that extends past the box has no shell there.
     */
    public static Shape generate(Region region, Expression expression, Coords coords, boolean hollow) {
        final double cx = (region.minX() + region.maxX()) / 2.0, cy = (region.minY() + region.maxY()) / 2.0, cz = (region.minZ() + region.maxZ()) / 2.0;
        double sx = region.maxX() - cx, sy = region.maxY() - cy, sz = region.maxZ() - cz;
        final double scaleX = sx == 0 ? 1 : sx, scaleY = sy == 0 ? 1 : sy, scaleZ = sz == 0 ? 1 : sz;
        final double[] slots = expression.newSlots();
        Job.ShapeFilter inside = switch (coords) {
            case UNIT -> (x, y, z) -> expression.evaluate(slots, (x - cx) / scaleX, (y - cy) / scaleY, (z - cz) / scaleZ) > 0;
            case CENTER -> (x, y, z) -> expression.evaluate(slots, x - cx, y - cy, z - cz) > 0;
            case LOCAL -> (x, y, z) -> expression.evaluate(slots, x, y, z) > 0;
        };
        if (!hollow) return new Shape(region, inside);
        Job.ShapeFilter shell = (x, y, z) -> inside.includes(x, y, z)
                && !(inside.includes(x + 1, y, z) && inside.includes(x - 1, y, z)
                && inside.includes(x, y + 1, z) && inside.includes(x, y - 1, z)
                && inside.includes(x, y, z + 1) && inside.includes(x, y, z - 1));
        return new Shape(region, shell);
    }
}
