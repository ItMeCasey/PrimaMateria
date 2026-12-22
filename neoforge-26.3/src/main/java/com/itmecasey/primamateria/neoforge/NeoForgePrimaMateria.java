package com.itmecasey.primamateria.neoforge;

import com.itmecasey.primamateria.Dev;
import com.itmecasey.primamateria.ModContent;
import com.itmecasey.primamateria.PrimaConfig;
import com.itmecasey.primamateria.PrimaMateria;
import com.itmecasey.primamateria.PrimaEvents;
import com.itmecasey.primamateria.PrimaStorages;
import com.itmecasey.primamateria.data.LookupPayload;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;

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
        PrimaEvents.register();
        if (net.neoforged.fml.loading.FMLEnvironment.getDist().isClient()) {
            NeoForgeClient.install();
        }
        modBus.addListener((net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent e) -> e.enqueueWork(() -> com.itmecasey.primamateria.fluid.FluidDispense.register(net.neoforged.neoforge.transfer.fluid.DispenseFluidContainer.getInstance())));
        Dev.call("com.itmecasey.primamateria.neoforge.dev.NeoForgeDev", "install", modBus);
    }
}
