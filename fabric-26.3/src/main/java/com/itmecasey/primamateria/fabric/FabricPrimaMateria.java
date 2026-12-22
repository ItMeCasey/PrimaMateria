package com.itmecasey.primamateria.fabric;

import com.itmecasey.barelycore.api.event.BarelyCoreEvents;
import com.itmecasey.primamateria.Dev;
import com.itmecasey.primamateria.ModContent;
import com.itmecasey.primamateria.PrimaConfig;
import com.itmecasey.primamateria.PrimaMateria;
import com.itmecasey.primamateria.PrimaEvents;
import com.itmecasey.primamateria.PrimaStorages;
import com.itmecasey.primamateria.data.LookupPayload;
import net.fabricmc.api.ModInitializer;
// core-bypass: BarelyCoreEvents does not wrap SYNC_DATA_PACK_CONTENTS
import net.fabricmc.loader.api.FabricLoader;

/** Fabric entry point. Delegates registration, config, networking, storages and serverStart to Barely Core. */
public final class FabricPrimaMateria implements ModInitializer {
    @Override
    public void onInitialize() {
        var configDir = FabricLoader.getInstance().getConfigDir();
        String version = FabricLoader.getInstance().getModContainer(PrimaMateria.MODID)
                .map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("2026.12.1");
        PrimaMateria.init(() -> configDir);
        PrimaConfig.register(configDir, version);
        ModContent.registerAll();
        PrimaStorages.register();
        LookupPayload.register();
        com.itmecasey.primamateria.fluid.FluidDispense.register(new net.minecraft.core.dispenser.DefaultDispenseItemBehavior() {
            private final net.minecraft.core.dispenser.DefaultDispenseItemBehavior fallback = new net.minecraft.core.dispenser.DefaultDispenseItemBehavior();

            @Override
            public net.minecraft.world.item.ItemStack execute(net.minecraft.core.dispenser.BlockSource source,
                                                              net.minecraft.world.item.ItemStack stack) {
                net.minecraft.world.item.DispensibleContainerItem item = (net.minecraft.world.item.DispensibleContainerItem) stack.getItem();
                net.minecraft.core.BlockPos target = source.pos().relative(source.state().getValue(net.minecraft.world.level.block.DispenserBlock.FACING));
                net.minecraft.world.level.Level level = source.level();
                if (item.emptyContents(null, level, target, null)) {
                    item.checkExtraContent(null, level, stack, target);
                    return this.consumeWithRemainder(source, stack, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BUCKET));
                }
                return this.fallback.dispense(source, stack);
            }
        });
        PrimaEvents.register();
        Dev.call("com.itmecasey.primamateria.fabric.dev.FabricDev", "install");
    }
}
