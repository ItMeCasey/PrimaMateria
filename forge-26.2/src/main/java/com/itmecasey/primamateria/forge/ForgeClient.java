package com.itmecasey.primamateria.forge;

import com.itmecasey.primamateria.ModAnim;
import com.itmecasey.primamateria.client.PrimaClient;
import com.itmecasey.primamateria.client.SiftParticles;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

/** Client-only setup: delegates config screen and block entity renderers to {@link PrimaClient}, plus particles, tints and disconnect cleanup. */
final class ForgeClient {
    private ForgeClient() {
    }

    static void install(FMLJavaModLoadingContext context) {
        PrimaClient.install();
        com.itmecasey.primamateria.client.SieveModels.partCollector = (model, state, random, parts) -> model.collectParts(random, parts, net.minecraftforge.client.model.data.ModelData.EMPTY);
        RegisterParticleProvidersEvent.BUS.addListener(ForgeClient::particles);
    }

    private static void particles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(ModAnim.particle("fines"), sprites -> (o, level, x, y, z, xa, ya, za, random) -> SiftParticles.fines(level, x, y, z, sprites));
        event.registerSpriteSet(ModAnim.particle("pour"), sprites -> (o, level, x, y, z, xa, ya, za, random) -> SiftParticles.pour(level, x, y, z, sprites));
        event.registerSpriteSet(ModAnim.particle("sift_dust"), sprites -> (o, level, x, y, z, xa, ya, za, random) -> SiftParticles.dust(level, x, y, z, sprites));
    }
}
