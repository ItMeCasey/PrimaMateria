package com.itmecasey.primamateria;

import com.itmecasey.barelycore.api.compat.BarelyCoreEnergyStorage;
import com.itmecasey.barelycore.api.compat.BarelyCoreFluidStack;
import com.itmecasey.barelycore.api.compat.BarelyCoreFluidStorage;
import com.itmecasey.barelycore.api.storage.BarelyCoreEnergyCapabilities;
import com.itmecasey.barelycore.api.storage.BarelyCoreStorages;
import com.itmecasey.primamateria.blockentity.DriveBlockEntity;
import com.itmecasey.primamateria.fluid.FluidIds;
import com.itmecasey.primamateria.fluid.FluidTanks;
import com.itmecasey.primamateria.fluid.MachineTank;
import com.itmecasey.primamateria.view.DriveKind;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluid;

/** Exposes fluid and energy storage capabilities on Prima Materia block entities through {@link BarelyCoreStorages}. */
public final class PrimaStorages {
    private PrimaStorages() {
    }

    public static void register() {
        // Item inventories: the machines are ordinary (Worldly)Containers; offering them as item storage lets SMWTI, pipes and\n        // other mods see the buffers, the fuel slot and the results the same way they see any inventory.\n        BarelyCoreStorages.exposeItems(() -> ModContent.BARREL_BE, (be, side) -> be);\n        BarelyCoreStorages.exposeItems(() -> ModContent.CRUCIBLE_BE, (be, side) -> be);\n        BarelyCoreStorages.exposeItems(() -> ModContent.TRAY_BE, (be, side) -> be);\n        BarelyCoreStorages.exposeItems(() -> ModContent.SIEVE_BE, (be, side) -> be);\n        BarelyCoreStorages.exposeItems(() -> ModContent.AUTO_HAMMER_BE, (be, side) -> be);\n        BarelyCoreStorages.exposeItems(() -> ModContent.WINDUP_DRIVE_BE, (be, side) -> be);\n        BarelyCoreStorages.exposeItems(() -> ModContent.FURNACE_DRIVE_BE, (be, side) -> be);\n        BarelyCoreStorages.exposeItems(() -> ModContent.POWERED_DRIVE_BE, (be, side) -> be);\n        BarelyCoreStorages.exposeFluidStorage(() -> ModContent.BARREL_BE, (be, side) -> fluidOf(be));
        BarelyCoreStorages.exposeFluidStorage(() -> ModContent.CRUCIBLE_BE, (be, side) -> fluidOf(be));
        BarelyCoreStorages.exposeFluidStorage(() -> ModContent.TRAY_BE, (be, side) -> fluidOf(be));
        BarelyCoreStorages.exposeEnergyStorage(() -> ModContent.POWERED_DRIVE_BE,
                (be, side) -> be.kind() == DriveKind.POWERED ? new DriveEnergy(be) : null);
    }

    private static BarelyCoreFluidStorage fluidOf(BlockEntity be) {
        MachineTank tank = FluidTanks.of(be);
        return tank == null ? null : new MachineFluidStorage(be, tank);
    }

    /** Adapts a {@link MachineTank} to {@link BarelyCoreFluidStorage} and reports executed changes via {@link FluidTanks#changed}. */
    private record MachineFluidStorage(BlockEntity be, MachineTank tank) implements BarelyCoreFluidStorage {
        @Override
        public int size() {
            return 1;
        }

        @Override
        public int capacity(int index) {
            return index == 0 ? tank.capacity(tank.fluid()) : -1;
        }

        @Override
        public BarelyCoreFluidStack getStack(int index) {
            if (index != 0 || tank.amount() <= 0) {
                return BarelyCoreFluidStack.EMPTY;
            }
            Fluid fluid = FluidIds.fluidOf(tank.fluid()).orElse(null);
            return fluid == null ? BarelyCoreFluidStack.EMPTY : new BarelyCoreFluidStack(fluid, tank.amount());
        }

        @Override
        public int insert(BarelyCoreFluidStack stack, boolean simulate) {
            if (stack.isEmpty()) {
                return 0;
            }
            String id = FluidIds.idOf(stack.fluid());
            int accepted = tank.insert(id, stack.amount(), true);
            if (accepted > 0 && !simulate) {
                accepted = tank.insert(id, accepted, false);
                FluidTanks.changed(be);
            }
            return accepted;
        }

        @Override
        public BarelyCoreFluidStack extract(int index, int amount, boolean simulate) {
            if (index != 0 || amount <= 0) {
                return BarelyCoreFluidStack.EMPTY;
            }
            String held = tank.fluid();
            int taken = tank.extract(held, amount, true);
            if (taken <= 0) {
                return BarelyCoreFluidStack.EMPTY;
            }
            if (!simulate) {
                taken = tank.extract(held, taken, false);
                FluidTanks.changed(be);
            }
            Fluid fluid = FluidIds.fluidOf(held).orElse(null);
            return fluid == null || taken <= 0 ? BarelyCoreFluidStack.EMPTY : new BarelyCoreFluidStack(fluid, taken);
        }
    }

    /** The powered drive's energy as other mods see it: receive-only, never drained. */
    private record DriveEnergy(DriveBlockEntity be) implements BarelyCoreEnergyStorage, BarelyCoreEnergyCapabilities {
        @Override
        public int amount() {
            return be.state().energy();
        }

        @Override
        public int capacity() {
            return be.state().capacity();
        }

        @Override
        public int insert(int amount, boolean simulate) {
            return be.receiveEnergy(amount, simulate);
        }

        @Override
        public int extract(int amount, boolean simulate) {
            return 0;
        }

        @Override
        public boolean canExtract() {
            return false;
        }
    }
}
