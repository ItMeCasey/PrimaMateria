package com.itmecasey.primamateria.fluid;

import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
// core-bypass: custom LiquidBlock wrapper for molten/brine fluids with custom FluidType physics
import net.minecraft.world.level.material.FlowingFluid;

/** The liquid block of one of our fluids. Vanilla's own liquid block does everything; this only makes its constructor reachable. */
public class PrimaLiquidBlock extends LiquidBlock {
    // core-bypass: custom LiquidBlock wrapper for molten/brine fluids with custom FluidType physics
    public PrimaLiquidBlock(FlowingFluid fluid, BlockBehaviour.Properties properties) {
        super(fluid, properties);
    }
}
