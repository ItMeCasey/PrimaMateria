package com.itmecasey.primamateria.fluid;

import com.itmecasey.primamateria.data.RecipeLookup;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** How a fluid looks inside a crucible or tray: the surface tint (0xRRGGBB), light level (0 to 15), hot/molten flags. */
public final class FluidLook {
    private static final Map<String, Integer> COLOR = new HashMap<>();
    private static final Map<String, Integer> GLOW = new HashMap<>();

    private static volatile Map<String, Integer> customColor = Map.of();
    private static volatile Map<String, Integer> customGlow = Map.of();
    private static volatile Set<String> customHot = Set.of();
    private static volatile Set<String> customMolten = Set.of();
    private static volatile Set<String> customIds = Set.of();

    static {
        COLOR.put("minecraft:lava", 0xFF6A00);
        COLOR.put("primamateria:brine", 0x45979C);
        COLOR.put("minecraft:water", 0x3F76E4);
        GLOW.put("minecraft:lava", 15);
        for (Metals.Metal metal : Metals.ALL) {
            COLOR.put("primamateria:" + metal.fluid(), metal.color());
            GLOW.put("primamateria:" + metal.fluid(), metal.glow());
        }
    }

    private FluidLook() {
    }

    /** Replaces custom/scripted fluid definitions (called on reload, script change, or reset). */
    public static void applyCustom(List<RecipeLookup.FluidDef> defs) {
        if (defs == null || defs.isEmpty()) {
            customColor = Map.of();
            customGlow = Map.of();
            customHot = Set.of();
            customMolten = Set.of();
            customIds = Set.of();
            return;
        }
        Map<String, Integer> c = new HashMap<>();
        Map<String, Integer> g = new HashMap<>();
        Set<String> h = new HashSet<>();
        Set<String> m = new HashSet<>();
        Set<String> ids = new HashSet<>();
        for (RecipeLookup.FluidDef def : defs) {
            if (def.fluid() == null || def.fluid().isEmpty()) {
                continue;
            }
            String key = def.fluid();
            ids.add(key);
            c.put(key, def.color() & 0xFFFFFF);
            g.put(key, Math.max(0, Math.min(15, def.glow())));
            if (def.hot()) {
                h.add(key);
            }
            if (def.molten()) {
                m.add(key);
            }
        }
        customColor = Map.copyOf(c);
        customGlow = Map.copyOf(g);
        customHot = Set.copyOf(h);
        customMolten = Set.copyOf(m);
        customIds = Set.copyOf(ids);
    }

    public static int color(String fluid) {
        Integer cc = customColor.get(fluid);
        return cc != null ? cc : COLOR.getOrDefault(fluid, 0xFFFFFF);
    }

    public static int glow(String fluid) {
        Integer cg = customGlow.get(fluid);
        return cg != null ? cg : GLOW.getOrDefault(fluid, 0);
    }

    public static boolean isHot(String fluid) {
        return fluid != null && (customHot.contains(fluid) || fluid.equals("minecraft:lava") || fluid.startsWith("primamateria:molten_"));
    }

    public static boolean isMolten(String fluid) {
        return fluid != null && (customMolten.contains(fluid) || fluid.startsWith("primamateria:molten_"));
    }

    public static boolean isCustom(String fluid) {
        return fluid != null && customIds.contains(fluid);
    }
}
