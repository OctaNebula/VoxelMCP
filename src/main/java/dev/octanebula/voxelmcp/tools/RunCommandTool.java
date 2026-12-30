package dev.octanebula.voxelmcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.octanebula.voxelmcp.mcp.Args;
import dev.octanebula.voxelmcp.mcp.Schema;
import dev.octanebula.voxelmcp.mcp.Tool;
import dev.octanebula.voxelmcp.mcp.ToolContext;
import dev.octanebula.voxelmcp.mcp.ToolException;
import dev.octanebula.voxelmcp.mcp.ToolResult;
import dev.octanebula.voxelmcp.world.ServerThread;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.ParseBox;
import net.minecraft.commands.ParseContext;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

import static dev.octanebula.voxelmcp.mcp.Schema.req;

/** Escape hatch: run a server console command. Not for building; for time, weather, teleporting, and the like. */
public final class RunCommandTool implements Tool {
    @Override
    public String name() {
        return "run_command";
    }

    @Override
    public String description() {
        return "Run a Minecraft server console command with full permissions and return its output, e.g. \"time set day\", "
                + "\"weather clear\", \"tp OctaNebula 10 70 10\", \"gamerule doDaylightCycle false\". Use it for world state and "
                + "player convenience, not for building; the building tools are faster, undoable, and work in local coordinates. "
                + "Command coordinates are WORLD coordinates.";
    }

    @Override
    public JsonObject inputSchema() {
        return Schema.object(
                req("command", Schema.string("the command without a leading slash"))
        );
    }

    @Override
    public ToolResult call(Args args, ToolContext ctx) throws ToolException {
        String command = args.string("command").trim();
        if (command.startsWith("/")) command = command.substring(1);
        if (command.isEmpty()) throw new ToolException("command is empty");
        String cmd = command;
        return ServerThread.call(ctx.server(), 30, () -> {
            Commands commands = ctx.server().getCommands();
            List<String> lines = new ArrayList<>();
            boolean[] outcome = {false, false}; // [callback fired, success]
            CommandSourceStack source = ctx.server().createCommandSourceStack()
                    .withSource(collector(lines))
                    .withCallback((success, result) -> {
                        outcome[0] = true;
                        outcome[1] = success;
                    });

            ParseBox.Result parse = commands.parseBox().parse(cmd, ParseContext.of(source));
            try {
                parse.unpack(); // throws on anything that would not run
            } catch (CommandSyntaxException e) {
                // Syntax errors are where models burn round trips; hand them the usage right away.
                throw new ToolException("command syntax error: " + e.getMessage() + usageHint(ctx, cmd));
            }
            Commands.performCommand(source, parse, cmd);

            boolean ok = !outcome[0] || outcome[1];
            String text = lines.isEmpty() ? (ok ? "ok (no output)" : "failed (no output)") : String.join("\n", lines);
            JsonObject o = new JsonObject();
            o.addProperty("success", ok);
            JsonArray arr = new JsonArray();
            lines.forEach(arr::add);
            o.add("output", arr);
            return ok ? ToolResult.text(text, o) : ToolResult.error("command failed: " + text);
        });
    }

    /** Runs {@code help <root>} for the failed command's root word and returns its lines, trimmed. */
    private static String usageHint(ToolContext ctx, String cmd) {
        String root = cmd.split("\\s+", 2)[0];
        if (root.isEmpty() || root.equals("help")) return "";
        List<String> lines = new ArrayList<>();
        CommandSourceStack source = ctx.server().createCommandSourceStack().withSource(collector(lines));
        try {
            ctx.server().getCommands().performPrefixedCommand(source, "help " + root);
        } catch (RuntimeException ignored) {
            return "";
        }
        if (lines.isEmpty()) return "";
        StringBuilder sb = new StringBuilder("\nAccepted forms of /").append(root).append(":");
        int shown = 0;
        for (String l : lines) {
            if (l.contains("minecraft:")) continue; // help lists namespaced duplicates; the bare form is enough
            sb.append("\n  ").append(l);
            if (++shown >= 25) {
                sb.append("\n  ... (").append(lines.size() - shown).append(" more; run \"help ").append(root).append("\")");
                break;
            }
        }
        return sb.toString();
    }

    private static CommandSource collector(List<String> lines) {
        return new CommandSource() {
            @Override
            public void sendSystemMessage(Component component) {
                lines.add(component.getString());
            }

            @Override
            public boolean acceptsSuccess() {
                return true;
            }

            @Override
            public boolean acceptsFailure() {
                return true;
            }

            @Override
            public boolean shouldInformAdmins() {
                return false;
            }
        };
    }
}
