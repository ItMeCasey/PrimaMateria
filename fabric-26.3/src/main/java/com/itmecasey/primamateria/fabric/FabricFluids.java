package com.itmecasey.primamateria.fabric;

import com.itmecasey.primamateria.fluid.ModFluids;
import com.itmecasey.primamateria.fluid.MoltenBehavior;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.InsideBlockEffectType;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.gamerules.GameRules;
// core-bypass: molten metals require lava physics; BarelyCoreFluids is water-like only
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;

/** Fabric fluid factory using vanilla FlowingFluid subclasses for brine (water-like) and molten metals (lava-like). */
public final class FabricFluids implements ModFluids.Factory {
    @Override
    public Fluid create(String id, boolean flowing) {
        if (ModFluids.isMolten(id)) {
            return flowing ? new MoltenFlowing(id) : new MoltenSource(id);
        }
        return flowing ? new BrineFlowing(id) : new BrineSource(id);
    }

    @Override
    public net.minecraft.world.level.block.LiquidBlock liquidBlock(String id, net.minecraft.world.level.block.state.BlockBehaviour.Properties properties) {
        // core-bypass: molten fluids need lava physics and custom FluidType properties
        return new PrimaLiquidBlock((net.minecraft.world.level.material.FlowingFluid) ModFluids.source(id), properties);
    }

    @Override
    public boolean pour(net.minecraft.world.item.BucketItem bucket, net.minecraft.world.entity.LivingEntity user, net.minecraft.world.level.Level level,
            net.minecraft.core.BlockPos pos, net.minecraft.world.phys.BlockHitResult hit, net.minecraft.world.item.ItemStack held) {
        return bucket.emptyContents(user, level, pos, hit);
    }

    @Override
    public java.util.Optional<net.minecraft.sounds.SoundEvent> pickupSound(net.minecraft.world.level.block.BucketPickup pickup,
            net.minecraft.world.level.block.state.BlockState state) {
        return pickup.getPickupSound();
    }

    @Override
    public Item bucket(String id, Item.Properties properties) {
        return new BucketItem(ModFluids.source(id), properties);
    }

    // core-bypass: BarelyCoreFluids is water-like only; brine uses water gamerule conversion
    private abstract static class BaseBrine extends FlowingFluid {
        private final String id;

        BaseBrine(String id) {
            this.id = id;
        }

        @Override
        public Fluid getFlowing() {
            return ModFluids.flowing(id);
        }

        @Override
        public Fluid getSource() {
            return ModFluids.source(id);
        }

        @Override
        public Item getBucket() {
            return ModFluids.bucket(id);
        }

        @Override
        public boolean isSame(Fluid other) {
            return other == getSource() || other == getFlowing();
        }

        @Override
        protected boolean canConvertToSource(ServerLevel level) {
            return level.getGameRules().get(GameRules.WATER_SOURCE_CONVERSION);
        }

        @Override
        protected void beforeDestroyingBlock(LevelAccessor level, BlockPos pos, BlockState state) {
            Block.dropResources(state, level, pos, state.hasBlockEntity() ? level.getBlockEntity(pos) : null);
        }

        @Override
        protected int getSlopeFindDistance(LevelReader level) {
            return 4;
        }

        @Override
        protected int getDropOff(LevelReader level) {
            return 1;
        }

        @Override
        public int getTickDelay(LevelReader level) {
            return 5;
        }

        @Override
        protected float getExplosionResistance() {
            return 100.0F;
        }

        @Override
        protected boolean canBeReplacedWith(FluidState state, BlockGetter level, BlockPos pos, Fluid other, Direction direction) {
            return direction == Direction.DOWN && !other.defaultFluidState().is(FluidTags.WATER);
        }

        @Override
        protected BlockState createLegacyBlock(FluidState state) {
            return ModFluids.block(id).defaultBlockState().setValue(LiquidBlock.LEVEL, getLegacyLevel(state));
        }

        @Override
        public Optional<SoundEvent> getPickupSound() {
            return Optional.of(SoundEvents.BUCKET_FILL);
        }
    }

    private static final class BrineSource extends BaseBrine {
        BrineSource(String id) {
            super(id);
        }

        @Override
        public int getAmount(FluidState state) {
            return 8;
        }

        @Override
        public boolean isSource(FluidState state) {
            return true;
        }
    }

    private static final class BrineFlowing extends BaseBrine {
        BrineFlowing(String id) {
            super(id);
        }

        @Override
        protected void createFluidStateDefinition(StateDefinition.Builder<Fluid, FluidState> builder) {
            super.createFluidStateDefinition(builder);
            builder.add(LEVEL);
        }

        @Override
        public int getAmount(FluidState state) {
            return state.getValue(LEVEL);
        }

        @Override
        public boolean isSource(FluidState state) {
            return false;
        }
    }

    // core-bypass: molten metals require lava physics, fire spread, and burning rules
    private abstract static class BaseMolten extends FlowingFluid {
        private final String id;

        BaseMolten(String id) {
            this.id = id;
        }

        @Override
        public Fluid getFlowing() {
            return ModFluids.flowing(id);
        }

        @Override
        public Fluid getSource() {
            return ModFluids.source(id);
        }

        @Override
        public Item getBucket() {
            return ModFluids.bucket(id);
        }

        @Override
        public boolean isSame(Fluid other) {
            return other == getSource() || other == getFlowing();
        }

        @Override
        protected boolean canConvertToSource(ServerLevel level) {
            return false;
        }

        @Override
        protected void beforeDestroyingBlock(LevelAccessor level, BlockPos pos, BlockState state) {
            level.levelEvent(1501, pos, 0);
        }

        @Override
        protected int getSlopeFindDistance(LevelReader level) {
            return 2;
        }

        @Override
        protected int getDropOff(LevelReader level) {
            return 2;
        }

        @Override
        public int getTickDelay(LevelReader level) {
            return 30;
        }

        @Override
        protected float getExplosionResistance() {
            return 100.0F;
        }

        @Override
        protected BlockState createLegacyBlock(FluidState state) {
            return ModFluids.block(id).defaultBlockState().setValue(LiquidBlock.LEVEL, getLegacyLevel(state));
        }

        @Override
        public Optional<SoundEvent> getPickupSound() {
            return Optional.of(SoundEvents.BUCKET_FILL_LAVA);
        }

        @Override
        public void animateTick(Level level, BlockPos pos, FluidState state, RandomSource random) {
            MoltenBehavior.animateTick(level, pos, random);
        }

        @Override
        public void randomTick(ServerLevel level, BlockPos pos, FluidState state, RandomSource random) {
            MoltenBehavior.randomTick(level, pos, random);
        }

        @Override
        protected boolean isRandomlyTicking() {
            return true;
        }

        @Override
        protected void spreadTo(LevelAccessor level, BlockPos pos, BlockState state, Direction direction, FluidState target) {
            if (!MoltenBehavior.spreadTo(level, pos, state, direction)) {
                super.spreadTo(level, pos, state, direction, target);
            }
        }

        @Override
        protected void entityInside(Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier applier) {
            applier.apply(InsideBlockEffectType.CLEAR_FREEZE);
            applier.apply(InsideBlockEffectType.LAVA_IGNITE);
            applier.runAfter(InsideBlockEffectType.LAVA_IGNITE, Entity::lavaHurt);
        }

        @Override
        protected boolean canBeReplacedWith(FluidState state, BlockGetter level, BlockPos pos, Fluid other, Direction direction) {
            return state.getHeight(level, pos) >= 0.44444445F && other.defaultFluidState().is(FluidTags.WATER);
        }
    }

    private static final class MoltenSource extends BaseMolten {
        MoltenSource(String id) {
            super(id);
        }

        @Override
        public int getAmount(FluidState state) {
            return 8;
        }

        @Override
        public boolean isSource(FluidState state) {
            return true;
        }
    }

    private static final class MoltenFlowing extends BaseMolten {
        MoltenFlowing(String id) {
            super(id);
        }

        @Override
        protected void createFluidStateDefinition(StateDefinition.Builder<Fluid, FluidState> builder) {
            super.createFluidStateDefinition(builder);
            builder.add(LEVEL);
        }

        @Override
        public int getAmount(FluidState state) {
            return state.getValue(LEVEL);
        }

        @Override
        public boolean isSource(FluidState state) {
            return false;
        }
    }
}
