package dev.octanebula.voxelmcp.tools;

import com.google.gson.JsonObject;
import dev.octanebula.voxelmcp.mcp.Args;
import dev.octanebula.voxelmcp.mcp.Schema;
import dev.octanebula.voxelmcp.mcp.Tool;
import dev.octanebula.voxelmcp.mcp.ToolContext;
import dev.octanebula.voxelmcp.mcp.ToolException;
import dev.octanebula.voxelmcp.mcp.ToolResult;
import dev.octanebula.voxelmcp.world.Frame;
import dev.octanebula.voxelmcp.world.Worlds;
import dev.octanebula.voxelmcp.world.clipboard.Clipboard;
import dev.octanebula.voxelmcp.world.edit.EditStats;
import dev.octanebula.voxelmcp.world.edit.SparseJob;
import dev.octanebula.voxelmcp.world.mask.Mask;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Locale;

import static dev.octanebula.voxelmcp.mcp.Schema.opt;
import static dev.octanebula.voxelmcp.mcp.Schema.req;

public final class PasteTool implements Tool {
    @Override
    public String name() {
        return "paste";
    }

    @Override
    public String description() {
        return "Paste the clipboard with its anchor at 'at', like WorldEdit //paste, optionally rotated (clockwise seen from above, "
                + "in quarter turns) and flipped. Directional blocks are rotated and mirrored correctly. Air in the clipboard is "
                + "skipped unless 'paste_air'; a mask limits which existing blocks may be replaced, e.g. \"air\" to only fill "
                + "empty space. One undo step.";
    }

    @Override
    public JsonObject inputSchema() {
        return Schema.object(
                req("at", Schema.array("local [x, y, z] where the clipboard's anchor goes", Schema.integer(null))),
                opt("rotate", Schema.withDefault(Schema.enumOf("clockwise degrees about the vertical axis", "0", "90", "180", "270"), "0")),
                opt("flip", Schema.enumOf("mirror before placing: 'x' east-west, 'z' north-south, 'y' upside down", "x", "z", "y")),
                opt("paste_air", Schema.withDefault(Schema.bool("also place the clipboard's air cells, clearing what is there"), false)),
                EditSupport.maskProp(),
                EditSupport.updatesProp(),
                EditSupport.physicsProp()
        );
    }

    @Override
    public ToolResult call(Args args, ToolContext ctx) throws ToolException {
        Frame frame = ctx.frame();
        Clipboard clip = ctx.clipboards().require(ctx.session());
        BlockPos at = args.pos("at");
        clip = transform(clip, args);
        boolean pasteAir = args.bool("paste_air", false);
        Mask mask = EditSupport.mask(args, ctx);
        long count = pasteAir ? clip.volume() : clip.nonAir();
        long[] positions = new long[(int) count];
        BlockState[] states = new BlockState[(int) count];
        int i = 0;
        for (int z = 0; z < clip.sizeZ; z++) {
            for (int y = 0; y < clip.sizeY; y++) {
                for (int x = 0; x < clip.sizeX; x++) {
                    BlockState s = clip.get(x, y, z);
                    if (!pasteAir && s.isAir()) continue;
                    positions[i] = BlockPos.asLong(at.getX() + x - clip.anchorX, at.getY() + y - clip.anchorY, at.getZ() + z - clip.anchorZ);
                    states[i++] = s;
                }
            }
        }
        String description = "paste " + clip.sizeX + "x" + clip.sizeY + "x" + clip.sizeZ + " at (" + at.toShortString() + ")"
                + (args.has("rotate") && !args.string("rotate").equals("0") ? " rotated " + args.string("rotate") : "")
                + (args.has("flip") ? " flipped " + args.string("flip") : "") + EditSupport.maskSuffix(args);
        EditStats stats = ctx.editor().run(new SparseJob(description, Worlds.level(ctx.server(), frame.dimension()), frame, positions, states,
                EditSupport.options(args, ctx), mask), ctx.session());
        JsonObject o = stats.toJson();
        o.addProperty("minCorner", (at.getX() - clip.anchorX) + ", " + (at.getY() - clip.anchorY) + ", " + (at.getZ() - clip.anchorZ));
        o.addProperty("size", clip.sizeX + "x" + clip.sizeY + "x" + clip.sizeZ);
        return ToolResult.text(stats.text() + "; occupies (" + (at.getX() - clip.anchorX) + ", " + (at.getY() - clip.anchorY) + ", " + (at.getZ() - clip.anchorZ)
                + ") to (" + (at.getX() - clip.anchorX + clip.sizeX - 1) + ", " + (at.getY() - clip.anchorY + clip.sizeY - 1) + ", " + (at.getZ() - clip.anchorZ + clip.sizeZ - 1) + ")", o);
    }

    static Clipboard transform(Clipboard clip, Args args) throws ToolException {
        if (args.has("flip")) {
            String f = args.string("flip").toLowerCase(Locale.ROOT);
            clip = switch (f) {
                case "x" -> clip.mirrored(Mirror.FRONT_BACK);
                case "z" -> clip.mirrored(Mirror.LEFT_RIGHT);
                case "y" -> clip.flippedVertically();
                default -> throw new ToolException("flip must be x, z, or y; got '" + f + "'");
            };
        }
        String r = args.string("rotate", "0");
        Rotation rotation = switch (r) {
            case "0" -> Rotation.NONE;
            case "90" -> Rotation.CLOCKWISE_90;
            case "180" -> Rotation.CLOCKWISE_180;
            case "270", "-90" -> Rotation.COUNTERCLOCKWISE_90;
            default -> throw new ToolException("rotate must be 0, 90, 180, or 270; got '" + r + "'");
        };
        return clip.rotated(rotation);
    }
}
