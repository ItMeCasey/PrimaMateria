package com.itmecasey.primamateria.forge;

import com.itmecasey.primamateria.Dev;
import com.itmecasey.primamateria.ModContent;
import com.itmecasey.primamateria.PrimaConfig;
import com.itmecasey.primamateria.PrimaMateria;
import com.itmecasey.primamateria.PrimaEvents;
import com.itmecasey.primamateria.PrimaStorages;
import com.itmecasey.primamateria.data.LookupPayload;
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
        PrimaEvents.register();
        net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent.getBus(context.getModBusGroup())
                .addListener((net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent e) -> e.enqueueWork(ForgePrimaMateria::registerDispensers));
        if (net.minecraftforge.fml.loading.FMLEnvironment.dist.isClient()) {
            ForgeClient.install(context);
            ForgeFluidClient.install();
        }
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
