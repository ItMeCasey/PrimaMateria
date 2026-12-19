package com.itmecasey.primamateria.neoforge;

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
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddServerReloadListenersEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;

/** NeoForge entry point. Delegates registration, config, networking, storages and serverStart to Barely Core. */
@Mod(PrimaMateria.MODID)
public final class NeoForgePrimaMateria {
    public NeoForgePrimaMateria(IEventBus modBus, net.neoforged.fml.ModContainer container) {
        PrimaMateria.init(FMLPaths.CONFIGDIR::get);
        PrimaConfig.register(FMLPaths.CONFIGDIR.get(), container.getModInfo().getVersion().toString());
        NeoForgeFluids.registerTypes();
        ModContent.registerAll();
        PrimaStorages.register();
        LookupPayload.register();
        BarelyCoreEvents.serverStarted(StartIslandPlacer::onServerStarted);
        if (net.neoforged.fml.loading.FMLEnvironment.getDist().isClient()) {
            NeoForgeClient.install();
        }
        modBus.addListener((net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent e) -> e.enqueueWork(() -> com.itmecasey.primamateria.fluid.FluidDispense.register(net.neoforged.neoforge.transfer.fluid.DispenseFluidContainer.getInstance())));
        // core-bypass: BarelyCoreEvents does not wrap server datapack reload listeners
        NeoForge.EVENT_BUS.addListener((AddServerReloadListenersEvent e) -> e.addListener(ModContent.id("data"), new PrimaReload()));
        // players of a dedicated server get the recipe lookup when they join and after every reload, before tags and recipes
        // core-bypass: BarelyCoreEvents does not wrap OnDatapackSyncEvent
        NeoForge.EVENT_BUS.addListener((OnDatapackSyncEvent e) -> {
            for (ServerPlayer player : e.getRelevantPlayers().toList()) {
                LookupPayload.sendTo(player);
            }
        });
        // A hammer crushes the block it breaks: HammerLogic does the work and the original break is canceled.
        // core-bypass: BarelyCoreEvents does not wrap BreakBlockEvent
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOW, (BreakBlockEvent e) -> {
            if (e.getPlayer() instanceof ServerPlayer player && e.getLevel() instanceof ServerLevel level
                    && HammerLogic.onBreak(player, level, e.getPos(), e.getState())) {
                e.setCanceled(true);
            }
        });
        Dev.call("com.itmecasey.primamateria.neoforge.dev.NeoForgeDev", "install", modBus);
    }
}
