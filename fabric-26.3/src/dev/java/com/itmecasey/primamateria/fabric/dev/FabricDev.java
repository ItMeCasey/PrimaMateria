package com.itmecasey.primamateria.fabric.dev;

import com.itmecasey.barelycore.api.event.BarelyCoreEvents;
import com.itmecasey.primamateria.dev.SelfTest;

/** Development hooks for Fabric 26.3: runs the shared headless server self test when requested. */
public final class FabricDev {
    private FabricDev() {
    }

    public static void install() {
        if (SelfTest.requested()) {
            BarelyCoreEvents.serverStarted(SelfTest::run);
        }
    }
}
