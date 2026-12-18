package com.itmecasey.primamateria.fabric;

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
import net.fabricmc.api.ModInitializer;
// core-bypass: BarelyCoreEvents does not wrap SYNC_DATA_PACK_CONTENTS
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.PackType;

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
        BarelyCoreEvents.serverStarted(StartIslandPlacer::onServerStarted);
        // core-bypass: BarelyCoreEvents does not wrap server datapack reload listeners
        ResourceLoader.get(PackType.SERVER_DATA).registerReloadListener(ModContent.id("data"), new PrimaReload());
        // core-bypass: BarelyCoreEvents does not wrap datapack sync
        ServerLifecycleEvents.SYNC_DATA_PACK_CONTENTS.register((player, joined) -> LookupPayload.sendTo(player));
        // core-bypass: BarelyCoreEvents does not wrap block break interception
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> {
            if (player instanceof ServerPlayer sp && level instanceof ServerLevel sl && HammerLogic.onBreak(sp, sl, pos, state)) {
                return false;
            }
            return true;
        });
        Dev.call("com.itmecasey.primamateria.fabric.dev.FabricDev", "install");
    }
}
