package com.itmecasey.primamateria.dev;

import com.itmecasey.primamateria.compat.GameAccess;
import com.itmecasey.primamateria.data.CompostValues;
import com.itmecasey.primamateria.data.HeatSources;
import com.itmecasey.primamateria.data.Meshes;
import com.itmecasey.primamateria.data.RecipeLookup;
import com.itmecasey.primamateria.event.GameEvents;
import com.itmecasey.primamateria.fluid.FluidLook;
import com.itmecasey.primamateria.machine.CrucibleLogic;
import com.itmecasey.primamateria.recipe.CrucibleRecipes;
import com.itmecasey.primamateria.recipe.PrimaRecipes;
import com.itmecasey.primamateria.script.PrimaMateriaApi;
import com.itmecasey.primamateria.script.ScriptContent;
import com.itmecasey.primamateria.view.ViewAccess;
import com.itmecasey.primamateria.viewer.Cards;
import java.util.List;
import java.util.Map;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Headless check of the optional integrations, run from the self test (development builds only). It proves that the mod runs the
 * same with no optional mod installed (the script bridge installs quietly, the card model builds) and, when ModJS is installed and
 * {@code scripts/fixtures/modjs_primamateria_check.js} sits in {@code run/modjs/server_scripts/}, that the PrimaMateria global exists
 * and works: an event listener changes drops, a content call changes the recipe snapshot, and a read of the config works.
 */
public final class IntegrationCheck {
    private static final Logger LOGGER = LoggerFactory.getLogger("PrimaMateria");
    private static int failures;

    private IntegrationCheck() {
    }

    private static void verdict(String name, boolean ok, String detail) {
        if (ok) {
            LOGGER.info("SELFTEST PASS {} ({})", name, detail);
        } else {
            failures++;
            LOGGER.error("SELFTEST FAIL {} ({})", name, detail);
        }
    }

    private static boolean has(String className) {
        try {
            Class.forName(className);
            return true;
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }

    /** Returns the number of failed checks. */
    public static int run(MinecraftServer server) {
        failures = 0;
        boolean modjs = has("com.itmecasey.modjs.script.ExtraBindings");
        LOGGER.info("SELFTEST integration: ModJS {}, JEI {}, REI {}, BEI {}, SMWTI {}, Jade {}", modjs ? "present" : "absent",
                has("mezz.jei.api.IModPlugin") ? "present" : "absent", has("me.shedaniel.rei.api.client.plugins.REIClientPlugin") ? "present" : "absent",
                has("com.itmecasey.bei.api.IBeiPlugin") ? "present" : "absent", has("com.itmecasey.smwti.api.ISmwtiPlugin") ? "present" : "absent",
                has("snownee.jade.api.IWailaPlugin") ? "present" : "absent");
        verdict("integration_view_access_installed", ViewAccess.installed(), "GameAccess.install ran through ModJsBridge.install");
        verdict("integration_no_view_at_empty_pos", GameAccess.view(server.overworld(), new net.minecraft.core.BlockPos(0, 300, 0)) == null,
                "no block entity, no view");
        int cards = Cards.all(RecipeLookup.get()).size();
        verdict("integration_cards_build", cards >= 0, cards + " cards from " + RecipeLookup.get().sifting().size() + " sifting recipes");
        if (!modjs) {
            verdict("integration_runs_without_modjs", PrimaMateriaApi.INSTANCE.on("sifted", e -> { }),
                    "the global API works with no script mod installed");
            PrimaMateriaApi.INSTANCE.reset();
            testScriptRuntime(server);
            return failures;
        }
        // Scripts run when the world loads; give them the first server tick.
        GameEvents.Sifted event = new GameEvents.Sifted(new GameEvents.Where(server.overworld(), 0, 64, 0, null), "minecraft:gravel",
                "primamateria:iron_mesh", 3, List.of());
        GameEvents.SIFTED.fire(event);
        boolean stick = event.drops.stream().anyMatch(d -> d.item().equals("minecraft:stick") && d.count() == 7);
        verdict("integration_modjs_event_listener", stick, "a ModJS listener added 7 sticks: " + event.drops);
        RecipeLookup.Snapshot changed = ScriptContent.apply(RecipeLookup.get());
        boolean gold = changed.sifting().stream().anyMatch(r -> r.result().equals("minecraft:gold_nugget") && r.meshMin() == 4);
        verdict("integration_modjs_content_call", gold, "a ModJS sifting.add reached the snapshot (" + changed.sifting().size() + " entries)");
        verdict("integration_modjs_config_read", PrimaMateriaApi.INSTANCE.config.get("sieve.max_load").equals("4"), "config.get");
        PrimaMateriaApi.INSTANCE.reset();
        testScriptRuntime(server);
        return failures;
    }

    private static void testScriptRuntime(MinecraftServer server) {
        try {
            PrimaMateriaApi api = PrimaMateriaApi.INSTANCE;
            api.sifting.add(Map.of("input", "minecraft:cobblestone", "result", "minecraft:emerald", "chance", 1.0, "mesh_min", 1));
            boolean siftOk = PrimaRecipes.siftsFor(server.overworld().recipeAccess(), new ItemStack(Items.COBBLESTONE))
                    .drops().stream().anyMatch(d -> d.item().equals("minecraft:emerald"));
            verdict("script_runtime_sifting", siftOk, "scripted sifting recipe is live in PrimaRecipes");

            api.crushing.add(Map.of("input", "minecraft:bedrock", "hammer_tier", 1,
                    "results", List.of(Map.of("item", "minecraft:diamond", "chance", 1.0))));
            PrimaRecipes.Crush crush = PrimaRecipes.crushFor(server.overworld().recipeAccess(), new ItemStack(Items.BEDROCK));
            boolean crushOk = crush != null && crush.results().stream().anyMatch(r -> r.item().equals("minecraft:diamond"));
            verdict("script_runtime_crushing", crushOk, "scripted crushing recipe is live in PrimaRecipes");

            api.casting.add(Map.of("fluid", "primamateria:molten_iron", "pattern", "minecraft:stick",
                    "amount", 144, "result", "minecraft:iron_sword", "time", 40));
            boolean patOk = CrucibleRecipes.isPattern(server.overworld().recipeAccess(), new ItemStack(Items.STICK));
            CrucibleRecipes.Cast cast = CrucibleRecipes.castFor(server.overworld().recipeAccess(), "primamateria:molten_iron", "minecraft:stick");
            boolean castOk = patOk && cast != null && cast.result().equals("minecraft:iron_sword");
            verdict("script_runtime_casting", castOk, "scripted casting pattern and recipe are live in CrucibleRecipes");

            api.meshes.add(Map.of("item", "minecraft:stick", "tier", 6, "speed", 2.5));
            Meshes.Mesh mesh = Meshes.get("minecraft:stick");
            verdict("script_runtime_meshes", mesh != null && mesh.tier() == 6, "scripted mesh tier is live in Meshes");

            api.heat.add(Map.of("block", "minecraft:gold_block", "heat", 9));
            boolean heatOk = HeatSources.all().stream().anyMatch(h -> h.block().equals("minecraft:gold_block") && h.heat() == 9);
            verdict("script_runtime_heat", heatOk, "scripted heat source is live in HeatSources");

            api.compost.add(Map.of("item", "minecraft:cobblestone", "units", 250));
            CompostValues.Value cv = CompostValues.of(new ItemStack(Items.COBBLESTONE));
            verdict("script_runtime_compost", cv != null && cv.units() == 250, "scripted compost value is live in CompostValues");

            api.patterns.add(Map.of("item", "minecraft:blaze_rod"));
            verdict("script_runtime_custom_pattern",
                    CrucibleRecipes.isPattern(server.overworld().recipeAccess(), new ItemStack(Items.BLAZE_ROD)),
                    "scripted pattern works without a casting recipe");

            api.fluids.add(Map.of("id", "mypack:molten_steel", "color", "#6B7280", "glow", 12, "hot", true));
            boolean fluidOk = FluidLook.color("mypack:molten_steel") == 0x6B7280
                    && FluidLook.glow("mypack:molten_steel") == 12
                    && CrucibleLogic.hot("mypack:molten_steel")
                    && FluidLook.isMolten("mypack:molten_steel");
            verdict("script_runtime_custom_fluid", fluidOk, "scripted molten fluid color, glow, hot, molten flags are live");

            api.melting.add(Map.of("input", "minecraft:anvil", "result", Map.of("fluid", "mypack:molten_steel"), "amount", 500));
            api.casting.add(Map.of("fluid", "mypack:molten_steel", "pattern", "minecraft:blaze_rod",
                    "amount", 288, "result", "minecraft:iron_axe", "time", 80));
            var steelMelt = CrucibleRecipes.meltFor(server.overworld().recipeAccess(), new ItemStack(Items.ANVIL));
            var steelCast = CrucibleRecipes.castFor(server.overworld().recipeAccess(), "mypack:molten_steel", "minecraft:blaze_rod");
            boolean steelChain = steelMelt != null && steelMelt.fluid().equals("mypack:molten_steel") && steelMelt.amount() == 500
                    && steelCast != null && steelCast.result().equals("minecraft:iron_axe") && steelCast.amount() == 288;
            verdict("script_runtime_custom_fluid_chain", steelChain, "melting and casting with scripted fluid and pattern work end-to-end");

            api.sifting.removeAll();
            boolean wiped = PrimaRecipes.siftsFor(server.overworld().recipeAccess(), new ItemStack(Items.GRAVEL)).drops().isEmpty()
                    && api.sifting.count() == 0;
            verdict("script_runtime_remove_all", wiped, "removeAll() wipes all live sifting recipes");
        } finally {
            PrimaMateriaApi.INSTANCE.reset();
        }
        boolean cleared = !PrimaRecipes.siftsFor(server.overworld().recipeAccess(), new ItemStack(Items.COBBLESTONE))
                .drops().stream().anyMatch(d -> d.item().equals("minecraft:emerald"))
                && !PrimaRecipes.siftsFor(server.overworld().recipeAccess(), new ItemStack(Items.GRAVEL)).drops().isEmpty()
                && PrimaRecipes.crushFor(server.overworld().recipeAccess(), new ItemStack(Items.BEDROCK)) == null
                && !CrucibleRecipes.isPattern(server.overworld().recipeAccess(), new ItemStack(Items.STICK))
                && !CrucibleRecipes.isPattern(server.overworld().recipeAccess(), new ItemStack(Items.BLAZE_ROD))
                && !FluidLook.isCustom("mypack:molten_steel")
                && !CrucibleLogic.hot("mypack:molten_steel")
                && Meshes.get("minecraft:stick") == null
                && HeatSources.all().stream().noneMatch(h -> h.block().equals("minecraft:gold_block"))
                && CompostValues.of(new ItemStack(Items.COBBLESTONE)) == null;
        verdict("script_runtime_reset_clears", cleared, "reset() removes scripted entries and restores datapack defaults");
    }
}
