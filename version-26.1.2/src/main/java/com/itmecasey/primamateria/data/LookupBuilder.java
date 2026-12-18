package com.itmecasey.primamateria.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.itmecasey.primamateria.script.ScriptContent;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Builds {@link RecipeLookup}'s snapshot after every datapack reload: the recipes of our types (encoded back to the JSON shape
 * and read by the same code scripts use) plus the meshes, heat sources and compost values from their data files, then the
 * script changes on top. Recipe viewers, SMWTI, Jade and the script bridge read the result.
 */
public final class LookupBuilder {
    private static final Logger LOGGER = LoggerFactory.getLogger("PrimaMateria");
    private static volatile RecipeLookup.Snapshot baseSnapshot = RecipeLookup.Snapshot.EMPTY;

    private LookupBuilder() {
    }

    /** recipe type path to the family name scripts and the lookup use */
    private static String family(String path) {
        return switch (path) {
            case "sifting_residue" -> "residue";
            case "sifting", "crushing", "composting", "soaking", "mixing", "steeping", "growing", "melting", "casting" -> path;
            default -> null;
        };
    }

    public static void rebuild(Map<String, Map<Identifier, JsonObject>> folders) {
        Map<String, List<Map.Entry<String, Map<String, Object>>>> data = new LinkedHashMap<>();
        Map<Identifier, JsonObject> recipes = folders.getOrDefault("recipe", Map.of());
        for (Map.Entry<Identifier, JsonObject> entry : recipes.entrySet()) {
            String type = entry.getValue().get("type").getAsString();
            String family = family(type.substring("primamateria:".length()));
            if (family != null) {
                data.computeIfAbsent(family, k -> new ArrayList<>()).add(Map.entry(entry.getKey().toString(), plain(entry.getValue())));
            }
        }
        add(data, "meshes", folders.get("primamateria/mesh"));
        add(data, "heat", folders.get("primamateria/heat"));
        add(data, "compost", folders.get("primamateria/compost"));
        data.put("patterns", List.of(
                Map.entry("primamateria:ingot_pattern", Map.of("item", com.itmecasey.primamateria.Ids.full(com.itmecasey.primamateria.Ids.INGOT_PATTERN))),
                Map.entry("primamateria:nugget_pattern", Map.of("item", com.itmecasey.primamateria.Ids.full(com.itmecasey.primamateria.Ids.NUGGET_PATTERN)))));
        baseSnapshot = ScriptContent.fromData(data);
        ScriptContent.setOnChange(LookupBuilder::reapplyScripts);
        reapplyScripts();
        RecipeLookup.Snapshot snapshot = RecipeLookup.get();
        LOGGER.info("Recipe lookup: {} sifting, {} crushing, {} barrel, {} crucible recipes, {} meshes, {} patterns, {} custom fluids",
                snapshot.sifting().size(), snapshot.crushing().size(),
                snapshot.soaking().size() + snapshot.mixing().size() + snapshot.steeping().size() + snapshot.growing().size() + snapshot.composting().size(),
                snapshot.melting().size() + snapshot.casting().size(), snapshot.meshes().size(),
                snapshot.patterns().size(), snapshot.fluids().size());
    }

    /** Re-applies all active script operations on top of the last datapack snapshot and refreshes runtime caches. */
    public static void reapplyScripts() {
        RecipeLookup.Snapshot snapshot = ScriptContent.apply(baseSnapshot);
        RecipeLookup.set(snapshot);
        com.itmecasey.primamateria.fluid.FluidLook.applyCustom(snapshot.fluids());
        Meshes.applyScriptSnapshot(snapshot.meshes());
        HeatSources.applyScriptSnapshot(snapshot.heat());
        CompostValues.applyScriptSnapshot(snapshot.compost());
        com.itmecasey.primamateria.recipe.PrimaRecipes.clearIndex();
    }

    public static RecipeLookup.Snapshot filterAvailable(RecipeLookup.Snapshot s) {
        List<RecipeLookup.Crushing> crushing = new ArrayList<>();
        for (RecipeLookup.Crushing c : s.crushing()) {
            if (!hasItem(c.input())) {
                continue;
            }
            List<RecipeLookup.Chance> results = c.results().stream().filter(r -> hasItem(r.item())).toList();
            if (!results.isEmpty()) {
                crushing.add(new RecipeLookup.Crushing(c.id(), c.input(), c.hammerTier(), results));
            }
        }
        java.util.Set<String> seenCasting = new java.util.HashSet<>();
        List<RecipeLookup.Casting> casting = new ArrayList<>();
        for (RecipeLookup.Casting c : s.casting()) {
            if (!hasFluid(c.fluid()) || !hasItem(c.pattern())) {
                continue;
            }
            String resolved = resolveItemText(c.result());
            if (resolved != null && seenCasting.add(c.fluid() + "|" + c.pattern() + "|" + resolved)) {
                casting.add(c);
            }
        }
        return new RecipeLookup.Snapshot(
                List.copyOf(crushing),
                s.sifting().stream().filter(r -> hasItem(r.input()) && hasItem(r.result())).toList(),
                s.residue().stream().filter(r -> hasItem(r.input()) && hasItem(r.result())).toList(),
                s.composting().stream().filter(r -> hasItem(r.result())).toList(),
                s.soaking().stream().filter(r -> hasFluid(r.fluid()) && hasItem(r.input()) && hasItem(r.result())).toList(),
                s.mixing().stream().filter(r -> hasFluid(r.baseFluid()) && hasFluid(r.addedFluid()) && hasItem(r.result())).toList(),
                s.steeping().stream().filter(r -> hasFluid(r.fluid()) && hasItem(r.input()) && hasFluid(r.resultFluid())).toList(),
                s.growing().stream().filter(r -> hasFluid(r.fluid()) && hasItem(r.seed()) && hasItem(r.result())).toList(),
                s.melting().stream().filter(r -> hasItem(r.input()) && hasFluid(r.fluid())).toList(),
                List.copyOf(casting),
                s.meshes().stream().filter(m -> hasItem(m.item())).toList(),
                s.heat(),
                s.compost().stream().filter(c -> hasItem(c.item())).toList(),
                s.patterns().stream().filter(p -> hasItem(p.item())).toList(),
                s.fluids());
    }

    private static String resolveItemText(String ref) {
        if (ref == null || ref.isEmpty()) {
            return null;
        }
        return com.itmecasey.primamateria.recipe.ItemRef.CODEC
                .parse(com.mojang.serialization.JsonOps.INSTANCE, new com.google.gson.JsonPrimitive(ref))
                .result()
                .map(com.itmecasey.primamateria.recipe.ItemRef::resolveText)
                .orElse(null);
    }

    private static boolean hasItem(String ref) {
        return resolveItemText(ref) != null;
    }

    private static boolean hasFluid(String id) {
        if (id == null || id.isEmpty()) {
            return false;
        }
        if (com.itmecasey.primamateria.fluid.FluidLook.isCustom(id)) {
            return true;
        }
        Identifier fid = Identifier.tryParse(id);
        return fid != null && net.minecraft.core.registries.BuiltInRegistries.FLUID.containsKey(fid);
    }

    private static void add(Map<String, List<Map.Entry<String, Map<String, Object>>>> data, String family, Map<Identifier, JsonObject> files) {
        if (files == null) {
            return;
        }
        List<Map.Entry<String, Map<String, Object>>> list = new ArrayList<>();
        for (Map.Entry<Identifier, JsonObject> e : files.entrySet()) {
            Map<String, Object> m = plain(e.getValue());
            Object state = m.get("state");
            if (state instanceof Map<?, ?> sm) {
                StringBuilder sb = new StringBuilder();
                for (Map.Entry<?, ?> s : sm.entrySet()) {
                    if (sb.length() > 0) {
                        sb.append(',');
                    }
                    sb.append(s.getKey()).append('=').append(s.getValue());
                }
                m.put("state", sb.toString());
            }
            list.add(Map.entry(e.getKey().toString(), m));
        }
        data.put(family, list);
    }

    /** JSON to plain maps, lists, numbers (as doubles), booleans and text. An ingredient list shows its first entry. */
    static Map<String, Object> plain(JsonObject o) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> e : o.entrySet()) {
            Object v = value(e.getValue());
            if ("input".equals(e.getKey()) && v instanceof List<?> l && !l.isEmpty()) {
                v = l.get(0);
            }
            out.put(e.getKey(), v);
        }
        return out;
    }

    private static Object value(JsonElement e) {
        if (e.isJsonObject()) {
            return plain(e.getAsJsonObject());
        }
        if (e.isJsonArray()) {
            List<Object> l = new ArrayList<>();
            JsonArray a = e.getAsJsonArray();
            for (JsonElement x : a) {
                l.add(value(x));
            }
            return l;
        }
        if (e.isJsonNull()) {
            return null;
        }
        JsonPrimitive p = e.getAsJsonPrimitive();
        if (p.isBoolean()) {
            return p.getAsBoolean();
        }
        if (p.isNumber()) {
            return p.getAsDouble();
        }
        return p.getAsString();
    }
}
