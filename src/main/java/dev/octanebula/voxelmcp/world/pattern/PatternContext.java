package dev.octanebula.voxelmcp.world.pattern;

import dev.octanebula.voxelmcp.world.LocalWorld;
import net.minecraft.core.Direction;

import java.util.random.RandomGenerator;

/**
 * What a pattern may consult while choosing a block: the world, a random source, and the
 * geometry of the operation it is part of, in local coordinates. {@code center} is the shape's
 * centre (or the box centre for fills) and is what {@code facing=inward} points at;
 * {@code lineAxis} is the dominant axis of a line, used by {@code axis=auto}.
 */
public record PatternContext(LocalWorld world, RandomGenerator random, double[] center, Direction.Axis lineAxis) {

    public boolean hasCenter() {
        return center != null;
    }
}
