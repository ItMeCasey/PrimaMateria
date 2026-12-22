package com.itmecasey.primamateria.client;

import com.itmecasey.barelycore.api.client.BarelyCoreClient;
import com.itmecasey.primamateria.Ids;
import com.itmecasey.primamateria.ModAnim;
import com.itmecasey.primamateria.ModContent;
import com.itmecasey.primamateria.blockentity.AutoHammerBlockEntity;
import com.itmecasey.primamateria.blockentity.BarrelBlockEntity;
import com.itmecasey.primamateria.blockentity.CastingTrayBlockEntity;
import com.itmecasey.primamateria.blockentity.CrucibleBlockEntity;
import com.itmecasey.primamateria.blockentity.DriveBlockEntity;
import com.itmecasey.primamateria.blockentity.MachinePreviewBlockEntity;
import com.itmecasey.primamateria.blockentity.SieveBlockEntity;
import com.itmecasey.primamateria.blockentity.SievePreviewBlockEntity;

/** Shared client registration via {@link BarelyCoreClient}: config screen and block entity renderers. */
public final class PrimaClient {
    private PrimaClient() {
    }

    public static void install() {
        BarelyCoreClient.configScreen(Ids.MODID);
        // the recipe lookup a dedicated server sent is dropped when the player leaves it
        BarelyCoreClient.clientLeave(com.itmecasey.primamateria.data.LookupSync::onDisconnect);
        BarelyCoreClient.blockTint(new FillTint(), () -> ModContent.block(Ids.SIEVE));
        BarelyCoreClient.blockEntityRenderer(() -> ModAnim.SIEVE_PREVIEW, SieveRenderer<SievePreviewBlockEntity>::new);
        BarelyCoreClient.blockEntityRenderer(() -> ModContent.SIEVE_BE, SieveRenderer<SieveBlockEntity>::new);
        BarelyCoreClient.blockEntityRenderer(() -> ModContent.BARREL_BE, MachineRenderer<BarrelBlockEntity>::new);
        BarelyCoreClient.blockEntityRenderer(() -> ModContent.CRUCIBLE_BE, MachineRenderer<CrucibleBlockEntity>::new);
        BarelyCoreClient.blockEntityRenderer(() -> ModContent.TRAY_BE, MachineRenderer<CastingTrayBlockEntity>::new);
        BarelyCoreClient.blockEntityRenderer(() -> ModContent.WINDUP_DRIVE_BE, MachineRenderer<DriveBlockEntity>::new);
        BarelyCoreClient.blockEntityRenderer(() -> ModContent.FURNACE_DRIVE_BE, MachineRenderer<DriveBlockEntity>::new);
        BarelyCoreClient.blockEntityRenderer(() -> ModContent.POWERED_DRIVE_BE, MachineRenderer<DriveBlockEntity>::new);
        BarelyCoreClient.blockEntityRenderer(() -> ModContent.AUTO_HAMMER_BE, MachineRenderer<AutoHammerBlockEntity>::new);
        BarelyCoreClient.blockEntityRenderer(() -> ModAnim.MACHINE_PREVIEW, MachineRenderer<MachinePreviewBlockEntity>::new);
        BarrelBlockEntity.onClientRemove = MachineOverlays::remove;
        CrucibleBlockEntity.onClientRemove = MachineOverlays::remove;
    }
}
