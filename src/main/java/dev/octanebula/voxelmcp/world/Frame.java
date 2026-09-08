package dev.octanebula.voxelmcp.world;

import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The local coordinate frame every building tool works in.
 *
 * <p>Local space is a Minecraft coordinate system (y up, north = -z, east = +x) that has been
 * translated to {@code origin} and yawed so that local south (+z) points along {@code facing}
 * in the world. The person who set the origin stands at local (0, 1, 0) looking toward +z, so
 * "in front of the player" is positive z and a build's front should face local north to look
 * back at them. Block states are rotated with the frame, so a model that says
 * {@code facing=north} always gets a block facing the player.
 */
public record Frame(String dimension, BlockPos origin, Direction facing) {

    public Frame {
        if (facing.getAxis().isVertical()) throw new IllegalArgumentException("facing must be horizontal");
    }

    /** Local to world rotation: maps local SOUTH onto {@link #facing}. */
    public Rotation rotation() {
        return switch (facing) {
            case SOUTH -> Rotation.NONE;
            case WEST -> Rotation.CLOCKWISE_90;
            case NORTH -> Rotation.CLOCKWISE_180;
            case EAST -> Rotation.COUNTERCLOCKWISE_90;
            default -> throw new IllegalStateException("vertical facing");
        };
    }

    /** World to local rotation. */
    public Rotation inverse() {
        return switch (rotation()) {
            case NONE -> Rotation.NONE;
            case CLOCKWISE_90 -> Rotation.COUNTERCLOCKWISE_90;
            case CLOCKWISE_180 -> Rotation.CLOCKWISE_180;
            case COUNTERCLOCKWISE_90 -> Rotation.CLOCKWISE_90;
        };
    }

    public BlockPos toWorld(int x, int y, int z) {
        return origin.offset(new BlockPos(x, y, z).rotate(rotation()));
    }

    public BlockPos toWorld(BlockPos local) {
        return toWorld(local.getX(), local.getY(), local.getZ());
    }

    public BlockPos toLocal(BlockPos world) {
        return world.subtract(origin).rotate(inverse());
    }

    public BlockState toWorld(BlockState local) {
        return facing == Direction.SOUTH ? local : local.rotate(rotation());
    }

    public BlockState toLocal(BlockState world) {
        return facing == Direction.SOUTH ? world : world.rotate(inverse());
    }

    /** Rotates a free vector from local to world space (no translation). */
    public double[] toWorldVector(double x, double y, double z) {
        return switch (rotation()) {
            case NONE -> new double[]{x, y, z};
            case CLOCKWISE_90 -> new double[]{-z, y, x};
            case CLOCKWISE_180 -> new double[]{-x, y, -z};
            case COUNTERCLOCKWISE_90 -> new double[]{z, y, -x};
        };
    }

    /** The world direction a local direction points at. */
    public Direction toWorld(Direction local) {
        return rotation().rotate(local);
    }

    public Direction toLocal(Direction world) {
        return inverse().rotate(world);
    }

    /** Briefing for the model. Written once, quoted by every origin-related tool. */
    public String describe() {
        return "Origin: world (" + origin.getX() + ", " + origin.getY() + ", " + origin.getZ() + ") in " + dimension
                + "; local +z points world " + facing.getName() + ".\n"
                + "Local frame: y up; y=0 is the ground block at the origin, y=1 the first air block above it. "
                + "north = -z, east = +x, as in Minecraft.\n"
                + "Whoever set the origin stood at local (0, 1, 0) looking toward +z (local south). "
                + "Build in front of them at positive z; a build's front should face north (-z) to look at them.\n"
                + "All coordinates and block-state directions you pass are local. Rotation into the world is done for you.";
    }

    public JsonObject toJson() {
        JsonObject o = new JsonObject();
        o.addProperty("dimension", dimension);
        o.addProperty("x", origin.getX());
        o.addProperty("y", origin.getY());
        o.addProperty("z", origin.getZ());
        o.addProperty("facing", facing.getName());
        return o;
    }

    public static Frame fromJson(JsonObject o) {
        Direction facing = Direction.byName(o.get("facing").getAsString());
        if (facing == null) throw new IllegalArgumentException("bad facing: " + o.get("facing"));
        return new Frame(o.get("dimension").getAsString(),
                new BlockPos(o.get("x").getAsInt(), o.get("y").getAsInt(), o.get("z").getAsInt()),
                facing);
    }
}
