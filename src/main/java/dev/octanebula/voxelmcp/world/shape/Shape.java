package dev.octanebula.voxelmcp.world.shape;

import dev.octanebula.voxelmcp.world.Region;
import dev.octanebula.voxelmcp.world.edit.Job;

/** A volume in local space: a bounding box plus a membership test. */
public record Shape(Region bounds, Job.ShapeFilter filter) {
}
