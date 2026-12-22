package com.itmecasey.primamateria.machine;

import com.itmecasey.primamateria.blockentity.CastingTrayBlockEntity;
import com.itmecasey.primamateria.blockentity.CrucibleBlockEntity;
import com.itmecasey.primamateria.fluid.FluidBuckets;
import com.itmecasey.primamateria.fluid.ItemFluids;
import com.itmecasey.primamateria.recipe.CrucibleRecipes;
import com.itmecasey.primamateria.util.Transfer;
import com.itmecasey.primamateria.view.TrayView;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** What happens when a player uses a crucible or a casting tray with something in hand. Server side. */
public final class CrucibleLogic {
    private CrucibleLogic() {
    }

    /** Lava, molten metals, and any scripted fluid flagged {@code hot: true} may go into a crucible. */
    public static boolean hot(String fluid) {
        return com.itmecasey.primamateria.fluid.FluidLook.isHot(fluid);
    }

    /** What a crucible takes from a bucket: a hot fluid, or any fluid of any mod that has any casting recipe. */
    public static boolean accepts(ServerLevel level, String fluid) {
        return hot(fluid) || CrucibleRecipes.hasAnyCast(level.recipeAccess(), fluid);
    }

    // ---- crucible ----

    public static InteractionResult useCrucible(ServerLevel level, BlockPos pos, Player player, InteractionHand hand, ItemStack stack) {
        if (!(level.getBlockEntity(pos) instanceof CrucibleBlockEntity be)) {
            return InteractionResult.PASS;
        }
        if (player.isSecondaryUseActive()) {
            return MachineClicks.take(level, pos, player);
        }
        if (stack.isEmpty()) {
            return be.pourIntoTrays(level) ? InteractionResult.SUCCESS : InteractionResult.PASS;
        }
        String id = Transfer.itemId(stack);
        Optional<String> bucketFluid = ItemFluids.carriedBy(stack);
        if (bucketFluid.isPresent()) {
            String fluid = bucketFluid.get();
            if (!accepts(level, fluid)) {
                return InteractionResult.PASS;
            }
            if (be.state().fill(fluid, FluidBuckets.BUCKET_AMOUNT)) {
                be.changed();
                ItemFluids.drainHeld(player, hand);
            }
            return InteractionResult.SUCCESS;
        }
        String held = be.state().fluid();
        if (!held.isEmpty() && ItemFluids.canFillWith(stack, held) && be.state().drain(FluidBuckets.BUCKET_AMOUNT)) {
            if (ItemFluids.fillHeld(player, hand, held)) {
                be.changed();
                return InteractionResult.SUCCESS;
            }
            be.state().fill(held, FluidBuckets.BUCKET_AMOUNT);
        }
        if (CrucibleRecipes.meltFor(level.recipeAccess(), stack) == null) {
            return MachineClicks.refuse(stack);
        }
        int put = 0;
        while (!stack.isEmpty() && be.state().addSolid(id)) {
            Transfer.consume(player, stack);
            put++;
        }
        if (put == 0) {
            return InteractionResult.CONSUME;
        }
        be.changed();
        return InteractionResult.SUCCESS;
    }

    // ---- casting tray ----

    public static InteractionResult useTray(ServerLevel level, BlockPos pos, Player player, InteractionHand hand, ItemStack stack) {
        if (!(level.getBlockEntity(pos) instanceof CastingTrayBlockEntity be)) {
            return InteractionResult.PASS;
        }
        if (player.isSecondaryUseActive()) {
            return MachineClicks.take(level, pos, player);
        }
        if (stack.isEmpty()) {
            if (!be.state().done()) {
                return InteractionResult.PASS;
            }
            String item = be.state().result();
            int taken = be.state().removeCount(be.state().count());
            be.changed();
            Transfer.giveBack(player, Transfer.stackOf(item, taken));
            return InteractionResult.SUCCESS;
        }
        if (be.state().stage() == TrayView.Stage.EMPTY && CrucibleRecipes.isPattern(level.recipeAccess(), stack)) {
            String id = Transfer.itemId(stack);
            if (id.equals(be.state().pattern())) {
                return MachineClicks.refuse(stack);
            }
            String old = be.state().clearPattern();
            be.state().setPattern(id);
            be.changed();
            Transfer.consume(player, stack);
            if (!old.isEmpty()) {
                Transfer.giveBack(player, Transfer.stackOf(old, 1));
            }
            return InteractionResult.SUCCESS;
        }
        Optional<String> bucketFluid = ItemFluids.carriedBy(stack);
        if (bucketFluid.isEmpty() || !accepts(level, bucketFluid.get())) {
            return MachineClicks.refuse(stack);
        }
        if (!be.state().canAccept()) {
            return InteractionResult.SUCCESS;
        }
        CrucibleRecipes.Cast cast = CrucibleRecipes.castFor(level.recipeAccess(), bucketFluid.get(), be.state().pattern());
        if (cast == null) {
            return InteractionResult.SUCCESS;
        }
        if (cast.consumePattern() && cast.amount() < FluidBuckets.BUCKET_AMOUNT) {
            // one pattern makes one item, so the rest of the bucket would be lost: a crucible pours this one
            return InteractionResult.SUCCESS;
        }
        // a bucket holds 1000 mB: it casts as many items as fit that amount (and one stack), so nothing is lost
        ItemStack sample = Transfer.stackOf(cast.result(), 1);
        int count = Math.max(1, Math.min(FluidBuckets.BUCKET_AMOUNT / cast.amount(), sample.isEmpty() ? 1 : sample.getMaxStackSize()));
        if (be.pour(bucketFluid.get(), cast, count)) {
            if (com.itmecasey.primamateria.Settings.soundEnabled("casting_tray")) {
                level.playSound(null, pos, SoundEvents.BUCKET_EMPTY_LAVA, SoundSource.BLOCKS, 0.8F, 1.0F);
            }
            ItemFluids.drainHeld(player, hand);
        }
        return InteractionResult.SUCCESS;
    }
}
