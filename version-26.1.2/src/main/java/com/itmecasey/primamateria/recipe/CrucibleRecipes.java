package com.itmecasey.primamateria.recipe;

import com.itmecasey.primamateria.ModContent;
import com.itmecasey.primamateria.crucible.CrucibleState;
import com.itmecasey.primamateria.data.RecipeLookup;
import com.itmecasey.primamateria.script.ScriptContent;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;

/** Lookup of melting, casting recipes and casting patterns, cached until the next datapack reload (see {@link PrimaRecipes#clearIndex}). */
public final class CrucibleRecipes {
    /** Extensible item tag: any mod or datapack can tag pattern items here (or simply reference them in casting recipes). */
    public static final TagKey<Item> PATTERN_TAG = TagKey.create(Registries.ITEM, ModContent.id("casting_patterns"));

    /** What a fluid + pattern casts into: the result item id, the fluid amount in mB and the cooling time in ticks and whether the pattern is used up. */
    public record Cast(String result, int amount, int time, boolean consumePattern) {
    }

    private static final Map<String, Optional<CrucibleState.Melt>> MELTS = new ConcurrentHashMap<>();
    private static final Map<String, Optional<Cast>> CASTS = new ConcurrentHashMap<>();
    private static final Map<String, Boolean> FLUID_CASTS = new ConcurrentHashMap<>();
    private static final Map<String, Boolean> RECIPE_PATTERNS = new ConcurrentHashMap<>();

    private CrucibleRecipes() {
    }

    public static void clear() {
        MELTS.clear();
        CASTS.clear();
        FLUID_CASTS.clear();
        RECIPE_PATTERNS.clear();
    }

    /** What melting one of this item gives, or null when no melting recipe matches. */
    public static CrucibleState.Melt meltFor(RecipeManager recipes, ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        String key = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        return MELTS.computeIfAbsent(key, k -> buildMelt(recipes, stack)).orElse(null);
    }

    private static Optional<CrucibleState.Melt> buildMelt(RecipeManager recipes, ItemStack stack) {
        if (ScriptContent.hasChanges("melting")) {
            for (RecipeLookup.Melting r : RecipeLookup.get().melting()) {
                if (PrimaRecipes.matchesItem(r.input(), stack)) {
                    return Optional.of(new CrucibleState.Melt(r.fluid(), r.amount()));
                }
            }
            return Optional.empty();
        }
        for (RecipeHolder<?> holder : recipes.getRecipes()) {
            if (holder.value() instanceof MeltingRecipe r && r.input().test(stack)) {
                return Optional.of(new CrucibleState.Melt(r.result().toString(), r.amount()));
            }
        }
        return Optional.empty();
    }

    /** True if {@code stack} can fit into a casting tray (registered pattern, tagged {@code primamateria:casting_patterns}, or used by any casting recipe). */
    public static boolean isPattern(RecipeManager recipes, ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        if (ScriptContent.hasChanges("patterns")) {
            for (RecipeLookup.Pattern p : RecipeLookup.get().patterns()) {
                if (PrimaRecipes.matchesItem(p.item(), stack)) {
                    return true;
                }
            }
        } else if (stack.is(PATTERN_TAG)) {
            return true;
        }
        Identifier key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return RECIPE_PATTERNS.computeIfAbsent(key.toString(), k -> {
            if (ScriptContent.hasChanges("casting")) {
                for (RecipeLookup.Casting r : RecipeLookup.get().casting()) {
                    if (r.pattern().equals(k)) {
                        return true;
                    }
                }
                return false;
            }
            for (RecipeHolder<?> holder : recipes.getRecipes()) {
                if (holder.value() instanceof CastingRecipe r && r.pattern().equals(key)) {
                    return true;
                }
            }
            return false;
        });
    }

    /** True when any loaded casting recipe uses {@code fluid} (regardless of pattern). */
    public static boolean hasAnyCast(RecipeManager recipes, String fluid) {
        if (fluid == null || fluid.isEmpty()) {
            return false;
        }
        return FLUID_CASTS.computeIfAbsent(fluid, k -> {
            if (ScriptContent.hasChanges("casting")) {
                for (RecipeLookup.Casting r : RecipeLookup.get().casting()) {
                    if (r.fluid().equals(k) && resolveRef(r.result()) != null) {
                        return true;
                    }
                }
                return false;
            }
            for (RecipeHolder<?> holder : recipes.getRecipes()) {
                if (holder.value() instanceof CastingRecipe r && r.fluid().toString().equals(k) && ItemRef.resolve(r.result()) != null) {
                    return true;
                }
            }
            return false;
        });
    }

    /** What a casting tray with {@code pattern} fitted makes of {@code fluid}, or null when no pattern/recipe matches. */
    public static Cast castFor(RecipeManager recipes, String fluid, String pattern) {
        if (fluid == null || fluid.isEmpty() || pattern == null || pattern.isEmpty()) {
            return null;
        }
        return CASTS.computeIfAbsent(fluid + "|" + pattern, k -> buildCast(recipes, fluid, pattern)).orElse(null);
    }

    private static Optional<Cast> buildCast(RecipeManager recipes, String fluid, String pattern) {
        if (ScriptContent.hasChanges("casting")) {
            for (RecipeLookup.Casting r : RecipeLookup.get().casting()) {
                if (r.fluid().equals(fluid) && r.pattern().equals(pattern)) {
                    String resolved = resolveRef(r.result());
                    if (resolved != null) {
                        return Optional.of(new Cast(resolved, r.amount(), r.time(), r.consumePattern()));
                    }
                }
            }
            return Optional.empty();
        }
        for (RecipeHolder<?> holder : recipes.getRecipes()) {
            if (holder.value() instanceof CastingRecipe r && r.fluid().toString().equals(fluid)
                    && r.pattern().toString().equals(pattern) && ItemRef.resolve(r.result()) != null) {
                return Optional.of(new Cast(ItemRef.resolveText(r.result()), r.amount(), r.time(), r.consumePattern()));
            }
        }
        return Optional.empty();
    }

    private static String resolveRef(String ref) {
        if (ref == null || ref.isEmpty()) {
            return null;
        }
        return ItemRef.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, new com.google.gson.JsonPrimitive(ref))
                .result()
                .map(ItemRef::resolveText)
                .orElse(null);
    }
}
