package dev.octanebula.voxelmcp.script;

import dev.octanebula.voxelmcp.VoxelMcp;
import dev.octanebula.voxelmcp.mcp.ToolException;
import dev.octanebula.voxelmcp.world.BlockParser;
import dev.octanebula.voxelmcp.world.Frame;
import dev.octanebula.voxelmcp.world.Region;
import dev.octanebula.voxelmcp.world.ServerThread;
import dev.octanebula.voxelmcp.world.Worlds;
import dev.octanebula.voxelmcp.world.edit.Job;
import dev.octanebula.voxelmcp.world.expr.NoiseFunctions;
import dev.octanebula.voxelmcp.world.pattern.Pattern;
import dev.octanebula.voxelmcp.world.pattern.PatternContext;
import dev.octanebula.voxelmcp.world.shape.Shape;
import dev.octanebula.voxelmcp.world.shape.Shapes;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.mozilla.javascript.BaseFunction;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.ContextFactory;
import org.mozilla.javascript.NativeArray;
import org.mozilla.javascript.RhinoException;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.ScriptableObject;
import org.mozilla.javascript.Undefined;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Runs a JavaScript build script against a block buffer. Everything the script places goes
 * into one buffer (last write wins) and is applied afterwards as a single undoable edit.
 * The script sees local coordinates and pattern strings, the same vocabulary as the tools.
 */
public final class ScriptRunner {
    private static final int MAX_LOG_LINES = 300;
    private static final int MAX_LOG_CHARS = 24_000;

    /** What a script produced. */
    public record Result(long[] positions, BlockState[] states, List<String> log, String completion) {
    }

    private final MinecraftServer server;
    private final Frame frame;
    private final ServerLevel level;
    private final long cap;
    private final long deadlineNanos;
    private final Long2ObjectLinkedOpenHashMap<BlockState> buffer = new Long2ObjectLinkedOpenHashMap<>();
    private final Map<String, Pattern> patterns = new HashMap<>();
    private final List<String> log = new ArrayList<>();
    private int logChars;
    private final Random random = new Random();

    public ScriptRunner(MinecraftServer server, Frame frame, long cap, int timeoutSeconds) throws ToolException {
        this.server = server;
        this.frame = frame;
        this.level = Worlds.level(server, frame.dimension());
        this.cap = cap;
        this.deadlineNanos = System.nanoTime() + timeoutSeconds * 1_000_000_000L;
    }

    private static final ContextFactory FACTORY = new ContextFactory() {
        @Override
        protected Context makeContext() {
            Context cx = super.makeContext();
            cx.setLanguageVersion(Context.VERSION_ECMASCRIPT);
            cx.setInterpretedMode(true);
            cx.setInstructionObserverThreshold(50_000);
            return cx;
        }

        @Override
        protected void observeInstructionCount(Context cx, int instructionCount) {
            Object deadline = cx.getThreadLocal("deadline");
            if (deadline instanceof Long d && System.nanoTime() > d) {
                throw new TimeoutError();
            }
        }
    };

    private static final class TimeoutError extends Error {
    }

    public Result run(String source) throws ToolException {
        Context cx = FACTORY.enterContext();
        try {
            cx.putThreadLocal("deadline", deadlineNanos);
            ScriptableObject scope = cx.initSafeStandardObjects();
            install(scope);
            Object value;
            try {
                value = cx.evaluateString(scope, prepare(source), "script", 1, null);
            } catch (TimeoutError e) {
                throw new ToolException("script exceeded the time limit; " + log.size() + " log lines and " + buffer.size()
                        + " buffered blocks were discarded. Reduce the work per call or raise scriptTimeoutSeconds in config");
            } catch (RhinoException e) {
                String details = e.details();
                if (details.contains("reserved word: class")) {
                    details = "ES6 classes are not supported by this engine; use functions and object literals instead";
                }
                throw new ToolException("script error at line " + e.lineNumber() + (e.columnNumber() > 0 ? ", column " + e.columnNumber() : "")
                        + ": " + details + (log.isEmpty() ? "" : "\nlog so far:\n" + String.join("\n", log)));
            } catch (ScriptApiException e) {
                throw new ToolException(e.getMessage() + (log.isEmpty() ? "" : "\nlog so far:\n" + String.join("\n", log)));
            }
            String completion = value == null || Undefined.isUndefined(value) ? null : Context.toString(value);
            long[] positions = new long[buffer.size()];
            BlockState[] states = new BlockState[buffer.size()];
            int i = 0;
            for (var it = buffer.long2ObjectEntrySet().fastIterator(); it.hasNext(); ) {
                var en = it.next();
                positions[i] = en.getLongKey();
                states[i++] = en.getValue();
            }
            return new Result(positions, states, log, completion);
        } finally {
            Context.exit();
        }
    }

    /**
     * Rhino scopes {@code const} to the function rather than the block, so idiomatic code such as
     * a {@code const} inside a loop body followed by another of the same name fails to parse.
     * Treating {@code const} as {@code let} keeps block scoping and loses only immutability.
     */
    static String prepare(String source) {
        return CONST.matcher(source).replaceAll("let");
    }

    private static final java.util.regex.Pattern CONST = java.util.regex.Pattern.compile("(?<![\\w$.])const(?=\\s)");

    /** Thrown by API functions; unwrapped into a tool error with the message intact. */
    static final class ScriptApiException extends RuntimeException {
        ScriptApiException(String message) {
            super(message);
        }
    }

    // ------------------------------------------------------------------ API

    private void install(ScriptableObject scope) {
        fn(scope, "set", 4, a -> {
            put(i(a, 0, "x"), i(a, 1, "y"), i(a, 2, "z"), pattern(a, 3), null);
            return Undefined.instance;
        });
        fn(scope, "get", 3, a -> {
            int x = i(a, 0, "x"), y = i(a, 1, "y"), z = i(a, 2, "z");
            try {
                return ServerThread.call(server, 10, () -> {
                    BlockPos w = frame.toWorld(x, y, z);
                    if (!level.isInWorldBounds(w)) return "air";
                    return BlockParser.toString(frame.toLocal(level.getBlockState(w)));
                });
            } catch (ToolException e) {
                throw new ScriptApiException(e.getMessage());
            }
        });
        fn(scope, "fill", 7, a -> {
            Region r = Region.of(new BlockPos(i(a, 0, "x1"), i(a, 1, "y1"), i(a, 2, "z1")), new BlockPos(i(a, 3, "x2"), i(a, 4, "y2"), i(a, 5, "z2")));
            String mode = opt(a, 7, "mode", "solid");
            Job.ShapeFilter f = switch (mode) {
                case "solid" -> null;
                case "walls" -> r::onWalls;
                case "faces" -> r::onFaces;
                default -> throw new ScriptApiException("fill: mode must be solid, walls, or faces");
            };
            return paint(new Shape(r, f), pattern(a, 6));
        });
        fn(scope, "sphere", 5, a -> {
            double[] rad = radii(a, 3, 3);
            return paint(Shapes.sphere(new BlockPos(i(a, 0, "cx"), i(a, 1, "cy"), i(a, 2, "cz")), rad[0], rad[1], rad[2], flag(a, 5, "hollow")), pattern(a, 4));
        });
        fn(scope, "cylinder", 6, a -> {
            double[] rad = radii(a, 3, 2);
            int h = i(a, 4, "height");
            if (h == 0) throw new ScriptApiException("cylinder: height must not be 0");
            return paint(Shapes.cylinder(new BlockPos(i(a, 0, "cx"), i(a, 1, "cy"), i(a, 2, "cz")), rad[0], rad[1], h, flag(a, 6, "hollow")), pattern(a, 5));
        });
        fn(scope, "pyramid", 5, a -> {
            int size = i(a, 3, "size");
            if (size < 1) throw new ScriptApiException("pyramid: size must be at least 1");
            return paint(Shapes.pyramid(new BlockPos(i(a, 0, "cx"), i(a, 1, "cy"), i(a, 2, "cz")), size, flag(a, 5, "hollow")), pattern(a, 4));
        });
        fn(scope, "line", 7, a -> {
            double thickness = a.length > 7 && a[7] instanceof Number n ? n.doubleValue() : optNumber(a, 7, "thickness", 0);
            return paint(Shapes.line(new BlockPos(i(a, 0, "x1"), i(a, 1, "y1"), i(a, 2, "z1")), new BlockPos(i(a, 3, "x2"), i(a, 4, "y2"), i(a, 5, "z2")),
                    thickness, flag(a, 7, "hollow")), pattern(a, 6));
        });
        fn(scope, "perlin", 7, a -> NoiseFunctions.perlin(d(a, 0), d(a, 1), d(a, 2), d(a, 3), d(a, 4), d(a, 5), d(a, 6)));
        fn(scope, "voronoi", 5, a -> NoiseFunctions.voronoi(d(a, 0), d(a, 1), d(a, 2), d(a, 3), d(a, 4)));
        fn(scope, "ridgedmulti", 6, a -> NoiseFunctions.ridgedmulti(d(a, 0), d(a, 1), d(a, 2), d(a, 3), d(a, 4), d(a, 5)));
        BaseFunction logFn = fn(scope, "log", 1, a -> {
            StringBuilder sb = new StringBuilder();
            for (int k = 0; k < a.length; k++) {
                if (k > 0) sb.append(' ');
                sb.append(Context.toString(a[k]));
            }
            String line = sb.toString();
            if (log.size() < MAX_LOG_LINES && logChars < MAX_LOG_CHARS) {
                log.add(line);
                logChars += line.length();
            } else if (log.size() == MAX_LOG_LINES) {
                log.add("... log truncated");
            }
            return Undefined.instance;
        });
        ScriptableObject.putProperty(scope, "print", logFn);
        fn(scope, "count", 0, a -> (double) buffer.size());
    }

    private interface Api {
        Object call(Object[] args);
    }

    private static BaseFunction fn(ScriptableObject scope, String name, int arity, Api api) {
        BaseFunction f = new BaseFunction() {
            @Override
            public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                return api.call(args);
            }

            @Override
            public int getArity() {
                return arity;
            }

            @Override
            public String getFunctionName() {
                return name;
            }
        };
        ScriptableObject.putProperty(scope, name, f);
        return f;
    }

    /** Paints a shape into the buffer; returns the number of blocks written. */
    private double paint(Shape shape, Pattern pattern) {
        Region b = shape.bounds();
        if (b.volume() > cap) throw new ScriptApiException("shape bounding box is " + b.volume() + " blocks; the limit is " + cap);
        PatternContext ctx = new PatternContext((x, y, z) -> Blocks.AIR.defaultBlockState(), random, shape.center(), shape.lineAxis());
        long n = 0;
        BlockState air = Blocks.AIR.defaultBlockState();
        for (int z = b.minZ(); z <= b.maxZ(); z++) {
            for (int y = b.minY(); y <= b.maxY(); y++) {
                for (int x = b.minX(); x <= b.maxX(); x++) {
                    if (shape.filter() != null && !shape.filter().includes(x, y, z)) continue;
                    putState(x, y, z, pattern.apply(ctx, x, y, z, air));
                    n++;
                }
            }
        }
        checkDeadline();
        return (double) n;
    }

    private void put(int x, int y, int z, Pattern pattern, double[] center) {
        PatternContext ctx = new PatternContext((px, py, pz) -> Blocks.AIR.defaultBlockState(), random, center, null);
        putState(x, y, z, pattern.apply(ctx, x, y, z, Blocks.AIR.defaultBlockState()));
    }

    private void putState(int x, int y, int z, BlockState state) {
        long key = BlockPos.asLong(x, y, z);
        buffer.remove(key);
        buffer.put(key, state);
        if (buffer.size() > cap) throw new ScriptApiException("more than " + cap + " blocks buffered; the limit is maxBlocksPerOperation in config");
    }

    private void checkDeadline() {
        if (System.nanoTime() > deadlineNanos) throw new TimeoutError();
    }

    private Pattern pattern(Object[] a, int idx) {
        if (a.length <= idx || !(a[idx] instanceof CharSequence)) {
            throw new ScriptApiException("argument " + (idx + 1) + " must be a block or pattern string, e.g. \"stone\" or \"60%stone,40%andesite\"");
        }
        String s = a[idx].toString();
        Pattern p = patterns.get(s);
        if (p == null) {
            try {
                p = Pattern.parse(server, s);
            } catch (ToolException e) {
                throw new ScriptApiException(e.getMessage());
            }
            if (p.needsShape() && !(s.contains("=inward") || s.contains("=outward") || s.contains("=auto"))) {
                // unreachable guard; needsShape only comes from those keywords
            }
            patterns.put(s, p);
        }
        return p;
    }

    private static int i(Object[] a, int idx, String name) {
        if (a.length <= idx || !(a[idx] instanceof Number n)) throw new ScriptApiException("argument '" + name + "' (position " + (idx + 1) + ") must be a number");
        double v = n.doubleValue();
        if (Double.isNaN(v) || Double.isInfinite(v)) throw new ScriptApiException("argument '" + name + "' is not a finite number");
        return (int) Math.floor(v);
    }

    private static double d(Object[] a, int idx) {
        if (a.length <= idx || !(a[idx] instanceof Number n)) throw new ScriptApiException("argument " + (idx + 1) + " must be a number");
        return n.doubleValue();
    }

    private static double[] radii(Object[] a, int idx, int count) {
        if (a.length <= idx) throw new ScriptApiException("missing radius");
        if (a[idx] instanceof Number n) {
            double[] r = new double[count];
            java.util.Arrays.fill(r, n.doubleValue());
            return r;
        }
        if (a[idx] instanceof NativeArray arr && arr.size() == count) {
            double[] r = new double[count];
            for (int k = 0; k < count; k++) {
                Object v = arr.get(k);
                if (!(v instanceof Number n)) throw new ScriptApiException("radii must be numbers");
                r[k] = n.doubleValue();
            }
            return r;
        }
        throw new ScriptApiException("radius must be a number or an array of " + count + " numbers");
    }

    private static boolean flag(Object[] a, int idx, String key) {
        if (a.length <= idx || a[idx] == null || Undefined.isUndefined(a[idx])) return false;
        if (a[idx] instanceof Boolean b) return b;
        if (a[idx] instanceof Scriptable s) {
            Object v = ScriptableObject.getProperty(s, key);
            return v instanceof Boolean b && b;
        }
        return false;
    }

    private static String opt(Object[] a, int idx, String key, String fallback) {
        if (a.length <= idx || !(a[idx] instanceof Scriptable s)) return fallback;
        Object v = ScriptableObject.getProperty(s, key);
        return v == null || Undefined.isUndefined(v) || v == Scriptable.NOT_FOUND ? fallback : Context.toString(v).toLowerCase();
    }

    private static double optNumber(Object[] a, int idx, String key, double fallback) {
        if (a.length <= idx || !(a[idx] instanceof Scriptable s)) return fallback;
        Object v = ScriptableObject.getProperty(s, key);
        return v instanceof Number n ? n.doubleValue() : fallback;
    }
}
