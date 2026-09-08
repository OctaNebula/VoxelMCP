package dev.octanebula.voxelmcp.world.expr;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * A compiled arithmetic expression in WorldEdit's expression syntax.
 *
 * <p>Supported: numbers, variables ({@code x y z} plus any assigned), operators
 * {@code + - * / % ^ **}, {@code << >>}, comparisons {@code < <= > >= == != ~=}, logic
 * {@code && || !}, {@code ~}, ternary {@code ?:}, assignment {@code = += -= *= /= %= ^=},
 * {@code ++ --}, statement sequences with {@code ;}, and the standard function set including
 * {@code perlin}, {@code voronoi} and {@code ridgedmulti}. Loops and {@code if} statements are
 * not supported; the ternary operator covers conditionals.
 *
 * <p>The syntax and function set follow WorldEdit's {@code Expression.g4} and {@code Functions}
 * (GPLv3) so that expressions written for {@code //generate} work unchanged; the implementation
 * is an independent tree-walking evaluator.
 */
public final class Expression {
    private static final int X = 0, Y = 1, Z = 2;

    private final Node root;
    private final int slotCount;
    private final String source;

    private Expression(Node root, int slotCount, String source) {
        this.root = root;
        this.slotCount = slotCount;
        this.source = source;
    }

    public static Expression compile(String source) throws ExpressionException {
        Parser p = new Parser(source);
        Node root = p.parseAll();
        return new Expression(root, p.slots.size(), source);
    }

    /** Fresh evaluation state; one per thread. */
    public double[] newSlots() {
        double[] s = new double[slotCount];
        s[Y] = 0;
        return s;
    }

    public double evaluate(double[] slots, double x, double y, double z) {
        slots[X] = x;
        slots[Y] = y;
        slots[Z] = z;
        return root.eval(slots);
    }

    @Override
    public String toString() {
        return source;
    }

    // ---------------------------------------------------------------- AST

    @FunctionalInterface
    interface Node {
        double eval(double[] s);
    }

    private static double bool(boolean b) {
        return b ? 1 : 0;
    }

    // ---------------------------------------------------------------- Parser

    private static final class Parser {
        private final String src;
        private int pos;
        final Map<String, Integer> slots = new HashMap<>();

        Parser(String src) throws ExpressionException {
            this.src = src;
            if (src == null || src.isBlank()) throw new ExpressionException("expression is empty");
            slots.put("x", X);
            slots.put("y", Y);
            slots.put("z", Z);
        }

        Node parseAll() throws ExpressionException {
            Node n = statements();
            skipWs();
            if (pos < src.length()) throw error("unexpected '" + src.charAt(pos) + "'");
            return n;
        }

        // statements : expression (';' expression)* ';'?
        private Node statements() throws ExpressionException {
            List<Node> list = new ArrayList<>();
            while (true) {
                skipWs();
                if (pos >= src.length()) break;
                if (peek(';')) {
                    pos++;
                    continue;
                }
                if (startsWithKeyword("if") || startsWithKeyword("while") || startsWithKeyword("for")
                        || startsWithKeyword("do") || startsWithKeyword("switch") || startsWithKeyword("return")) {
                    throw error("statements like if/while/for/switch/return are not supported; use the ternary operator, e.g. cond ? a : b");
                }
                list.add(expression());
                skipWs();
                if (peek(';')) {
                    pos++;
                } else {
                    break;
                }
            }
            if (list.isEmpty()) throw new ExpressionException("expression is empty");
            if (list.size() == 1) return list.getFirst();
            Node[] arr = list.toArray(new Node[0]);
            return s -> {
                double v = 0;
                for (Node n : arr) v = n.eval(s);
                return v;
            };
        }

        // expression : assignment | conditional
        private Node expression() throws ExpressionException {
            skipWs();
            int save = pos;
            if (isIdentStart(peekChar())) {
                String name = ident();
                skipWs();
                String op = null;
                for (String candidate : new String[]{"^=", "*=", "/=", "%=", "+=", "-=", "="}) {
                    if (src.startsWith(candidate, pos) && !(candidate.equals("=") && src.startsWith("==", pos))) {
                        op = candidate;
                        break;
                    }
                }
                if (op != null) {
                    pos += op.length();
                    int slot = slotFor(name);
                    Node value = expression();
                    return switch (op) {
                        case "=" -> s -> s[slot] = value.eval(s);
                        case "+=" -> s -> s[slot] += value.eval(s);
                        case "-=" -> s -> s[slot] -= value.eval(s);
                        case "*=" -> s -> s[slot] *= value.eval(s);
                        case "/=" -> s -> s[slot] /= value.eval(s);
                        case "%=" -> s -> s[slot] %= value.eval(s);
                        default -> s -> s[slot] = Math.pow(s[slot], value.eval(s));
                    };
                }
                pos = save;
            }
            return conditional();
        }

        private Node conditional() throws ExpressionException {
            Node cond = or();
            skipWs();
            if (peek('?')) {
                pos++;
                Node a = expression();
                skipWs();
                expect(':');
                Node b = conditional();
                return s -> cond.eval(s) > 0 ? a.eval(s) : b.eval(s);
            }
            return cond;
        }

        private Node or() throws ExpressionException {
            Node left = and();
            while (true) {
                skipWs();
                if (src.startsWith("||", pos)) {
                    pos += 2;
                    Node l = left, r = and();
                    left = s -> bool(l.eval(s) > 0 || r.eval(s) > 0);
                } else return left;
            }
        }

        private Node and() throws ExpressionException {
            Node left = equality();
            while (true) {
                skipWs();
                if (src.startsWith("&&", pos)) {
                    pos += 2;
                    Node l = left, r = equality();
                    left = s -> bool(l.eval(s) > 0 && r.eval(s) > 0);
                } else return left;
            }
        }

        private Node equality() throws ExpressionException {
            Node left = relational();
            while (true) {
                skipWs();
                if (src.startsWith("==", pos)) {
                    pos += 2;
                    Node l = left, r = relational();
                    left = s -> bool(l.eval(s) == r.eval(s));
                } else if (src.startsWith("!=", pos)) {
                    pos += 2;
                    Node l = left, r = relational();
                    left = s -> bool(l.eval(s) != r.eval(s));
                } else if (src.startsWith("~=", pos)) {
                    pos += 2;
                    Node l = left, r = relational();
                    left = s -> bool(Math.abs(l.eval(s) - r.eval(s)) < 1e-7);
                } else return left;
            }
        }

        private Node relational() throws ExpressionException {
            Node left = shift();
            while (true) {
                skipWs();
                if (src.startsWith("<=", pos)) {
                    pos += 2;
                    Node l = left, r = shift();
                    left = s -> bool(l.eval(s) <= r.eval(s));
                } else if (src.startsWith(">=", pos)) {
                    pos += 2;
                    Node l = left, r = shift();
                    left = s -> bool(l.eval(s) >= r.eval(s));
                } else if (peek('<') && !src.startsWith("<<", pos)) {
                    pos++;
                    Node l = left, r = shift();
                    left = s -> bool(l.eval(s) < r.eval(s));
                } else if (peek('>') && !src.startsWith(">>", pos)) {
                    pos++;
                    Node l = left, r = shift();
                    left = s -> bool(l.eval(s) > r.eval(s));
                } else return left;
            }
        }

        private Node shift() throws ExpressionException {
            Node left = additive();
            while (true) {
                skipWs();
                if (src.startsWith("<<", pos)) {
                    pos += 2;
                    Node l = left, r = additive();
                    left = s -> l.eval(s) * Math.pow(2, r.eval(s));
                } else if (src.startsWith(">>", pos)) {
                    pos += 2;
                    Node l = left, r = additive();
                    left = s -> l.eval(s) / Math.pow(2, r.eval(s));
                } else return left;
            }
        }

        private Node additive() throws ExpressionException {
            Node left = multiplicative();
            while (true) {
                skipWs();
                if (peek('+') && !src.startsWith("++", pos) && !src.startsWith("+=", pos)) {
                    pos++;
                    Node l = left, r = multiplicative();
                    left = s -> l.eval(s) + r.eval(s);
                } else if (peek('-') && !src.startsWith("--", pos) && !src.startsWith("-=", pos)) {
                    pos++;
                    Node l = left, r = multiplicative();
                    left = s -> l.eval(s) - r.eval(s);
                } else return left;
            }
        }

        private Node multiplicative() throws ExpressionException {
            Node left = power();
            while (true) {
                skipWs();
                if (peek('*') && !src.startsWith("**", pos) && !src.startsWith("*=", pos)) {
                    pos++;
                    Node l = left, r = power();
                    left = s -> l.eval(s) * r.eval(s);
                } else if (peek('/') && !src.startsWith("/=", pos)) {
                    pos++;
                    Node l = left, r = power();
                    left = s -> l.eval(s) / r.eval(s);
                } else if (peek('%') && !src.startsWith("%=", pos)) {
                    pos++;
                    Node l = left, r = power();
                    left = s -> l.eval(s) % r.eval(s);
                } else return left;
            }
        }

        // WorldEdit's power is left-associative: a^b^c = (a^b)^c
        private Node power() throws ExpressionException {
            Node left = unary();
            while (true) {
                skipWs();
                if (src.startsWith("**", pos) || (peek('^') && !src.startsWith("^=", pos))) {
                    pos += src.startsWith("**", pos) ? 2 : 1;
                    Node l = left, r = unary();
                    left = s -> Math.pow(l.eval(s), r.eval(s));
                } else return left;
            }
        }

        private Node unary() throws ExpressionException {
            skipWs();
            if (peek('-') && !src.startsWith("--", pos)) {
                pos++;
                Node n = unary();
                return s -> -n.eval(s);
            }
            if (peek('+') && !src.startsWith("++", pos)) {
                pos++;
                return unary();
            }
            if (peek('!')) {
                pos++;
                Node n = unary();
                return s -> bool(n.eval(s) <= 0);
            }
            if (peek('~')) {
                pos++;
                Node n = unary();
                return s -> ~(long) n.eval(s);
            }
            return postfix();
        }

        private Node postfix() throws ExpressionException {
            skipWs();
            if (isIdentStart(peekChar())) {
                int save = pos;
                String name = ident();
                skipWs();
                if (src.startsWith("++", pos)) {
                    pos += 2;
                    int slot = slotFor(name);
                    return s -> s[slot]++;
                }
                if (src.startsWith("--", pos)) {
                    pos += 2;
                    int slot = slotFor(name);
                    return s -> s[slot]--;
                }
                pos = save;
            }
            return primary();
        }

        private Node primary() throws ExpressionException {
            skipWs();
            if (pos >= src.length()) throw error("expected a value");
            char c = src.charAt(pos);
            if (c == '(') {
                pos++;
                Node n = expression();
                skipWs();
                expect(')');
                return n;
            }
            if (Character.isDigit(c) || (c == '.' && pos + 1 < src.length() && Character.isDigit(src.charAt(pos + 1)))) {
                return number();
            }
            if (isIdentStart(c)) {
                String name = ident();
                skipWs();
                if (peek('(')) return call(name);
                return variable(name);
            }
            throw error("unexpected '" + c + "'");
        }

        private Node number() throws ExpressionException {
            int start = pos;
            while (pos < src.length() && (Character.isDigit(src.charAt(pos)) || src.charAt(pos) == '.')) pos++;
            if (pos < src.length() && (src.charAt(pos) == 'e' || src.charAt(pos) == 'E')) {
                int save = pos;
                pos++;
                if (pos < src.length() && (src.charAt(pos) == '+' || src.charAt(pos) == '-')) pos++;
                if (pos < src.length() && Character.isDigit(src.charAt(pos))) {
                    while (pos < src.length() && Character.isDigit(src.charAt(pos))) pos++;
                } else {
                    pos = save;
                }
            }
            double v;
            try {
                v = Double.parseDouble(src.substring(start, pos));
            } catch (NumberFormatException e) {
                throw error("bad number '" + src.substring(start, pos) + "'");
            }
            return s -> v;
        }

        private Node variable(String name) throws ExpressionException {
            switch (name.toLowerCase(Locale.ROOT)) {
                case "pi" -> { return s -> Math.PI; }
                case "e" -> { return s -> Math.E; }
                case "true" -> { return s -> 1; }
                case "false" -> { return s -> 0; }
                default -> { }
            }
            Integer slot = slots.get(name);
            if (slot == null) {
                throw error("unknown variable '" + name + "'; available: x, y, z, pi, e, or assign it first (a = 2; ...)");
            }
            int i = slot;
            return s -> s[i];
        }

        private int slotFor(String name) {
            return slots.computeIfAbsent(name, k -> slots.size());
        }

        private Node call(String name) throws ExpressionException {
            expect('(');
            List<Node> args = new ArrayList<>();
            skipWs();
            if (!peek(')')) {
                while (true) {
                    args.add(expression());
                    skipWs();
                    if (peek(',')) {
                        pos++;
                        continue;
                    }
                    break;
                }
            }
            skipWs();
            expect(')');
            return Functions.bind(name, args, this::error);
        }

        // ------------------------------------------------------------ lexing helpers

        private void skipWs() {
            while (pos < src.length() && Character.isWhitespace(src.charAt(pos))) pos++;
        }

        private boolean peek(char c) {
            return pos < src.length() && src.charAt(pos) == c;
        }

        private char peekChar() {
            return pos < src.length() ? src.charAt(pos) : '\0';
        }

        private void expect(char c) throws ExpressionException {
            if (!peek(c)) throw error("expected '" + c + "'");
            pos++;
        }

        private static boolean isIdentStart(char c) {
            return Character.isLetter(c) || c == '_';
        }

        private String ident() {
            int start = pos;
            while (pos < src.length() && (Character.isLetterOrDigit(src.charAt(pos)) || src.charAt(pos) == '_')) pos++;
            return src.substring(start, pos);
        }

        private boolean startsWithKeyword(String kw) {
            if (!src.startsWith(kw, pos)) return false;
            int end = pos + kw.length();
            return end >= src.length() || !(Character.isLetterOrDigit(src.charAt(end)) || src.charAt(end) == '_');
        }

        ExpressionException error(String message) {
            int at = Math.min(pos, src.length());
            String before = src.substring(Math.max(0, at - 20), at);
            String after = src.substring(at, Math.min(src.length(), at + 20));
            return new ExpressionException("expression error: " + message + " at position " + at + ": " + before + "<--[HERE]" + after);
        }
    }

    // ---------------------------------------------------------------- Functions

    private static final class Functions {
        interface ErrorFactory {
            ExpressionException error(String message);
        }

        static Node bind(String name, List<Node> args, ErrorFactory err) throws ExpressionException {
            String n = name.toLowerCase(Locale.ROOT);
            Node[] a = args.toArray(new Node[0]);
            switch (n) {
                case "sin": return unary(n, a, Math::sin, err);
                case "cos": return unary(n, a, Math::cos, err);
                case "tan": return unary(n, a, Math::tan, err);
                case "asin": return unary(n, a, Math::asin, err);
                case "acos": return unary(n, a, Math::acos, err);
                case "atan": return unary(n, a, Math::atan, err);
                case "sinh": return unary(n, a, Math::sinh, err);
                case "cosh": return unary(n, a, Math::cosh, err);
                case "tanh": return unary(n, a, Math::tanh, err);
                case "sqrt": return unary(n, a, Math::sqrt, err);
                case "cbrt": return unary(n, a, Math::cbrt, err);
                case "abs": return unary(n, a, Math::abs, err);
                case "ceil": return unary(n, a, Math::ceil, err);
                case "floor": return unary(n, a, Math::floor, err);
                case "rint": return unary(n, a, Math::rint, err);
                case "round": return unary(n, a, v -> (double) Math.round(v), err);
                case "exp": return unary(n, a, Math::exp, err);
                case "log": case "ln": return unary(n, a, Math::log, err);
                case "log10": return unary(n, a, Math::log10, err);
                case "atan2": {
                    arity(n, a, 2, err);
                    Node y = a[0], x = a[1];
                    return s -> Math.atan2(y.eval(s), x.eval(s));
                }
                case "min": {
                    if (a.length < 1) throw err.error("min needs at least one argument");
                    return s -> {
                        double m = a[0].eval(s);
                        for (int i = 1; i < a.length; i++) m = Math.min(m, a[i].eval(s));
                        return m;
                    };
                }
                case "max": {
                    if (a.length < 1) throw err.error("max needs at least one argument");
                    return s -> {
                        double m = a[0].eval(s);
                        for (int i = 1; i < a.length; i++) m = Math.max(m, a[i].eval(s));
                        return m;
                    };
                }
                case "random": {
                    arity(n, a, 0, err);
                    return s -> ThreadLocalRandom.current().nextDouble();
                }
                case "randint": {
                    arity(n, a, 1, err);
                    Node m = a[0];
                    return s -> {
                        int max = (int) Math.floor(m.eval(s));
                        return max <= 0 ? 0 : ThreadLocalRandom.current().nextInt(max);
                    };
                }
                case "perlin": {
                    arity(n, a, 7, err);
                    return s -> Noise.perlin(a[0].eval(s), a[1].eval(s), a[2].eval(s), a[3].eval(s), a[4].eval(s), a[5].eval(s), a[6].eval(s));
                }
                case "voronoi": {
                    arity(n, a, 5, err);
                    return s -> Noise.voronoi(a[0].eval(s), a[1].eval(s), a[2].eval(s), a[3].eval(s), a[4].eval(s));
                }
                case "ridgedmulti": {
                    arity(n, a, 6, err);
                    return s -> Noise.ridgedmulti(a[0].eval(s), a[1].eval(s), a[2].eval(s), a[3].eval(s), a[4].eval(s), a[5].eval(s));
                }
                default:
                    throw err.error("unknown function '" + name + "'. Available: sin cos tan asin acos atan sinh cosh tanh sqrt cbrt abs "
                            + "ceil floor rint round exp log ln log10 atan2 min max random randint "
                            + "perlin(seed,x,y,z,frequency,octaves,persistence) voronoi(seed,x,y,z,frequency) ridgedmulti(seed,x,y,z,frequency,octaves)");
            }
        }

        private interface D2D {
            double apply(double v);
        }

        private static Node unary(String name, Node[] a, D2D f, ErrorFactory err) throws ExpressionException {
            arity(name, a, 1, err);
            Node n = a[0];
            return s -> f.apply(n.eval(s));
        }

        private static void arity(String name, Node[] a, int expected, ErrorFactory err) throws ExpressionException {
            if (a.length != expected) {
                throw err.error(name + " takes " + expected + " argument" + (expected == 1 ? "" : "s") + ", got " + a.length);
            }
        }
    }
}
