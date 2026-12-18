package com.itmecasey.primamateria.fabric;

import com.itmecasey.primamateria.Ids;
import com.itmecasey.primamateria.ModAnim;
import com.itmecasey.primamateria.ModContent;
import com.itmecasey.primamateria.client.PrimaClient;
import com.itmecasey.primamateria.client.SiftParticles;
import com.itmecasey.primamateria.data.LookupSync;
import com.itmecasey.primamateria.fluid.ModFluids;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderingRegistry;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.resources.model.sprite.Material;

/** Fabric client entry point: delegates config screen and block entity renderers to {@link PrimaClient}. */
public final class FabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        PrimaClient.install();
        // core-bypass: BarelyCoreEvents does not wrap client disconnect
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> LookupSync.onDisconnect());
        // core-bypass: BarelyCoreClient does not wrap ParticleProviderRegistry
        ParticleProviderRegistry.getInstance().register(ModAnim.particle("fines"),
                sprites -> (o, level, x, y, z, xa, ya, za, random) -> SiftParticles.fines(level, x, y, z, sprites));
        ParticleProviderRegistry.getInstance().register(ModAnim.particle("pour"),
                sprites -> (o, level, x, y, z, xa, ya, za, random) -> SiftParticles.pour(level, x, y, z, sprites));
        ParticleProviderRegistry.getInstance().register(ModAnim.particle("sift_dust"),
                sprites -> (o, level, x, y, z, xa, ya, za, random) -> SiftParticles.dust(level, x, y, z, sprites));
        // core-bypass: FluidRenderingRegistry for custom animated fluid textures
        for (String id : Ids.FLUIDS) {
            Material still = new Material(ModContent.id("block/" + id + "_still"));
            Material flowing = new Material(ModContent.id("block/" + id + "_flow"));
            Material overlay = ModFluids.isMolten(id) ? null : new Material(ModContent.id("block/" + id + "_overlay"));
            FluidModel.Unbaked model = new FluidModel.Unbaked(still, flowing, overlay, (state) -> 0xFFFFFFFF);
            FluidRenderingRegistry.register(ModFluids.source(id), model);
            FluidRenderingRegistry.register(ModFluids.flowing(id), model);
        }
    }
}
