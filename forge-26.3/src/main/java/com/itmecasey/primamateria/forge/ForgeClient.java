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
        RegisterParticleProvidersEvent.BUS.addListener(ForgeClient::particles);
        // the recipe lookup a dedicated server sent is dropped when the player leaves it
        net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut.BUS.addListener(
                (net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut e) -> com.itmecasey.primamateria.data.LookupSync.onDisconnect());
        net.minecraftforge.client.event.RegisterColorHandlersEvent.Block.BUS.addListener(ForgeClient::tints);
    }

    private static void tints(net.minecraftforge.client.event.RegisterColorHandlersEvent.Block event) {
        event.register(java.util.List.of(new com.itmecasey.primamateria.client.FillTint()), com.itmecasey.primamateria.ModContent.block(com.itmecasey.primamateria.Ids.SIEVE));
    }

    private static void particles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(ModAnim.particle("fines"), sprites -> (o, level, x, y, z, xa, ya, za, random) -> SiftParticles.fines(level, x, y, z, sprites));
        event.registerSpriteSet(ModAnim.particle("pour"), sprites -> (o, level, x, y, z, xa, ya, za, random) -> SiftParticles.pour(level, x, y, z, sprites));
        event.registerSpriteSet(ModAnim.particle("sift_dust"), sprites -> (o, level, x, y, z, xa, ya, za, random) -> SiftParticles.dust(level, x, y, z, sprites));
    }
}
