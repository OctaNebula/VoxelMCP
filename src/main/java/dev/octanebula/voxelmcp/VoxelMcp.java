package dev.octanebula.voxelmcp;

import dev.octanebula.voxelmcp.mcp.McpHttpServer;
import dev.octanebula.voxelmcp.mcp.McpServer;
import dev.octanebula.voxelmcp.mcp.ToolContext;
import dev.octanebula.voxelmcp.mcp.ToolRegistry;
import dev.octanebula.voxelmcp.net.ScreenshotPayloads;
import dev.octanebula.voxelmcp.net.ScreenshotService;
import dev.octanebula.voxelmcp.tools.BlockEntityTool;
import dev.octanebula.voxelmcp.tools.CopyTool;
import dev.octanebula.voxelmcp.tools.CylinderTool;
import dev.octanebula.voxelmcp.tools.EditSettingsTool;
import dev.octanebula.voxelmcp.tools.FillTool;
import dev.octanebula.voxelmcp.tools.GenerateTool;
import dev.octanebula.voxelmcp.tools.GetBlockTool;
import dev.octanebula.voxelmcp.tools.GetOriginTool;
import dev.octanebula.voxelmcp.tools.HistoryTool;
import dev.octanebula.voxelmcp.tools.LineTool;
import dev.octanebula.voxelmcp.tools.MoveTool;
import dev.octanebula.voxelmcp.tools.PasteTool;
import dev.octanebula.voxelmcp.tools.PyramidTool;
import dev.octanebula.voxelmcp.tools.RenderTool;
import dev.octanebula.voxelmcp.tools.ReplaceTool;
import dev.octanebula.voxelmcp.tools.RunCommandTool;
import dev.octanebula.voxelmcp.tools.RunScriptTool;
import dev.octanebula.voxelmcp.tools.SchematicTool;
import dev.octanebula.voxelmcp.tools.ScreenshotTool;
import dev.octanebula.voxelmcp.tools.SetBlocksTool;
import dev.octanebula.voxelmcp.tools.SetContainerTool;
import dev.octanebula.voxelmcp.tools.SetPropertiesTool;
import dev.octanebula.voxelmcp.tools.SetSignTool;
import dev.octanebula.voxelmcp.tools.ServerInfoTool;
import dev.octanebula.voxelmcp.tools.SetBlockTool;
import dev.octanebula.voxelmcp.tools.SetOriginTool;
import dev.octanebula.voxelmcp.tools.SphereTool;
import dev.octanebula.voxelmcp.tools.StackTool;
import dev.octanebula.voxelmcp.tools.UndoTool;
import dev.octanebula.voxelmcp.world.OriginStore;
import dev.octanebula.voxelmcp.world.clipboard.ClipboardStore;
import dev.octanebula.voxelmcp.world.edit.Editor;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;

/**
 * Mod entrypoint. Boots the MCP endpoint when a server (dedicated or integrated) starts
 * and tears it down when it stops.
 */
public final class VoxelMcp implements ModInitializer {
    public static final String MOD_ID = "voxelmcp";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static VoxelMcpConfig config;
    private static McpHttpServer httpServer;
    private static Editor editor;

    public static VoxelMcpConfig config() {
        return config;
    }

    public static String version() {
        return FabricLoader.getInstance().getModContainer(MOD_ID)
                .map(c -> c.getMetadata().getVersion().getFriendlyString())
                .orElse("dev");
    }

    @Override
    public void onInitialize() {
        config = VoxelMcpConfig.load();
        ScreenshotPayloads.register();
        ScreenshotService.register();
        ServerLifecycleEvents.SERVER_STARTED.register(VoxelMcp::onServerStarted);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> stop());
        LOGGER.info("VoxelMCP {} loaded; MCP endpoint will listen on http://{}:{}/mcp",
                version(), config.bind, config.port);
    }

    private static void onServerStarted(MinecraftServer server) {
        stop();
        editor = new Editor(server, config);
        ToolContext ctx = new ToolContext(server, new OriginStore(server), editor, new ClipboardStore());
        ToolRegistry tools = new ToolRegistry()
                .register(new ServerInfoTool())
                .register(new SetOriginTool())
                .register(new GetOriginTool())
                .register(new GetBlockTool())
                .register(new SetBlockTool())
                .register(new FillTool())
                .register(new SetBlocksTool())
                .register(new RunScriptTool())
                .register(new ReplaceTool())
                .register(new SphereTool())
                .register(new CylinderTool())
                .register(new PyramidTool())
                .register(new LineTool())
                .register(new GenerateTool())
                .register(new CopyTool())
                .register(new PasteTool())
                .register(new StackTool())
                .register(new MoveTool())
                .register(new SchematicTool())
                .register(new SetPropertiesTool())
                .register(new BlockEntityTool())
                .register(new SetSignTool())
                .register(new SetContainerTool())
                .register(new RenderTool())
                .register(new ScreenshotTool())
                .register(new UndoTool(true))
                .register(new UndoTool(false))
                .register(new HistoryTool())
                .register(new EditSettingsTool())
                .register(new RunCommandTool());
        McpServer mcp = new McpServer("voxelmcp", version(), tools, ctx);
        try {
            httpServer = new McpHttpServer(config, mcp);
            httpServer.start();
            LOGGER.info("MCP endpoint ready at http://{}:{}/mcp ({} tools)",
                    config.bind, config.port, tools.size());
        } catch (IOException e) {
            LOGGER.error("Could not start MCP endpoint on {}:{} — is the port in use?",
                    config.bind, config.port, e);
            httpServer = null;
        }
    }

    private static void stop() {
        editor = null;
        if (httpServer != null) {
            httpServer.close();
            httpServer = null;
            LOGGER.info("MCP endpoint stopped");
        }
    }
}
