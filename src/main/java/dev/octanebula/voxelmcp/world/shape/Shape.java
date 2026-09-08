package dev.octanebula.voxelmcp.world.shape;

import dev.octanebula.voxelmcp.world.Region;
import dev.octanebula.voxelmcp.world.edit.Job;

import net.minecraft.core.Direction;

/**
 * A volume in local space: a bounding box, a membership test, and what auto-oriented patterns
 * need: the centre {@code facing=inward} points at, and the dominant axis of a line.
 */
public record Shape(Region bounds, Job.ShapeFilter filter, double[] center, Direction.Axis lineAxis) {

    public Shape(Region bounds, Job.ShapeFilter filter) {
        this(bounds, filter, bounds.center(), null);
    }

    public Shape withCenter(double cx, double cy, double cz) {
        return new Shape(bounds, filter, new double[]{cx, cy, cz}, lineAxis);
    }
}
