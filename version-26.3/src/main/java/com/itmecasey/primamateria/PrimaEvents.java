package com.itmecasey.primamateria;

import com.itmecasey.barelycore.api.event.BarelyCoreEvents;
import com.itmecasey.primamateria.hammer.HammerLogic;
import com.itmecasey.primamateria.data.LookupPayload;
import com.itmecasey.primamateria.data.PrimaReload;
import com.itmecasey.primamateria.machine.MachineClicks;
import com.itmecasey.primamateria.world.StartIslandPlacer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** Everything the mod listens to on every loader, through Barely Core. */
public final class PrimaEvents {
    private PrimaEvents() {
    }

    public static void register() {
        MachineClicks.register();
        BarelyCoreEvents.serverStarted(StartIslandPlacer::onServerStarted);
        BarelyCoreEvents.reloadListener(ModContent.id("data"), new PrimaReload());
        // players of a dedicated server get the recipe lookup when they join and after every reload, before tags and recipes
        BarelyCoreEvents.datapackSync(LookupPayload::sendTo);
        // A hammer crushes the block it breaks: HammerLogic does the work and the original break is canceled (true cancels).
        // Late, so claim mods have had their say.
        BarelyCoreEvents.blockBreakLate((level, player, pos, state) -> level instanceof ServerLevel server
                && player instanceof ServerPlayer breaker && HammerLogic.onBreak(breaker, server, pos, state));
    }
}
