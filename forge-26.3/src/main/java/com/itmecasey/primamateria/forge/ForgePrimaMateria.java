package com.itmecasey.primamateria.forge;

import com.itmecasey.barelycore.api.event.BarelyCoreEvents;
import com.itmecasey.primamateria.Dev;
import com.itmecasey.primamateria.ModContent;
import com.itmecasey.primamateria.PrimaConfig;
import com.itmecasey.primamateria.PrimaMateria;
import com.itmecasey.primamateria.PrimaStorages;
import com.itmecasey.primamateria.data.LookupPayload;
import com.itmecasey.primamateria.data.PrimaReload;
import com.itmecasey.primamateria.hammer.HammerLogic;
import com.itmecasey.primamateria.world.StartIslandPlacer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLPaths;

/** Forge entry point. Delegates registration, config, networking, storages and serverStart to Barely Core. */
@Mod(PrimaMateria.MODID)
public final class ForgePrimaMateria {
    public ForgePrimaMateria(FMLJavaModLoadingContext context) {
        PrimaMateria.init(FMLPaths.CONFIGDIR::get);
        PrimaConfig.register(FMLPaths.CONFIGDIR.get(), context.getContainer().getModInfo().getVersion().toString());
        ForgeFluids.registerTypes();
        ModContent.registerAll();
        PrimaStorages.register();
        LookupPayload.register();
        BarelyCoreEvents.serverStarted(StartIslandPlacer::onServerStarted);
        net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent.getBus(context.getModBusGroup())
                .addListener((net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent e) -> e.enqueueWork(ForgePrimaMateria::registerDispensers));
        if (net.minecraftforge.fml.loading.FMLEnvironment.dist.isClient()) {
            ForgeClient.install(context);
            ForgeFluidClient.install();
        }
        // players of a dedicated server get the recipe lookup when they join and after every reload, before tags and recipes
        OnDatapackSyncEvent.BUS.addListener((OnDatapackSyncEvent e) -> {
            for (ServerPlayer player : e.getPlayers()) {
                LookupPayload.sendTo(player);
            }
        });
        AddReloadListenerEvent.BUS.addListener((AddReloadListenerEvent e) -> e.addListener(new PrimaReload()));
        // A hammer crushes the block it breaks: HammerLogic does the work and the original break is canceled (true cancels).
        BlockEvent.BreakEvent.BUS.addListener(net.minecraftforge.eventbus.api.listener.Priority.LOW, (BlockEvent.BreakEvent e) ->
                e.getPlayer() instanceof ServerPlayer player && e.getLevel() instanceof ServerLevel level
                        && HammerLogic.onBreak(player, level, e.getPos(), e.getState()));
        Dev.call("com.itmecasey.primamateria.forge.dev.ForgeDev", "install", context);
    }

    /**
     * Forge's {@code DispenseFluidContainer} is the loader's dispenser behavior for fluid containers, but it finds the container's
     * fluid through {@code FluidUtil.getFluidHandler(ItemStack)}, which this Forge build stubs out ("TEMP FIX"), and then swallows
     * the bucket. So on Forge the dispensers use the game's own bucket behavior, which it registers for every bucket.
     */
    private static void registerDispensers() {
        net.minecraft.core.dispenser.DispenseItemBehavior game = net.minecraft.world.level.block.DispenserBlock.DISPENSER_REGISTRY.get(net.minecraft.world.item.Items.LAVA_BUCKET);
        if (game != null) {
            com.itmecasey.primamateria.fluid.FluidDispense.register(game);
        }
    }
}
