package com.example.app.project;

import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Colors of project bars (연간 프로젝트 보기). A project may pick any color; when it doesn't, one is chosen
 * from its type's family so the type shows at a glance: SI (구축) in deep blues, teals and greens, SM (유지보수)
 * in light reds, oranges and pinks. The V10 migration gave older projects colors with the same palettes.
 */
public final class ProjectColors {

    /** "#rrggbb", the only form accepted and stored. */
    public static final Pattern HEX = Pattern.compile("#[0-9a-fA-F]{6}");

    public static final List<String> SI = List.of(
            "#1f4e8c", "#2a64b0", "#17707a", "#1e6b45", "#3a4f9a", "#1d6a96", "#3c7a2e", "#163a6b");

    public static final List<String> SM = List.of(
            "#f3a6a0", "#f5b07a", "#f2b8c6", "#f9cf8b", "#eb9a8f", "#f6b896", "#e8a3a8", "#f7c3bc");

    private ProjectColors() {
    }

    public static List<String> palette(ProjectType type) {
        return type == ProjectType.SM ? SM : SI;
    }

    public static Map<String, List<String>> palettes() {
        return Map.of("SI", SI, "SM", SM);
    }

    /** True when the color is one of the type's own colors (so it was most likely picked automatically). */
    public static boolean inPalette(ProjectType type, String color) {
        return color != null && palette(type).contains(color.toLowerCase());
    }

    /** The color of a project that has none stored (made before colors existed): stable per id. */
    public static String fallback(ProjectType type, Long id) {
        List<String> p = palette(type);
        return p.get((int) Math.floorMod(id == null ? 0 : id, (long) p.size()));
    }

    /** The type's color used least by the given colors (first such color on a tie). */
    public static String leastUsed(ProjectType type, List<String> used) {
        List<String> p = palette(type);
        String best = p.get(0);
        long bestCount = Long.MAX_VALUE;
        for (String c : p) {
            long n = used.stream().filter(u -> c.equalsIgnoreCase(u)).count();
            if (n < bestCount) {
                best = c;
                bestCount = n;
            }
        }
        return best;
    }
}
