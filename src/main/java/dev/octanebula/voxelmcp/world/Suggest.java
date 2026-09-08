package dev.octanebula.voxelmcp.world;

import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * "Did you mean" over registry ids: shared underscore tokens first (so {@code oak_wood_planks}
 * finds {@code oak_planks}), then small edit distances on the whole path or on a token (so
 * {@code diamnd} finds {@code diamond}).
 */
public final class Suggest {
    private Suggest() {}

    public static List<String> closest(Iterable<Identifier> ids, String wanted, int limit) {
        String w = wanted.contains(":") ? wanted.substring(wanted.indexOf(':') + 1) : wanted;
        Set<String> wantedTokens = new HashSet<>(Arrays.asList(w.split("_")));
        record Scored(String path, double score, int distance) {}
        List<Scored> scored = new ArrayList<>();
        for (Identifier id : ids) {
            String path = id.getPath();
            String[] parts = path.split("_");
            Set<String> tokens = new HashSet<>(Arrays.asList(parts));
            long shared = tokens.stream().filter(wantedTokens::contains).count();
            double overlap = shared / (double) (tokens.size() + wantedTokens.size() - shared);
            int distance = levenshtein(w, path);
            double score;
            if (distance <= 2 && w.length() >= 4) {
                score = 2.0 - 0.1 * distance;          // nearly typed the exact name: top tier
            } else if (overlap > 0) {
                score = overlap;                       // shares whole tokens
            } else {
                int best = Integer.MAX_VALUE;          // a single misspelled token
                for (String wt : wantedTokens) for (String t : parts) best = Math.min(best, levenshtein(wt, t));
                if (best <= 1 && w.length() >= 4) {
                    score = 0.01;
                    distance = best + 2;
                } else {
                    continue;
                }
            }
            scored.add(new Scored(path, score, distance));
        }
        scored.sort(Comparator.comparingDouble(Scored::score).reversed().thenComparingInt(Scored::distance).thenComparing(Scored::path));
        List<String> out = new ArrayList<>();
        for (int i = 0; i < Math.min(limit, scored.size()); i++) out.add(scored.get(i).path());
        return out;
    }

    static int levenshtein(String a, String b) {
        int[] prev = new int[b.length() + 1];
        int[] cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
            }
            int[] t = prev;
            prev = cur;
            cur = t;
        }
        return prev[b.length()];
    }
}
