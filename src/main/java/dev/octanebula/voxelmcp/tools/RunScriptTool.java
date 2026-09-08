package dev.octanebula.voxelmcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.octanebula.voxelmcp.VoxelMcp;
import dev.octanebula.voxelmcp.mcp.Args;
import dev.octanebula.voxelmcp.mcp.Schema;
import dev.octanebula.voxelmcp.mcp.Tool;
import dev.octanebula.voxelmcp.mcp.ToolContext;
import dev.octanebula.voxelmcp.mcp.ToolException;
import dev.octanebula.voxelmcp.mcp.ToolResult;
import dev.octanebula.voxelmcp.script.ScriptRunner;
import dev.octanebula.voxelmcp.world.Frame;
import dev.octanebula.voxelmcp.world.Worlds;
import dev.octanebula.voxelmcp.world.edit.EditOptions;
import dev.octanebula.voxelmcp.world.edit.EditStats;
import dev.octanebula.voxelmcp.world.edit.SparseJob;
import net.minecraft.server.level.ServerLevel;

import static dev.octanebula.voxelmcp.mcp.Schema.opt;
import static dev.octanebula.voxelmcp.mcp.Schema.req;

public final class RunScriptTool implements Tool {
    @Override
    public String name() {
        return "run_script";
    }

    @Override
    public String description() {
        return "Run a JavaScript build script inside the server and apply everything it places as one undo step. This is how to "
                + "build anything procedural or detailed at scale: loops, functions, math, noise, your own helpers. The script sees "
                + "local coordinates and the same pattern strings as the tools. API: set(x,y,z,pattern); get(x,y,z) -> block string "
                + "(reads the world, slow per call); fill(x1,y1,z1,x2,y2,z2,pattern,{mode:'solid'|'walls'|'faces'}); "
                + "sphere(cx,cy,cz,r|[rx,ry,rz],pattern,{hollow}); cylinder(cx,cy,cz,r|[rx,rz],height,pattern,{hollow}); "
                + "pyramid(cx,cy,cz,size,pattern,{hollow}); line(x1,y1,z1,x2,y2,z2,pattern,{thickness,hollow}); "
                + "perlin(seed,x,y,z,freq,octaves,persistence); voronoi(seed,x,y,z,freq); ridgedmulti(seed,x,y,z,freq,octaves); "
                + "log(...); count() -> blocks buffered so far. Math, let/const, arrow functions, template strings and destructuring "
                + "are available; ES6 classes are not (use functions and objects); no imports, no network. "
                + "Later writes to the same position win. Auto orientation (facing=inward etc.) works inside the shape functions. "
                + "The script's final expression value and its log come back with the placement stats.";
    }

    @Override
    public JsonObject inputSchema() {
        return Schema.object(
                req("script", Schema.string("JavaScript source")),
                opt("description", Schema.string("short label for the history entry, e.g. \"dragon body\"")),
                EditSupport.updatesProp(),
                EditSupport.physicsProp()
        );
    }

    @Override
    public ToolResult call(Args args, ToolContext ctx) throws ToolException {
        Frame frame = ctx.frame();
        EditOptions options = EditSupport.options(args, ctx);
        String source = args.string("script");
        if (source.isBlank()) throw new ToolException("script is empty");
        long t0 = System.nanoTime();
        ScriptRunner runner = new ScriptRunner(ctx.server(), frame, VoxelMcp.config().maxBlocksPerOperation, VoxelMcp.config().scriptTimeoutSeconds);
        ScriptRunner.Result result = runner.run(source);
        long scriptMs = (System.nanoTime() - t0) / 1_000_000;

        StringBuilder text = new StringBuilder();
        if (!result.log().isEmpty()) text.append(String.join("\n", result.log())).append('\n');
        if (result.completion() != null) text.append("=> ").append(result.completion()).append('\n');
        JsonObject o = new JsonObject();
        JsonArray logArr = new JsonArray();
        result.log().forEach(logArr::add);
        o.add("log", logArr);
        if (result.completion() != null) o.addProperty("value", result.completion());
        o.addProperty("scriptMillis", scriptMs);

        if (result.positions().length == 0) {
            text.append("script ran in ").append(scriptMs).append(" ms and placed nothing");
            o.addProperty("changed", 0);
            return ToolResult.text(text.toString(), o);
        }
        String description = "script: " + args.string("description", "run_script") + " (" + result.positions().length + " blocks)";
        ServerLevel level = Worlds.level(ctx.server(), frame.dimension());
        EditStats stats = ctx.editor().run(new SparseJob(description, level, frame, result.positions(), result.states(), options), ctx.session());
        text.append(stats.text()).append(" (script ").append(scriptMs).append(" ms)");
        JsonObject statsJson = stats.toJson();
        for (var e : statsJson.entrySet()) o.add(e.getKey(), e.getValue());
        return ToolResult.text(text.toString(), o);
    }
}
