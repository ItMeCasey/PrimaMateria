package com.itmecasey.primamateria.neoforge;

import com.itmecasey.primamateria.ModAnim;
import com.itmecasey.primamateria.PrimaMateria;
import com.itmecasey.primamateria.client.PrimaClient;
import com.itmecasey.primamateria.client.SiftParticles;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;

/** Client-only setup: delegates config screen and block entity renderers to {@link PrimaClient}, plus particles, tints and disconnect cleanup. */
// core-bypass: BarelyCoreEvents does not wrap client disconnect, block tint or particle provider events
@EventBusSubscriber(modid = PrimaMateria.MODID, value = Dist.CLIENT)
public final class NeoForgeClient {
    private NeoForgeClient() {
    }

    /** Registers the shared Barely Core config screen and block entity renderers. */
    public static void install() {
        PrimaClient.install();
    }

    /** The recipe lookup a dedicated server sent is dropped when the player leaves it. */
    // core-bypass: BarelyCoreEvents does not wrap client network LoggingOut
    @SubscribeEvent
    public static void loggedOut(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
        com.itmecasey.primamateria.data.LookupSync.onDisconnect();
    }

    // core-bypass: BarelyCoreClient does not wrap RegisterColorHandlersEvent.BlockTintSources
    @SubscribeEvent
    public static void tints(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.BlockTintSources event) {
        event.register(java.util.List.of(new com.itmecasey.primamateria.client.FillTint()), com.itmecasey.primamateria.ModContent.block(com.itmecasey.primamateria.Ids.SIEVE));
    }

    // core-bypass: BarelyCoreClient does not wrap RegisterParticleProvidersEvent
    @SubscribeEvent
    public static void particles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(ModAnim.particle("fines"), sprites -> (o, level, x, y, z, xa, ya, za, random) -> SiftParticles.fines(level, x, y, z, sprites));
        event.registerSpriteSet(ModAnim.particle("pour"), sprites -> (o, level, x, y, z, xa, ya, za, random) -> SiftParticles.pour(level, x, y, z, sprites));
        event.registerSpriteSet(ModAnim.particle("sift_dust"), sprites -> (o, level, x, y, z, xa, ya, za, random) -> SiftParticles.dust(level, x, y, z, sprites));
    }
}
