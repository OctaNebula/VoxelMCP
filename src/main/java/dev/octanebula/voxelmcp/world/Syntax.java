package dev.octanebula.voxelmcp.world;

import java.util.ArrayList;
import java.util.List;

/** Small helpers for WorldEdit-style pattern and mask strings. */
public final class Syntax {
    private Syntax() {}

    /** Splits on {@code sep} outside square brackets, so {@code a[x=1,y=2],b} yields two parts. */
    public static List<String> splitTopLevel(String s, char sep) {
        List<String> out = new ArrayList<>();
        int depth = 0, start = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '[') depth++;
            else if (c == ']') depth = Math.max(0, depth - 1);
            else if (c == sep && depth == 0) {
                out.add(s.substring(start, i));
                start = i + 1;
            }
        }
        out.add(s.substring(start));
        return out;
    }
}
